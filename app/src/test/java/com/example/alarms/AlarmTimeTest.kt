package com.example.alarms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AlarmTimeTest {
    private val tz = TimeZone.getTimeZone("UTC")

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long {
        val c = Calendar.getInstance(tz)
        c.clear()
        c.set(y, mo - 1, d, h, mi, 0)
        return c.timeInMillis
    }

    private fun fields(ms: Long): String {
        val c = Calendar.getInstance(tz)
        c.timeInMillis = ms
        return "%04d-%02d-%02d %02d:%02d dow=%d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.DAY_OF_WEEK))
    }

    @Test fun onceLaterTodayRingsToday() {
        // Tuesday 2026-12-01 10:00, alarm 18:30
        assertEquals("2026-12-01 18:30 dow=3", fields(AlarmTime.nextTrigger(18, 30, 0, at(2026, 12, 1, 10, 0), tz)))
    }

    @Test fun onceAlreadyPassedRingsTomorrow() {
        assertEquals("2026-12-02 07:00 dow=4", fields(AlarmTime.nextTrigger(7, 0, 0, at(2026, 12, 1, 10, 0), tz)))
    }

    @Test fun sameMinuteIsNotNow() {
        assertEquals("2026-12-02 10:00 dow=4", fields(AlarmTime.nextTrigger(10, 0, 0, at(2026, 12, 1, 10, 0), tz)))
    }

    @Test fun weekdaysSkipTheWeekend() {
        // Friday 2026-12-04 20:00, weekday alarm 07:00 -> Monday 2026-12-07
        assertEquals("2026-12-07 07:00 dow=2", fields(AlarmTime.nextTrigger(7, 0, AlarmTime.WEEKDAYS, at(2026, 12, 4, 20, 0), tz)))
    }

    @Test fun singleDayOneWeekAhead() {
        // Tuesday 2026-12-01 10:00, Tuesday-only alarm at 09:00 -> next Tuesday 2026-12-08
        assertEquals("2026-12-08 09:00 dow=3", fields(AlarmTime.nextTrigger(9, 0, AlarmTime.TUE, at(2026, 12, 1, 10, 0), tz)))
    }

    @Test fun everyDayMatchesOnce() {
        val now = at(2026, 12, 1, 10, 0)
        assertEquals(AlarmTime.nextTrigger(18, 0, 0, now, tz), AlarmTime.nextTrigger(18, 0, AlarmTime.EVERY_DAY, now, tz))
    }

    @Test fun bitsAreOnePerWeekday() {
        assertEquals(AlarmTime.EVERY_DAY, AlarmTime.WEEKDAYS or AlarmTime.WEEKENDS)
        assertEquals(AlarmTime.SUN, AlarmTime.bitFor(Calendar.SUNDAY))
        assertEquals(AlarmTime.MON, AlarmTime.bitFor(Calendar.MONDAY))
        assertTrue(AlarmTime.bitFor(Calendar.SATURDAY) == AlarmTime.SAT)
    }
}
