package com.drift.schedule.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class WeekParity(val code: Int) {
    ALL(0),
    ODD(1),
    EVEN(2)
}

data class PeriodTime(
    val number: Int,
    val startMinutes: Int, // -1 if unknown
    val endMinutes: Int
)

data class SectionRange(
    val startSection: Int,
    val endSection: Int,
    val startMinutes: Int,
    val endMinutes: Int
)

data class CourseRule(
    val title: String,
    val room: String,
    val teacher: String,
    val startSection: Int,
    val endSection: Int,
    val weekday: Int, // 1 = Monday .. 7 = Sunday
    val weeks: List<Int>,
    val parity: WeekParity = WeekParity.ALL
)

data class CourseEvent(
    val rule: CourseRule,
    val start: LocalDateTime,
    val end: LocalDateTime
) {
    val title: String get() = rule.title
    val room: String get() = rule.room
    val teacher: String get() = rule.teacher
    val startSection: Int get() = rule.startSection
    val endSection: Int get() = rule.endSection

    fun sectionLabel(): String {
        return if (startSection == endSection) {
            "第${startSection}节"
        } else {
            "第${startSection}–${endSection}节"
        }
    }

    fun timeRangeLabel(): String {
        return "${formatTime(start.toLocalTime())}-${formatTime(end.toLocalTime())}"
    }
}

data class ParsedSchedule(
    val semesterStart: LocalDate,
    val courses: List<CourseRule>,
    val periods: Map<Int, PeriodTime>,
    val ranges: List<SectionRange>,
    val lastSyncTimeMillis: Long,
    val semesterCode: String = ""
) {
    fun weekNumberAt(date: LocalDate): Int {
        val days = ChronoUnit.DAYS.between(semesterStart, date)
        return Math.floorDiv(days, 7L).toInt() + 1
    }

    fun eventsOn(date: LocalDate): List<CourseEvent> {
        if (date.isBefore(semesterStart)) return emptyList()
        val week = weekNumberAt(date)
        val weekday = date.dayOfWeek.value // 1..7
        return courses.asSequence()
            .filter { c ->
                c.weekday == weekday &&
                    c.weeks.contains(week) &&
                    when (c.parity) {
                        WeekParity.ALL -> true
                        WeekParity.ODD -> week % 2 == 1
                        WeekParity.EVEN -> week % 2 == 0
                    }
            }
            .mapNotNull { c ->
                val range = ranges.firstOrNull { it.startSection == c.startSection && it.endSection == c.endSection }
                var startMin = periods[c.startSection]?.startMinutes ?: -1
                var endMin = periods[c.endSection]?.endMinutes ?: -1
                if (startMin < 0 || endMin < 0) {
                    if (range != null) {
                        startMin = range.startMinutes
                        endMin = range.endMinutes
                    }
                }
                if (startMin >= 0 && endMin > startMin) {
                    CourseEvent(
                        rule = c,
                        start = date.atTime(LocalTime.of(startMin / 60, startMin % 60)),
                        end = date.atTime(LocalTime.of(endMin / 60, endMin % 60))
                    )
                } else {
                    null
                }
            }
            .sortedBy { it.start }
            .toList()
    }
}

data class WidgetDayView(
    val displayDate: LocalDate,
    val courses: List<CourseEvent>,
    val isTomorrow: Boolean,
    val weekNumber: Int,
    val statusText: String
)

data class CachedSchedule(
    val rawJson: String,
    val schedule: ParsedSchedule,
    val rawOverrides: String?,
    val isDemo: Boolean
)

fun computeWidgetView(schedule: ParsedSchedule, now: LocalDateTime): WidgetDayView {
    val today = now.toLocalDate()
    val todayEvents = schedule.eventsOn(today)
    val remaining = todayEvents.filter { it.end.isAfter(now) }
    val isTomorrow = remaining.isEmpty()
    val displayDate = if (isTomorrow) today.plusDays(1) else today
    val courses = if (isTomorrow) schedule.eventsOn(displayDate) else remaining
    val statusText = when {
        remaining.isNotEmpty() -> "今日剩余 ${remaining.size} 节"
        todayEvents.isNotEmpty() -> "今日已结课"
        else -> "今日无课"
    }
    return WidgetDayView(
        displayDate = displayDate,
        courses = courses,
        isTomorrow = isTomorrow,
        weekNumber = schedule.weekNumberAt(displayDate),
        statusText = statusText
    )
}

fun nextTransitionTime(schedule: ParsedSchedule?, now: LocalDateTime): LocalDateTime {
    val candidates = mutableListOf(
        now.plusMinutes(30),
        now.toLocalDate().plusDays(1).atStartOfDay().plusSeconds(5)
    )
    if (schedule != null) {
        for (event in schedule.eventsOn(now.toLocalDate())) {
            if (event.start.isAfter(now)) candidates.add(event.start.plusSeconds(2))
            if (event.end.isAfter(now)) candidates.add(event.end.plusSeconds(2))
        }
    }
    val earliest = candidates.minOrNull() ?: now.plusMinutes(30)
    return if (earliest.isBefore(now.plusSeconds(15))) now.plusSeconds(15) else earliest
}

fun weekdayChinese(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "一"
    DayOfWeek.TUESDAY -> "二"
    DayOfWeek.WEDNESDAY -> "三"
    DayOfWeek.THURSDAY -> "四"
    DayOfWeek.FRIDAY -> "五"
    DayOfWeek.SATURDAY -> "六"
    DayOfWeek.SUNDAY -> "日"
}

fun formatTime(time: LocalTime): String {
    return "%02d:%02d".format(time.hour, time.minute)
}

fun formatMinutes(minutes: Int): String {
    return "%02d:%02d".format(minutes / 60, minutes % 60)
}
