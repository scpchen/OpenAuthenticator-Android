package com.openauthenticator.android.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.openauthenticator.android.crypto.Totp
import com.openauthenticator.android.model.TokenRecord

@SuppressLint("ViewConstructor")
class TokenCardView(context: Context) : FrameLayout(context) {
    private val logoView: TextView
    private val nameView: TextView
    private val codeView: TextView
    private val nextIconView: TextView
    private val nextCodeView: TextView
    private val ringView: CountdownRingView
    private val nextGroup: LinearLayout
    private var token: TokenRecord? = null

    var onClick: (() -> Unit)? = null
    var onLongClick: (() -> Unit)? = null

    init {
        isClickable = true
        isLongClickable = true
        layoutParams = androidx.recyclerview.widget.RecyclerView.LayoutParams(
            LayoutParams.MATCH_PARENT, Ui.dp(context, 75f)
        ).apply {
            bottomMargin = Ui.dp(context, 10f)
        }
        background = Ui.ripple(Ui.rounded(context, Theme.cardBg(), 15f), Theme.withAlpha(Theme.accent, 40))
        setPadding(Ui.dp(context, 12f), 0, Ui.dp(context, 8f), 0)

        logoView = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 17.6f)
            setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
            background = Ui.circle(context, Theme.accentTint(), Theme.accent, 1f)
        }
        addView(logoView, FrameLayout.LayoutParams(Ui.dp(context, 40f), Ui.dp(context, 40f), Gravity.START or Gravity.CENTER_VERTICAL))

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nameView = Ui.text(context, "", 14f, Theme.primaryText(), medium = true).apply {
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        column.addView(nameView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val codeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        codeView = Ui.text(context, "", 24f, Theme.primaryText(), medium = true).apply {
            isSingleLine = true
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24f)
            letterSpacing = 0.02f
            fontFeatureSettings = "tnum"
        }
        codeRow.addView(codeView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        nextGroup = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = GONE
        }
        nextIconView = Ui.text(context, "←", 13f, Theme.withAlpha(Theme.secondaryText(), 200), bold = true).apply {
            setPadding(0, 0, Ui.dp(context, 4f), 0)
        }
        nextGroup.addView(nextIconView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        nextCodeView = Ui.text(context, "", 20f, Theme.withAlpha(Theme.primaryText(), 178), medium = true).apply {
            isSingleLine = true
            letterSpacing = 0.02f
            fontFeatureSettings = "tnum"
        }
        nextGroup.addView(nextCodeView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        codeRow.addView(nextGroup, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = Ui.dp(context, 10f)
        })
        column.addView(codeRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(context, 4f)
        })

        val columnParams = FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL
        ).apply {
            marginStart = Ui.dp(context, 52f)
            marginEnd = Ui.dp(context, 50f)
        }
        addView(column, columnParams)

        ringView = CountdownRingView(context)
        addView(ringView, FrameLayout.LayoutParams(Ui.dp(context, 40f), Ui.dp(context, 40f), Gravity.END or Gravity.CENTER_VERTICAL))
    }

    fun bind(record: TokenRecord) {
        token = record
        val source = record.remark.trim().ifEmpty { record.name.trim() }.ifEmpty { record.name }
        val letter = source.trim().firstOrNull()?.uppercase() ?: "?"
        logoView.text = letter
        logoView.setTextColor(Theme.accent)
        logoView.background = Ui.circle(context, Theme.accentTint(), Theme.accent, 1f)
        background = Ui.ripple(Ui.rounded(context, Theme.cardBg(), 15f), Theme.withAlpha(Theme.accent, 40))
        nameView.text = record.displayName(Theme.english)
        nameView.setTextColor(Theme.primaryText())
        codeView.setTextColor(Theme.primaryText())
        nextCodeView.setTextColor(Theme.withAlpha(Theme.primaryText(), 178))
        nextGroup.visibility = if (Theme.showNextToken) VISIBLE else GONE
        bindTime(System.currentTimeMillis())
    }

    fun bindTime(now: Long) {
        val record = token ?: return
        codeView.text = record.formattedCode(now)
        if (Theme.showNextToken) {
            nextCodeView.text = record.nextFormattedCode(now)
        }
        if (record.isHotp()) {
            ringView.setState(0f, "", false, true)
        } else {
            val period = record.effectivePeriod()
            val remaining = Totp.remainingSeconds(now, period)
            ringView.setState(remaining.toFloat() / period.toFloat(), remaining.toString(), remaining <= 5, false)
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        onClick?.invoke()
        return true
    }

    override fun performLongClick(): Boolean {
        super.performLongClick()
        onLongClick?.invoke()
        return true
    }
}
