package com.jayveerraj.spamwall.rules

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Times when calls from unknown callers get [action] if it is stricter than
 * [ScreeningSettings.unknownCallers]: from [start] to [end] (local time) on each of the [days]
 * while [scheduled], and all the time while [manual] is on.
 *
 * A window belongs to the day it starts on: 22:00–07:00 on Friday covers Saturday 03:00, even
 * when Saturday isn't one of the [days]. When [start] equals [end], the window lasts 24 hours.
 */
data class QuietHours(
    /** The weekly schedule is on. */
    val scheduled: Boolean = false,
    val start: LocalTime = LocalTime.of(22, 0),
    val end: LocalTime = LocalTime.of(7, 0),
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    /** [RuleAction.SILENCE] or [RuleAction.BLOCK]; [RuleAction.ALLOW] changes nothing. */
    val action: RuleAction = RuleAction.SILENCE,
    /** "Quiet now", e.g. turned on at bedtime: applies until turned off, whatever the schedule says. */
    val manual: Boolean = false,
) {
    /** True when quiet hours apply at [now] in [zone]. */
    fun isActive(now: Instant, zone: ZoneId): Boolean =
        manual || (scheduled && covers(LocalDateTime.ofInstant(now, zone)))

    /** True when the local [time] falls in one of the scheduled windows, whether or not [scheduled] is on. */
    fun covers(time: LocalDateTime): Boolean {
        val clock = time.toLocalTime()
        val day = time.dayOfWeek
        if (start < end) return day in days && clock >= start && clock < end
        // Crosses midnight or lasts 24 hours: before midnight is today's window, after it yesterday's.
        return (day in days && clock >= start) || (day.minus(1) in days && clock < end)
    }
}
