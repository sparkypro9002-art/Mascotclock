package com.kevin.strictalarm.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kevin.strictalarm.data.AlarmEntity
import com.kevin.strictalarm.data.AlarmRepository
import com.kevin.strictalarm.data.DirectBootAlarmStore
import com.kevin.strictalarm.service.AlarmScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlarmViewModel(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
    private val appContext: Context? = null
) : ViewModel() {
    val allAlarms: StateFlow<List<AlarmEntity>> = repository.allAlarms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun insert(alarm: AlarmEntity) = viewModelScope.launch {
        val id = repository.insert(alarm)
        scheduler.schedule(alarm.copy(id = id.toInt()))
        syncDirectBootCache()
    }

    fun update(alarm: AlarmEntity) = viewModelScope.launch {
        repository.update(alarm)
        scheduler.schedule(alarm)
        syncDirectBootCache()
    }

    fun delete(alarm: AlarmEntity) = viewModelScope.launch {
        repository.delete(alarm)
        scheduler.cancel(alarm)
        syncDirectBootCache()
    }

    private suspend fun syncDirectBootCache() {
        appContext?.let { ctx ->
            val alarms = repository.getAllAlarmsOnce()
            DirectBootAlarmStore.saveAlarms(ctx, alarms)
        }
    }
}

class AlarmViewModelFactory(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
    private val appContext: Context? = null
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AlarmViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AlarmViewModel(repository, scheduler, appContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
