package com.kirana.fefoguard.domain.engine

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** When the daily reminder should fire next. Pure, so it can be tested without a phone. */
object ReminderTime {
    /**
     * The next moment at [hour]:00 in [zone] that is strictly after [now]: today if that time is still ahead,
     * otherwise tomorrow. A wall-clock time that does not exist that day (a daylight-saving gap) moves forward.
     */
    fun nextTrigger(
        now: Instant,
        hour: Int,
        zone: TimeZone,
    ): Instant {
        require(hour in 0..23) { "Hour must be between 0 and 23" }
        val today = now.toLocalDateTime(zone).date
        val todayAt: Instant = today.atTime(hour, 0).toInstant(zone)
        if (todayAt > now) return todayAt
        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        val tomorrowAt: LocalDateTime = tomorrow.atTime(hour, 0)
        return tomorrowAt.toInstant(zone)
    }
}
