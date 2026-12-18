package com.kevin.strictalarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kevin.strictalarm.service.AlarmService
import com.kevin.strictalarm.ui.StrictAlarmApp
import com.kevin.strictalarm.ui.theme.StrictAlarmTheme

class MainActivity : ComponentActivity() {
    private var launchWakeUpSignal by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        (application as? StrictAlarmApplication)?.ensureThemeInitialized()

        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.navigationBarDividerColor = android.graphics.Color.TRANSPARENT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        val initialWakeUp = isWakeUpIntent(intent)
        launchWakeUpSignal = initialWakeUp
        applyWakeUpWindowFlags(initialWakeUp)

        setContent {
            val ringingState by AlarmService.ringingState.collectAsState()
            val effectiveWakeUp = launchWakeUpSignal || ringingState != null || AlarmService.isRinging

            LaunchedEffect(effectiveWakeUp) {
                applyWakeUpWindowFlags(effectiveWakeUp)
            }

            val challengeType = ringingState?.challengeType
                ?: intent.getStringExtra("CHALLENGE_TYPE")?.takeIf { it != "None" }
                ?: if (AlarmService.isRinging) AlarmService.currentChallengeType else "None"
            val qrCodeData = ringingState?.qrCodeData
                ?: intent.getStringExtra("QR_CODE_DATA")?.takeIf { it.isNotEmpty() }
                ?: if (AlarmService.isRinging) AlarmService.currentQrCodeData else ""
            val qrCodeName = ringingState?.qrCodeName
                ?: intent.getStringExtra("QR_CODE_NAME")?.takeIf { it.isNotEmpty() }
                ?: if (AlarmService.isRinging) AlarmService.currentQrCodeName else ""
            val cameraObject = ringingState?.cameraObject
                ?: intent.getStringExtra("CAMERA_OBJECT")?.takeIf { it.isNotEmpty() }
                ?: if (AlarmService.isRinging) AlarmService.currentCameraObject else ""
            val mathOperations = ringingState?.mathOperations
                ?: intent.getStringExtra("MATH_OPERATIONS")?.takeIf { it.isNotEmpty() }
                ?: if (AlarmService.isRinging) AlarmService.currentMathOperations else ""
            val mathDifficulty = ringingState?.mathDifficulty
                ?: intent.getStringExtra("MATH_DIFFICULTY")?.takeIf { it.isNotEmpty() }
                ?: if (AlarmService.isRinging) AlarmService.currentMathDifficulty else ""

            StrictAlarmTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    StrictAlarmApp(
                        isWakeUp = effectiveWakeUp,
                        challengeType = challengeType,
                        qrCodeData = qrCodeData,
                        qrCodeName = qrCodeName,
                        cameraObject = cameraObject,
                        mathOperations = mathOperations,
                        mathDifficulty = mathDifficulty,
                        onWakeUpDismissed = {
                            launchWakeUpSignal = false
                            intent.removeExtra("IS_WAKE_UP")
                            applyWakeUpWindowFlags(false)
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val isWakeUp = isWakeUpIntent(intent)
        launchWakeUpSignal = isWakeUp
        applyWakeUpWindowFlags(isWakeUp)
    }

    private fun isWakeUpIntent(intent: Intent?): Boolean {
        return intent?.getBooleanExtra("IS_WAKE_UP", false) == true
    }

    private fun applyWakeUpWindowFlags(enable: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(enable)
            setTurnScreenOn(enable)
        } else {
            @Suppress("DEPRECATION")
            if (enable) {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            } else {
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
        if (enable) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (shouldBlockVolumeKey(keyCode)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (shouldBlockVolumeKey(keyCode)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun shouldBlockVolumeKey(keyCode: Int): Boolean {
        return AlarmService.isRinging && AlarmService.currentLockVolume &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE)
    }
}
