package com.openauthenticator.android.ui

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.openauthenticator.android.data.SettingsStore
import java.util.Locale

/**
 * Runtime text lookup. The translation tables are extracted from the HarmonyOS original
 * (LocaleText.ets) so wording stays consistent across both apps.
 */
object I18n {
    private var traditional: Map<String, String> = emptyMap()
    private var english: Map<String, String> = emptyMap()
    private var currentTag: String = "zh-Hans"

    fun init(context: Context) {
        traditional = loadMap(context, "i18n/zh-Hant.json")
        english = loadMap(context, "i18n/en.json")
    }

    private fun loadMap(context: Context, path: String): Map<String, String> {
        return try {
            val text = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val type = object : TypeToken<Map<String, String>>() {}.type
            Gson().fromJson<Map<String, String>>(text, type) ?: emptyMap()
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun setLanguage(language: String, context: Context?) {
        currentTag = when (SettingsStore.normalizeLanguage(language)) {
            SettingsStore.LANGUAGE_ZH_CN -> "zh-Hans"
            SettingsStore.LANGUAGE_ZH_TW -> "zh-Hant"
            SettingsStore.LANGUAGE_EN_US, SettingsStore.LANGUAGE_EN_GB -> "en-US"
            else -> systemLanguageTag(context)
        }
    }

    fun refreshFromSettings(context: Context) {
        setLanguage(SettingsStore(context).language, context)
    }

    private fun systemLanguageTag(context: Context?): String {
        val locale: Locale = if (context != null) {
            val locales = context.resources.configuration.locales
            if (!locales.isEmpty) locales[0] else Locale.getDefault()
        } else {
            Locale.getDefault()
        }
        val tag = locale.toLanguageTag().lowercase()
        if (tag.contains("hant") || tag.contains("tw") || tag.contains("hk") || tag.contains("mo")) {
            return "zh-Hant"
        }
        if (tag.startsWith("en")) {
            return "en-US"
        }
        return "zh-Hans"
    }

    fun t(text: String): String {
        return when {
            currentTag == "zh-Hant" -> traditional[text] ?: text
            currentTag.startsWith("en") -> english[text] ?: text
            else -> text
        }
    }

    fun isEnglish(): Boolean = currentTag.startsWith("en")

    fun tag(): String = currentTag
}
