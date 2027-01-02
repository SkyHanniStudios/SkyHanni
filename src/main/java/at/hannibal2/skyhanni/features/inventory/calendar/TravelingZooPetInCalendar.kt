package at.hannibal2.skyhanni.features.inventory.calendar

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.CalendarApi
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.SkyblockSeason.Companion.getSeasonByMonth
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import at.hannibal2.skyhanni.utils.compat.appendWithColor
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.withColor
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import java.util.Random
import kotlin.time.Duration.Companion.minutes

@SkyHanniModule
object TravelingZooPetInCalendar {
    private val cache = TimeLimitedCache<Int, Map<String, LorenzRarity>>(1.minutes)

    @HandleEvent
    private fun onTooltip(event: ToolTipTextEvent) {
        if (!isEnabled()) return

        if (CalendarApi.inCalendar) {
            val skyblockEvents = CalendarApi.parseCalendarItem(event.itemStack) ?: return
            for ((name, startTime) in skyblockEvents) {
                if (name == "Traveling Zoo") {
                    event.toolTip.add("")
                    event.toolTip.addAll(getZooPets(startTime))
                }
            }
        }

        if (CalendarApi.inMainCalendar) {
            val (name, startTime) = CalendarApi.parseMainCalendarItem(event.itemStack) ?: return
            if (name == "Traveling Zoo") {
                val approximateTime = SkyBlockTime.fromTimeMark(startTime)
                event.toolTip.add("")
                event.toolTip.addAll(getZooPets(approximateTime))
            }
        }
    }

    private fun getZooPets(time: SkyBlockTime): List<Component> {
        val stock = getTravelZooStock(time)

        return buildList {
            add("Pets available:".asComponent().withColor(ChatFormatting.GRAY))

            stock.entries
                .sortedByDescending { it.value.ordinal }
                .forEach { [pet, rarity] ->
                    add(
                        componentBuilder {
                            appendWithColor(pet, rarity.color.toChatFormatting())
                            appendWithColor(" (${rarity.formattedName})", ChatFormatting.GRAY)
                        }
                    )
                }
        }
    }

    private fun getTravelZooStock(time: SkyBlockTime): Map<String, LorenzRarity> {
        val zooOfYear = when (getSeasonByMonth(time.month).first) {
            SPRING, SUMMER -> TravelingZoo.EARLY_SUMMER
            AUTUMN, WINTER -> TravelingZoo.EARLY_WINTER
        }

        val year = time.year
        val zooNumber = 2 * year + zooOfYear.ordinal
        return cache.getOrPut(zooNumber) { zooOfYear.predict(year) }
    }

    fun isEnabled() = SkyHanniMod.feature.inventory.oringoPetInCalendar
}

private enum class TravelingZoo(private val month: Int, private val legendaryCycle: Array<String>) {
    EARLY_SUMMER(4, arrayOf("Elephant", "Blue Whale", "Lion")),
    EARLY_WINTER(10, arrayOf("Giraffe", "Tiger", "Monkey")),
    ;

    fun predict(year: Int): Map<String, LorenzRarity> {
        val yearIndex = year - 1

        // Each season cycles through three legendary pets.
        val legendary: String = legendaryCycle[yearIndex % 3]

        val pool = mutableListOf(
            "Giraffe", "Blue Whale", "Tiger",
            "Lion", "Monkey", "Elephant",
        )
        pool.remove(legendary)

        // Seed using the zero-based year and one-based month.
        val seed = yearIndex * 100L + month
        val random = Random(seed)
        pool.shuffle(random)

        val tiers: Array<LorenzRarity> = arrayOf(COMMON, UNCOMMON, RARE, EPIC)
        val stock = mutableMapOf<String, LorenzRarity>()
        stock[legendary] = LEGENDARY

        // Continue using the same RNG for both rarities.
        for (i in 0..1) {
            val rarity = tiers[random.nextInt(tiers.size)]
            stock[pool[i]] = rarity
        }

        return stock
    }
}
