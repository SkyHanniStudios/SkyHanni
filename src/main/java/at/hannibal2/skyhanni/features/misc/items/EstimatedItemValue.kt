package at.hannibal2.skyhanni.features.misc.items

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.misc.EstimatedItemValueConfig
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemValueCalculationDataJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemsJson
import at.hannibal2.skyhanni.events.NeuRepositoryReloadEvent
import at.hannibal2.skyhanni.events.RenderItemTooltipEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.features.misc.items.enchants.Enchant
import at.hannibal2.skyhanni.features.misc.items.enchants.EnchantsJson
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemCategory
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.isRune
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyClicked
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds

private typealias NeuGemstoneCostJson = HashMap<NeuInternalName, HashMap<String, List<String>>>

@SkyHanniModule
object EstimatedItemValue {

    val config: EstimatedItemValueConfig get() = SkyHanniMod.feature.inventory.estimatedItemValues

    private val repoReloadCoroutine = CoroutineSettings("estimated item value repo reload")
    private val neuRepoReloadCoroutine = CoroutineSettings("estimated item value neu repo reload")

    private val tooltipTimeout = 200.milliseconds

    // dwell time on the same slot before the first display of an inventory session
    private val hoverDelay get() = config.hoverDelay.milliseconds

    private var display = emptyList<Renderable>()
    private val cache = mutableMapOf<SafeItemStack, List<Renderable>>()
    private var lastToolTipTime = SimpleTimeMark.farPast()
    private var hoveredItem: SafeItemStack? = null
    private var hoverStart = SimpleTimeMark.farPast()
    private var hoverDelayOver = false

    val gemstoneUnlockCosts = NeuGemstoneCostJson()
    var hasLegacyGemstoneSlots = emptyList<NeuInternalName>()
    var bookBundleAmount = emptyMap<String, Int>()
    var crimsonPrestigeCosts = emptyMap<String, Map<NeuInternalName, Int>>()
    private var currentlyShowing = false

    var itemValueCalculationData: ItemValueCalculationDataJson? = null
        private set

    internal var stackingEnchants: Map<String, Enchant.Stacking> = emptyMap()
        private set

    fun isCurrentlyShowing() = currentlyShowing && MinecraftCompat.screen != null

    @HandleEvent
    private fun onNeuRepoReload(event: NeuRepositoryReloadEvent) = neuRepoReloadCoroutine.launch {
        gemstoneUnlockCosts.clear()
        event.getConstantAsync<NeuGemstoneCostJson>("gemstonecosts").let(gemstoneUnlockCosts::putAll)
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) = repoReloadCoroutine.launch {
        val data = event.getConstantAsync<ItemsJson>("Items")
        bookBundleAmount = data.bookBundleAmount
        itemValueCalculationData = data.valueCalculationData
        crimsonPrestigeCosts = data.crimsonPrestigeCosts
        hasLegacyGemstoneSlots = data.hasLegacyGemstoneSlots.orEmpty()
        stackingEnchants = event.getConstantAsync<EnchantsJson>("Enchants").stacking
    }

    // TODO test if this can go now since NEU pv is gone (SB-PV mod support?)
    /**
     * Workaround for NEU Profile Viewer bug where the ItemTooltipEvent gets called for two items when hovering
     * over the border between two items.
     * Also fixes complications with ChatTriggers where they call the stack.getToolTips() method that causes the
     * ItemTooltipEvent to getting triggered multiple times per frame.
     */
    private var renderedItems = 0

    @HandleEvent
    private fun onGuiRenderOverlay() {
        renderedItems = 0
    }

    fun tryRendering() {
        currentlyShowing = checkCurrentlyVisible()
        if (!currentlyShowing) return

        if (SkyBlockUtils.debug) {
            if (InputKeys.KEY_RIGHT.isKeyClicked()) {
                EstimatedItemValueCalculator.starChange += 1
                cache.clear()
            } else if (InputKeys.KEY_LEFT.isKeyClicked()) {
                EstimatedItemValueCalculator.starChange -= 1
                cache.clear()
            }
        }

        try {
            // TODO this code needs to be changed around
            config.position.renderRenderables(display, posLabel = "Estimated Item Value")
        } catch (ex: RuntimeException) {
            // "No OpenGL context found in the current thread." - caused indiscriminately by any other mod
            // that tries to over-render the tooltip, and is not explicitly something we can solve here?
            // TODO start a deep sea activity: read mixin dumps, pinpoint the culprit, write over engineered workaround
            if (ex.message?.contains("No OpenGL context found in the current thread.") == true) return
            ErrorManager.logErrorWithData(
                ex, "Error in Estimated Item Value renderer",
                "display" to display,
                "posLabel" to "Estimated Item Value",
            )
        }
    }

    @HandleEvent
    private fun onChestGuiRender() {
        tryRendering()
    }

    private fun checkCurrentlyVisible(): Boolean {
        if (!SkyBlockUtils.inSkyBlock) return false
        if (!config.enabled) return false
        val hotkeyHeld = config.hotkey.isKeyHeld()
        if (!hotkeyHeld && !config.alwaysEnabled) return false
        if (lastToolTipTime.passedSince() > tooltipTimeout) return false

        if (display.isEmpty()) return false
        if (hotkeyHeld) return true

        // after the display check on purpose, an empty display must not end the delay
        return passHoverDelay()
    }

    private fun passHoverDelay(): Boolean {
        if (hoverDelayOver) return true
        if (!hoverDelay.isPositive()) return true
        // null before the first hover of an inventory session
        if (hoveredItem == null) return false
        // measured on the tooltip stream, so the linger time after leaving a slot does not count
        if (lastToolTipTime - hoverStart < hoverDelay) return false

        hoverDelayOver = true
        return true
    }

    @HandleEvent
    private fun onInventoryClose() {
        cache.clear()
        hoveredItem = null
        hoverDelayOver = false
    }

    @HandleEvent
    private fun onConfigLoad() {
        with(config) {
            ConditionalUtils.onToggle(
                enchantmentsCap,
                exactPrice,
                ignoreHelmetSkins,
                ignoreArmorDyes,
                ignoreRunes,
                priceSource,
            ) {
                cache.clear()
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onRenderItemTooltip(event: RenderItemTooltipEvent) {
        if (!config.enabled) return

        updateItem(event.stack)
    }

    private fun updateHoverTime(item: SafeItemStack) {
        // also restarts when the tooltip stream was interrupted, e.g. by moving over an empty area
        if (item === hoveredItem && lastToolTipTime.passedSince() <= tooltipTimeout) return
        hoveredItem = item
        hoverStart = SimpleTimeMark.now()
    }

    fun updateItem(item: SafeItemStack) {
        updateHoverTime(item)
        cache[item]?.let {
            display = it
            lastToolTipTime = SimpleTimeMark.now()
            return
        }

        val openInventoryName = InventoryUtils.openInventoryName()
        if (openInventoryName.startsWith("Museum ")) {
            if (item.getLore().any { it.contains("Armor Set") }) {
                return
            }
        }
        if (openInventoryName == "Island Deliveries") {
            if (item.getLore().any { it == "§eClick to collect!" }) {
                return
            }
        }

        val newDisplay = try {
            draw(item)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Error in Estimated Item Value renderer",
                "openInventoryName" to openInventoryName,
                "item" to item,
                "item name" to item.repoItemName,
                "internal name" to item.getInternalNameOrNull(),
                "lore" to item.getLore(),
            )
            emptyList()
        }

        cache[item] = newDisplay
        display = newDisplay
        lastToolTipTime = SimpleTimeMark.now()
    }

    private fun SafeItemStack.shouldIgnoreDraw(): Boolean {
        this.getInternalNameOrNull()?.let { internalName ->
            val name = this.hoverName.formattedTextCompatLeadingWhiteLessResets()
            return (
                this.getItemCategoryOrNull() == ItemCategory.ENCHANTED_BOOK ||
                    name.contains("Salesperson") ||
                    name == "§6☘ Category: Item Ability (Passive)" ||
                    internalName.isRune() ||
                    internalName.startsWith("ULTIMATE_ULTIMATE_") ||
                    internalName.startsWith("CATACOMBS_PASS_") ||
                    internalName.startsWith("MASTER_CATACOMBS_PASS_") ||
                    internalName.startsWith("MAP-") ||
                    internalName.contains("UNIQUE_RUNE") ||
                    internalName.contains("WISP_POTION") ||
                    (
                        !InventoryUtils.isSlotInPlayerInventory(this) &&
                            InventoryUtils.openInventoryName() == "Choose a wardrobe slot"
                        )
                )
        } ?: return true
    }

    private fun draw(stack: SafeItemStack): List<Renderable> {
        if (stack.shouldIgnoreDraw()) return emptyList()

        val list = mutableListOf<String>()
        list.add("§aEstimated Item Value:")
        val estimateData = EstimatedItemValueCalculator.calculate(stack)
        list.addAll(estimateData.costBreakdown)
        val totalPrice = estimateData.totalPrice
        val basePrice = estimateData.basePrice

        if (basePrice == totalPrice) return emptyList()

        val numberFormat = if (config.exactPrice.get()) {
            totalPrice.roundToLong().addSeparators()
        } else {
            totalPrice.shortFormat()
        }
        list.add("§aTotal: §6§l$numberFormat coins")

        return list.map(StringRenderable::from)
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "misc.estimatedIemValueEnabled", "misc.estimatedItemValues.enabled")
        event.move(3, "misc.estimatedItemValueHotkey", "misc.estimatedItemValues.hotkey")
        event.move(3, "misc.estimatedIemValueAlwaysEnabled", "misc.estimatedItemValues.alwaysEnabled")
        event.move(3, "misc.estimatedIemValueEnchantmentsCap", "misc.estimatedItemValues.enchantmentsCap")
        event.move(3, "misc.estimatedIemValueExactPrice", "misc.estimatedItemValues.exactPrice")
        event.move(3, "misc.itemPriceDataPos", "misc.estimatedItemValues.itemPriceDataPos")

        event.move(31, "misc.estimatedItemValues", "inventory.estimatedItemValues")

        event.move(94, "inventory.estimatedItemValues.itemPriceDataPos", "inventory.estimatedItemValues.position")
    }
}
