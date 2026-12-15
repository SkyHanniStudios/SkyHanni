package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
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
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getPetInternalNameWithLevel
import at.hannibal2.skyhanni.utils.ItemUtils.isAnySoulbound
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemNameCompact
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
        "Personal Vault|Chest Storage|Wood Chest\\+"
    )

    /**
     * REGEX-TEST: Redstone Minion XII
     * REGEX-FAIL: Inferno Minion Recipes
     */
    private val minionInventoryPattern by patternGroup.pattern(
        "minion",
        ".* Minion (?:[IVX]{1,4}|\\d+)$"
    )

    /**
     * REGEX-TEST: Ender Chest (1/4)
     * REGEX-TEST: Small Backpack (Slot #1)
     * REGEX-TEST: Small Backpack ✦ (Slot #9)
     * REGEX-TEST: Rift Storage (1/2)
     */
    // TODO: StorageApi
    private val storagesPattern by patternGroup.list(
        "storages",
        "Ender Chest \\((?<page>\\d+)/\\d+\\)",
        ".* Backpack (?:✦ )?\\(Slot #(?<page>\\d+)\\)",
        "Rift Storage(?: \\((?<page>\\d+)/\\d+\\))?"
    )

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
                posLabel = featureName(),
            )
        }
    }

    private fun featureName() = if (inOwnInventory) "Estimated Inventory Value" else "Estimated Chest Value"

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

    private fun update() {
        display = drawDisplay()
    }

    private fun drawDisplay() = buildList {
        init()

        if (chestItems.isEmpty()) return@buildList

        val values = chestItems.values
        addToList(values, featureName())
        addButton()
    }

    fun MutableList<Renderable>.addToList(values: Collection<ChestItem>, featureName: String) {
        val sortedList = sortedList(values)
        var totalPrice = 0.0
        var rendered = 0
        val amountShowing = if (config.itemToShow > sortedList.size) sortedList.size else config.itemToShow
        addString("§7$featureName: §o(Showing $amountShowing of ${sortedList.size} items)")
        for ((index, amount, stack, total, tips) in sortedList) {
            if (config.ignoreSoulbound && stack.isAnySoulbound()) continue
            totalPrice += total
            if (rendered >= config.itemToShow) continue
            if (total < config.hideBelow) continue
            val textAmount = " §7x${amount.addSeparators()}:"
            val width = Minecraft.getInstance().font.width(textAmount)
            val level = if (stack.getPetInternalNameWithLevel() != stack.getInternalName()) " ${stack.getPetLevel()}" else ""
            val displayName = "${stack.repoItemNameCompact}$level"
            val name = "${displayName.reduceStringLength((config.nameLength - width), ' ')} $textAmount"
            val price = "§6${(total).formatPrice()}"
            val text = if (config.alignedDisplay) "$name $price"
            else "$displayName §7x$amount: §6${total.formatPrice()}"

            addLine {
                val renderable = Renderable.hoverTips(
                    text,
                    tips,
                    stack = stack,
                    highlightsOnHoverSlots = if (config.enableHighlight) index else emptyList(),
                )
                addString(" §7- ")
                if (config.showStacks) addItemStack(stack)
                add(renderable)
            }
            rendered++
        }
        addString("§aTotal value: §6${totalPrice.formatPrice()} coins")
    }

    private fun sortedList(values: Collection<ChestItem>): List<ChestItem> = when (config.sortingType) {
        SortingTypeEntry.DESCENDING -> values.sortedByDescending { it.total }
        SortingTypeEntry.ASCENDING -> values.sortedBy { it.total }
    }

    private fun MutableList<Renderable>.addButton() {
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
            onChange = {
                update()
            },
            scrollValue = scrollValue,
        )
    }

    private fun init() {
        if (!inInventory) return
        val slots = if (inOwnInventory) {
            InventoryUtils.getSlotsInOwnInventory()
        } else {
            val isMinion = minionInventoryPattern.matches(InventoryUtils.openInventoryName())
            InventoryUtils.getItemsInOpenChest().filter {
                it.hasItem() && it.container != MinecraftCompat.localPlayerOrThrow.inventory && (!isMinion || it.index % 9 != 1)
            }
        }
        val stacks = buildMap {
            slots.forEach {
                put(it.containerSlot, it.item)
            }
        }
        chestItems = createItems(stacks)
    }

    fun createItems(stacks: Map<Int, SafeItemStack>) = buildMap {
        for ((i, stack) in stacks) {
            val internalName = stack.getInternalNameOrNull() ?: continue
            if (internalName.getItemStackOrNull() == null) continue
            val estimateData = EstimatedItemValueCalculator.calculate(stack)
            val total = estimateData.totalPrice
            val key = "$internalName+$total"

            val list = estimateData.costBreakdown.toMutableList()
            list.add("§aTotal: §6§l${total.formatPrice()} coins")
            if (total == 0.0) continue
            val item = getOrPut(key) {
                ChestItem(mutableListOf(), 0, stack, 0.0, list)
            }
            item.index.add(i)
            item.amount += stack.count
            item.total += total * stack.count
        }
    }

    private fun Double.formatPrice(): String {
        return when (config.formatType) {
            NumberFormatEntry.SHORT -> this.shortFormat(preciseBillions = this > 1_000_000_000)
            NumberFormatEntry.LONG -> this.addSeparators()
        }
    }

    @Suppress("ReturnCount")
    private fun isValidStorage(): Boolean {
        if (inOwnInventory) return true
        val name = InventoryUtils.openInventoryName().removeColor()
        if (MinecraftCompat.screen !is ContainerScreen) return false
        if (BazaarApi.inBazaarInventory) return false
        if (MinionFeatures.minionInventoryOpen) return false
        if (MinionFeatures.minionStorageInventoryOpen) return false

        if (storagesPattern.matches(name)) return true

        val inMinion = minionInventoryPattern.matches(name) && IslandType.PRIVATE_ISLAND.isInIsland()
        return InventoryUtils.isInNormalChest() || inMinion || relevantChestValuePattern.matches(name)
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
    )

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled
}
