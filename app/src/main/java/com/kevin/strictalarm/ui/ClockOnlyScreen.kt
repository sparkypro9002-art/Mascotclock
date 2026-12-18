package com.kevin.strictalarm.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kevin.strictalarm.utils.AlarmUtils

@Composable
fun ClockOnlyScreen(viewModel: AlarmViewModel? = null) {
    val rawAlarms by viewModel?.allAlarms?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) }
    val nextAlarm = remember(rawAlarms) {
        rawAlarms.filter { it.isActive }.minByOrNull { AlarmUtils.getNextTriggerTime(it) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AlarmHealthCheckCard(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 100.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SystemClockCard(nextAlarm = nextAlarm)
        }
    }
}
