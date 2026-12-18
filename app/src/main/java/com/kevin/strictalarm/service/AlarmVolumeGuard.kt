package com.kevin.strictalarm.service

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import kotlin.math.roundToInt

internal object AlarmVolumePolicy {
    const val START_VOLUME_PERCENT = 40
    const val SPEAKER_CEILING_PERCENT = 85
    const val HEADPHONE_CEILING_PERCENT = 55
    const val RAMP_DURATION_MS = 20_000L

    @SuppressLint("InlinedApi")
    fun isHeadphoneDeviceType(type: Int, sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET
        ) {
            return true
        }
        if (sdkInt >= Build.VERSION_CODES.P && type == AudioDeviceInfo.TYPE_HEARING_AID) {
            return true
        }
        if (sdkInt >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
            return true
        }
        return false
    }

    fun computeCeilingPercent(requestedPercent: Int, headphonesConnected: Boolean): Float {
        val safeCap = if (headphonesConnected) HEADPHONE_CEILING_PERCENT else SPEAKER_CEILING_PERCENT
        return minOf(requestedPercent.coerceIn(0, 100), safeCap).toFloat()
    }

    fun computeActiveRampPercent(
        elapsedMs: Long,
        requestedPercent: Int,
        headphonesConnected: Boolean
    ): Float {
        val ceilingPercent = computeCeilingPercent(requestedPercent, headphonesConnected)
        if (ceilingPercent <= 0f) return 0f
        val startPercent = minOf(START_VOLUME_PERCENT.toFloat(), ceilingPercent)
        val progress = (elapsedMs.coerceAtLeast(0L).toFloat() / RAMP_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        return startPercent + (ceilingPercent - startPercent) * progress
    }

    fun computeCeilingStep(
        ceilingPercent: Float,
        maxStreamVolume: Int,
        minStreamVolume: Int = 0
    ): Int {
        if (maxStreamVolume <= 0 || ceilingPercent <= 0f) return minStreamVolume.coerceAtLeast(0)
        val clampedMin = minStreamVolume.coerceIn(0, maxStreamVolume)
        return ((ceilingPercent.coerceIn(0f, 100f) / 100f) * maxStreamVolume)
            .toInt()
            .coerceIn(maxOf(1, clampedMin), maxStreamVolume)
    }

    fun computeVolumeStep(
        percent: Float,
        ceilingPercent: Float,
        maxStreamVolume: Int,
        minStreamVolume: Int = 0
    ): Int {
        if (maxStreamVolume <= 0 || ceilingPercent <= 0f) return minStreamVolume.coerceAtLeast(0)
        val clampedMin = minStreamVolume.coerceIn(0, maxStreamVolume)
        val ceilingStep = computeCeilingStep(ceilingPercent, maxStreamVolume, clampedMin)
        val desiredStep = ((percent.coerceIn(0f, 100f) / 100f) * maxStreamVolume).roundToInt()
        return desiredStep.coerceIn(clampedMin, ceilingStep)
    }
}

class AlarmVolumeGuard(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var requestedVolumePercent = AlarmVolumePolicy.SPEAKER_CEILING_PERCENT
    private var previousVolume = -1
    private var isLocked = true
    private var isActive = false
    private var rampStartElapsedMs = 0L
    private var activeRampStep = 0
    private var activeCeilingStep = 0
    private var lastAutoRampedStep = 0
    private var settingsObserver: ContentObserver? = null
    private var volumeReceiver: BroadcastReceiver? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private val rampAndWatchdog = object : Runnable {
        override fun run() {
            if (!isActive) return
            updateRampAndEnforce(forceExactInitial = false)
            mainHandler.postDelayed(this, RAMP_TICK_MS)
        }
    }

    fun start(volumePercent: Int, lockVolume: Boolean) {
        unregisterGuards()
        mainHandler.removeCallbacks(rampAndWatchdog)

        requestedVolumePercent = volumePercent.coerceIn(0, 100)
        isLocked = lockVolume
        isActive = true
        rampStartElapsedMs = SystemClock.elapsedRealtime()

        if (previousVolume == -1) {
            previousVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        }

        // Start STREAM_ALARM at 40% (or lower if user/headphone cap is below 40%)
        updateRampAndEnforce(forceExactInitial = true)
        registerGuards()
        mainHandler.postDelayed(rampAndWatchdog, RAMP_TICK_MS)
    }

    private fun isHeadphoneOutputConnected(): Boolean {
        return runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .any { AlarmVolumePolicy.isHeadphoneDeviceType(it.type) }
        }.getOrDefault(false)
    }

    private fun updateRampAndEnforce(forceExactInitial: Boolean) {
        if (!isActive) return
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val minVol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            audioManager.getStreamMinVolume(AudioManager.STREAM_ALARM)
        } else {
            0
        }

        val headphonesConnected = isHeadphoneOutputConnected()
        val elapsedMs = SystemClock.elapsedRealtime() - rampStartElapsedMs
        val ceilingPercent = AlarmVolumePolicy.computeCeilingPercent(requestedVolumePercent, headphonesConnected)
        val rampPercent = AlarmVolumePolicy.computeActiveRampPercent(
            elapsedMs = elapsedMs,
            requestedPercent = requestedVolumePercent,
            headphonesConnected = headphonesConnected
        )

        activeCeilingStep = AlarmVolumePolicy.computeCeilingStep(ceilingPercent, maxVol, minVol)
        activeRampStep = AlarmVolumePolicy.computeVolumeStep(rampPercent, ceilingPercent, maxVol, minVol)

        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        when {
            forceExactInitial -> {
                if (currentVol != activeRampStep) {
                    setAlarmVolume(activeRampStep)
                }
                lastAutoRampedStep = activeRampStep
            }
            currentVol > activeCeilingStep -> {
                // Hard-cap speakers at 85% and wired/Bluetooth headphones at 55%
                setAlarmVolume(activeCeilingStep)
            }
            currentVol < activeRampStep && isLocked -> {
                // Prevent lowering below active ramp level (and advance ramp steps smoothly)
                setAlarmVolume(activeRampStep)
                lastAutoRampedStep = activeRampStep
            }
            activeRampStep > lastAutoRampedStep -> {
                if (currentVol < activeRampStep) {
                    setAlarmVolume(activeRampStep)
                }
                lastAutoRampedStep = activeRampStep
            }
        }
    }

    private fun enforceVolumeBounds() {
        if (!isActive) return
        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        if (currentVol > activeCeilingStep) {
            setAlarmVolume(activeCeilingStep)
        } else if (isLocked && currentVol < activeRampStep) {
            setAlarmVolume(activeRampStep)
        }
    }

    private fun setAlarmVolume(step: Int) {
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, step, 0)
        }
    }

    private fun registerGuards() {
        settingsObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                enforceVolumeBounds()
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                settingsObserver!!
            )
        }

        volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == VOLUME_CHANGED_ACTION) {
                    enforceVolumeBounds()
                }
            }
        }
        val filter = IntentFilter(VOLUME_CHANGED_ACTION)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(volumeReceiver, filter)
            }
        }

        audioDeviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                updateRampAndEnforce(forceExactInitial = false)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                updateRampAndEnforce(forceExactInitial = false)
            }
        }
        runCatching {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }
    }

    private fun unregisterGuards() {
        settingsObserver?.let { observer ->
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
        settingsObserver = null

        volumeReceiver?.let { receiver ->
            runCatching { context.unregisterReceiver(receiver) }
        }
        volumeReceiver = null

        audioDeviceCallback?.let { callback ->
            runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        }
        audioDeviceCallback = null
    }

    fun stop() {
        isActive = false
        mainHandler.removeCallbacks(rampAndWatchdog)
        unregisterGuards()
        if (previousVolume != -1) {
            setAlarmVolume(previousVolume)
            previousVolume = -1
        }
    }

    companion object {
        private const val RAMP_TICK_MS = 250L
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    }
}
