package com.corkboard.app.worker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.random.Random

class DailyReminderWorkerTest {

    private fun timeAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun isTimestampToday_returnsTrueForCurrentTime() {
        val now = System.currentTimeMillis()
        assertTrue(DailyReminderWorker.isTimestampToday(now))
    }

    @Test
    fun isTimestampToday_returnsTrueForStartOfToday() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 1)
        }
        assertTrue(DailyReminderWorker.isTimestampToday(cal.timeInMillis))
    }

    @Test
    fun isTimestampToday_returnsFalseForYesterday() {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        assertFalse(DailyReminderWorker.isTimestampToday(cal.timeInMillis))
    }

    @Test
    fun isTimestampToday_returnsFalseForZeroOrNegative() {
        assertFalse(DailyReminderWorker.isTimestampToday(0L))
        assertFalse(DailyReminderWorker.isTimestampToday(-100L))
    }

    @Test
    fun isWithinAwakeHours_enforces8amTo11pmWindow() {
        assertFalse(DailyReminderWorker.isWithinAwakeHours(timeAt(2026, Calendar.NOVEMBER, 25, 4, 0)))
        assertFalse(DailyReminderWorker.isWithinAwakeHours(timeAt(2026, Calendar.NOVEMBER, 25, 7, 59)))
        assertTrue(DailyReminderWorker.isWithinAwakeHours(timeAt(2026, Calendar.NOVEMBER, 25, 8, 0)))
        assertTrue(DailyReminderWorker.isWithinAwakeHours(timeAt(2026, Calendar.NOVEMBER, 25, 14, 30)))
        assertTrue(DailyReminderWorker.isWithinAwakeHours(timeAt(2026, Calendar.NOVEMBER, 25, 23, 0)))
        assertFalse(DailyReminderWorker.isWithinAwakeHours(timeAt(2026, Calendar.NOVEMBER, 25, 23, 1)))
    }

    @Test
    fun calculateNextRandomTriggerMillis_at4am_schedulesTodayInAwakeHours() {
        val fourAm = timeAt(2026, Calendar.NOVEMBER, 25, 4, 0)
        val rng = Random(42)

        repeat(50) {
            val trigger = DailyReminderWorker.calculateNextRandomTriggerMillis(
                nowMillis = fourAm,
                forTomorrowOnly = false,
                random = rng
            )
            assertTrue("Trigger should be in the future", trigger > fourAm)
            assertTrue("Trigger should be within awake hours", DailyReminderWorker.isWithinAwakeHours(trigger))

            val triggerCal = Calendar.getInstance().apply { timeInMillis = trigger }
            assertEquals(25, triggerCal.get(Calendar.DAY_OF_MONTH))
        }
    }

    @Test
    fun calculateNextRandomTriggerMillis_lateNight_schedulesTomorrowInAwakeHours() {
        val lateNight = timeAt(2026, Calendar.NOVEMBER, 25, 23, 30)
        val rng = Random(99)

        repeat(50) {
            val trigger = DailyReminderWorker.calculateNextRandomTriggerMillis(
                nowMillis = lateNight,
                forTomorrowOnly = false,
                random = rng
            )
            assertTrue("Trigger should be in the future", trigger > lateNight)
            assertTrue("Trigger should be within awake hours", DailyReminderWorker.isWithinAwakeHours(trigger))

            val triggerCal = Calendar.getInstance().apply { timeInMillis = trigger }
            assertEquals(26, triggerCal.get(Calendar.DAY_OF_MONTH))
        }
    }

    @Test
    fun calculateNextRandomTriggerMillis_forTomorrowOnly_alwaysSchedulesTomorrow() {
        val tenAm = timeAt(2026, Calendar.NOVEMBER, 25, 10, 0)
        val rng = Random(7)

        repeat(50) {
            val trigger = DailyReminderWorker.calculateNextRandomTriggerMillis(
                nowMillis = tenAm,
                forTomorrowOnly = true,
                random = rng
            )
            assertTrue(DailyReminderWorker.isWithinAwakeHours(trigger))
            val triggerCal = Calendar.getInstance().apply { timeInMillis = trigger }
            assertEquals(26, triggerCal.get(Calendar.DAY_OF_MONTH))
        }
    }

    @Test
    fun calculateNextScheduledTriggerMillis_beforeTargetTime_schedulesToday() {
        val twoPm = timeAt(2026, Calendar.NOVEMBER, 25, 14, 0)
        val trigger = DailyReminderWorker.calculateNextScheduledTriggerMillis(
            nowMillis = twoPm,
            hour = 20,
            minute = 30,
            forTomorrowOnly = false
        )
        val triggerCal = Calendar.getInstance().apply { timeInMillis = trigger }
        assertEquals(25, triggerCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, triggerCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, triggerCal.get(Calendar.MINUTE))
    }

    @Test
    fun calculateNextScheduledTriggerMillis_afterTargetTime_schedulesTomorrow() {
        val ninePm = timeAt(2026, Calendar.NOVEMBER, 25, 21, 0)
        val trigger = DailyReminderWorker.calculateNextScheduledTriggerMillis(
            nowMillis = ninePm,
            hour = 20,
            minute = 30,
            forTomorrowOnly = false
        )
        val triggerCal = Calendar.getInstance().apply { timeInMillis = trigger }
        assertEquals(26, triggerCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, triggerCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, triggerCal.get(Calendar.MINUTE))
    }

    @Test
    fun isWithinScheduledWindow_handlesNormalStaleAndMidnightWrap() {
        // Scheduled 8:00 PM, checked at 8:30 PM -> true
        assertTrue(DailyReminderWorker.isWithinScheduledWindow(timeAt(2026, Calendar.NOVEMBER, 25, 20, 30), 20, 0))
        // Scheduled 8:00 PM, checked at 4:00 AM -> false (stale)
        assertFalse(DailyReminderWorker.isWithinScheduledWindow(timeAt(2026, Calendar.NOVEMBER, 26, 4, 0), 20, 0))
        // Scheduled 11:30 PM, checked at 12:15 AM -> true (midnight wrap)
        assertTrue(DailyReminderWorker.isWithinScheduledWindow(timeAt(2026, Calendar.NOVEMBER, 26, 0, 15), 23, 30))
        // Night-shift user explicitly sets 4:00 AM, checked at 4:05 AM -> true
        assertTrue(DailyReminderWorker.isWithinScheduledWindow(timeAt(2026, Calendar.NOVEMBER, 26, 4, 5), 4, 0))
    }

    @Test
    fun formatLocalDateKey_formatsZeroPaddedIsoDate() {
        assertEquals(
            "2026-01-05",
            DailyReminderWorker.formatLocalDateKey(timeAt(2026, Calendar.JANUARY, 5, 9, 15))
        )
        assertEquals(
            "2026-12-07",
            DailyReminderWorker.formatLocalDateKey(timeAt(2026, Calendar.DECEMBER, 7, 23, 59))
        )
        assertEquals(
            "2026-12-07",
            DailyReminderWorker.formatLocalDateKey(timeAt(2026, Calendar.DECEMBER, 7, 0, 0))
        )
    }
}
