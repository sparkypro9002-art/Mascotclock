package com.kevin.strictalarm.service

import android.content.Intent
import com.kevin.strictalarm.data.AlarmEntity
import com.kevin.strictalarm.data.SnoozePayload

object AlarmRescheduler {
    val SUPPORTED_ACTIONS = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_LOCKED_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_USER_UNLOCKED,
        "android.intent.action.QUICKBOOT_POWERON",
        "com.htc.intent.action.QUICKBOOT_POWERON"
    )

    fun isSupportedAction(action: String?): Boolean = action != null && action in SUPPORTED_ACTIONS

    fun rescheduleAlarms(
        alarms: List<AlarmEntity>,
        scheduler: AlarmSchedulingTarget,
        pendingSnooze: SnoozePayload? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        var scheduledCount = 0
        alarms.forEach { alarm ->
            if (alarm.isActive) {
                scheduler.schedule(alarm)
                scheduledCount++
            }
        }
        if (pendingSnooze != null && pendingSnooze.triggerTimeMillis > nowMillis) {
            scheduler.scheduleSnooze(pendingSnooze, pendingSnooze.triggerTimeMillis)
            scheduledCount++
        }
        return scheduledCount
    }
}
