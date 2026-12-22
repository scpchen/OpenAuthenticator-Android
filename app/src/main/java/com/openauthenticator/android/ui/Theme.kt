package com.openauthenticator.android.ui

import android.app.Activity
import android.content.Context
import androidx.core.view.WindowInsetsControllerCompat
import com.openauthenticator.android.data.SettingsStore

/**
 * Color tokens copied from the HarmonyOS original (Index.ets theme helpers).
 */
object Theme {
    var dark: Boolean = false
        private set
    var accent: Int = 0xFFCE96A4.toInt()
        private set
    var themeColorName: String = "灰豆沙粉"
        private set
    var showNextToken: Boolean = false
        private set
    var english: Boolean = false
        private set

    const val LIGHT_PAGE_BG = 0xFFF2F3F5.toInt()
    const val LIGHT_CARD_BG = 0xFFFFFFFF.toInt()
    const val LIGHT_PRIMARY_TEXT = 0xFF1A1A1A.toInt()
    const val LIGHT_SECONDARY_TEXT = 0xFF666666.toInt()
    const val LIGHT_DIVIDER = 0xFFE6E6E6.toInt()
    const val DARK_PAGE_BG = 0xFF000000.toInt()
    const val DARK_CARD_BG = 0xFF191919.toInt()
    const val DARK_PRIMARY_TEXT = 0xFFEEEEEE.toInt()
    const val DARK_SECONDARY_TEXT = 0xFFB8B8B8.toInt()
    const val DARK_DIVIDER = 0xFF444444.toInt()
    const val ERROR_RED = 0xFFD93025.toInt()

    fun apply(context: Context) {
        val settings = SettingsStore(context)
        dark = when (settings.themeMode) {
            SettingsStore.THEME_DARK -> true
            SettingsStore.THEME_LIGHT -> false
            else -> SettingsStore.isSystemNight(context)
        }
        themeColorName = settings.themeColor
        accent = accentFor(themeColorName, dark)
        showNextToken = settings.showNextToken
        english = I18n.isEnglish()
    }

    fun applySystemBars(activity: Activity) {
        val window = activity.window
        window.statusBarColor = pageBg()
        window.navigationBarColor = pageBg()
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    fun accentFor(name: String, isDark: Boolean): Int {
        return when (name) {
            "柠檬黄" -> if (isDark) 0xFFF2CF3A.toInt() else 0xFFE5BA0B.toInt()
            "奶油黄" -> if (isDark) 0xFFE4CA7B.toInt() else 0xFFD6B75D.toInt()
            "鼠尾草绿" -> if (isDark) 0xFF8DBBA5.toInt() else 0xFF72A28B.toInt()
            "雾霾蓝" -> if (isDark) 0xFF8AB4C9.toInt() else 0xFF6F98AE.toInt()
            "灰豆沙粉" -> if (isDark) 0xFFDDAEB9.toInt() else 0xFFCE96A4.toInt()
            "清透炭黑" -> if (isDark) 0xFF73777D.toInt() else 0xFF292C30.toInt()
            else -> if (isDark) 0xFF9AA3AE.toInt() else 0xFFD0D5DD.toInt()
        }
    }

    fun pageBg(): Int = if (dark) DARK_PAGE_BG else LIGHT_PAGE_BG

    fun cardBg(): Int = if (dark) DARK_CARD_BG else LIGHT_CARD_BG

    fun primaryText(): Int = if (dark) DARK_PRIMARY_TEXT else LIGHT_PRIMARY_TEXT

    fun secondaryText(): Int = if (dark) DARK_SECONDARY_TEXT else LIGHT_SECONDARY_TEXT

    fun divider(): Int = if (dark) DARK_DIVIDER else LIGHT_DIVIDER

    fun searchBg(): Int = if (dark) 0xE6303030.toInt() else 0xF7FFFFFF.toInt()

    fun searchBorder(): Int = if (dark) 0x33FFFFFF else 0xFFFFFFFF.toInt()

    fun accentContrast(): Int = if (themeColorName == "清透炭黑") 0xFFFFFFFF.toInt() else 0xFF1A1A1A.toInt()

    fun accentTint(): Int = withAlpha(accent, 51)

    fun accentSoft(): Int = withAlpha(accent, 36)

    fun lowTimeColor(): Int = if (dark) 0xFF444444.toInt() else 0xFFD5D5D5.toInt()

    fun disabledBg(): Int = if (dark) 0xFF3A3A3C.toInt() else 0xFFDADBDD.toInt()

    fun grayCircle(): Int = if (dark) 0xFF2A2A2A.toInt() else 0xFFE9EAEC.toInt()

    fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)
}
