package com.kevin.strictalarm.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.kevin.strictalarm.ui.theme.errorContainerDark
import com.kevin.strictalarm.ui.theme.errorDark
import com.kevin.strictalarm.ui.theme.onErrorContainerDark
import com.kevin.strictalarm.ui.theme.onPrimaryDark
import com.kevin.strictalarm.ui.theme.onSurfaceDark
import com.kevin.strictalarm.ui.theme.onSurfaceVariantDark
import com.kevin.strictalarm.ui.theme.outlineVariantDark
import com.kevin.strictalarm.ui.theme.primaryDark

data class AlarmHealthStatus(
    val hasExactAlarm: Boolean,
    val hasBatteryExemption: Boolean,
    val hasNotifications: Boolean,
    val hasFullScreenIntent: Boolean
) {
    val isHealthy: Boolean
        get() = hasExactAlarm && hasBatteryExemption && hasNotifications && hasFullScreenIntent
}

fun checkAlarmHealth(context: Context): AlarmHealthStatus {
    val hasExactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    } else {
        true
    }

    val hasBatteryExemption = context.getSystemService(PowerManager::class.java)
        ?.isIgnoringBatteryOptimizations(context.packageName) == true

    val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    val hasFullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true
    } else {
        true
    }

    return AlarmHealthStatus(
        hasExactAlarm = hasExactAlarm,
        hasBatteryExemption = hasBatteryExemption,
        hasNotifications = hasNotifications,
        hasFullScreenIntent = hasFullScreenIntent
    )
}

@Composable
fun AlarmHealthCheckCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var health by remember { mutableStateOf(checkAlarmHealth(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                health = checkAlarmHealth(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (health.isHealthy) return

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = errorContainerDark.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = errorDark,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Alarm Health Check",
                        color = onErrorContainerDark,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Fix missing permissions so alarms always ring reliably",
                        color = onErrorContainerDark.copy(alpha = 0.85f),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val missingItems = buildList<HealthIssueItem> {
                if (!health.hasExactAlarm) {
                    add(
                        HealthIssueItem(
                            icon = Icons.Outlined.Alarm,
                            title = "Exact Alarm Permission",
                            subtitle = "Required so alarms fire on the exact second",
                            buttonLabel = "Fix",
                            onFix = { openExactAlarmSettings(context) }
                        )
                    )
                }
                if (!health.hasBatteryExemption) {
                    add(
                        HealthIssueItem(
                            icon = Icons.Outlined.BatteryAlert,
                            title = "Battery Optimization",
                            subtitle = "Allow unrestricted background execution",
                            buttonLabel = "Fix",
                            onFix = { openBatteryOptimizationSettings(context) }
                        )
                    )
                }
                if (!health.hasNotifications) {
                    add(
                        HealthIssueItem(
                            icon = Icons.Outlined.NotificationsOff,
                            title = "Notification Permission",
                            subtitle = "Needed for alarm alerts and foreground service",
                            buttonLabel = "Fix",
                            onFix = { openNotificationSettings(context) }
                        )
                    )
                }
                if (!health.hasFullScreenIntent) {
                    add(
                        HealthIssueItem(
                            icon = Icons.Outlined.Fullscreen,
                            title = "Full-Screen Alerts",
                            subtitle = "Needed to wake the screen over the lock screen",
                            buttonLabel = "Fix",
                            onFix = { openFullScreenIntentSettings(context) }
                        )
                    )
                }
            }

            missingItems.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        color = outlineVariantDark.copy(alpha = 0.35f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = onSurfaceDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = item.title,
                                color = onSurfaceDark,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = item.subtitle,
                                color = onSurfaceVariantDark,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = item.onFix,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryDark,
                            contentColor = onPrimaryDark
                        )
                    ) {
                        Text(item.buttonLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private data class HealthIssueItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val buttonLabel: String,
    val onFix: () -> Unit
)

private fun openExactAlarmSettings(context: Context) {
    val pkgUri = Uri.parse("package:${context.packageName}")
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply { data = pkgUri })
            add(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
        }
        add(appDetailsIntent(context))
    }
    launchFirstResolvable(context, candidates)
}

private fun openBatteryOptimizationSettings(context: Context) {
    val pkgUri = Uri.parse("package:${context.packageName}")
    val candidates = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply { data = pkgUri },
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        appDetailsIntent(context)
    )
    launchFirstResolvable(context, candidates)
}

private fun openNotificationSettings(context: Context) {
    val candidates = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        },
        appDetailsIntent(context)
    )
    launchFirstResolvable(context, candidates)
}

private fun openFullScreenIntentSettings(context: Context) {
    val pkgUri = Uri.parse("package:${context.packageName}")
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            add(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply { data = pkgUri })
        }
        add(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        })
        add(appDetailsIntent(context))
    }
    launchFirstResolvable(context, candidates)
}

private fun appDetailsIntent(context: Context): Intent {
    return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
}

private fun launchFirstResolvable(context: Context, intents: List<Intent>) {
    for (intent in intents) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) {
            return
        }
    }
}
