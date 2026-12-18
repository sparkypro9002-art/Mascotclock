package com.kevin.strictalarm.service

import android.content.Intent
import com.kevin.strictalarm.data.AlarmEntity
import com.kevin.strictalarm.data.SnoozePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmReschedulerTest {

    private class FakeScheduler : AlarmSchedulingTarget {
        val scheduledAlarms = mutableListOf<AlarmEntity>()
        val scheduledSnoozes = mutableListOf<Pair<SnoozePayload, Long>>()
        val cancelledAlarms = mutableListOf<AlarmEntity>()

        override fun schedule(alarm: AlarmEntity) {
            scheduledAlarms.add(alarm)
        }

        override fun scheduleAt(alarm: AlarmEntity, triggerTimeMillis: Long, isSnooze: Boolean) {
            scheduledAlarms.add(alarm)
        }

        override fun scheduleSnooze(payload: SnoozePayload, triggerTimeMillis: Long) {
            scheduledSnoozes.add(payload to triggerTimeMillis)
        }

        override fun cancel(alarm: AlarmEntity) {
            cancelledAlarms.add(alarm)
        }
    }

    private fun alarm(id: Int, isActive: Boolean) = AlarmEntity(
        id = id,
        timeHour = 7,
        timeMinute = 30,
        daysOfWeek = "Mon-Fri",
        isActive = isActive,
        challengeType = "Math"
    )

    @Test
    fun supportedActions_includesAllBootUpdateAndTimeActions() {
        assertTrue(AlarmRescheduler.isSupportedAction(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(AlarmRescheduler.isSupportedAction(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertTrue(AlarmRescheduler.isSupportedAction(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertTrue(AlarmRescheduler.isSupportedAction(Intent.ACTION_TIME_CHANGED))
        assertTrue(AlarmRescheduler.isSupportedAction(Intent.ACTION_TIMEZONE_CHANGED))
        assertTrue(AlarmRescheduler.isSupportedAction(Intent.ACTION_USER_UNLOCKED))
        assertFalse(AlarmRescheduler.isSupportedAction(null))
        assertFalse(AlarmRescheduler.isSupportedAction(Intent.ACTION_AIRPLANE_MODE_CHANGED))
    }

    @Test
    fun rescheduleAlarms_onlySchedulesActiveAlarms() {
        val fakeScheduler = FakeScheduler()
        val active1 = alarm(id = 1, isActive = true)
        val inactive = alarm(id = 2, isActive = false)
        val active2 = alarm(id = 3, isActive = true)

        val count = AlarmRescheduler.rescheduleAlarms(
            alarms = listOf(active1, inactive, active2),
            scheduler = fakeScheduler,
            pendingSnooze = null,
            nowMillis = 1_000L
        )

        assertEquals(2, count)
        assertEquals(listOf(1, 3), fakeScheduler.scheduledAlarms.map { it.id })
        assertTrue(fakeScheduler.scheduledSnoozes.isEmpty())
    }

    @Test
    fun rescheduleAlarms_restoresFutureSnoozeAndIgnoresExpiredSnooze() {
        val fakeScheduler = FakeScheduler()
        val active = alarm(id = 1, isActive = true)
        val futureSnooze = SnoozePayload(
            alarmId = 1,
            triggerTimeMillis = 10_000L,
            challengeType = "Math",
            soundUri = "",
            vibrationEnabled = true,
            qrCodeData = "",
            qrCodeName = "",
            cameraObject = "",
            mathOperations = "Addition",
            mathDifficulty = "Easy",
            volumePercent = 85,
            lockVolumeWhileRinging = true
        )

        val countWithFuture = AlarmRescheduler.rescheduleAlarms(
            alarms = listOf(active),
            scheduler = fakeScheduler,
            pendingSnooze = futureSnooze,
            nowMillis = 5_000L
        )
        assertEquals(2, countWithFuture)
        assertEquals(1, fakeScheduler.scheduledSnoozes.size)
        assertEquals(10_000L, fakeScheduler.scheduledSnoozes.first().second)

        val fakeScheduler2 = FakeScheduler()
        val countWithExpired = AlarmRescheduler.rescheduleAlarms(
            alarms = listOf(active),
            scheduler = fakeScheduler2,
            pendingSnooze = futureSnooze.copy(triggerTimeMillis = 5_000L),
            nowMillis = 5_000L
        )
        assertEquals(1, countWithExpired)
        assertTrue(fakeScheduler2.scheduledSnoozes.isEmpty())
    }
}
