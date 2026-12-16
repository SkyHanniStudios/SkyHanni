package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.asTimeMark
import at.hannibal2.skyhanni.utils.StringUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.filterNotEmptyString
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.Year
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.SortedSet

/**
 * Quartz cron expression with seconds and an optional year. Handles lists, ranges, steps, names and the L, W and # day
 * rules. [nextAfter] returns the next matching time, or null when there is none.
 *
 * Ported to Kotlin from org.apache.logging.log4j.
 */
class CronExpression(expression: String) {
    private val parts = expression.uppercase()
        .split(' ', '\t')
        .filterNotEmptyString()

    init {
        require(parts.size in Field.YEAR.ordinal..Field.entries.size) {
            "Cron expression '$expression' needs ${Field.YEAR.ordinal} or ${Field.entries.size} fields"
        }
    }

    private val seconds = values(Field.SECOND)
    private val minutes = values(Field.MINUTE)
    private val hours = values(Field.HOUR)
    private val months = values(Field.MONTH)
    private val years = values(Field.YEAR)

    private val dayRule = when (UNSPECIFIED) {
        text(Field.DAY_OF_MONTH) -> dayOfWeekRule(text(Field.DAY_OF_WEEK))
        text(Field.DAY_OF_WEEK) -> dayOfMonthRule(text(Field.DAY_OF_MONTH))
        else -> throw IllegalArgumentException(
            "Cron expression '$expression' needs '$UNSPECIFIED' as its day of month or day of week",
        )
    }

    fun nextAfter(time: SimpleTimeMark): SimpleTimeMark? = time.toLocalDateTime()
        .atZone(ZoneId.systemDefault())
        .truncatedTo(ChronoUnit.SECONDS)
        .plusSeconds(1)
        .let(::search)
        ?.toOffsetDateTime()
        ?.asTimeMark()

    private tailrec fun search(time: ZonedDateTime): ZonedDateTime? = when {
        time.year > years.last() -> null
        time.year !in years -> search(time.plusYears(1).withDayOfYear(1).truncatedTo(ChronoUnit.DAYS))
        time.monthValue !in months -> search(time.plusMonths(1).withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS))
        !dayRule.matches(time.toLocalDate()) -> search(time.plusDays(1).truncatedTo(ChronoUnit.DAYS))
        time.hour !in hours -> search(time.plusHours(1).truncatedTo(ChronoUnit.HOURS))
        time.minute !in minutes -> search(time.plusMinutes(1).truncatedTo(ChronoUnit.MINUTES))
        time.second !in seconds -> search(time.plusSeconds(1))
        else -> time
    }

    private fun text(field: Field) = parts.getOrElse(field.ordinal) { ANY }

    private fun values(field: Field) = field.values(text(field))

    private fun dayOfMonthRule(text: String): DayRule {
        val base = text.removeSuffix(WEEKDAY)
        val nearestWeekday = base != text
        return when {
            base.startsWith(LAST) -> {
                val sub = base.substringAfter('-', "")
                val fromEnd = sub.takeIfNotEmpty()?.let(Field.DAY_OF_MONTH::number) ?: 0
                targetDayRule(nearestWeekday) { it.lengthOfMonth() - fromEnd }
            }

            nearestWeekday -> {
                val day = Field.DAY_OF_MONTH.number(base)
                targetDayRule(nearestWeekday = true) { day }
            }

            else -> {
                val days = Field.DAY_OF_MONTH.values(text)
                DayRule { it.dayOfMonth in days }
            }
        }
    }

    private fun targetDayRule(nearestWeekday: Boolean, day: (LocalDate) -> Int) = DayRule { date ->
        val target = day(date).takeIf {
            it in 1..date.lengthOfMonth()
        }?.let(date::withDayOfMonth)
        date == if (nearestWeekday) target?.nearestWeekday() else target
    }

    private fun dayOfWeekRule(text: String): DayRule = when {
        text == LAST -> DayRule { it.cronDayOfWeek == Field.DAY_OF_WEEK.range.last }

        text.endsWith(LAST) -> {
            val day = Field.DAY_OF_WEEK.number(text.removeSuffix(LAST))
            DayRule { it.cronDayOfWeek == day && it.plusWeeks(1).month != it.month }
        }

        NTH in text -> {
            val day = Field.DAY_OF_WEEK.number(text.substringBefore(NTH))
            val week = weekOfMonth(text.substringAfter(NTH))
            DayRule { it.cronDayOfWeek == day && it[ChronoField.ALIGNED_WEEK_OF_MONTH] == week }
        }

        else -> {
            val days = Field.DAY_OF_WEEK.values(text)
            DayRule { it.cronDayOfWeek in days }
        }
    }

    private fun weekOfMonth(token: String): Int = token.toIntOrNull()
        ?.takeIf { ChronoField.ALIGNED_WEEK_OF_MONTH.range().isValidValue(it.toLong()) }
        ?: throw IllegalArgumentException("Invalid cron week of month '$token'")

    private val LocalDate.cronDayOfWeek get() = dayOfWeek.plus(1).value

    private fun LocalDate.nearestWeekday(): LocalDate = when (dayOfWeek) {
        DayOfWeek.SATURDAY -> if (dayOfMonth == 1) plusDays(2) else minusDays(1)
        DayOfWeek.SUNDAY -> if (dayOfMonth == lengthOfMonth()) minusDays(2) else plusDays(1)
        else -> this
    }

    private fun interface DayRule {
        fun matches(date: LocalDate): Boolean
    }

    private enum class Field(val range: IntRange, private val names: Map<String, Int> = emptyMap()) {
        SECOND(ChronoField.SECOND_OF_MINUTE),
        MINUTE(ChronoField.MINUTE_OF_HOUR),
        HOUR(ChronoField.HOUR_OF_DAY),
        DAY_OF_MONTH(ChronoField.DAY_OF_MONTH),
        MONTH(
            ChronoField.MONTH_OF_YEAR,
            Month.entries.associate { it.name.take(NAME_LENGTH) to it.value },
        ),
        DAY_OF_WEEK(
            ChronoField.DAY_OF_WEEK,
            DayOfWeek.entries.associate { it.name.take(NAME_LENGTH) to it.plus(1).value },
        ),
        YEAR(FIRST_YEAR..Year.now().value + YEARS_AHEAD),
        ;

        constructor(field: ChronoField, names: Map<String, Int> = emptyMap()) : this(
            range = field.range().let {
                it.minimum.toInt()..it.maximum.toInt()
            },
            names = names,
        )

        fun values(text: String): SortedSet<Int> = text.split(',').flatMapTo(sortedSetOf<Int>()) { partValues(it) }

        fun number(token: String): Int = names[token]
            ?: token.toIntOrNull()?.takeIf { it in range }
            ?: invalid(token)

        private fun partValues(part: String): List<Int> {
            val span = part.substringBefore('/')
            val step = part.substringAfter('/', "1").toIntOrNull()?.takeIf {
                it > 0
            } ?: invalid(part)
            val [first, last] = when {
                span == ANY || span == UNSPECIFIED -> range.first to range.last
                '-' in span -> number(span.substringBefore('-')) to
                    number(span.substringAfter('-'))
                '/' in part -> number(span) to range.last
                else -> number(span).let { it to it }
            }
            val ordered = if (first <= last) (first..last).toList()
            else (first..range.last) + (range.first..last).toList()
            return ordered.filterIndexed { index, _ -> index % step == 0 }
        }

        private fun invalid(token: String): Nothing = throw IllegalArgumentException(
            "Invalid cron ${name.lowercase().replace('_', ' ')} '$token'",
        )
    }

    private companion object {
        const val ANY = "*"
        const val UNSPECIFIED = "?"
        const val LAST = "L"
        const val WEEKDAY = "W"
        const val NTH = '#'
        const val NAME_LENGTH = 3
        const val FIRST_YEAR = 1970
        const val YEARS_AHEAD = 100
    }
}
