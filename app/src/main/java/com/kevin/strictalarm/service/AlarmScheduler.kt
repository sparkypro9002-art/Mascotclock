package com.kevin.strictalarm.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.kevin.strictalarm.MainActivity
import com.kevin.strictalarm.data.AlarmEntity
import com.kevin.strictalarm.data.DirectBootAlarmStore
import com.kevin.strictalarm.data.SnoozePayload
import com.kevin.strictalarm.utils.AlarmUtils

interface AlarmSchedulingTarget {
    fun schedule(alarm: AlarmEntity)
    fun scheduleAt(alarm: AlarmEntity, triggerTimeMillis: Long, isSnooze: Boolean = false)
    fun scheduleSnooze(payload: SnoozePayload, triggerTimeMillis: Long)
    fun cancel(alarm: AlarmEntity)
}

class AlarmScheduler(private val context: Context) : AlarmSchedulingTarget {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    companion object {
        const val ACTION_ALARM_TRIGGER = "com.kevin.strictalarm.ACTION_ALARM_TRIGGER"
        const val ACTION_ALARM_SNOOZE = "com.kevin.strictalarm.ACTION_ALARM_SNOOZE"
        private const val SNOOZE_REQUEST_CODE_OFFSET = 100_000
        private const val SHOW_REQUEST_CODE_OFFSET = 200_000
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    override fun schedule(alarm: AlarmEntity) {
        if (!alarm.isActive) {
            cancel(alarm)
            return
        }
        val trigger = AlarmUtils.getNextTriggerTime(alarm)
        scheduleAt(alarm, trigger, isSnooze = false)
    }

    override fun scheduleAt(alarm: AlarmEntity, triggerTimeMillis: Long, isSnooze: Boolean) {
        if (!alarm.isActive && !isSnooze) {
            cancel(alarm)
            return
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = if (isSnooze) ACTION_ALARM_SNOOZE else ACTION_ALARM_TRIGGER
            data = Uri.parse("strictalarm://${if (isSnooze) "snooze" else "alarm"}/${alarm.id}")
            putExtra("ALARM_ID", alarm.id)
            putExtra("IS_SNOOZE", isSnooze)
            putExtra("SCHEDULED_TRIGGER_MS", triggerTimeMillis)
            putExtra("CHALLENGE_TYPE", alarm.challengeType)
            putExtra("SOUND_URI", alarm.soundUri)
            putExtra("VIBRATION_ENABLED", alarm.vibrationEnabled)
            putExtra("QR_CODE_DATA", alarm.qrCodeData)
            putExtra("QR_CODE_NAME", alarm.qrCodeName)
            putExtra("CAMERA_OBJECT", alarm.cameraObject)
            putExtra("MATH_OPERATIONS", alarm.mathOperations)
            putExtra("MATH_DIFFICULTY", alarm.mathDifficulty)
            putExtra("VOLUME_PERCENT", alarm.volumePercent)
            putExtra("LOCK_VOLUME", alarm.lockVolumeWhileRinging)
        }
        val requestCode = if (isSnooze) {
            SNOOZE_REQUEST_CODE_OFFSET + alarm.id.coerceAtLeast(0)
        } else {
            alarm.id
        }
        val operationIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = createShowPendingIntent(alarm.id)
        scheduleExactAlarmClock(triggerTimeMillis, showIntent, operationIntent)
    }

    override fun scheduleSnooze(payload: SnoozePayload, triggerTimeMillis: Long) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_SNOOZE
            data = Uri.parse("strictalarm://snooze/${payload.alarmId}")
            putExtra("ALARM_ID", payload.alarmId)
            putExtra("IS_SNOOZE", true)
            putExtra("SCHEDULED_TRIGGER_MS", triggerTimeMillis)
            putExtra("CHALLENGE_TYPE", payload.challengeType)
            putExtra("SOUND_URI", payload.soundUri)
            putExtra("VIBRATION_ENABLED", payload.vibrationEnabled)
            putExtra("QR_CODE_DATA", payload.qrCodeData)
            putExtra("QR_CODE_NAME", payload.qrCodeName)
            putExtra("CAMERA_OBJECT", payload.cameraObject)
            putExtra("MATH_OPERATIONS", payload.mathOperations)
            putExtra("MATH_DIFFICULTY", payload.mathDifficulty)
            putExtra("VOLUME_PERCENT", payload.volumePercent)
            putExtra("LOCK_VOLUME", payload.lockVolumeWhileRinging)
        }
        val requestCode = SNOOZE_REQUEST_CODE_OFFSET + payload.alarmId.coerceAtLeast(0)
        val operationIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = createShowPendingIntent(payload.alarmId)
        DirectBootAlarmStore.savePendingSnooze(context, payload.copy(triggerTimeMillis = triggerTimeMillis))
        scheduleExactAlarmClock(triggerTimeMillis, showIntent, operationIntent)
    }

    override fun cancel(alarm: AlarmEntity) {
        val alarmIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_TRIGGER
            data = Uri.parse("strictalarm://alarm/${alarm.id}")
        }
        val alarmPi = PendingIntent.getBroadcast(
            context,
            alarm.id,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(alarmPi)

        // Also cancel any legacy PendingIntent created without action/data URI
        val legacyPi = PendingIntent.getBroadcast(
            context,
            alarm.id,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(legacyPi)

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_ALARM_SNOOZE
            data = Uri.parse("strictalarm://snooze/${alarm.id}")
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_CODE_OFFSET + alarm.id.coerceAtLeast(0),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(snoozePi)

        val pendingSnooze = DirectBootAlarmStore.loadPendingSnooze(context)
        if (pendingSnooze?.alarmId == alarm.id) {
            DirectBootAlarmStore.clearPendingSnooze(context)
        }
    }

    private fun createShowPendingIntent(alarmId: Int): PendingIntent {
        val showActivityIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            SHOW_REQUEST_CODE_OFFSET + alarmId.coerceAtLeast(0),
            showActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleExactAlarmClock(
        triggerTimeMillis: Long,
        showIntent: PendingIntent,
        operationIntent: PendingIntent
    ) {
        val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerTimeMillis, showIntent)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            try {
                alarmManager.setAlarmClock(alarmClockInfo, operationIntent)
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMillis, operationIntent)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMillis, operationIntent)
        }
    }
}
