package at.hannibal2.skyhanni.utils.tracker

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.config.features.misc.tracker.ItemTrackerGenericConfig
import at.hannibal2.skyhanni.config.features.misc.tracker.ItemTrackerGenericConfig.ItemTrackerConfig.TextPart
import at.hannibal2.skyhanni.config.features.misc.tracker.individual.GenericIndividualTrackerConfig
import at.hannibal2.skyhanni.config.storage.ProfileSpecificStorage
import at.hannibal2.skyhanni.data.ItemAddManager
import at.hannibal2.skyhanni.data.TrackerManager
import at.hannibal2.skyhanni.data.slayer.SlayerApi
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.ItemAddEvent
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.ItemPriceSource
import at.hannibal2.skyhanni.utils.ItemPriceUtils.formatCoin
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPriceName
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.ItemUtils.readableInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemNameCompact
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.SKYBLOCK_COIN
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.pluralize
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sortedDesc
import at.hannibal2.skyhanni.utils.compat.appendWithColor
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.inPartialHours
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.addButton
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.empty
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.renderables.toSearchable
import net.minecraft.ChatFormatting
import kotlin.math.absoluteValue
import kotlin.math.min
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

open class
SkyHanniItemTracker<Data : ItemTrackerData<*>>(
    name: String,
    createNewSession: () -> Data,
    getStorage: (ProfileSpecificStorage) -> Data,
    extraDisplayModes: Map<DisplayMode, (ProfileSpecificStorage) -> Data> = emptyMap(),
    trackerConfig: () -> GenericIndividualTrackerConfig<ItemTrackerGenericConfig>,
    customUptimeControl: Boolean = false,
    drawDisplay: (Data) -> List<Searchable>,
) : SkyHanniTracker<Data, GenericIndividualTrackerConfig<ItemTrackerGenericConfig>>(
    name,
    createNewSession,
    getStorage,
    extraDisplayModes,
    customUptimeControl = customUptimeControl,
    drawDisplay = drawDisplay,
    trackerConfig = { trackerConfig() },
) {
    companion object {
        private val universalTracker get() = SkyHanniMod.feature.misc.tracker
    }

    private val config: ItemTrackerGenericConfig
        get() =
            if (trackerSpecificConfig.useUniversalConfig) universalTracker else trackerSpecificConfig.trackerConfig

    @get:JvmName("getItemTrackerConfig")
    internal val itemTrackerConfig: ItemTrackerGenericConfig.ItemTrackerConfig get() = config.itemTracker

    private var scrollValue = ScrollValue()

    open fun addCoins(amount: Int, command: Boolean) {
        modify {
            it.addItem(SKYBLOCK_COIN, amount, command)
        }
    }

    open fun addItem(internalName: NeuInternalName, amount: Int, command: Boolean, message: Boolean = true) {
        modify {
            it.addItem(internalName, amount, command)
        }
        getSharedTracker()?.let { sharedData ->
            val isHidden = sharedData.get(DisplayMode.TOTAL).items[internalName]?.hidden
            if (isHidden != null) sharedData.modify { it.items[internalName]?.hidden = isHidden }
        }

        if (command) logCommandAdd(internalName, amount)
        handlePossibleRareDrop(internalName, amount, message)
    }

    open fun ItemAddEvent.addItemFromEvent() {
        val command = source == ItemAddManager.Source.COMMAND
        modify { data ->
            data.addItem(internalName, amount, command)
            logCompletedAddEvent()
        }
    }

    fun logCommandAdd(internalName: NeuInternalName, amount: Int) {
        val action = if (amount > 0) "added to" else "removed from"
        ChatUtils.chat("Manually $action $name: ${internalName.getPriceName(amount.absoluteValue)}")
    }

    fun ItemAddEvent.logCompletedAddEvent() {
        if (source != ItemAddManager.Source.COMMAND) return
        TrackerManager.commandEditTrackerSuccess = true
        logCommandAdd(internalName, amount)
    }

    private fun NeuInternalName.getCleanName(
        items: Map<NeuInternalName, ItemTrackerData.TrackedItem>,
        getCoinName: (ItemTrackerData.TrackedItem) -> String,
    ): String {
        val item = items[this] ?: error("Item not found for $this")
        return if (this == SKYBLOCK_COIN) getCoinName.invoke(item) else this.repoItemNameCompact
    }

    open fun drawItems(
        data: Data,
        filter: (NeuInternalName) -> Boolean,
        lists: MutableList<Searchable>,
        /**
         * Extensions to allow for BucketedTrackers to re-use this code block.
         * The default values are for any 'normal' item tracker, but can in theory
         * be overridden by any tracker that needs to.
         */
        itemsAccessor: () -> Map<NeuInternalName, ItemTrackerData.TrackedItem> = { data.items },
        getCoinName: (ItemTrackerData.TrackedItem) -> String = { item -> data.getCoinName(item) },
        itemRemover: (NeuInternalName, String) -> Unit = { item, cleanName ->
            modify {
                it.items.remove(item)
            }
            ChatUtils.chat("Removed $cleanName §efrom $name.")
        },
        itemHider: (NeuInternalName, Boolean) -> Unit = { item, currentlyHidden ->
            modify {
                it.toggleItemHide(item, currentlyHidden)
            }
        },
        getLoreList: (NeuInternalName, ItemTrackerData.TrackedItem) -> List<String> = { internalName, item ->
            if (internalName == SKYBLOCK_COIN) data.getCoinDescription(item)
            else data.getDescription(item)
        },
    ): Double {
        var profit = 0.0
        val items = mutableMapOf<NeuInternalName, Long>()
        val dataItems = itemsAccessor.invoke()
        for ([internalName, itemProfit] in dataItems) {
            if (!filter(internalName)) continue

            val amount = itemProfit.totalAmount
            val pricePer = if (internalName == SKYBLOCK_COIN) 1.0 else data.getCustomPricePer(internalName, this)
            val price = (pricePer * amount).toLong()
            val hidden = itemProfit.hidden

            if (isInventoryOpen() || !hidden) {
                items[internalName] = price
            }
            if (!hidden || !itemTrackerConfig.excludeHiddenItemsInPrice) {
                profit += price
            }
        }

        val table = mutableMapOf<List<Renderable>, String>()

        for ([internalName, price] in items.sortedDesc()) {
            val itemProfit = dataItems[internalName] ?: error("Item not found for $internalName")

            val amount = itemProfit.totalAmount
            val displayAmount = if (internalName == SKYBLOCK_COIN) itemProfit.timesGained else amount

            val cleanName = internalName.getCleanName(dataItems, getCoinName)

            val hidden = itemProfit.hidden
            val priceFormat = price.formatCoin(gray = hidden)
            val newDrop = itemProfit.lastTimeUpdated.passedSince() < 10.seconds && itemTrackerConfig.showRecentDrops
            val numberColor = if (newDrop) "§a§l" else "§7"

            val formattedName = cleanName.removeColor(keepFormatting = true).replace("§r", "")
            val displayName = if (hidden) "§8§m$formattedName" else cleanName

            val loreText = getLoreList.invoke(internalName, itemProfit)
            val lore: List<String> = buildLore(loreText, hidden, newDrop, internalName, displayAmount)

            // TODO add row abstraction to api, with common click+hover behaviour
            fun string(string: String): Renderable = if (isInventoryOpen()) Renderable.clickable(
                string,
                tips = lore,
                onLeftClick = {
                    if (KeyboardManager.isModifierKeyDown()) itemRemover.invoke(internalName, cleanName)
                    else itemHider.invoke(internalName, hidden)
                    // TODO remove unnecessary update call, as both invokes above call the modify fun. in modify there is also a update call
                    update()
                },
            ) else Renderable.text(string)

            val row = mutableMapOf<TextPart, Renderable>()
            row[TextPart.NAME] = string(" $displayName")

            row[TextPart.ICON] = if (internalName == SKYBLOCK_COIN) {
                Renderable.item(ItemUtils.getCoinItemStack(amount))
            } else {
                Renderable.item(internalName)
            }

            row[TextPart.TOTAL_PRICE] = string(" $priceFormat")
            row[TextPart.AMOUNT] = string(" $numberColor${formatItemAmount(displayAmount)}x")

            val line = itemTrackerConfig.textOrder.get().mapNotNull { row[it] }
            table[line] = cleanName
        }

        val scrollValue = (data as? BucketedItemTrackerData<*, *>)?.selectedScrollValue ?: scrollValue
        Renderable.searchableScrollable(
            table,
            key = 99,
            lines = min(items.size, itemTrackerConfig.itemsShown.get()),
            velocity = 5.0,
            textInput = textInput,
            scrollValue = scrollValue,
            asTable = itemTrackerConfig.showTable.get(),
            showScrollableTipsInList = isInventoryOpen(),
        )?.let {
            lists.add(it.toSearchable())
        }


        return profit
    }

    private fun buildLore(
        loreFormat: List<String>,
        hidden: Boolean,
        newDrop: Boolean,
        internalName: NeuInternalName,
        displayAmount: Long,
    ) = buildList {
        add(internalName.repoItemName)
        if (shouldShowExactItemAmount(displayAmount)) {
            add("§7Exact amount: §e${displayAmount.addSeparators()}x")
        }
        add("")
        addAll(loreFormat)
        add("")
        if (newDrop) {
            add("§aYou obtained this item recently.")
            add("")
        }
        add("§eClick to " + (if (hidden) "show" else "hide") + "!")
        add("§eControl + Click to remove this item!")

        add("")
        add("§7Use §e/shedittracker ${internalName.readableInternalName} <amount>")
        add("§7to edit the number.")
        add("§7Use negative numbers to remove items.")

        if (SkyBlockUtils.debug) {
            add("")
            add("§7$internalName")
        }
    }

    protected open fun formatItemAmount(amount: Long): String = amount.addSeparators()

    protected open fun shouldShowExactItemAmount(amount: Long): Boolean = false

    fun addTotalProfit(
        profit: Double,
        totalAmount: Long,
        action: String,
        duration: Duration,
        actionPluralized: String = "",
        actionShorten: Boolean = true,
    ): List<Searchable> {
        val profitFormat = profit.toLong().addSeparators()
        val profitPrefix = if (profit < 0) "§c" else "§6"

        val profitTips = buildList {
            if (totalAmount > 0) {
                val profitPerCatch = profit / totalAmount
                add("§7Profit per $action: $profitPrefix${profitPerCatch.shortFormat()}")
            }

            if (duration > 0.seconds) {
                val profitPerHour = profit / duration.inPartialHours
                add("§7Profit per hour: $profitPrefix${profitPerHour.shortFormat()}")
            }

            if (totalAmount > 0 && duration > 0.seconds && actionPluralized != "") {
                val amountPerHour = totalAmount / duration.inPartialHours
                val amount = if (actionShorten) amountPerHour.shortFormat() else amountPerHour.roundTo(1)
                add("§7$actionPluralized per hour: §e$amount")
            }
        }


        val tips: List<String> = buildList {
            addAll(profitTips)
            addAll(
                listOf(
                    "",
                    "§eClick to copy line!",
                    "§eShift Click to include stats in this tooltip!",
                ),
            )
        }

        val coinFormat = "coin".pluralize(profit.toInt())
        val text = "§e${getDisplayMode()} Profit: $profitPrefix$profitFormat $coinFormat"

        val profitRenderable = Renderable.clickable(
            text,
            tips = tips,
            onLeftClick = {
                val line = "$name: ${text.removeColor()}"
                val tipStats = profitTips.take(2)
                val fullTipsLine = line + "\n " + tipStats.joinToString(" \n") { it.removeColor() }
                copyOnClick(line, fullTipsLine, "profit")
            },
        )
        val profitPerHourRenderable =
            if (shouldShowProfitPerHour()) profitPerHourRenderable(profit, duration) else Renderable.empty()
        return listOf(profitRenderable.toSearchable(), profitPerHourRenderable.toSearchable())
    }

    private fun shouldShowProfitPerHour() =
        config.itemTracker.profitPerHour.get() && !(getDisplayMode() == DisplayMode.TOTAL && config.onlyShowSession.get())

    private fun profitPerHourRenderable(profit: Double, duration: Duration): Renderable {
        if (duration == 0.seconds) return Renderable.empty()
        val profitPerHour = profit / duration.inPartialHours
        val profitPerHourFormat = profitPerHour.roundTo(0).addSeparators()
        val coinFormat = "coin".pluralize(profitPerHour.toInt())
        val profitPrefix = if (profitPerHour < 0) "§c" else "§6"
        val text = "§eProfit Per Hour: $profitPrefix$profitPerHourFormat $coinFormat"

        val tips = listOf(
            "§7Uptime: §b${duration.format()}",
            "",
            "§eClick to copy line!",
            "§eShift Click to include stats in this tooltip!",
        )
        return Renderable.clickable(
            text,
            tips = tips,
            onLeftClick = {
                val line = "$name: ${text.removeColor()}"
                val tipStats = tips[0]
                val fullTipsLine = "$line\n${tipStats.removeColor()}"
                copyOnClick(line, fullTipsLine, "profit per hour")
            },
        )
    }

    private fun copyOnClick(line: String, fullTipsLine: String, type: String) {
        if (KeyboardManager.isShiftKeyDown()) ClipboardUtils.copyToClipboard(fullTipsLine)
        else ClipboardUtils.copyToClipboard(line)
        ChatUtils.chat("§eCopied $name $type to clipboard!")
    }

    fun handlePossibleRareDrop(internalName: NeuInternalName, amount: Int, message: Boolean = true) {
        val [itemName, price] = SlayerApi.getItemNameAndPrice(internalName, amount)
        if (itemTrackerConfig.warnings.chat && price >= itemTrackerConfig.warnings.minimumChat && message) {
            ChatUtils.chat(
                componentBuilder {
                    appendWithColor("+Tracker Drop", ChatFormatting.GREEN)
                    appendWithColor(": ", ChatFormatting.GRAY)
                    append("§r$itemName")
                },
            )
        }
        if (itemTrackerConfig.warnings.title && price >= itemTrackerConfig.warnings.minimumTitle) {
            TitleManager.sendTitle("§a+ $itemName", weight = price)
        }
    }

    fun addPriceFromButton(lists: MutableList<Searchable>) {
        if (isInventoryOpen()) {
            lists.addButton<ItemPriceSource>(
                label = "Price Source",
                current = config.priceSource,
                getName = { it.sellName },
                onChange = {
                    config.priceSource = it
                    update()
                },
                universe = ItemPriceSource.entries,
            )
        }
    }

    override fun hideInEstimatedItemValue(): Boolean {
        return config.itemTracker.hideInEstimatedItemValue
    }

    override fun hideOutsideInventory(): Boolean {
        return config.itemTracker.hideOutsideInventory
    }
}
