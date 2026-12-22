package com.openauthenticator.android.ui

import android.app.KeyguardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import com.openauthenticator.android.App
import com.openauthenticator.android.R
import com.openauthenticator.android.data.SettingsStore

class SettingsActivity : AppCompatActivity() {
    private val app: App get() = application as App
    private val settings: SettingsStore get() = app.settings

    private var pendingLockSwitch: SwitchCompat? = null
    private var suppressLockCallback: Boolean = false

    private val credentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val switch = pendingLockSwitch
            pendingLockSwitch = null
            if (result.resultCode == RESULT_OK) {
                settings.appLock = true
                app.unlocked = true
                suppressLockCallback = true
                switch?.isChecked = true
                suppressLockCallback = false
                Ui.toast(this, I18n.t("应用锁定已开启"))
            } else {
                suppressLockCallback = true
                switch?.isChecked = false
                suppressLockCallback = false
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        I18n.setLanguage(settings.language, this)
        Theme.apply(this)
        Theme.applySystemBars(this)

        val context = this
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.pageBg())
        }
        root.addView(Ui.headerRow(this, I18n.t("设置")))

        val scroll = ScrollView(context).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), Ui.dp(context, 30f))
        }

        // 功能与安全
        column.addView(sectionTitle(I18n.t("功能与安全")))

        val securityCard = card()
        val lockRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 12f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
        }
        lockRow.addView(Ui.text(context, I18n.t("应用锁定"), 15f, Theme.primaryText(), medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val lockSwitch = makeSwitch(settings.appLock) { sw, isChecked ->
            if (suppressLockCallback) return@makeSwitch
            if (isChecked) {
                enableAppLock(sw)
            } else {
                settings.appLock = false
                Ui.toast(this, I18n.t("应用锁定已关闭"))
            }
        }
        lockRow.addView(lockSwitch)
        securityCard.addView(lockRow)
        securityCard.addView(Ui.divider(context, 16f, 0f))
        securityCard.addView(selectRow(I18n.t("语言"), languageLabel(settings.language)) {
            val options = SettingsStore.LANGUAGES
            Ui.showSelectDialog(this, I18n.t("语言"), options, options.indexOf(settings.language).coerceAtLeast(0), { _, value -> languageLabel(value) }) { index ->
                settings.language = options[index]
                I18n.setLanguage(settings.language, this)
                recreate()
            }
        })
        column.addView(securityCard)

        // 外观与主题
        column.addView(sectionTitle(I18n.t("外观与主题")))

        val appearanceCard = card()
        appearanceCard.addView(selectRow(I18n.t("深色模式"), I18n.t(settings.themeMode)) {
            val options = SettingsStore.THEME_MODES
            Ui.showSelectDialog(this, I18n.t("深色模式"), options, options.indexOf(settings.themeMode).coerceAtLeast(0), { _, value -> I18n.t(value) }) { index ->
                settings.themeMode = options[index]
                applyNightMode(settings.themeMode)
                Ui.toast(this, I18n.t("已保存"))
            }
        })
        appearanceCard.addView(Ui.divider(context, 16f, 0f))

        val accentRow = selectRowWithDot(I18n.t("主题色"), I18n.t(settings.themeColor), Theme.accent) {
            val options = SettingsStore.THEME_COLORS
            Ui.showSelectDialog(this, I18n.t("主题色"), options, options.indexOf(settings.themeColor).coerceAtLeast(0), { _, value -> I18n.t(value) }) { index ->
                settings.themeColor = options[index]
                recreate()
            }
        }
        appearanceCard.addView(accentRow)
        appearanceCard.addView(Ui.divider(context, 16f, 0f))

        val nextRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 12f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
        }
        nextRow.addView(Ui.text(context, I18n.t("显示下一组令牌"), 15f, Theme.primaryText(), medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nextRow.addView(makeSwitch(settings.showNextToken) { _, isChecked ->
            settings.showNextToken = isChecked
        })
        appearanceCard.addView(nextRow)
        column.addView(appearanceCard)

        // 关于
        column.addView(sectionTitle(I18n.t("关于")))

        val aboutCard = card()
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (_: Throwable) {
            ""
        }
        aboutCard.addView(valueRow(I18n.t("版本"), version))
        aboutCard.addView(Ui.divider(context, 16f, 0f))
        aboutCard.addView(linkRow(I18n.t("开源地址"), MainActivity.URL_SOURCE))
        aboutCard.addView(Ui.divider(context, 16f, 0f))
        aboutCard.addView(linkRow(I18n.t("用户协议"), MainActivity.URL_AGREEMENT))
        aboutCard.addView(Ui.divider(context, 16f, 0f))
        aboutCard.addView(linkRow(I18n.t("隐私声明"), MainActivity.URL_AGREEMENT))
        column.addView(aboutCard)

        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll)
        setContentView(root)
    }

    private fun enableAppLock(switch: SwitchCompat) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isDeviceSecure) {
            Ui.toast(this, I18n.t("请先在系统设置中设置锁屏密码"))
            suppressLockCallback = true
            switch.isChecked = false
            suppressLockCallback = false
            return
        }
        val intent = keyguard.createConfirmDeviceCredentialIntent(I18n.t("验证身份"), I18n.t("请验证身份以继续"))
        if (intent == null) {
            Ui.toast(this, I18n.t("请先在系统设置中设置锁屏密码"))
            suppressLockCallback = true
            switch.isChecked = false
            suppressLockCallback = false
            return
        }
        pendingLockSwitch = switch
        credentialLauncher.launch(intent)
    }

    private fun applyNightMode(themeMode: String) {
        val mode = when (themeMode) {
            SettingsStore.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            SettingsStore.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun languageLabel(stored: String): String {
        return when (SettingsStore.normalizeLanguage(stored)) {
            SettingsStore.LANGUAGE_SYSTEM -> I18n.t("跟随系统")
            SettingsStore.LANGUAGE_ZH_CN -> "简体中文"
            SettingsStore.LANGUAGE_ZH_TW -> "繁體中文"
            SettingsStore.LANGUAGE_EN_US -> "English (US)"
            SettingsStore.LANGUAGE_EN_GB -> "English (UK)"
            else -> I18n.t("跟随系统")
        }
    }

    private fun sectionTitle(title: String): TextView {
        return Ui.text(this, title, 13f, Theme.secondaryText(), medium = true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(this@SettingsActivity, 22f)
                bottomMargin = Ui.dp(this@SettingsActivity, 10f)
                marginStart = Ui.dp(this@SettingsActivity, 4f)
            }
        }
    }

    private fun card(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(this@SettingsActivity, Theme.cardBg(), 15f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun makeSwitch(checked: Boolean, onToggle: (SwitchCompat, Boolean) -> Unit): SwitchCompat {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf(-android.R.attr.state_checked))
        return SwitchCompat(this).apply {
            isChecked = checked
            thumbTintList = ColorStateList(states, intArrayOf(Theme.cardBg(), Color.WHITE))
            trackTintList = ColorStateList(states, intArrayOf(Theme.accent, Theme.withAlpha(Theme.secondaryText(), 70)))
            setOnCheckedChangeListener { button: CompoundButton, isChecked: Boolean -> onToggle(button as SwitchCompat, isChecked) }
        }
    }

    private fun selectRow(label: String, value: String, onClick: () -> Unit): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 14f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
            background = Ui.ripple(GradientDrawable().apply { setColor(Color.TRANSPARENT) }, Theme.withAlpha(Theme.accent, 26))
            setOnClickListener { onClick() }
        }
        row.addView(Ui.text(context, label, 15f, Theme.primaryText(), medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val valueView = Ui.text(context, value, 14f, Theme.secondaryText())
        valueView.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = Ui.dp(context, 4f)
        }
        row.addView(valueView)
        val chevron = Ui.icon(context, R.drawable.ic_chevron_right, 16f, Theme.secondaryText())
        chevron.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 16f), Ui.dp(context, 16f))
        row.addView(chevron)
        return row
    }

    private fun selectRowWithDot(label: String, value: String, dotColor: Int, onClick: () -> Unit): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 14f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
            background = Ui.ripple(GradientDrawable().apply { setColor(Color.TRANSPARENT) }, Theme.withAlpha(Theme.accent, 26))
            setOnClickListener { onClick() }
        }
        row.addView(Ui.text(context, label, 15f, Theme.primaryText(), medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val dot = View(context).apply { background = Ui.circle(context, dotColor) }
        dot.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 14f), Ui.dp(context, 14f)).apply { marginEnd = Ui.dp(context, 7f) }
        row.addView(dot)
        val valueView = Ui.text(context, value, 14f, Theme.secondaryText())
        valueView.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = Ui.dp(context, 4f)
        }
        row.addView(valueView)
        val chevron = Ui.icon(context, R.drawable.ic_chevron_right, 16f, Theme.secondaryText())
        chevron.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 16f), Ui.dp(context, 16f))
        row.addView(chevron)
        return row
    }

    private fun valueRow(label: String, value: String): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
        }
        row.addView(Ui.text(context, label, 15f, Theme.primaryText(), medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.text(context, value, 14f, Theme.secondaryText()))
        return row
    }

    private fun linkRow(label: String, url: String): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 14f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
            background = Ui.ripple(GradientDrawable().apply { setColor(Color.TRANSPARENT) }, Theme.withAlpha(Theme.accent, 26))
            setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Throwable) {
                    Ui.toast(this@SettingsActivity, I18n.t("没有找到可打开的应用"))
                }
            }
        }
        row.addView(Ui.text(context, label, 15f, Theme.primaryText(), medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val chevron: ImageView = Ui.icon(context, R.drawable.ic_chevron_right, 16f, Theme.secondaryText())
        chevron.layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 16f), Ui.dp(context, 16f))
        row.addView(chevron)
        return row
    }
}
