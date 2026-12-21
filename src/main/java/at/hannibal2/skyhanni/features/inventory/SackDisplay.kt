package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.inventory.SackDisplayConfig.NumberFormatEntry
import at.hannibal2.skyhanni.config.features.inventory.SackDisplayConfig.PriceFormatEntry
import at.hannibal2.skyhanni.config.features.inventory.SackDisplayConfig.SortingTypeEntry
import at.hannibal2.skyhanni.data.SackApi
import at.hannibal2.skyhanni.events.SackOpenEvent
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ComponentMatcherUtils.matchAllStyledComponents
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemPriceSource
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemNameCompact
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.anyMatches
import at.hannibal2.skyhanni.utils.RenderDisplayHelper
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addItemStack
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.addRenderableButton
import at.hannibal2.skyhanni.utils.renderables.SearchTextInput
import at.hannibal2.skyhanni.utils.renderables.buildSearchableTable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.TextColor

private typealias GemstoneQuality = SkyBlockItemModifierUtils.GemstoneQuality

// Shows the price of items in sacks while being in the sacks
@SkyHanniModule
object SackDisplay {

    private var display = emptyList<Renderable>()
    private val config get() = SkyHanniMod.feature.inventory.sackDisplay
    private val patternGroup = RepoPattern.group("inventory.sack.display")

    /**
     * REGEX-TEST: Stored: 60.5k/60.5k
     * REGEX-TEST: Stored: 28,183/60.5k
     */
    private val storedPattern by patternGroup.pattern(
        "stored",
        "Stored: (?<stored>[\\d.,]+[kKmMbB]?)/(?<total>[\\d.,]+[kKmMbB]?)",
    )

    private val fullColor = TextColor.fromLegacyFormat(ChatFormatting.GREEN)
    private val MAGMA_FISH = "MAGMA_FISH".toInternalName()
    private val textInputs = mutableMapOf<String, SearchTextInput>()

    /**
     * REGEX-TEST: Stored: 1,000
     */
    private val storedAmountPattern by RepoPattern.pattern(
        "inventory.sack.stored-amount",
        "Stored: .*",
    )

    private fun getSackTextInput(name: String) = textInputs.getOrPut(name) { SearchTextInput() }

    init {
        RenderDisplayHelper(inventory = SackApi.inventory, condition = ::isEnabled) {
            config.position.renderRenderables(
                display, extraSpace = config.extraSpace, posLabel = "Sacks Items",
            )
        }
    }

    @HandleEvent
    private fun onBackgroundDrawn() {
        if (!SackApi.inventory.isInside()) return
        if (!config.highlightFull) return
        // TODO calculate slots on inventory update, use here instead of iterating in render event
        for (slot in InventoryUtils.getItemsInOpenChest()) {
            storedPattern.matchAllStyledComponents(slot.item.getLoreComponent()) {
                if (groupOrThrow("stored").sampleStyleAtStart().color == fullColor) slot.highlight(LorenzColor.RED)
            }
        }
    }

    @HandleEvent
    private fun onSackOpen(event: SackOpenEvent) {
        DelayedRun.runOrNextTick {
            update(event.isNewInventory)
        }
    }

    fun update(savingSacks: Boolean) {
        display = drawDisplay(savingSacks)
    }

    private fun drawDisplay(savingSacks: Boolean) = buildList {
        var totalPrice = 0L
        totalPrice += drawNormalList(savingSacks)
        totalPrice += drawGemstoneDisplay()
        drawRunesDisplay()
        drawOptions(totalPrice)
    }

    private fun MutableList<Renderable>.drawNormalList(savingSacks: Boolean): Long {
        SackApi.getSacksData(savingSacks)
        val sackItems = SackApi.sackItem.toList()
        if (sackItems.isEmpty()) return 0L

        var totalPrice = 0L
        var rendered = 0
        var totalMagmaFish = 0L
        val sortedPairs = sort(sackItems)
        val amountShowing = if (config.itemToShow > sortedPairs.size) sortedPairs.size else config.itemToShow
        addString("§7Items in Sacks: §o(Rendering $amountShowing of ${sortedPairs.size} items)")
        val table = buildMap {
            for (item in sortedPairs.values) {
                val (internalName, colorCode, total, magmaFish) = item
                val stored = item.stored
                val price = item.price
                val slot = item.slot

                totalPrice += price
                if (rendered >= config.itemToShow) continue
                if (stored == 0 && !config.showEmpty) continue
                val name = internalName.repoItemNameCompact

                val row = buildList {
                    addString(" §7- ")
                    addItemStack(internalName)
                    // TODO move replace into itemName
                    val nameText = Renderable.optionalLink(
                        name.replace("§k", ""),
                        onLeftClick = {
                            if (!SackApi.isTrophySack) {
                                BazaarApi.searchForBazaarItemOrRecipe(internalName)
                            }
                        },
                        highlightsOnHoverSlots = listOf(slot),
                    )
                    add(nameText)


                    when (config.numberFormat) {
                        NumberFormatEntry.DEFAULT -> {
                            addAlignedNumber("$colorCode${stored.addSeparators()}")
                            addString("§7/")
                            addAlignedNumber("§b${total.shortFormat()}")
                        }

                        NumberFormatEntry.FORMATTED -> {
                            addAlignedNumber("$colorCode${stored.shortFormat()}")
                            addString("§7/")
                            addAlignedNumber("§b${total.shortFormat()}")
                        }

                        NumberFormatEntry.UNFORMATTED -> {
                            addAlignedNumber("$colorCode${stored.addSeparators()}")
                            addString("§7/")
                            addAlignedNumber("§b${total.addSeparators()}")
                        }
                    }

                    // TODO change color of amount if full
                    // if (colorCode == "§a") addString("§c§l(Full!)")

                    if (SackApi.isTrophySack && magmaFish > 0) {
                        totalMagmaFish += magmaFish
                        add(
                            Renderable.hoverTips(
                                Renderable.text(
                                    "§d$magmaFish",
                                    horizontalAlign = config.alignment,
                                ),
                                listOf(
                                    "§6Magmafish: §b${magmaFish.addSeparators()}",
                                    "§6Magmafish value: §b${price / magmaFish}",
                                    "§6Magmafish per: §b${magmaFish / stored}",
                                ),
                            ),
                        )
                        addItemStack(MAGMA_FISH)
                    }
                    if (config.showPrice && price != 0L) addAlignedNumber("§6${format(price)}")
                }
                put(row, name)
                rendered++
            }
        }

        add(table.buildSearchableTable(getSackTextInput(InventoryUtils.openInventoryName())))

        if (SackApi.isTrophySack) addString("§cTotal Magmafish: §6${totalMagmaFish.addSeparators()}")
        return totalPrice
    }

    private fun <T : SackApi.AbstractSackItem, K> sort(sackItems: List<Pair<K, T>>): MutableMap<K, T> {
        val sortedPairs: MutableMap<K, T> = when (config.sortingType) {
            SortingTypeEntry.DESC_STORED -> sackItems.sortedByDescending { it.second.stored }
            SortingTypeEntry.ASC_STORED -> sackItems.sortedBy { it.second.stored }
            SortingTypeEntry.DESC_PRICE -> sackItems.sortedByDescending { it.second.price }
            SortingTypeEntry.ASC_PRICE -> sackItems.sortedBy { it.second.price }
        }.toMap().toMutableMap()

        for ((k, v) in sortedPairs.toList()) {
            if (v.stored == 0 && !config.showEmpty) {
                sortedPairs.remove(k)
            }
        }
        return sortedPairs
    }

    private fun MutableList<Renderable>.drawOptions(totalPrice: Long) {
        addRenderableButton<SortingTypeEntry>(
            label = "Sorted By",
            current = config.sortingType,
            onChange = {
                config.sortingType = it
                update(false)
            },
        )

        addRenderableButton<NumberFormatEntry>(
            label = "Number Format",
            current = config.numberFormat,
            onChange = {
                config.numberFormat = it
                update(false)
            },
        )

        if (config.showPrice) {
            addRenderableButton<ItemPriceSource>(
                label = "Price Source",
                current = config.priceSource,
                getName = { it.sellName },
                onChange = {
                    config.priceSource = it
                    update(false)
                },
            )

            addRenderableButton<PriceFormatEntry>(
                label = "Price Format",
                current = config.priceFormat,
                onChange = {
                    config.priceFormat = it
                    update(false)
                },
            )

            addString("§eTotal price: §6${format(totalPrice)}")
        }
    }

    private fun MutableList<Renderable>.drawRunesDisplay() {
        if (SackApi.runeItem.isEmpty()) return
        addString("§7Runes:")
        val table = buildMap {
            for ((name, rune) in sort(SackApi.runeItem.toList())) {
                val (stack, lv1, lv2, lv3) = rune
                val row = buildList {
                    addString(" §7- ")
                    stack?.let { addItemStack(it) }
                    add(
                        Renderable.optionalLink(
                            name,
                            onLeftClick = {},
                            highlightsOnHoverSlots = listOf(rune.slot),
                        ),
                    )
                    addAlignedNumber("§e$lv1")
                    addAlignedNumber("§e$lv2")
                    addAlignedNumber("§e$lv3")
                }
                put(row, name)
            }
        }
        add(table.buildSearchableTable(getSackTextInput("rune")))
    }

    private fun MutableList<Renderable>.drawGemstoneDisplay(): Long {
        if (SackApi.gemstoneItem.isEmpty()) return 0L

        val filterType = SackApi.gemstoneStackFilter
        val filterFormat = filterType?.let { " ($it§7)" }.orEmpty()

        addString("§7Gemstones$filterFormat§7:")
        var totalPrice = 0L
        val table = buildMap {
            for ((_, gem) in sort(SackApi.gemstoneItem.toList())) {
                val name = "${gem.gemType.toDisplayString()} Gemstones"
                val row = buildList {
                    addString(" §7- ")
                    addItemStack(gem.internalName)
                    add(
                        Renderable.optionalLink(
                            name,
                            onLeftClick = {
                                BazaarApi.searchForBazaarItemOrRecipe(gem.internalName)
                            },
                            highlightsOnHoverSlots = listOf(gem.slot),
                        ),
                    )
                    when (SackApi.gemstoneStackFilter) {
                        GemstoneQuality.ROUGH -> addAlignedNumber(gem.rough.addSeparators())
                        GemstoneQuality.FLAWED -> addAlignedNumber("§a${gem.flawed.addSeparators()}")
                        GemstoneQuality.FINE -> addAlignedNumber("§9${gem.fine.addSeparators()}")
                        else -> {
                            addAlignedNumber(gem.rough.addSeparators())
                            addAlignedNumber("§a${gem.flawed.addSeparators()}")
                            addAlignedNumber("§9${gem.fine.addSeparators()}")
                        }
                    }
                    val price = when (SackApi.gemstoneStackFilter) {
                        GemstoneQuality.ROUGH -> gem.roughPrice
                        GemstoneQuality.FLAWED -> gem.flawedPrice
                        GemstoneQuality.FINE -> gem.finePrice
                        else -> gem.priceSum
                    }
                    totalPrice += price
                    if (config.showPrice && price != 0L) addAlignedNumber("§7(§6${format(price)}§7)")
                }
                put(row, name)
            }
        }

        add(table.buildSearchableTable(getSackTextInput("gemstone")))
        return totalPrice
    }

    private fun MutableList<Renderable>.addAlignedNumber(string: String) {
        addString(string, horizontalAlign = config.alignment)
    }

    private fun format(price: Long) = if (config.priceFormat == PriceFormatEntry.FORMATTED) {
        price.shortFormat()
    } else {
        price.addSeparators()
    }

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled
}
