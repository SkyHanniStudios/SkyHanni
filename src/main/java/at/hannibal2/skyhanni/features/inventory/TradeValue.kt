package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.events.SkyHanniTickEvent
import at.hannibal2.skyhanni.features.inventory.ChestValue.ChestItem
import at.hannibal2.skyhanni.features.inventory.ChestValue.addToList
import at.hannibal2.skyhanni.features.misc.items.EstimatedItemValueCalculator
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getCoinItemStack
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatDouble
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderDisplayHelper
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object TradeValue {
    private val config get() = SkyHanniMod.feature.inventory.trade

    // other person's trade slots
    private val otherList = (5..8).flatMap { x ->
        (0..3).map { y -> x + 9 * y }
    }.toSet()

    private val yourList = (0..3).flatMap { x ->
        (0..3).map { y -> x + 9 * y }
    }.toSet()

    private var otherPrevTotal = 0.0
    private var yourPrevTotal = 0.0
    private var otherDisplay = emptyList<Renderable>()
    private var yourDisplay = emptyList<Renderable>()

    /**
     * WRAPPED-REGEX-TEST: " §71"
     * WRAPPED-REGEX-TEST: " §8(1,000)"
     */
    private val coinPattern by RepoPattern.pattern(
        "inventory.tradevalue.coins",
        "§(?<type>[87])\\(?(?<number>[^)]*)\\)?",
    )

    /**
     * REGEX-TEST: You     1
     */
    private val tradeMenuPattern by RepoPattern.pattern(
        "inventory.tradevalue.menu",
        "You {5}.*",
    )

    // Detects trade menu thx NEU
    val inventory = InventoryDetector(onOpenInventory = { onOpen() }) { tradeMenuPattern }

    init {
        RenderDisplayHelper(
            inventory,
            condition = ::isEnabled,
        ) {
            config.otherPosition.renderRenderables(otherDisplay, posLabel = "Trade Value")
            config.yourPosition.renderRenderables(yourDisplay, posLabel = "Trade Value")
        }
    }

    private fun onOpen() {
        otherPrevTotal = 0.0
        yourPrevTotal = 0.0
        otherDisplay = emptyList()
        yourDisplay = emptyList()
    }

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onTick(event: SkyHanniTickEvent) {
        if (!inventory.isInside()) return
        if (!event.isMod(2)) return

        val otherMap = mutableMapOf<Int, SafeItemStack>()
        val yourMap = mutableMapOf<Int, SafeItemStack>()
        // Gets total value of trade
        for (slot in InventoryUtils.getItemsInOpenChest()) {
            if (slot.containerSlot in otherList) {
                otherMap[slot.containerSlot] = slot.item
            }
            if (slot.containerSlot in yourList) {
                yourMap[slot.containerSlot] = slot.item
            }
        }
        val [yourCoin, yourTotal] = calculatePrice(yourMap)
        val [otherCoin, otherTotal] = calculatePrice(otherMap)
        if (otherTotal != otherPrevTotal) {
            otherPrevTotal = otherTotal
            val otherItems = ChestValue.createItems(otherMap)
            update(otherItems, TradeSide.OTHER.ordinal, otherCoin)
        }
        if (yourTotal != yourPrevTotal) {
            yourPrevTotal = yourTotal
            val yourItems = ChestValue.createItems(yourMap)
            update(yourItems, TradeSide.YOU.ordinal, yourCoin)
        }
    }

    private fun calculatePrice(items: MutableMap<Int, SafeItemStack>): Pair<Double?, Double> {
        var coin: Double? = null
        var total = 0.0
        for ([slot, stack] in items.toMap()) {
            if (stack.getLore().contains("§7Lump-sum amount")) {
                if (coin == null) {
                    coinPattern.matchMatcher(stack.getLore().last()) {
                        val number = group("number")
                        coin = number.formatDouble()
                    }
                }
                items.remove(slot)
                continue
            }
            total += (EstimatedItemValueCalculator.calculate(stack, mutableListOf()).first * (stack.count))
        }
        coin?.let {
            total += it
        }
        return coin to total
    }

    // Display trade value breakdown
    private fun update(items: Map<String, ChestItem>, indicator: Int = 0, coin: Double?) {
        val map = items.toMutableMap()
        coin?.let {
            map["Coin: $it"] = ChestItem(
                emptyList<Int>().toMutableList(), 1, getCoinItemStack(coin), it,
                buildList {
                    add("§eCoin value: §6${it.toInt().addSeparators()}")
                },
            )
        }

        if (indicator == 0) {
            yourDisplay = buildList {
                addToList(map.values, "§eTrade Value Your")
            }
        } else {
            otherDisplay = buildList {
                addToList(map.values, "§eTrade Value Other")
            }
        }
    }

    private fun isEnabled(): Boolean = SkyBlockUtils.inSkyBlock && config.enabled

    enum class TradeSide {
        YOU,
        OTHER,
    }
}

