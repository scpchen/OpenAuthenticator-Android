package com.openauthenticator.android.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.openauthenticator.android.App
import com.openauthenticator.android.R
import com.openauthenticator.android.crypto.Totp
import com.openauthenticator.android.data.ImportExport
import com.openauthenticator.android.model.TokenRecord

class AddTokenActivity : AppCompatActivity() {
    private val app: App get() = application as App

    private var editingId: String? = null
    private var existing: TokenRecord? = null

    private var tokenType: String = "TOTP"
    private var algorithm: String = "SHA1"
    private var digits: Int = 6
    private var period: Int = 30
    private var counter: Long = 0L

    private lateinit var nameEdit: EditText
    private lateinit var remarkEdit: EditText
    private lateinit var secretEdit: EditText
    private lateinit var counterEdit: EditText
    private var secretVisible: Boolean = false
    private lateinit var secretToggle: ImageView
    private lateinit var logoLetter: TextView

    private lateinit var typeValue: TextView
    private lateinit var algorithmValue: TextView
    private lateinit var algorithmChevron: ImageView
    private lateinit var digitsValue: TextView
    private lateinit var periodValue: TextView
    private lateinit var counterRow: LinearLayout
    private lateinit var errorText: TextView
    private lateinit var confirmButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        I18n.setLanguage(app.settings.language, this)
        Theme.apply(this)
        Theme.applySystemBars(this)

        editingId = intent.getStringExtra(EXTRA_TOKEN_ID)
        if (editingId != null) {
            existing = app.tokenStore.load().firstOrNull { it.id == editingId }
        }
        val current = existing
        if (current != null) {
            tokenType = current.normalizedType()
            algorithm = current.effectiveAlgorithm()
            digits = current.effectiveDigits()
            period = current.effectivePeriod()
            counter = current.counter
        }
        buildUi()
        if (current != null) {
            nameEdit.setText(current.name)
            remarkEdit.setText(current.remark)
            secretEdit.setText(current.secret)
            counterEdit.setText(current.counter.toString())
        }
        updateLogoLetter()
        updateDynamicRows()
        updateSaveState()
    }

    private fun buildUi() {
        val context = this
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Theme.pageBg())
        }
        root.addView(Ui.headerRow(this, if (existing != null) I18n.t("编辑令牌") else I18n.t("新增令牌")))

        val scroll = ScrollView(context).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 8f), Ui.dp(context, 20f), Ui.dp(context, 24f))
        }

        val logoWrap = FrameLayout(context).apply {
            background = Ui.circle(context, Theme.accentTint(), Theme.accent, 1.5f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 108f), Ui.dp(context, 108f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = Ui.dp(context, 10f)
            }
        }
        logoLetter = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 44f)
            setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD))
        }
        logoWrap.addView(logoLetter, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        column.addView(logoWrap)
        val logoHint = Ui.text(context, I18n.t("图标根据名称自动生成"), 12f, Theme.secondaryText()).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = Ui.dp(context, 10f)
            }
        }
        column.addView(logoHint)

        val basicCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(context, Theme.cardBg(), 15f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(context, 18f)
            }
        }
        nameEdit = Ui.editText(context, I18n.t("请输入名称"), InputType.TYPE_CLASS_TEXT)
        remarkEdit = Ui.editText(context, I18n.t("请输入发行方"), InputType.TYPE_CLASS_TEXT)
        secretEdit = Ui.editText(context, I18n.t("仅支持 Base32 密钥"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        secretEdit.setTypeface(android.graphics.Typeface.create("monospace", android.graphics.Typeface.NORMAL))
        basicCard.addView(inputRow(I18n.t("名称"), nameEdit))
        basicCard.addView(Ui.divider(context, 16f, 0f))
        basicCard.addView(inputRow(I18n.t("发行方"), remarkEdit))
        basicCard.addView(Ui.divider(context, 16f, 0f))
        basicCard.addView(secretRow())
        column.addView(basicCard)

        val detailCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(context, Theme.cardBg(), 15f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(context, 10f)
            }
        }
        typeValue = Ui.text(context, tokenType, 14f, Theme.primaryText(), medium = true)
        detailCard.addView(selectRow(I18n.t("类型"), typeValue, true) {
            Ui.showSelectDialog(this, I18n.t("类型"), listOf("TOTP", "Steam", "HOTP"), listOf("TOTP", "Steam", "HOTP").indexOf(tokenType)) { index ->
                applyTypeDefaults(listOf("TOTP", "Steam", "HOTP")[index])
                updateDynamicRows()
                updateSaveState()
            }
        })
        detailCard.addView(Ui.divider(context, 16f, 0f))

        algorithmValue = Ui.text(context, algorithm, 14f, Theme.primaryText(), medium = true)
        algorithmChevron = chevronView()
        detailCard.addView(selectRowWithChevron(I18n.t("算法"), algorithmValue, algorithmChevron) {
            if (tokenType != "TOTP") return@selectRowWithChevron
            val options = Totp.SUPPORTED_ALGORITHMS
            Ui.showSelectDialog(this, I18n.t("算法"), options, options.indexOf(algorithm)) { index ->
                algorithm = options[index]
                updateDynamicRows()
            }
        })
        detailCard.addView(Ui.divider(context, 16f, 0f))

        digitsValue = Ui.text(context, "", 14f, Theme.primaryText(), medium = true)
        detailCard.addView(selectRow(I18n.t("令牌长度"), digitsValue, true) {
            if (tokenType == "Steam") return@selectRow
            val options = if (tokenType == "HOTP") listOf(6, 8) else listOf(4, 6, 8)
            val labels = options.map { I18n.t("${it}位") }
            Ui.showSelectDialog(this, I18n.t("令牌长度"), labels, options.indexOf(digits).coerceAtLeast(0)) { index ->
                digits = options[index]
                updateDynamicRows()
            }
        })
        detailCard.addView(Ui.divider(context, 16f, 0f))

        periodValue = Ui.text(context, "", 14f, Theme.primaryText(), medium = true)
        detailCard.addView(selectRow(I18n.t("刷新时间"), periodValue, true) {
            if (tokenType != "TOTP") return@selectRow
            val options = listOf(30, 60)
            val labels = options.map { I18n.t("${it}秒") }
            Ui.showSelectDialog(this, I18n.t("刷新时间"), labels, options.indexOf(period).coerceAtLeast(0)) { index ->
                period = options[index]
                updateDynamicRows()
            }
        })

        counterRow = buildCounterRow()
        detailCard.addView(Ui.divider(context, 16f, 0f))
        detailCard.addView(counterRow)
        column.addView(detailCard)

        errorText = Ui.text(context, "", 14f, Theme.ERROR_RED).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Ui.dp(context, 14f)
            }
            visibility = View.GONE
        }
        column.addView(errorText)

        confirmButton = Ui.primaryButton(context, I18n.t("确认"), false) { saveToken() }
        confirmButton.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 46f)).apply {
            topMargin = Ui.dp(context, 18f)
        }
        column.addView(confirmButton)

        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll)
        setContentView(root)

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                updateLogoLetter()
                updateSaveState()
            }
        }
        nameEdit.addTextChangedListener(watcher)
        remarkEdit.addTextChangedListener(watcher)
        secretEdit.addTextChangedListener(watcher)
        counterEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                counter = s?.toString()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            }
        })
    }

    private fun inputRow(label: String, edit: EditText): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
        }
        val labelView = Ui.text(context, label, 14f, Theme.secondaryText())
        row.addView(labelView, LinearLayout.LayoutParams(Ui.dp(context, 86f), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(edit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun secretRow(): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 12f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
        }
        row.addView(Ui.text(context, I18n.t("密钥"), 14f, Theme.secondaryText()), LinearLayout.LayoutParams(Ui.dp(context, 86f), ViewGroup.LayoutParams.WRAP_CONTENT))
        secretEdit.transformationMethod = PasswordTransformationMethod.getInstance()
        row.addView(secretEdit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        secretToggle = Ui.icon(context, R.drawable.ic_eye_off, 20f, Theme.secondaryText()).apply {
            setOnClickListener {
                secretVisible = !secretVisible
                secretEdit.transformationMethod = if (secretVisible) null else PasswordTransformationMethod.getInstance()
                setImageResource(if (secretVisible) R.drawable.ic_eye else R.drawable.ic_eye_off)
            }
            layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 20f), Ui.dp(context, 20f)).apply {
                marginStart = Ui.dp(context, 10f)
            }
        }
        row.addView(secretToggle)
        return row
    }

    private fun chevronView(): ImageView {
        return Ui.icon(this, R.drawable.ic_chevron_right, 16f, Theme.secondaryText()).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@AddTokenActivity, 16f), Ui.dp(this@AddTokenActivity, 16f)).apply {
                marginStart = Ui.dp(this@AddTokenActivity, 6f)
            }
        }
    }

    private fun selectRow(label: String, valueView: TextView, enabled: Boolean, onClick: () -> Unit): LinearLayout {
        val chevron = chevronView()
        val row = selectRowWithChevron(label, valueView, chevron, onClick)
        chevron.visibility = if (enabled) View.VISIBLE else View.INVISIBLE
        row.isEnabled = enabled
        row.alpha = if (enabled) 1f else 0.5f
        return row
    }

    private fun selectRowWithChevron(label: String, valueView: TextView, chevron: ImageView, onClick: () -> Unit): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
            background = Ui.ripple(GradientDrawable().apply { setColor(Color.TRANSPARENT) }, Theme.withAlpha(Theme.accent, 26))
            setOnClickListener { onClick() }
        }
        row.addView(Ui.text(context, label, 14f, Theme.secondaryText()), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(valueView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (chevron.parent == null) {
            row.addView(chevron)
        }
        return row
    }

    private fun buildCounterRow(): LinearLayout {
        val context = this
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 58f))
        }
        row.addView(Ui.text(context, I18n.t("HOTP 计数器"), 14f, Theme.secondaryText()), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        counterEdit = Ui.editText(context, "0", InputType.TYPE_CLASS_NUMBER).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 110f), ViewGroup.LayoutParams.WRAP_CONTENT)
            setTextColor(Theme.primaryText())
        }
        row.addView(counterEdit)
        return row
    }

    private fun applyTypeDefaults(newType: String) {
        tokenType = newType
        if (!Totp.SUPPORTED_ALGORITHMS.contains(algorithm)) algorithm = "SHA1"
        when (newType) {
            "Steam" -> {
                digits = 5
                period = 30
            }
            "HOTP" -> {
                if (digits != 6 && digits != 8) digits = 6
                period = 30
            }
            else -> {
                if (digits != 4 && digits != 6 && digits != 8) digits = 6
                if (period != 30 && period != 60) period = 30
            }
        }
        secretEdit.hint = if (newType == "Steam") I18n.t("仅支持 Base32 或 Steam Base64 密钥") else I18n.t("仅支持 Base32 密钥")
    }

    private fun updateDynamicRows() {
        typeValue.text = tokenType
        algorithmValue.text = algorithm
        val algorithmEditable = tokenType == "TOTP"
        algorithmValue.setTextColor(if (algorithmEditable) Theme.primaryText() else Theme.secondaryText())
        algorithmChevron.visibility = if (algorithmEditable) View.VISIBLE else View.INVISIBLE
        digitsValue.text = I18n.t("${digits}位")
        digitsValue.setTextColor(if (tokenType == "Steam") Theme.secondaryText() else Theme.primaryText())
        periodValue.text = if (tokenType == "HOTP") I18n.t("不刷新") else I18n.t("${period}秒")
        periodValue.setTextColor(if (tokenType == "TOTP") Theme.primaryText() else Theme.secondaryText())
        counterRow.visibility = if (tokenType == "HOTP") View.VISIBLE else View.GONE
    }

    private fun updateLogoLetter() {
        val source = remarkEdit.text.toString().trim().ifEmpty { nameEdit.text.toString().trim() }
        val letter = source.trim().firstOrNull()?.uppercase() ?: "?"
        logoLetter.text = letter
        logoLetter.setTextColor(Theme.accent)
        (logoLetter.parent as? FrameLayout)?.background = Ui.circle(this, Theme.accentTint(), Theme.accent, 1.5f)
    }

    private fun updateSaveState() {
        val secretInput = secretEdit.text.toString().trim()
        val secretValid = secretInput.isNotEmpty() && Totp.isValidSecret(secretInput, tokenType)
        val configValid = when (tokenType) {
            "Steam" -> digits == 5 && period == 30
            "HOTP" -> (digits == 6 || digits == 8) && counter >= 0
            else -> (digits == 4 || digits == 6 || digits == 8) && (period == 30 || period == 60) && Totp.SUPPORTED_ALGORITHMS.contains(algorithm)
        }
        val formComplete = nameEdit.text.toString().trim().isNotEmpty() && remarkEdit.text.toString().trim().isNotEmpty()
        val invalidSecret = secretInput.isNotEmpty() && !secretValid
        val canSave = formComplete && secretInput.isNotEmpty() && configValid && secretValid

        errorText.visibility = if (invalidSecret) View.VISIBLE else View.GONE
        errorText.text = if (tokenType == "Steam") {
            I18n.t("密钥格式无效，请输入有效的Base32或Steam Base64密钥")
        } else {
            I18n.t("密钥格式无效，请输入有效的Base32密钥")
        }

        confirmButton.isEnabled = canSave
        confirmButton.text = I18n.t("确认")
        confirmButton.setTextColor(if (canSave) Theme.accentContrast() else Theme.secondaryText())
        confirmButton.background = if (canSave) {
            Ui.ripple(Ui.rounded(this, Theme.accent, 23f), Theme.withAlpha(Theme.accentContrast(), 40))
        } else {
            Ui.rounded(this, Theme.disabledBg(), 23f)
        }
    }

    private fun saveToken() {
        val name = nameEdit.text.toString().trim()
        val remark = remarkEdit.text.toString().trim()
        val secret = Totp.normalizeSecret(secretEdit.text.toString(), tokenType)
        if (name.isEmpty() || remark.isEmpty() || secret.isEmpty()) {
            return
        }
        val now = System.currentTimeMillis()
        val current = existing
        val tokens = app.tokenStore.load()
        if (current != null) {
            val index = tokens.indexOfFirst { it.id == current.id }
            if (index >= 0) {
                val old = tokens[index]
                tokens[index] = old.copy(
                    name = name,
                    remark = remark,
                    type = tokenType,
                    algorithm = if (tokenType == "TOTP") algorithm else "SHA1",
                    secret = secret,
                    digits = digits,
                    period = period,
                    counter = if (tokenType == "HOTP") counter else 0L,
                    steamData = if (tokenType == "Steam") old.steamData else "",
                    modifiedTime = now
                )
            }
        } else {
            tokens.add(
                0,
                TokenRecord(
                    id = ImportExport.newId(),
                    name = name,
                    remark = remark,
                    type = tokenType,
                    algorithm = if (tokenType == "TOTP") algorithm else "SHA1",
                    secret = secret,
                    digits = digits,
                    period = period,
                    counter = if (tokenType == "HOTP") counter else 0L,
                    createdAt = now,
                    modifiedTime = now
                )
            )
        }
        val saved = app.tokenStore.save(tokens)
        if (!saved) {
            Ui.toast(this, I18n.t("保存失败，请重试"))
            return
        }
        currentFocus?.let { view ->
            (getSystemService(InputMethodManager::class.java))?.hideSoftInputFromWindow(view.windowToken, 0)
        }
        Ui.toast(this, if (existing != null) I18n.t("已更新") else I18n.t("已保存"))
        setResult(RESULT_OK)
        finish()
    }

    companion object {
        const val EXTRA_TOKEN_ID = "token_id"
    }
}
