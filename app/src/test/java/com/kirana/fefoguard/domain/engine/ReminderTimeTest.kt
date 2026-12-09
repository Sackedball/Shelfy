package com.kirana.fefoguard.domain.engine

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderTimeTest {
    private val kolkata = TimeZone.of("Asia/Kolkata")

    @Test
    fun firesTodayWhenTheTimeIsStillAhead() {
        // 02:30 UTC is 08:00 in Kolkata (UTC+5:30); at 07:00 local the 08:00 reminder is an hour away.
        val now = Instant.parse("2026-11-15T01:30:00Z")
        assertEquals(Instant.parse("2026-11-15T02:30:00Z"), ReminderTime.nextTrigger(now, 8, kolkata))
    }

    @Test
    fun firesTomorrowOnceTheTimeHasPassed() {
        val now = Instant.parse("2026-11-15T04:00:00Z") // 09:30 local
        assertEquals(Instant.parse("2026-11-16T02:30:00Z"), ReminderTime.nextTrigger(now, 8, kolkata))
    }

    @Test
    fun exactlyAtTheTimeMeansTomorrow() {
        val now = Instant.parse("2026-11-15T02:30:00Z")
        assertEquals(Instant.parse("2026-11-16T02:30:00Z"), ReminderTime.nextTrigger(now, 8, kolkata))
    }

    @Test
    fun midnightHourWorks() {
        val now = Instant.parse("2026-11-15T10:00:00Z") // 15:30 local
        assertEquals(Instant.parse("2026-11-15T18:30:00Z"), ReminderTime.nextTrigger(now, 0, kolkata))
    }

    @Test
    fun aDaylightSavingGapMovesForwardInsteadOfFailing() {
        val newYork = TimeZone.of("America/New_York")
        // 2026-03-08 02:00 does not exist in New York (clocks jump to 03:00).
        val now = Instant.parse("2026-03-08T05:00:00Z") // 00:00 local
        assertEquals(Instant.parse("2026-03-08T07:00:00Z"), ReminderTime.nextTrigger(now, 2, newYork))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAnHourOutsideTheDay() {
        ReminderTime.nextTrigger(Instant.parse("2026-11-15T00:00:00Z"), 24, kolkata)
    }
}
