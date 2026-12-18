package com.kevin.strictalarm

import android.app.Application
import android.content.Context
import android.os.UserManager
import com.kevin.strictalarm.data.AlarmRepository
import com.kevin.strictalarm.data.AppDatabase
import com.kevin.strictalarm.data.UserPreferencesRepository
import com.kevin.strictalarm.service.AlarmScheduler
import com.kevin.strictalarm.ui.theme.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class StrictAlarmApplication : Application() {
    val database by lazy { AppDatabase.getDatabase(this) }
    val repository by lazy { AlarmRepository(database.alarmDao()) }
    val scheduler by lazy { AlarmScheduler(this) }
    val userPreferencesRepository by lazy { UserPreferencesRepository(this) }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile
    private var themeInitialized = false

    override fun onCreate() {
        super.onCreate()
        ensureThemeInitialized()
    }

    fun ensureThemeInitialized() {
        if (themeInitialized) return
        val userManager = getSystemService(Context.USER_SERVICE) as? UserManager
        if (userManager?.isUserUnlocked == false) {
            // Avoid accessing credential-encrypted DataStore during Direct Boot
            return
        }
        themeInitialized = true
        ThemeManager.initialize(userPreferencesRepository, applicationScope)
    }
}
