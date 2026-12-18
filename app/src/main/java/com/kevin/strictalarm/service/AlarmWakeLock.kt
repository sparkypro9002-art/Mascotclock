package com.kevin.strictalarm.service

import android.content.Context
import android.os.PowerManager

/**
 * Coordinates the short-lived WakeLock acquired inside [AlarmReceiver] until [AlarmService]
 * promotes itself to the foreground and acquires its own service WakeLock.
 */
object AlarmWakeLock {
    private const val RECEIVER_LOCK_TAG = "MyStrictAlarm:AlarmReceiverWakeLock"
    private const val BOOT_LOCK_TAG = "MyStrictAlarm:BootReceiverWakeLock"
    const val RECEIVER_TIMEOUT_MS = 30_000L
    private const val BOOT_TIMEOUT_MS = 30_000L

    private val lock = Any()
    private var receiverWakeLock: PowerManager.WakeLock? = null

    fun acquireReceiverWakeLock(context: Context) {
        synchronized(lock) {
            if (receiverWakeLock == null) {
                val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
                receiverWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, RECEIVER_LOCK_TAG).apply {
                    setReferenceCounted(false)
                }
            }
            receiverWakeLock?.acquire(RECEIVER_TIMEOUT_MS)
        }
    }

    fun releaseReceiverWakeLock() {
        synchronized(lock) {
            runCatching {
                if (receiverWakeLock?.isHeld == true) {
                    receiverWakeLock?.release()
                }
            }
        }
    }

    fun acquireBootWakeLock(context: Context): PowerManager.WakeLock? {
        return runCatching {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, BOOT_LOCK_TAG).apply {
                setReferenceCounted(false)
                acquire(BOOT_TIMEOUT_MS)
            }
        }.getOrNull()
    }
}
