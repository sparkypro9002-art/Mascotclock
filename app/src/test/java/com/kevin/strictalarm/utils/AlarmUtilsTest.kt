package com.kevin.strictalarm.utils

import com.kevin.strictalarm.data.AlarmEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AlarmUtilsTest {

    private fun makeAlarm(
        id: Int = 1,
        hour: Int,
        minute: Int,
        daysOfWeek: String = "Never",
        isActive: Boolean = true
    ) = AlarmEntity(
        id = id,
        timeHour = hour,
        timeMinute = minute,
        daysOfWeek = daysOfWeek,
        isActive = isActive,
        challengeType = "Math"
    )

    private fun calendarMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0
    ): Long = Calendar.getInstance().apply {
        set(year, month, day, hour, minute, second)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun oneTimeAlarmLaterToday_schedulesToday() {
        // Wednesday, 2026-04-08 06:30:00
        val now = calendarMillis(2026, Calendar.APRIL, 8, 6, 30, 0)
        val alarm = makeAlarm(hour = 7, minute = 15, daysOfWeek = "Never")

        val trigger = AlarmUtils.getNextTriggerTime(alarm, now)
        val expected = calendarMillis(2026, Calendar.APRIL, 8, 7, 15, 0)
        assertEquals(expected, trigger)
    }

    @Test
    fun oneTimeAlarmPastToday_schedulesTomorrow() {
        // Wednesday, 2026-04-08 08:00:00 -> 07:15 alarm rolls to Thursday 2026-04-09
        val now = calendarMillis(2026, Calendar.APRIL, 8, 8, 0, 0)
        val alarm = makeAlarm(hour = 7, minute = 15, daysOfWeek = "Never")

        val trigger = AlarmUtils.getNextTriggerTime(alarm, now)
        val expected = calendarMillis(2026, Calendar.APRIL, 9, 7, 15, 0)
        assertEquals(expected, trigger)
    }

    @Test
    fun oneTimeAlarmExactMinuteBoundary_schedulesTomorrow() {
        val now = calendarMillis(2026, Calendar.APRIL, 8, 7, 15, 0)
        val alarm = makeAlarm(hour = 7, minute = 15, daysOfWeek = "Never")

        val trigger = AlarmUtils.getNextTriggerTime(alarm, now)
        val expected = calendarMillis(2026, Calendar.APRIL, 9, 7, 15, 0)
        assertEquals(expected, trigger)
    }

    @Test
    fun midnightRollover_schedulesNextDayAfterMidnight() {
        // 23:55 on 2026-04-08 -> 00:10 alarm rings at 2026-04-09 00:10
        val now = calendarMillis(2026, Calendar.APRIL, 8, 23, 55, 0)
        val alarm = makeAlarm(hour = 0, minute = 10, daysOfWeek = "Never")

        val trigger = AlarmUtils.getNextTriggerTime(alarm, now)
        val expected = calendarMillis(2026, Calendar.APRIL, 9, 0, 10, 0)
        assertEquals(expected, trigger)
    }

    @Test
    fun repeatingWeekdays_onFridayAfterAlarm_skipsWeekendToMonday() {
        // Friday, 2026-04-10 09:00 -> Mon-Fri 07:00 alarm next triggers Monday 2026-04-13
        val now = calendarMillis(2026, Calendar.APRIL, 10, 9, 0, 0)
        val alarm = makeAlarm(hour = 7, minute = 0, daysOfWeek = "Mon-Fri")

        val trigger = AlarmUtils.getNextTriggerTime(alarm, now)
        val expected = calendarMillis(2026, Calendar.APRIL, 13, 7, 0, 0)
        assertEquals(expected, trigger)
    }

    @Test
    fun repeatingCustomDays_wrapsAroundWeekCorrectly() {
        // Friday, 2026-04-10 07:01 -> "Mon, Wed, Fri" 07:00 wraps to Monday 2026-04-13
        val now = calendarMillis(2026, Calendar.APRIL, 10, 7, 1, 0)
        val alarm = makeAlarm(hour = 7, minute = 0, daysOfWeek = "Mon, Wed, Fri")

        val trigger = AlarmUtils.getNextTriggerTime(alarm, now)
        val expected = calendarMillis(2026, Calendar.APRIL, 13, 7, 0, 0)
        assertEquals(expected, trigger)
    }

    @Test
    fun repeatingAlarmFiredSlightlyEarly_advancingPastMinuteNeverDoubleFires() {
        // Scheduled 07:00:00; AlarmManager delivers at 06:59:59; reference = scheduled + 61s
        val scheduled = calendarMillis(2026, Calendar.APRIL, 8, 7, 0, 0)
        val alarm = makeAlarm(hour = 7, minute = 0, daysOfWeek = "Daily")

        val nextTrigger = AlarmUtils.getNextTriggerTime(alarm, scheduled + 61_000L)
        val expectedTomorrow = calendarMillis(2026, Calendar.APRIL, 9, 7, 0, 0)
        assertEquals(expectedTomorrow, nextTrigger)
        assertTrue(nextTrigger > scheduled)
    }

    @Test
    fun snoozeTriggerTime_addsConfiguredMinutesExactly() {
        val now = calendarMillis(2026, Calendar.APRIL, 8, 7, 0, 15)
        val snoozeTrigger = AlarmUtils.getSnoozeTriggerTime(now, snoozeMinutes = 5)
        assertEquals(now + 5 * 60_000L, snoozeTrigger)
    }
}
