package com.openauthenticator.android.data

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, THEME_FOLLOW_SYSTEM) ?: THEME_FOLLOW_SYSTEM
        set(value) = prefs.edit().putString(KEY_THEME_MODE, normalizeThemeMode(value)).apply()

    var themeColor: String
        get() = prefs.getString(KEY_THEME_COLOR, DEFAULT_THEME_COLOR) ?: DEFAULT_THEME_COLOR
        set(value) = prefs.edit().putString(KEY_THEME_COLOR, normalizeThemeColor(value)).apply()

    var showNextToken: Boolean
        get() = prefs.getBoolean(KEY_SHOW_NEXT_TOKEN, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_NEXT_TOKEN, value).apply()

    var appLock: Boolean
        get() = prefs.getBoolean(KEY_APP_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_APP_LOCK, value).apply()

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, LANGUAGE_SYSTEM) ?: LANGUAGE_SYSTEM
        set(value) = prefs.edit().putString(KEY_LANGUAGE, normalizeLanguage(value)).apply()

    var issuerLogoColorMode: String
        get() = prefs.getString(KEY_LOGO_COLOR, "纯色") ?: "纯色"
        set(value) = prefs.edit().putString(KEY_LOGO_COLOR, value).apply()

    fun isEnglish(): Boolean {
        val tag = effectiveLanguageTag()
        return tag.startsWith("en")
    }

    fun effectiveLanguageTag(context: Context? = null): String {
        val language = normalizeLanguage(language)
        return when (language) {
            LANGUAGE_ZH_CN -> "zh-Hans"
            LANGUAGE_ZH_TW -> "zh-Hant"
            LANGUAGE_EN_US, LANGUAGE_EN_GB -> "en-US"
            else -> systemLanguageTag(context)
        }
    }

    private fun systemLanguageTag(context: Context?): String {
        val locales: LocaleList? = if (context != null) {
            context.resources.configuration.locales
        } else {
            null
        }
        val locale = if (locales != null && !locales.isEmpty) locales[0] else Locale.getDefault()
        val tag = locale.toLanguageTag().lowercase()
        if (tag.contains("hant") || tag.contains("tw") || tag.contains("hk") || tag.contains("mo")) {
            return "zh-Hant"
        }
        if (tag.startsWith("en")) {
            return "en-US"
        }
        return "zh-Hans"
    }

    companion object {
        const val THEME_FOLLOW_SYSTEM = "跟随系统"
        const val THEME_DARK = "深色"
        const val THEME_LIGHT = "浅色"
        const val DEFAULT_THEME_COLOR = "灰豆沙粉"

        const val LANGUAGE_SYSTEM = "跟随系统"
        const val LANGUAGE_ZH_CN = "简体中文"
        const val LANGUAGE_ZH_TW = "繁体中文"
        const val LANGUAGE_EN_US = "English(US)"
        const val LANGUAGE_EN_GB = "English(UK)"

        val THEME_COLORS = listOf("柠檬黄", "奶油黄", "鼠尾草绿", "雾霾蓝", "灰豆沙粉", "清透炭黑")
        val THEME_MODES = listOf(THEME_FOLLOW_SYSTEM, THEME_DARK, THEME_LIGHT)
        val LANGUAGES = listOf(LANGUAGE_SYSTEM, LANGUAGE_ZH_CN, LANGUAGE_ZH_TW, LANGUAGE_EN_US, LANGUAGE_EN_GB)

        private const val KEY_THEME_MODE = "themeMode"
        private const val KEY_THEME_COLOR = "themeColor"
        private const val KEY_SHOW_NEXT_TOKEN = "showNextToken"
        private const val KEY_APP_LOCK = "appLock"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_LOGO_COLOR = "issuerLogoColorMode"

        fun normalizeThemeMode(value: String): String {
            val trimmed = value.trim()
            return if (THEME_MODES.contains(trimmed)) trimmed else THEME_FOLLOW_SYSTEM
        }

        fun normalizeThemeColor(value: String): String {
            val trimmed = value.trim()
            return if (THEME_COLORS.contains(trimmed)) trimmed else DEFAULT_THEME_COLOR
        }

        fun normalizeLanguage(value: String): String {
            val trimmed = value.trim()
            val normalized = trimmed.lowercase()
            if (trimmed == LANGUAGE_SYSTEM || trimmed == "跟隨系統" || normalized == "follow system" || normalized == "system") {
                return LANGUAGE_SYSTEM
            }
            if (trimmed == LANGUAGE_ZH_CN || trimmed == "簡體中文" || normalized == "simplified chinese" ||
                normalized == "zh-cn" || normalized == "zh-hans" || normalized == "zh"
            ) {
                return LANGUAGE_ZH_CN
            }
            if (trimmed == LANGUAGE_ZH_TW || trimmed == "繁體中文" || normalized == "traditional chinese" ||
                normalized == "zh-tw" || normalized == "zh-hant"
            ) {
                return LANGUAGE_ZH_TW
            }
            if (trimmed == LANGUAGE_EN_US || normalized == "english(us)" || normalized == "en-us") {
                return LANGUAGE_EN_US
            }
            if (trimmed == LANGUAGE_EN_GB || normalized == "english(uk)" || normalized == "en-gb") {
                return LANGUAGE_EN_GB
            }
            return LANGUAGE_SYSTEM
        }

        fun isSystemNight(context: Context): Boolean {
            val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return mode == Configuration.UI_MODE_NIGHT_YES
        }
    }
}
