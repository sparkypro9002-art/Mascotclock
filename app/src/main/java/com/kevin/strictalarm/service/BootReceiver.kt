package com.kevin.strictalarm.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.kevin.strictalarm.data.AppDatabase
import com.kevin.strictalarm.data.DirectBootAlarmStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!AlarmRescheduler.isSupportedAction(intent.action)) return

        val pendingResult = goAsync()
        val bootWakeLock = AlarmWakeLock.acquireBootWakeLock(context)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
                val isUnlocked = userManager?.isUserUnlocked ?: true

                val alarms = if (isUnlocked) {
                    val list = AppDatabase.getDatabase(context).alarmDao().getAllAlarmsOnce()
                    DirectBootAlarmStore.saveAlarms(context, list)
                    list
                } else {
                    DirectBootAlarmStore.loadAlarms(context)
                }

                val nowMillis = System.currentTimeMillis()
                val pendingSnooze = DirectBootAlarmStore.loadPendingSnooze(context)
                if (pendingSnooze != null && pendingSnooze.triggerTimeMillis <= nowMillis) {
                    DirectBootAlarmStore.clearPendingSnooze(context)
                }

                AlarmRescheduler.rescheduleAlarms(
                    alarms = alarms,
                    scheduler = AlarmScheduler(context),
                    pendingSnooze = pendingSnooze,
                    nowMillis = nowMillis
                )
            } finally {
                runCatching {
                    if (bootWakeLock?.isHeld == true) {
                        bootWakeLock.release()
                    }
                }
                pendingResult.finish()
            }
        }
    }
}
