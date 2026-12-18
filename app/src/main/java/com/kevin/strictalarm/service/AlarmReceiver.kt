package com.kevin.strictalarm.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import androidx.core.content.ContextCompat
import com.kevin.strictalarm.data.AppDatabase
import com.kevin.strictalarm.data.DirectBootAlarmStore
import com.kevin.strictalarm.utils.AlarmUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Acquire a short-lived PARTIAL_WAKE_LOCK immediately before handing off to AlarmService
        AlarmWakeLock.acquireReceiverWakeLock(context)

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            intent.extras?.let { putExtras(it) }
        }

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            AlarmWakeLock.releaseReceiverWakeLock()
            throw e
        }

        val alarmId = intent.getIntExtra("ALARM_ID", -1)
        val isSnooze = intent.getBooleanExtra("IS_SNOOZE", false)
        val scheduledTriggerMs = intent.getLongExtra("SCHEDULED_TRIGGER_MS", System.currentTimeMillis())

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (isSnooze) {
                    DirectBootAlarmStore.clearPendingSnooze(context)
                } else if (alarmId > 0) {
                    val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
                    val isUnlocked = userManager?.isUserUnlocked ?: true
                    val alarm = if (isUnlocked) {
                        AppDatabase.getDatabase(context).alarmDao().getAlarmById(alarmId)
                    } else {
                        DirectBootAlarmStore.loadAlarms(context).firstOrNull { it.id == alarmId }
                    }

                    if (alarm != null && alarm.isActive && alarm.daysOfWeek != "Never") {
                        // Advance past the current minute so repeating alarms never double-fire
                        val referenceMillis = maxOf(System.currentTimeMillis(), scheduledTriggerMs) + 61_000L
                        val nextTrigger = AlarmUtils.getNextTriggerTime(alarm, referenceMillis)
                        AlarmScheduler(context).scheduleAt(alarm, nextTrigger, isSnooze = false)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
