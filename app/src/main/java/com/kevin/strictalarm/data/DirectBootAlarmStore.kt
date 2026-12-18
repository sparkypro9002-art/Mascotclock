package com.kevin.strictalarm.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SnoozePayload(
    val alarmId: Int,
    val triggerTimeMillis: Long,
    val challengeType: String,
    val soundUri: String,
    val vibrationEnabled: Boolean,
    val qrCodeData: String,
    val qrCodeName: String,
    val cameraObject: String,
    val mathOperations: String,
    val mathDifficulty: String,
    val volumePercent: Int,
    val lockVolumeWhileRinging: Boolean
)

/**
 * Mirrors active alarms and pending snoozes into Device Protected Storage so [BootReceiver]
 * can reschedule alarms during LOCKED_BOOT_COMPLETED before credential-encrypted storage is unlocked.
 */
object DirectBootAlarmStore {
    private const val PREFS_NAME = "direct_boot_alarm_store"
    private const val KEY_ALARMS = "alarms_json"
    private const val KEY_SNOOZE = "pending_snooze_json"

    private fun getPrefs(context: Context) =
        context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveAlarms(context: Context, alarms: List<AlarmEntity>) {
        val jsonArray = JSONArray()
        alarms.forEach { alarm ->
            val obj = JSONObject().apply {
                put("id", alarm.id)
                put("timeHour", alarm.timeHour)
                put("timeMinute", alarm.timeMinute)
                put("daysOfWeek", alarm.daysOfWeek)
                put("isActive", alarm.isActive)
                put("challengeType", alarm.challengeType)
                put("soundName", alarm.soundName)
                put("soundUri", alarm.soundUri)
                put("vibrationEnabled", alarm.vibrationEnabled)
                put("qrCodeData", alarm.qrCodeData)
                put("qrCodeName", alarm.qrCodeName)
                put("cameraObject", alarm.cameraObject)
                put("mathOperations", alarm.mathOperations)
                put("mathDifficulty", alarm.mathDifficulty)
                put("volumePercent", alarm.volumePercent)
                put("lockVolumeWhileRinging", alarm.lockVolumeWhileRinging)
            }
            jsonArray.put(obj)
        }
        getPrefs(context).edit().putString(KEY_ALARMS, jsonArray.toString()).apply()
    }

    fun loadAlarms(context: Context): List<AlarmEntity> {
        val raw = getPrefs(context).getString(KEY_ALARMS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        AlarmEntity(
                            id = obj.getInt("id"),
                            timeHour = obj.getInt("timeHour"),
                            timeMinute = obj.getInt("timeMinute"),
                            daysOfWeek = obj.getString("daysOfWeek"),
                            isActive = obj.getBoolean("isActive"),
                            challengeType = obj.getString("challengeType"),
                            soundName = obj.optString("soundName", "Default"),
                            soundUri = obj.optString("soundUri", ""),
                            vibrationEnabled = obj.optBoolean("vibrationEnabled", true),
                            qrCodeData = obj.optString("qrCodeData", ""),
                            qrCodeName = obj.optString("qrCodeName", ""),
                            cameraObject = obj.optString("cameraObject", ""),
                            mathOperations = obj.optString("mathOperations", "Addition,Subtraction"),
                            mathDifficulty = obj.optString("mathDifficulty", "Easy"),
                            volumePercent = obj.optInt("volumePercent", 100),
                            lockVolumeWhileRinging = obj.optBoolean("lockVolumeWhileRinging", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePendingSnooze(context: Context, payload: SnoozePayload) {
        val obj = JSONObject().apply {
            put("alarmId", payload.alarmId)
            put("triggerTimeMillis", payload.triggerTimeMillis)
            put("challengeType", payload.challengeType)
            put("soundUri", payload.soundUri)
            put("vibrationEnabled", payload.vibrationEnabled)
            put("qrCodeData", payload.qrCodeData)
            put("qrCodeName", payload.qrCodeName)
            put("cameraObject", payload.cameraObject)
            put("mathOperations", payload.mathOperations)
            put("mathDifficulty", payload.mathDifficulty)
            put("volumePercent", payload.volumePercent)
            put("lockVolumeWhileRinging", payload.lockVolumeWhileRinging)
        }
        getPrefs(context).edit().putString(KEY_SNOOZE, obj.toString()).apply()
    }

    fun loadPendingSnooze(context: Context): SnoozePayload? {
        val raw = getPrefs(context).getString(KEY_SNOOZE, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            SnoozePayload(
                alarmId = obj.getInt("alarmId"),
                triggerTimeMillis = obj.getLong("triggerTimeMillis"),
                challengeType = obj.optString("challengeType", "None"),
                soundUri = obj.optString("soundUri", ""),
                vibrationEnabled = obj.optBoolean("vibrationEnabled", true),
                qrCodeData = obj.optString("qrCodeData", ""),
                qrCodeName = obj.optString("qrCodeName", ""),
                cameraObject = obj.optString("cameraObject", ""),
                mathOperations = obj.optString("mathOperations", "Addition,Subtraction"),
                mathDifficulty = obj.optString("mathDifficulty", "Easy"),
                volumePercent = obj.optInt("volumePercent", 100),
                lockVolumeWhileRinging = obj.optBoolean("lockVolumeWhileRinging", true)
            )
        }.getOrNull()
    }

    fun clearPendingSnooze(context: Context) {
        getPrefs(context).edit().remove(KEY_SNOOZE).apply()
    }
}
