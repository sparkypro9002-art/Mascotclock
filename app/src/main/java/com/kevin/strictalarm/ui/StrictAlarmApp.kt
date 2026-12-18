package com.kevin.strictalarm.ui

import android.content.Intent
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kevin.strictalarm.StrictAlarmApplication
import com.kevin.strictalarm.data.AlarmRepository
import com.kevin.strictalarm.data.AppDatabase
import com.kevin.strictalarm.data.DirectBootAlarmStore
import com.kevin.strictalarm.data.SnoozePayload
import com.kevin.strictalarm.service.AlarmScheduler
import com.kevin.strictalarm.service.AlarmService
import com.kevin.strictalarm.ui.theme.*
import com.kevin.strictalarm.utils.AlarmUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun StrictAlarmApp(
    isWakeUp: Boolean = false,
    challengeType: String = "None",
    qrCodeData: String = "",
    qrCodeName: String = "",
    cameraObject: String = "",
    mathOperations: String = "",
    mathDifficulty: String = "",
    onWakeUpDismissed: () -> Unit = {}
) {
    val context = LocalContext.current
    val hasAllPermissions = remember {
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val hasCam = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() == true
        } else {
            true
        }
        hasNotif && hasCam && hasExact
    }

    val settingsScrollState = androidx.compose.foundation.rememberScrollState()
    var currentScreen by remember { mutableStateOf(if (isWakeUp) "WakeUp" else if (!hasAllPermissions) "Permissions" else "Clock") }
    var selectedAlarm by remember { mutableStateOf<com.kevin.strictalarm.data.AlarmEntity?>(null) }

    var activeChallengeType by remember { mutableStateOf(challengeType) }
    var activeQrCodeData by remember { mutableStateOf(qrCodeData) }
    var activeQrCodeName by remember { mutableStateOf(qrCodeName) }
    var activeCameraObject by remember { mutableStateOf(cameraObject) }
    var activeMathOperations by remember { mutableStateOf(mathOperations) }
    var activeMathDifficulty by remember { mutableStateOf(mathDifficulty) }
    var activeSoundUri by remember { mutableStateOf("") }
    var activeVibrationEnabled by remember { mutableStateOf(true) }
    var activeVolumePercent by remember { mutableIntStateOf(85) }
    var activeLockVolume by remember { mutableStateOf(true) }

    val ringingState by AlarmService.ringingState.collectAsState()
    LaunchedEffect(isWakeUp, ringingState) {
        val state = ringingState
        if (state != null) {
            currentScreen = "WakeUp"
            activeChallengeType = state.challengeType
            activeQrCodeData = state.qrCodeData
            activeQrCodeName = state.qrCodeName
            activeCameraObject = state.cameraObject
            activeMathOperations = state.mathOperations
            activeMathDifficulty = state.mathDifficulty
            activeSoundUri = state.soundUri
            activeVibrationEnabled = state.vibrationEnabled
            activeVolumePercent = state.volumePercent
            activeLockVolume = state.lockVolume
        } else if (isWakeUp) {
            currentScreen = "WakeUp"
            activeChallengeType = challengeType
            activeQrCodeData = qrCodeData
            activeQrCodeName = qrCodeName
            activeCameraObject = cameraObject
            activeMathOperations = mathOperations
            activeMathDifficulty = mathDifficulty
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (AlarmService.isRinging) {
                    currentScreen = "WakeUp"
                    activeChallengeType = AlarmService.currentChallengeType
                    activeQrCodeData = AlarmService.currentQrCodeData
                    activeQrCodeName = AlarmService.currentQrCodeName
                    activeCameraObject = AlarmService.currentCameraObject
                    activeMathOperations = AlarmService.currentMathOperations
                    activeMathDifficulty = AlarmService.currentMathDifficulty
                    activeSoundUri = AlarmService.currentSoundUri
                    activeVibrationEnabled = AlarmService.currentVibrationEnabled
                    activeVolumePercent = AlarmService.currentVolumePercent
                    activeLockVolume = AlarmService.currentLockVolume
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val prefs = context.getSharedPreferences("strict_alarm_prefs", android.content.Context.MODE_PRIVATE)
    val predictiveBackEnabled = prefs.getBoolean("predictive_back_enabled", true)
    val isRootScreen = currentScreen == "Dashboard" || currentScreen == "Alarms" || currentScreen == "Clock" || currentScreen == "Stopwatch" || currentScreen == "Timer" || currentScreen == "Settings"

    if (isRootScreen && !predictiveBackEnabled) {
        val activity = context as? android.app.Activity
        androidx.activity.compose.BackHandler(enabled = true) {
            activity?.finish()
        }
    }

    val app = context.applicationContext as StrictAlarmApplication
    val alarmViewModel: AlarmViewModel = viewModel(
        factory = AlarmViewModelFactory(app.repository, app.scheduler, app)
    )

    val density = LocalDensity.current
    var bottomNavOffset by remember { mutableStateOf(0f) }
    val maxBottomNavOffset = with(density) { 120.dp.toPx() }

    LaunchedEffect(currentScreen) {
        if (currentScreen != "Settings") {
            bottomNavOffset = 0f
        }
    }

    val nestedScrollConnection = remember(currentScreen) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (currentScreen == "Settings") {
                    val delta = available.y
                    val newOffset = bottomNavOffset - delta
                    bottomNavOffset = newOffset.coerceIn(0f, maxBottomNavOffset)
                }
                return Offset.Zero
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp
        val availableWidth = maxWidth
        val showNavigation = currentScreen != "Setup" && currentScreen != "WakeUp" && currentScreen != "Permissions"

        Row(modifier = Modifier.fillMaxSize()) {
            if (isTablet && showNavigation) {
                MainNavigationRail(currentScreen = currentScreen, onNavigate = { currentScreen = it })
            }

            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                containerColor = backgroundDark
            ) { innerPadding ->
                val horizontalMargin = if (isTablet) availableWidth * 0.1f else 0.dp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = horizontalMargin)
                        .nestedScroll(nestedScrollConnection)
                ) {
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            (scaleIn(
                                initialScale = 0.9f,
                                animationSpec = tween(150)
                            ) + fadeIn(animationSpec = tween(150))) togetherWith (scaleOut(
                                targetScale = 0.9f,
                                animationSpec = tween(150)
                            ) + fadeOut(animationSpec = tween(150)))
                        },
                        label = "ScreenTransition"
                    ) { targetScreen ->
                        when (targetScreen) {
                            "Permissions" -> PermissionsScreen(onComplete = { currentScreen = "Clock" })
                            "Clock" -> ClockOnlyScreen(viewModel = alarmViewModel)
                            "Alarms" -> ClockDashboard(
                                viewModel = alarmViewModel,
                                onNavigateToSetup = {
                                    selectedAlarm = null
                                    currentScreen = "Setup"
                                },
                                onEditAlarm = { alarm ->
                                    selectedAlarm = alarm
                                    currentScreen = "Setup"
                                }
                            )
                            "Setup" -> SetupAlarmScreen(
                                viewModel = alarmViewModel,
                                alarm = selectedAlarm,
                                onBack = { currentScreen = "Alarms" }
                            )
                            "WakeUp" -> {
                                val activity = context as android.app.Activity
                                val soundUri = if (activeSoundUri.isNotEmpty()) activeSoundUri else activity.intent.getStringExtra("SOUND_URI") ?: ""
                                val vibrationEnabled = if (AlarmService.isRinging) activeVibrationEnabled else activity.intent.getBooleanExtra("VIBRATION_ENABLED", true)

                                WakeUpScreen(
                                    challengeType = activeChallengeType,
                                    qrCodeData = activeQrCodeData,
                                    qrCodeName = activeQrCodeName,
                                    cameraObject = activeCameraObject,
                                    mathOperations = activeMathOperations,
                                    mathDifficulty = activeMathDifficulty,
                                    onStopAlarm = {
                                        val launchedFromWakeUp = activity.intent.getBooleanExtra("IS_WAKE_UP", false)
                                        onWakeUpDismissed()
                                        context.stopService(Intent(context, AlarmService::class.java))
                                        DirectBootAlarmStore.clearPendingSnooze(context)

                                        val activeAlarmId = if (AlarmService.isRinging) {
                                            AlarmService.currentAlarmId
                                        } else {
                                            activity.intent.getIntExtra("ALARM_ID", -1)
                                        }

                                        if (activeAlarmId != -1) {
                                            val appCtx = context.applicationContext
                                            CoroutineScope(Dispatchers.IO).launch {
                                                val repo = AlarmRepository(AppDatabase.getDatabase(appCtx).alarmDao())
                                                val scheduler = AlarmScheduler(appCtx)
                                                val alarm = repo.getAlarmById(activeAlarmId)
                                                if (alarm != null) {
                                                    if (alarm.daysOfWeek == "Never") {
                                                        val alarmPrefs = appCtx.getSharedPreferences("strict_alarm_prefs", android.content.Context.MODE_PRIVATE)
                                                        if (alarmPrefs.getBoolean("auto_delete_one_time", false)) {
                                                            repo.delete(alarm)
                                                        } else {
                                                            repo.update(alarm.copy(isActive = false))
                                                        }
                                                        scheduler.cancel(alarm)
                                                    } else if (alarm.isActive) {
                                                        scheduler.schedule(alarm)
                                                    }
                                                }
                                                DirectBootAlarmStore.saveAlarms(appCtx, repo.getAllAlarmsOnce())
                                            }
                                        }

                                        val streakPrefs = context.getSharedPreferences("strict_alarm_prefs", android.content.Context.MODE_PRIVATE)
                                        val currentStreak = streakPrefs.getInt("wake_up_streak", 0)
                                        val lastDate = streakPrefs.getString("last_streak_date", "")
                                        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

                                        if (lastDate != today) {
                                            val calendar = Calendar.getInstance()
                                            calendar.add(Calendar.DAY_OF_YEAR, -1)
                                            val yesterday = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.time)

                                            val newStreak = if (lastDate == yesterday) currentStreak + 1 else 1
                                            val historySet = streakPrefs.getStringSet("wake_up_history", setOf())?.toMutableSet() ?: mutableSetOf()
                                            val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                                            historySet.add(nowStr)

                                            streakPrefs.edit()
                                                .putInt("wake_up_streak", newStreak)
                                                .putString("last_streak_date", today)
                                                .putStringSet("wake_up_history", historySet)
                                                .apply()
                                        }

                                        if (launchedFromWakeUp) {
                                            activity.finish()
                                        } else {
                                            currentScreen = "Alarms"
                                        }
                                    },
                                    onSnoozeAlarm = {
                                        val launchedFromWakeUp = activity.intent.getBooleanExtra("IS_WAKE_UP", false)
                                        onWakeUpDismissed()
                                        context.stopService(Intent(context, AlarmService::class.java))

                                        val alarmId = if (AlarmService.isRinging) {
                                            AlarmService.currentAlarmId
                                        } else {
                                            activity.intent.getIntExtra("ALARM_ID", -1)
                                        }
                                        val triggerTime = AlarmUtils.getSnoozeTriggerTime()
                                        val payload = SnoozePayload(
                                            alarmId = alarmId,
                                            triggerTimeMillis = triggerTime,
                                            challengeType = activeChallengeType,
                                            soundUri = soundUri,
                                            vibrationEnabled = vibrationEnabled,
                                            qrCodeData = activeQrCodeData,
                                            qrCodeName = activeQrCodeName,
                                            cameraObject = activeCameraObject,
                                            mathOperations = activeMathOperations,
                                            mathDifficulty = activeMathDifficulty,
                                            volumePercent = activeVolumePercent,
                                            lockVolumeWhileRinging = activeLockVolume
                                        )
                                        AlarmScheduler(context).scheduleSnooze(payload, triggerTime)

                                        if (launchedFromWakeUp) {
                                            activity.finish()
                                        } else {
                                            currentScreen = "Alarms"
                                        }
                                    }
                                )
                            }
                            "Timer" -> TimerScreen()
                            "Settings" -> SettingsScreen(
                                onNavigateToWakeUpStreak = { currentScreen = "WakeUpStreak" },
                                onNavigateToAlarmPreference = { currentScreen = "AlarmPreference" },
                                onNavigateToColorScheme = { currentScreen = "ColorScheme" },
                                onNavigateToThemeMode = { currentScreen = "ThemeMode" },
                                onNavigateToQrManagement = { currentScreen = "QrManagement" },
                                onNavigateToZenMode = { currentScreen = "ZenMode" },
                                onNavigateToCustomisation = { currentScreen = "Customisation" },
                                onNavigateToMathSettings = { currentScreen = "MathSettings" },
                                onNavigateToPuzzles = { currentScreen = "PuzzleSettings" },
                                onNavigateToFlashbang = { currentScreen = "FlashbangSettings" },
                                onNavigateToAiReadiness = { currentScreen = "AiReadiness" },
                                onNavigateToAbout = { currentScreen = "About" },
                                onNavigateToAppIcons = { currentScreen = "AppIcons" },
                                onNavigateToClockFormat = { currentScreen = "ClockFormat" },
                                scrollState = settingsScrollState
                            )
                            "AppIcons" -> AppIconsScreen(onBack = { currentScreen = "Settings" })
                            "AlarmPreference" -> AlarmPreferenceScreen(onBack = { currentScreen = "Settings" })
                            "WakeUpStreak" -> WakeUpStreakScreen(onBack = { currentScreen = "Settings" })
                            "MathSettings" -> MathSettingsScreen(onBack = { currentScreen = "Settings" })
                            "PuzzleSettings" -> PuzzleSettingsScreen(onBack = { currentScreen = "Settings" })
                            "FlashbangSettings" -> FlashbangSettingsScreen(onBack = { currentScreen = "Settings" })
                            "ColorScheme" -> ColorSchemeScreen(onBack = { currentScreen = "Settings" })
                            "ThemeMode" -> ThemeModeScreen(onBack = { currentScreen = "Settings" })
                            "QrManagement" -> QrManagementScreen(onBack = { currentScreen = "Settings" })
                            "ZenMode" -> ZenModeScreen(onBack = { currentScreen = "Settings" })
                            "Customisation" -> CustomisationScreen(onBack = { currentScreen = "Settings" })
                            "AiReadiness" -> AiReadinessScreen(onBack = { currentScreen = "Settings" })
                            "About" -> AboutScreen(onBack = { currentScreen = "Settings" })
                            "ClockFormat" -> ClockFormatScreen(onBack = { currentScreen = "Settings" })
                            else -> ClockDashboard(onNavigateToSetup = { currentScreen = "Setup" })
                        }
                    }
                    if (!isTablet && showNavigation) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            val animatedOffset by animateFloatAsState(
                                targetValue = bottomNavOffset,
                                label = "navOffset",
                                animationSpec = tween(durationMillis = 150)
                            )
                            Box(modifier = Modifier.offset { IntOffset(0, animatedOffset.toInt()) }) {
                                MainNavigationBar(currentScreen = currentScreen, onNavigate = { currentScreen = it })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MainNavigationBar(currentScreen: String, onNavigate: (String) -> Unit) {
    val destinations = listOf("Clock", "Alarms", "Timer", "Settings")
    val selectedIndex = destinations.indexOf(currentScreen).takeIf { it >= 0 } ?: 0

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(bottom = 16.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val buttonBounds = remember { mutableStateMapOf<Int, Rect>() }
        val targetRect = buttonBounds[selectedIndex]
        val button0Rect = buttonBounds[0]
        val pillRelativeX = (targetRect?.left ?: 0f) - (button0Rect?.left ?: 0f)

        val pillAnimatedX by animateFloatAsState(
            targetValue = pillRelativeX,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow,
            ),
            label = "pillX",
        )
        val pillAnimatedWidth by animateFloatAsState(
            targetValue = targetRect?.width ?: 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow,
            ),
            label = "pillWidth",
        )
        val pillColor = MaterialTheme.colorScheme.primary

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .padding(8.dp)
                    .height(56.dp)
                    .drawBehind {
                        if (pillAnimatedWidth > 0f) {
                            drawRoundRect(
                                color = pillColor,
                                topLeft = Offset(pillAnimatedX, 0f),
                                size = Size(pillAnimatedWidth, size.height),
                                cornerRadius = CornerRadius(size.height / 2f),
                            )
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEachIndexed { index, destination ->
                    val selected = currentScreen == destination

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onNavigate(destination) }
                            )
                            .onGloballyPositioned { coords ->
                                buttonBounds[index] = coords.boundsInParent()
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val icon = when (destination) {
                                "Clock" -> if (selected) Icons.Filled.Schedule else Icons.Outlined.Schedule
                                "Alarms" -> if (selected) Icons.Filled.Alarm else Icons.Outlined.Alarm
                                "Timer" -> if (selected) Icons.Filled.Timer else Icons.Outlined.Timer
                                "Settings" -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                                else -> Icons.Filled.Schedule
                            }

                            val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer

                            Icon(
                                imageVector = icon,
                                contentDescription = destination,
                                modifier = Modifier.size(24.dp),
                                tint = contentColor
                            )

                            AnimatedVisibility(
                                visible = selected,
                                enter = expandHorizontally(
                                    animationSpec = tween(300, easing = LinearOutSlowInEasing)
                                ),
                                exit = shrinkHorizontally(
                                    animationSpec = tween(300, easing = FastOutLinearInEasing)
                                ),
                            ) {
                                Text(
                                    text = destination,
                                    modifier = Modifier.padding(start = 8.dp),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = contentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MainNavigationRail(currentScreen: String, onNavigate: (String) -> Unit) {
    NavigationRail(
        containerColor = surfaceContainerLowDark
    ) {
        Spacer(modifier = Modifier.weight(1f))
        NavigationRailItem(
            selected = currentScreen == "Clock",
            onClick = { onNavigate("Clock") },
            icon = {
                val rotation by animateFloatAsState(
                    targetValue = if (currentScreen == "Clock") 180f else 0f,
                    animationSpec = tween(300),
                    label = "ClockRotation"
                )
                Crossfade(targetState = currentScreen == "Clock", label = "ClockIcon") { isSelected ->
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.Schedule else Icons.Outlined.Schedule,
                        contentDescription = "Clock",
                        modifier = Modifier.graphicsLayer(rotationZ = rotation)
                    )
                }
            },
            label = { Text("Clock") },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = onPrimaryContainerDark,
                selectedTextColor = onSurfaceDark,
                indicatorColor = primaryContainerDark,
                unselectedIconColor = onSurfaceVariantDark,
                unselectedTextColor = onSurfaceVariantDark
            )
        )
        NavigationRailItem(
            selected = currentScreen == "Alarms",
            onClick = { onNavigate("Alarms") },
            icon = {
                Crossfade(targetState = currentScreen == "Alarms", label = "AlarmsIcon") { isSelected ->
                    Icon(if (isSelected) Icons.Filled.Alarm else Icons.Outlined.Alarm, contentDescription = "Alarms")
                }
            },
            label = { Text("Alarms") },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = onPrimaryContainerDark,
                selectedTextColor = onSurfaceDark,
                indicatorColor = primaryContainerDark,
                unselectedIconColor = onSurfaceVariantDark,
                unselectedTextColor = onSurfaceVariantDark
            )
        )
        NavigationRailItem(
            selected = currentScreen == "Timer",
            onClick = { onNavigate("Timer") },
            icon = {
                Crossfade(targetState = currentScreen == "Timer", label = "TimerIcon") { isSelected ->
                    Icon(if (isSelected) Icons.Filled.Timer else Icons.Outlined.Timer, contentDescription = "Timer")
                }
            },
            label = { Text("Timer") },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = onPrimaryContainerDark,
                selectedTextColor = onSurfaceDark,
                indicatorColor = primaryContainerDark,
                unselectedIconColor = onSurfaceVariantDark,
                unselectedTextColor = onSurfaceVariantDark
            )
        )
        NavigationRailItem(
            selected = currentScreen == "Settings",
            onClick = { onNavigate("Settings") },
            icon = {
                val rotation by animateFloatAsState(
                    targetValue = if (currentScreen == "Settings") 180f else 0f,
                    animationSpec = tween(300),
                    label = "SettingsRotation"
                )
                Crossfade(targetState = currentScreen == "Settings", label = "SettingsIcon") { isSelected ->
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        modifier = Modifier.graphicsLayer(rotationZ = rotation)
                    )
                }
            },
            label = { Text("Settings") },
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = onPrimaryContainerDark,
                selectedTextColor = onSurfaceDark,
                indicatorColor = primaryContainerDark,
                unselectedIconColor = onSurfaceVariantDark,
                unselectedTextColor = onSurfaceVariantDark
            )
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}
