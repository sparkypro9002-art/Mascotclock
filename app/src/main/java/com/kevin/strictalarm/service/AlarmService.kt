package com.kevin.strictalarm.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.kevin.strictalarm.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AlarmRingingState(
    val alarmId: Int,
    val challengeType: String,
    val qrCodeData: String,
    val qrCodeName: String,
    val cameraObject: String,
    val soundUri: String,
    val vibrationEnabled: Boolean,
    val mathOperations: String,
    val mathDifficulty: String,
    val volumePercent: Int,
    val lockVolume: Boolean
)

class AlarmService : Service() {
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var volumeGuard: AlarmVolumeGuard? = null
    private var serviceWakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var toneFallbackJob: Job? = null

    companion object {
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "my_strict_alarm_channel_v3"
        private const val SERVICE_WAKE_LOCK_TAG = "MyStrictAlarm:AlarmServiceWakeLock"
        private const val SERVICE_WAKE_LOCK_TIMEOUT_MS = 60 * 60 * 1000L

        var isRinging = false
        var currentChallengeType = "None"
        var currentQrCodeData = ""
        var currentQrCodeName = ""
        var currentCameraObject = ""
        var currentAlarmId = -1
        var currentSoundUri = ""
        var currentVibrationEnabled = true
        var currentMathOperations = ""
        var currentMathDifficulty = ""
        var currentVolumePercent = 100
        var currentLockVolume = true

        private val _ringingState = MutableStateFlow<AlarmRingingState?>(null)
        val ringingState: StateFlow<AlarmRingingState?> = _ringingState.asStateFlow()
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MyStrictAlarm Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                setSound(null, null)
                enableVibration(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Hold our own service WakeLock before promoting to foreground and releasing receiver WakeLock
        acquireServiceWakeLock()

        val alarmId = intent?.getIntExtra("ALARM_ID", currentAlarmId) ?: currentAlarmId
        val challengeType = intent?.getStringExtra("CHALLENGE_TYPE") ?: currentChallengeType
        val soundUriStr = intent?.getStringExtra("SOUND_URI") ?: currentSoundUri
        val vibrationEnabled = intent?.getBooleanExtra("VIBRATION_ENABLED", currentVibrationEnabled) ?: currentVibrationEnabled
        val qrCodeData = intent?.getStringExtra("QR_CODE_DATA") ?: currentQrCodeData
        val qrCodeName = intent?.getStringExtra("QR_CODE_NAME") ?: currentQrCodeName
        val cameraObject = intent?.getStringExtra("CAMERA_OBJECT") ?: currentCameraObject
        val mathOperations = intent?.getStringExtra("MATH_OPERATIONS") ?: currentMathOperations
        val mathDifficulty = intent?.getStringExtra("MATH_DIFFICULTY") ?: currentMathDifficulty
        val volumePercent = intent?.getIntExtra("VOLUME_PERCENT", currentVolumePercent) ?: currentVolumePercent
        val lockVolume = intent?.getBooleanExtra("LOCK_VOLUME", currentLockVolume) ?: currentLockVolume

        isRinging = true
        currentAlarmId = alarmId
        currentChallengeType = challengeType
        currentQrCodeData = qrCodeData
        currentQrCodeName = qrCodeName
        currentCameraObject = cameraObject
        currentSoundUri = soundUriStr
        currentVibrationEnabled = vibrationEnabled
        currentMathOperations = mathOperations
        currentMathDifficulty = mathDifficulty
        currentVolumePercent = volumePercent
        currentLockVolume = lockVolume

        _ringingState.value = AlarmRingingState(
            alarmId = alarmId,
            challengeType = challengeType,
            qrCodeData = qrCodeData,
            qrCodeName = qrCodeName,
            cameraObject = cameraObject,
            soundUri = soundUriStr,
            vibrationEnabled = vibrationEnabled,
            mathOperations = mathOperations,
            mathDifficulty = mathDifficulty,
            volumePercent = volumePercent,
            lockVolume = lockVolume
        )

        val fullScreenIntent = Intent(this, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("IS_WAKE_UP", true)
            putExtra("CHALLENGE_TYPE", challengeType)
            putExtra("ALARM_ID", alarmId)
            putExtra("SOUND_URI", soundUriStr)
            putExtra("VIBRATION_ENABLED", vibrationEnabled)
            putExtra("QR_CODE_DATA", qrCodeData)
            putExtra("QR_CODE_NAME", qrCodeName)
            putExtra("CAMERA_OBJECT", cameraObject)
            putExtra("MATH_OPERATIONS", mathOperations)
            putExtra("MATH_DIFFICULTY", mathDifficulty)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            alarmId.coerceAtLeast(0),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (challengeType == "None") {
            "Wake up! Tap to dismiss alarm."
        } else {
            "Wake up! Challenge: $challengeType"
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MyStrictAlarm")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        // Foreground service is active and holding its own WakeLock; release the receiver WakeLock
        AlarmWakeLock.releaseReceiverWakeLock()

        requestAlarmAudioFocus()
        runCatching {
            volumeGuard?.stop()
            volumeGuard = AlarmVolumeGuard(this).apply { start(volumePercent, lockVolume) }
        }
        playRingtone(soundUriStr)
        if (vibrationEnabled) {
            startVibration()
        } else {
            stopVibration()
        }

        return START_STICKY
    }

    private fun acquireServiceWakeLock() {
        if (serviceWakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            serviceWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, SERVICE_WAKE_LOCK_TAG).apply {
                setReferenceCounted(false)
            }
        }
        if (serviceWakeLock?.isHeld == false) {
            serviceWakeLock?.acquire(SERVICE_WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseServiceWakeLock() {
        runCatching {
            if (serviceWakeLock?.isHeld == true) {
                serviceWakeLock?.release()
            }
        }
    }

    private fun alarmAudioAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    private fun requestAlarmAudioFocus() {
        runCatching {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(alarmAudioAttributes())
                .setWillPauseWhenDucked(false)
                .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request)
        }
    }

    private fun abandonAlarmAudioFocus() {
        runCatching {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        }
    }

    private fun playRingtone(soundUriStr: String) {
        stopPlayback()
        if (soundUriStr == "Silent") return

        val defaultPrefSound = runCatching {
            getSharedPreferences("strict_alarm_prefs", Context.MODE_PRIVATE)
                .getString("default_alarm_sound", "") ?: ""
        }.getOrDefault("")

        if (soundUriStr.isEmpty() && defaultPrefSound == "Silent") return

        val candidateUris = buildList<Uri> {
            if (soundUriStr.isNotEmpty()) {
                runCatching { Uri.parse(soundUriStr) }.getOrNull()?.let(::add)
            } else if (defaultPrefSound.isNotEmpty()) {
                runCatching { Uri.parse(defaultPrefSound) }.getOrNull()?.let(::add)
            }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let(::add)
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let(::add)
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let(::add)
            Settings.System.DEFAULT_ALARM_ALERT_URI?.let(::add)
        }.distinct()

        val attrs = alarmAudioAttributes()
        for (uri in candidateUris) {
            val player = MediaPlayer()
            val started = runCatching {
                player.apply {
                    setAudioAttributes(attrs)
                    setDataSource(this@AlarmService, uri)
                    isLooping = true
                    setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                    prepare()
                    start()
                }
            }.isSuccess

            if (started) {
                mediaPlayer = player
                return
            } else {
                runCatching { player.release() }
            }
        }

        // Last-resort audible alarm fallback if no ringtone URI can be opened
        startToneGeneratorFallback()
    }

    private fun startToneGeneratorFallback() {
        toneFallbackJob?.cancel()
        toneFallbackJob = serviceScope.launch {
            val toneGen = runCatching {
                ToneGenerator(AudioManager.STREAM_ALARM, 100)
            }.getOrNull() ?: return@launch

            try {
                while (isActive && isRinging) {
                    toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600)
                    delay(1000L)
                }
            } finally {
                runCatching { toneGen.release() }
            }
        }
    }

    private fun stopPlayback() {
        toneFallbackJob?.cancel()
        toneFallbackJob = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
            }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }

    private fun startVibration() {
        stopVibration()
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 1000, 1000)
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator?.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(effect, alarmAudioAttributes())
        }
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    override fun onDestroy() {
        isRinging = false
        _ringingState.value = null
        volumeGuard?.stop()
        volumeGuard = null
        stopPlayback()
        stopVibration()
        abandonAlarmAudioFocus()
        serviceScope.cancel()
        AlarmWakeLock.releaseReceiverWakeLock()
        releaseServiceWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
