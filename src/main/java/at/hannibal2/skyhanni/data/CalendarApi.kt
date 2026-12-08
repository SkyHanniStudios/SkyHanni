package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.InventoryOpenEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.TimeUtils
import at.hannibal2.skyhanni.utils.TimeUtils.parse12HourTime
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.time.Duration

@SkyHanniModule
object CalendarApi {

    var inMainCalendar = false
        private set
    var inCalendar = false
        private set

    var calendarYear = 0
        private set
    var calendarMonth = 0
        private set

    private val patternGroup = RepoPattern.group("calendarapi")

    @RegexTest("Calendar and Events")
    private val calendarGuiPattern by patternGroup.pattern(
        "gui",
        "Calendar and Events",
    )

    @RegexTest(
        "Summer, Year 498",
        "Late Summer, Year 498",
        "Early Autumn, Year 498",
        "Autumn, Year 498",
        "Late Autumn, Year 498",
        "Early Winter, Year 498",
        "Winter, Year 498",
        "Late Winter, Year 498",
    )
    private val calendarSeasonPattern by patternGroup.pattern(
        "date",
        "(?<season>(?:Early |Late )?(?:Spring|Summer|Autumn|Winter)), Year (?<year>\\d+)"
    )

    @RegexTest(
        "Day 3",
        "Day 2",
        "Day 1",
    )
    val dayHeaderPattern by patternGroup.pattern(
        "day-header",
        "Day (?<dayNum>\\d+)"
    )

    @RegexTest(
        "All day: Traveling Zoo (40h)",
        "All day: Bonus Fishing Festival (40h)",
        "12:00 am-11:59 pm: Jacob's Farming Contest (41h)",
        "All day: Bonus Fishing Festival (30h)",
        "12:00 am-12:41 am: 61,711th Dark Auction (30h)",
        "All day: Bonus Fishing Festival",
        "12:00 am-11:59 pm: Jacob's Farming Contest",
        "12:00 am-12:41 am: 61,680th Dark Auction",
    )
    val eventLinePattern by patternGroup.pattern(
        "event-line",
        """^(?<timePrefix>.*?):\s+(?<eventName>.*?)(?:\s+\((?<countdown>\d+h)\))?$"""
    )

    @RegexTest(
        "Starts in: 1h 58m 40s",
        "Starts in: 58m 40s",
        "Starts in: 40s",
        "Starts in: 1d 2h 58m 40s",
    )
    val mainCalendarStartsInPattern by patternGroup.pattern(
        "main.startsin",
        "Starts in: (?<time>(?:\\d\\d?[dhms] ?)+)"
    )

    @RegexTest(
        "Event lasts for 1h!",
        "Event lasts for 2h 40m!",
    )
    val mainCalendarDurationPattern by patternGroup.pattern(
        "main.duration",
        "Event lasts for (?<time>(?:\\d\\d?[hms] ?)+)!"
    )

    fun parseCalendarItem(item: SafeItemStack): List<CalendarEvent>? {
        val currentDay = dayHeaderPattern.matchMatcher(item.cleanName) {
            group("dayNum")?.toInt()
        } ?: return null

        return item.getCleanLore()
            .mapNotNull { line ->
                eventLinePattern.matchMatcher(line) {
                    val timePrefix = group("timePrefix") ?: return@matchMatcher null
                    val eventName = group("eventName")?.trim() ?: return@matchMatcher null
                    if (eventName.isBlank()) return@matchMatcher null
                    val (start, end) = parseEventTimes(currentDay, timePrefix) ?: return@matchMatcher null

                    CalendarEvent(
                        name = eventName,
                        startTime = start,
                        endTime = end
                    )
                }
            }.toList()
    }

    private fun parseEventTimes(day: Int, prefix: String): Pair<SkyBlockTime, SkyBlockTime>? {
        if (prefix == "All day") {
            return SkyBlockTime(
                year = calendarYear,
                month = calendarMonth,
                day = day,
                hour = 0,
                minute = 0
            ) to SkyBlockTime(
                year = calendarYear,
                month = calendarMonth,
                day = day,
                hour = 23,
                minute = 59
            )
        }

        val split = prefix.split("-")

        if (split.size != 2) {
            return parseEventTimes(day, "All day")
        }

        val start = split[0].parse12HourTime() ?: return null
        val end = split[1].parse12HourTime() ?: return null

        return SkyBlockTime(
            year = calendarYear,
            month = calendarMonth,
            day = day,
            hour = start.first,
            minute = start.second
        ) to SkyBlockTime(
            year = calendarYear,
            month = calendarMonth,
            day = day,
            hour = end.first,
            minute = end.second
        )
    }

    @HandleEvent(onlyOnSkyblock = true, priority = HandleEvent.HIGH)
    private fun onInventoryOpen(event: InventoryOpenEvent) {
        if (calendarGuiPattern.matches(event.inventoryName)) {
            inMainCalendar = true
        }
        calendarSeasonPattern.matchMatcher(event.inventoryName) {
            calendarMonth = SkyBlockTime.getSBMonthByName(group("season"))
            calendarYear = group("year").toInt()
            inCalendar = true
        }
    }

    @HandleEvent(onlyOnSkyblock = true, priority = HandleEvent.LOW)
    private fun onInventoryClose(event: InventoryCloseEvent) {
        if (!event.reopenSameName) {
            inMainCalendar = false
            inCalendar = false
        }
    }

    // Example:
    // Traveling Zoo
    // Starts in: 1h 58m 40s
    // Event lasts for 1h!
    //
    // Oringo The Taveling Zookeeper is
    // visiting SkyBlock with pets to trade!
    fun parseMainCalendarItem(item: SafeItemStack): MainCalendarEvent? {
        val lore = item.getCleanLore()
        if (lore.size < 2) return null
        val eventName = item.cleanName

        val startTime = mainCalendarStartsInPattern.firstMatcher(lore) {
            val timeString = group("time")
            TimeUtils.getDurationOrNull(timeString)?.fromNow()
        } ?: return null

        val duration = mainCalendarDurationPattern.firstMatcher(lore) {
            val timeString = group("time")
            TimeUtils.getDurationOrNull(timeString)
        } ?: return null

        return MainCalendarEvent(
            name = eventName,
            startTime = startTime,
            duration = duration
        )
    }
}

// Notice that this does not give an exact time and is an approximation of the event start time
data class MainCalendarEvent(
    val name: String,
    val startTime: SimpleTimeMark,
    val duration: Duration,
)

data class CalendarEvent(
    val name: String,
    val startTime: SkyBlockTime,
    val endTime: SkyBlockTime,
)
