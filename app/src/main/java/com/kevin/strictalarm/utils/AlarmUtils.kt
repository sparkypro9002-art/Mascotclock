package com.kevin.strictalarm.utils

import com.kevin.strictalarm.data.AlarmEntity
import java.util.Calendar

object AlarmUtils {
    private val dayMap = mapOf(
        "Sun" to Calendar.SUNDAY,
        "Mon" to Calendar.MONDAY,
        "Tue" to Calendar.TUESDAY,
        "Wed" to Calendar.WEDNESDAY,
        "Thu" to Calendar.THURSDAY,
        "Fri" to Calendar.FRIDAY,
        "Sat" to Calendar.SATURDAY
    )

    fun getNextTriggerTime(alarm: AlarmEntity, nowMillis: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, alarm.timeHour)
            set(Calendar.MINUTE, alarm.timeMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val normalizedDays = alarm.daysOfWeek.trim()
        if (normalizedDays.isEmpty() || normalizedDays == "Never" || normalizedDays == "Daily") {
            if (calendar.timeInMillis <= nowMillis) {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
            return calendar.timeInMillis
        }

        val targetDays = mutableSetOf<Int>()
        when (normalizedDays) {
            "Mon-Fri" -> targetDays.addAll(
                listOf(
                    Calendar.MONDAY,
                    Calendar.TUESDAY,
                    Calendar.WEDNESDAY,
                    Calendar.THURSDAY,
                    Calendar.FRIDAY
                )
            )
            "Sat-Sun" -> targetDays.addAll(listOf(Calendar.SATURDAY, Calendar.SUNDAY))
            else -> {
                normalizedDays.split(",").forEach { token ->
                    dayMap[token.trim()]?.let { day -> targetDays.add(day) }
                }
            }
        }

        if (targetDays.isEmpty()) {
            if (calendar.timeInMillis <= nowMillis) {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
            return calendar.timeInMillis
        }

        for (i in 0..7) {
            val checkCalendar = (calendar.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, i)
            }
            if (targetDays.contains(checkCalendar.get(Calendar.DAY_OF_WEEK)) &&
                checkCalendar.timeInMillis > nowMillis
            ) {
                return checkCalendar.timeInMillis
            }
        }

        if (calendar.timeInMillis <= nowMillis) {
            calendar.add(Calendar.DAY_OF_YEAR, 7)
        }
        return calendar.timeInMillis
    }

    fun getSnoozeTriggerTime(
        nowMillis: Long = System.currentTimeMillis(),
        snoozeMinutes: Int = 5
    ): Long {
        return nowMillis + snoozeMinutes.coerceAtLeast(1) * 60_000L
    }

    fun formatTimeUntil(targetTime: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diff = targetTime - nowMillis
        if (diff <= 0) return "Alarm set for less than a minute from now"

        val days = diff / (1000 * 60 * 60 * 24)
        val hours = (diff / (1000 * 60 * 60)) % 24
        val minutes = (diff / (1000 * 60)) % 60

        val parts = mutableListOf<String>()
        if (days > 0) parts.add("$days ${if (days == 1L) "day" else "days"}")
        if (hours > 0) parts.add("$hours ${if (hours == 1L) "hour" else "hours"}")
        if (minutes > 0) parts.add("$minutes ${if (minutes == 1L) "minute" else "minutes"}")

        if (parts.isEmpty()) return "Alarm set for less than a minute from now"
        return "Alarm set for " + parts.joinToString(", ") + " from now"
    }
}
