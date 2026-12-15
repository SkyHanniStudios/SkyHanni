package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.StorageApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.inventory.ChestValueConfig.NumberFormatEntry
import at.hannibal2.skyhanni.config.features.inventory.ChestValueConfig.SortingTypeEntry
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.InventoryOpenEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniTickEvent
import at.hannibal2.skyhanni.features.dungeon.DungeonApi
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi
import at.hannibal2.skyhanni.features.minion.MinionFeatures
import at.hannibal2.skyhanni.features.misc.items.EstimatedItemValue
import at.hannibal2.skyhanni.features.misc.items.EstimatedItemValueCalculator
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.features.rift.RiftApi.motesNpcPrice
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getPetInternalNameWithLevel
import at.hannibal2.skyhanni.utils.ItemUtils.isAnySoulbound
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemNameCompact
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStackOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getPetLevel
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addItemStack
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.addRenderableButton
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.addLine
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.world.inventory.Slot

@SkyHanniModule
object ChestValue {

    private val config get() = SkyHanniMod.feature.inventory.chestValueConfig
    private var display = emptyList<Renderable>()
    private var chestItems = emptyMap<String, ChestItem>()
    private val inInventory get() = isValidStorage()
    private var inOwnInventory = false
    private val scrollValue = ScrollValue()

    private val patternGroup = RepoPattern.group("inventory.chestvalue")

    /**
     * REGEX-TEST: Personal Vault
     * REGEX-TEST: Chest Storage
     * REGEX-TEST: Wood Chest+
     */
    private val relevantChestValuePattern by patternGroup.pattern(
        "relevant",
        "Personal Vault|Chest Storage|Wood Chest\\+",
    )

    /**
     * REGEX-TEST: Redstone Minion XII
     * REGEX-FAIL: Inferno Minion Recipes
     */
    private val minionInventoryPattern by patternGroup.pattern(
        "minion",
        ".* Minion (?:[IVX]{1,4}|\\d+)$",
    )

    private val minionChestPattern by patternGroup.pattern("minionchest", "Minion Chest")

    private val chestValueInventory = InventoryDetector(checkInventoryName = ::isChestValueInventory)
    private val minionMenu = InventoryDetector(
        checkInventoryName = { IslandType.PRIVATE_ISLAND.isInIsland() && minionInventoryPattern.matches(it.removeColor()) },
    )
    private val minionChest = InventoryDetector(
        checkInventoryName = { IslandType.PRIVATE_ISLAND.isInIsland() && minionChestPattern.matches(it.removeColor()) },
    )

    private enum class ValueContext(val displayName: String, val useMotes: Boolean = false) {
        OWN_INVENTORY("Estimated Inventory Value"),
        OWN_INVENTORY_RIFT("Estimated Inventory Motes Value", useMotes = true),
        RIFT("Estimated Motes Value", useMotes = true),
        MINION_MENU("Estimated Minion Value"),
        MINION_CHEST("Estimated Chest Value"),
        CHEST("Estimated Chest Value"),
    }

    private fun currentContext(): ValueContext {
        val inRift = RiftApi.inRift()
        return when {
            inOwnInventory -> if (inRift) ValueContext.OWN_INVENTORY_RIFT else ValueContext.OWN_INVENTORY
            inRift -> ValueContext.RIFT
            minionMenu.isInside() -> ValueContext.MINION_MENU
            minionChest.isInside() -> ValueContext.MINION_CHEST
            else -> ValueContext.CHEST
        }
    }

    @HandleEvent
    private fun onChestGuiRender() {
        if (!isEnabled()) return
        if (DungeonApi.inDungeon() && !config.enableInDungeons) return
        if (!inOwnInventory) {
            if (InventoryUtils.openInventoryName() == "") return
        }

        if (!config.showDuringEstimatedItemValue && EstimatedItemValue.isCurrentlyShowing()) return

        if (inInventory) {
            config.position.renderRenderables(
                display,
                extraSpace = -1,
                posLabel = currentContext().displayName,
            )
        }
    }

    @HandleEvent
    private fun onTick(event: SkyHanniTickEvent) {
        if (!isEnabled()) return
        if (!event.isMod(5)) return
        val inInv = MinecraftCompat.screen is InventoryScreen
        inOwnInventory = inInv && config.enableInOwnInventory
        if (!inInventory) return
        update()
    }

    @HandleEvent(InventoryOpenEvent::class)
    private fun onInventoryOpen() {
        if (!isEnabled()) return
        if (inInventory) {
            DelayedRun.runOrNextTick {
                update()
            }
        }
    }

    @HandleEvent
    private fun onInventoryClose() {
        chestItems = emptyMap()
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(152, "rift.motes.inventoryValue.enabled", "inventory.chestValueConfig.showMotesInRift")
    }

    private fun update() {
        display = drawDisplay()
    }

    private fun drawDisplay() = buildList {
        val context = currentContext()
        init(context)

        if (chestItems.isEmpty()) return@buildList

        val values = chestItems.values
        addToList(values, context.displayName, context.useMotes)
        addButton(context)
    }

    fun MutableList<Renderable>.addToList(values: Collection<ChestItem>, featureName: String, useMotes: Boolean = false) {
        val priceColor = if (useMotes) "§d" else "§6"

        val counted = sortedList(values).filter { useMotes || !config.ignoreSoulbound || !it.stack.isAnySoulbound() }
        val shown = counted.filter { useMotes || it.total >= config.hideBelow }.take(config.itemToShow.coerceAtLeast(0))
        addString("§7$featureName: §o(Showing ${shown.size} of ${counted.size} items)")

        for (item in shown) {
            with(item) {
                val text = formatItemLine(amount, name ?: stack.displayNameWithPetLevel(), priceColor, total)
                addLine { addItemLine(text, tips, stack, index) }
            }
        }

        val currency = if (useMotes) "Motes" else "coins"
        addString("§aTotal value: $priceColor${counted.sumOf { it.total }.formatPrice()} $currency")
    }

    private fun SafeItemStack.displayNameWithPetLevel(): String {
        val level = if (getPetInternalNameWithLevel() != getInternalName()) " ${getPetLevel()}" else ""
        return "${repoItemNameCompact}$level"
    }

    private fun formatItemLine(amount: Int, displayName: String, priceColor: String, total: Double): String {
        if (!config.alignedDisplay) {
            return "$displayName §7x$amount: $priceColor${total.formatPrice()}"
        }

        val textAmount = " §7x${amount.addSeparators()}:"
        val width = Minecraft.getInstance().font.width(textAmount)
        val name = "${displayName.reduceStringLength((config.nameLength - width), ' ')} $textAmount"
        val price = "$priceColor${(total).formatPrice()}"
        return "$name $price"
    }

    private fun MutableList<Renderable>.addItemLine(text: String, tips: List<String>, stack: SafeItemStack, index: MutableList<Int>) {
        addString(" §7- ")
        if (config.showStacks) addItemStack(stack)
        Renderable.hoverTips(
            text,
            tips,
            stack = stack,
            highlightsOnHoverSlots = if (config.enableHighlight) index else emptyList(),
        ).let(::add)
    }

    private fun sortedList(values: Collection<ChestItem>): List<ChestItem> = when (config.sortingType) {
        SortingTypeEntry.DESCENDING -> values.sortedByDescending { it.total }
        SortingTypeEntry.ASCENDING -> values.sortedBy { it.total }
    }

    private fun MutableList<Renderable>.addButton(context: ValueContext) {
        addRenderableButton<SortingTypeEntry>(
            label = "Price Sorting",
            current = config.sortingType,
            onChange = {
                config.sortingType = it
                update()
            },
            scrollValue = scrollValue,
        )

        addRenderableButton<NumberFormatEntry>(
            label = "Value Format",
            current = config.formatType,
            onChange = {
                config.formatType = it
                update()
            },
            scrollValue = scrollValue,
        )

        addRenderableButton(
            label = "Display Type",
            config = config::alignedDisplay,
            enabled = "Aligned",
            disabled = "Normal",
            onChange = { update() },
            scrollValue = scrollValue,
        )

        if (context == MINION_MENU) {
            addRenderableButton(
                label = "Include Tools",
                config = config::includeMinionTools,
                enabled = "Yes",
                disabled = "No",
                onChange = { update() },
                scrollValue = scrollValue,
            )
            addRenderableButton(
                label = "Include Minion",
                config = config::includeMinionItem,
                enabled = "Yes",
                disabled = "No",
                onChange = { update() },
                scrollValue = scrollValue,
            )
        }
    }

    private fun init(context: ValueContext) {
        if (!inInventory) return
        val slots = if (inOwnInventory) {
            InventoryUtils.getSlotsInOwnInventory()
        } else {
            InventoryUtils.getItemsInOpenChest().filter {
                it.hasItem() && it.container != MinecraftCompat.localPlayerOrThrow.inventory &&
                    (context != MINION_MENU || it.isCountedInMinionMenu())
            }
        }
        val stacks = buildMap {
            slots.forEach {
                put(it.containerSlot, it.item)
            }
        }
        val items = createItems(stacks, context.useMotes)
        val heldCoins = if (context == MINION_MENU) MinionFeatures.getHeldCoinsOrNull()?.takeIf { it > 0 } else null
        chestItems = heldCoins?.let { items + ("Held Coins" to heldCoinsItem(it)) } ?: items
    }

    /** The tool column and the minion itself only count when their button in the display is on. */
    private fun Slot.isCountedInMinionMenu(): Boolean {
        if (index % 9 == 1 && !config.includeMinionTools) return false
        if (item.isMinionItem() && !config.includeMinionItem) return false
        return true
    }

    private fun heldCoinsItem(coins: Double) = ChestItem(
        mutableListOf(MinionFeatures.MINION_HOPPER_SLOT),
        1,
        ItemUtils.getCoinItemStack(coins),
        coins,
        listOf("§aHeld Coins: §6§l${coins.formatPrice()} coins"),
        name = "§6Hopper Coins",
    )

    private fun SafeItemStack.isMinionItem() = getInternalNameOrNull()?.contains("_GENERATOR_") == true

    fun createItems(stacks: Map<Int, SafeItemStack>, useMotes: Boolean = false): Map<String, ChestItem> = buildMap {
        for ([i, stack] in stacks) {
            val (internalName, value, tips) = stack.getItemValueOrNull(useMotes) ?: continue
            val item = getOrPut("$internalName+$value") {
                ChestItem(mutableListOf(), 0, stack, 0.0, tips)
            }
            item.index.add(i)
            item.amount += stack.count
            item.total += value * stack.count
        }
    }

    private data class ItemValue(val internalName: NeuInternalName, val value: Double, val tips: List<String>)

    private fun SafeItemStack.getItemValueOrNull(useMotes: Boolean): ItemValue? {
        val internalName = getInternalNameOrNull() ?: return null
        if (internalName.getItemStackOrNull() == null) return null
        val tips = mutableListOf<String>()
        val value = if (useMotes) {
            // The stack overload returns null for items transferred into the Rift
            if (motesNpcPrice() == null) return null
            internalName.motesNpcPrice() ?: return null
        } else {
            EstimatedItemValueCalculator.calculate(this, tips).first
        }
        if (value == 0.0) return null
        tips.add(
            if (useMotes) "§aValue per item: §d§l${value.formatPrice()} Motes"
            else "§aTotal: §6§l${value.formatPrice()} coins",
        )
        return ItemValue(internalName, value, tips)
    }

    private fun Double.formatPrice(): String {
        return when (config.formatType) {
            NumberFormatEntry.SHORT -> this.shortFormat(preciseBillions = this > 1_000_000_000)
            NumberFormatEntry.LONG -> this.addSeparators()
        }
    }

    private fun isValidStorage(): Boolean {
        if (inOwnInventory) return true
        if (MinecraftCompat.screen !is ContainerScreen) return false
        if (BazaarApi.inBazaarInventory) return false
        val context = currentContext()
        if (context == MINION_MENU || context == MINION_CHEST) return config.enableInMinions
        return chestValueInventory.isInside()
    }

    private fun isChestValueInventory(inventoryName: String): Boolean {
        if (StorageApi.isStorageInventory(inventoryName)) return true
        return InventoryUtils.isInNormalChest(inventoryName) || relevantChestValuePattern.matches(inventoryName.removeColor())
    }

    private fun String.reduceStringLength(targetLength: Int, char: Char): String {
        val font = Minecraft.getInstance().font
        val spaceWidth = font.width(char.toString())

        var currentString = this
        var currentLength = font.width(currentString)

        while (currentLength > targetLength) {
            currentString = currentString.dropLast(1)
            currentLength = font.width(currentString)
        }

        val difference = targetLength - currentLength

        if (difference > 0) {
            val numSpacesToAdd = difference / spaceWidth
            val spaces = " ".repeat(numSpacesToAdd)
            return currentString + spaces
        }

        return currentString
    }

    data class ChestItem(
        val index: MutableList<Int>,
        var amount: Int,
        val stack: SafeItemStack,
        var total: Double,
        val tips: List<String>,
        val name: String? = null,
    )

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && if (currentContext().useMotes) config.showMotesInRift else config.enabled
}
