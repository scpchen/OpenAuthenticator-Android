package com.openauthenticator.android

import android.app.Application
import android.os.SystemClock
import com.openauthenticator.android.data.SettingsStore
import com.openauthenticator.android.data.TokenStore
import com.openauthenticator.android.ui.I18n

class App : Application() {
    lateinit var tokenStore: TokenStore
    lateinit var settings: SettingsStore

    var unlocked: Boolean = false
    var backgroundAt: Long = 0L

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsStore(this)
        val nightMode = when (settings.themeMode) {
            SettingsStore.THEME_DARK -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            SettingsStore.THEME_LIGHT -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(nightMode)
        tokenStore = TokenStore(this)
        I18n.init(this)
        I18n.setLanguage(settings.language, this)
    }

    fun onAppBackgrounded() {
        if (backgroundAt == 0L) {
            backgroundAt = SystemClock.elapsedRealtime()
        }
    }

    fun onAppForegrounded() {
        if (backgroundAt > 0L) {
            val elapsed = SystemClock.elapsedRealtime() - backgroundAt
            if (elapsed > RELOCK_TIMEOUT_MS) {
                unlocked = false
            }
            backgroundAt = 0L
        }
    }

    fun requiresUnlock(): Boolean = settings.appLock && !unlocked

    companion object {
        private const val RELOCK_TIMEOUT_MS = 60_000L

        lateinit var instance: App
            private set
    }
}
