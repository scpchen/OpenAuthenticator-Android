package com.openauthenticator.android.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.openauthenticator.android.R

object Ui {
    const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    fun rounded(context: Context, color: Int, radiusDp: Float, strokeColor: Int? = null, strokeDp: Float = 0f): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * context.resources.displayMetrics.density
            setColor(color)
            if (strokeColor != null && strokeDp > 0f) {
                setStroke(dp(context, strokeDp).coerceAtLeast(1), strokeColor)
            }
        }
    }

    fun topRounded(context: Context, color: Int, radiusDp: Float): GradientDrawable {
        val radius = radiusDp * context.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
            setColor(color)
        }
    }

    fun circle(context: Context, color: Int, strokeColor: Int? = null, strokeDp: Float = 0f): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            if (strokeColor != null && strokeDp > 0f) {
                setStroke(dp(context, strokeDp).coerceAtLeast(1), strokeColor)
            }
        }
    }

    fun ripple(content: Drawable, rippleColor: Int): RippleDrawable {
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, null)
    }

    fun text(context: Context, value: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false, medium: Boolean = false): TextView {
        return TextView(context).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(color)
            includeFontPadding = false
            when {
                bold -> setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD))
                medium -> setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
        }
    }

    fun icon(context: Context, res: Int, sizeDp: Float, tint: Int): ImageView {
        return ImageView(context).apply {
            setImageResource(res)
            setColorFilter(tint)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp))
        }
    }

    fun lp(width: Int, height: Int, gravity: Int = -1, margins: IntArray? = null): ViewGroup.LayoutParams {
        val params = FrameLayout.LayoutParams(width, height)
        if (gravity >= 0) params.gravity = gravity
        if (margins != null) {
            params.setMargins(margins[0], margins[1], margins[2], margins[3])
        }
        return params
    }

    fun linearLp(width: Int, height: Int, margins: IntArray? = null, weight: Float = 0f): LinearLayout.LayoutParams {
        val params = LinearLayout.LayoutParams(width, height)
        if (weight > 0f) params.weight = weight
        if (margins != null) {
            params.setMargins(margins[0], margins[1], margins[2], margins[3])
        }
        return params
    }

    fun editText(context: Context, hint: String, inputType: Int = InputType.TYPE_CLASS_TEXT): EditText {
        return EditText(context).apply {
            background = null
            this.hint = hint
            this.inputType = inputType
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(Theme.primaryText())
            setHintTextColor(Theme.secondaryText())
            isSingleLine = true
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
    }

    fun divider(context: Context, startMarginDp: Float = 0f, endMarginDp: Float = 0f): View {
        val view = View(context)
        view.setBackgroundColor(Theme.divider())
        view.layoutParams = LinearLayout.LayoutParams(MATCH, dp(context, 0.75f)).apply {
            setMargins(dp(context, startMarginDp), 0, dp(context, endMarginDp), 0)
        }
        return view
    }

    fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun circleIconButton(context: Context, iconRes: Int, sizeDp: Float = 40f): ImageView {
        val size = dp(context, sizeDp)
        return ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(Theme.secondaryText())
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = ripple(circle(context, Theme.grayCircle()), Theme.withAlpha(Theme.accent, 50))
            layoutParams = FrameLayout.LayoutParams(size, size)
            val pad = dp(context, 9f)
            setPadding(pad, pad, pad, pad)
        }
    }

    fun styleDialog(dialog: android.app.Dialog) {
        dialog.window?.setBackgroundDrawable(rounded(dialog.context, Theme.cardBg(), 20f))
    }

    data class SheetItem(
        val iconRes: Int,
        val label: String,
        val danger: Boolean = false,
        val subtitle: String = "",
        val onClick: () -> Unit
    )

    fun showSheet(activity: Activity, title: String, items: List<SheetItem>) {
        val context = activity
        val dialog = BottomSheetDialog(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = topRounded(context, Theme.cardBg(), 24f)
            setPadding(0, dp(context, 18f), 0, dp(context, 10f))
        }
        if (title.isNotEmpty()) {
            val titleView = text(context, title, 16f, Theme.primaryText(), bold = true)
            titleView.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
                setMargins(dp(context, 20f), 0, dp(context, 20f), dp(context, 8f))
            }
            root.addView(titleView)
        }
        items.forEachIndexed { index, item ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(context, 20f), 0, dp(context, 20f), 0)
                layoutParams = LinearLayout.LayoutParams(MATCH, dp(context, 58f))
                background = ripple(GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                }, Theme.withAlpha(Theme.accent, 30))
            }
            val tint = if (item.danger) Theme.ERROR_RED else Theme.accent
            val iconView = icon(context, item.iconRes, 22f, tint)
            iconView.layoutParams = LinearLayout.LayoutParams(dp(context, 22f), dp(context, 22f)).apply {
                marginEnd = dp(context, 14f)
            }
            row.addView(iconView)
            val labelColumn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            }
            labelColumn.addView(text(context, item.label, 15f, if (item.danger) Theme.ERROR_RED else Theme.primaryText(), medium = true))
            if (item.subtitle.isNotEmpty()) {
                labelColumn.addView(text(context, item.subtitle, 12f, Theme.secondaryText()).apply {
                    layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(context, 3f) }
                })
            }
            row.addView(labelColumn)
            row.setOnClickListener {
                dialog.dismiss()
                item.onClick()
            }
            root.addView(row)
            if (index != items.lastIndex) {
                val divider = View(context).apply { setBackgroundColor(Theme.divider()) }
                divider.layoutParams = LinearLayout.LayoutParams(MATCH, dp(context, 0.75f)).apply {
                    setMargins(dp(context, 56f), 0, dp(context, 20f), 0)
                }
                root.addView(divider)
            }
        }
        dialog.setContentView(root)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }

    fun showConfirmDialog(activity: Activity, title: String, message: String, confirmText: String, danger: Boolean = false, onConfirm: () -> Unit) {
        val dialog = androidx.appcompat.app.AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(confirmText) { _, _ -> onConfirm() }
            .setNegativeButton(I18n.t("取消"), null)
            .create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(rounded(activity, Theme.cardBg(), 20f))
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(if (danger) Theme.ERROR_RED else Theme.accent)
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Theme.secondaryText())
        }
        dialog.show()
    }

    fun showMessageDialog(activity: Activity, title: String, message: String, positiveText: String = I18n.t("确定"), onPositive: (() -> Unit)? = null) {
        val dialog = androidx.appcompat.app.AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positiveText) { _, _ -> onPositive?.invoke() }
            .create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(rounded(activity, Theme.cardBg(), 20f))
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(Theme.accent)
        }
        dialog.show()
    }

    fun showSelectDialog(activity: Activity, title: String, options: List<String>, selectedIndex: Int, display: (Int, String) -> String = { _, s -> s }, onSelect: (Int) -> Unit) {
        val labels = options.mapIndexed { index, value -> display(index, value) }.toTypedArray()
        val builder = androidx.appcompat.app.AlertDialog.Builder(activity)
            .setTitle(title)
            .setSingleChoiceItems(labels, selectedIndex) { dialog, which ->
                dialog.dismiss()
                onSelect(which)
            }
            .setNegativeButton(I18n.t("取消"), null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(rounded(activity, Theme.cardBg(), 20f))
            val listView = dialog.listView
            listView?.setBackgroundColor(Color.TRANSPARENT)
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Theme.secondaryText())
            listView?.setOnHierarchyChangeListener(null)
            dialog.listView?.post {
                val adapter = dialog.listView?.adapter
                // single choice list uses a custom adapter internally; recolor text via decor iteration
                tintListText(dialog, selectedIndex)
            }
        }
        dialog.show()
        dialog.listView?.post { tintListText(dialog, selectedIndex) }
    }

    private fun tintListText(dialog: androidx.appcompat.app.AlertDialog, selectedIndex: Int) {
        val listView = dialog.listView ?: return
        for (i in 0 until listView.childCount) {
            val child = listView.getChildAt(i)
            val textView = findTextView(child)
            if (textView != null) {
                textView.setTextColor(if (i == selectedIndex) Theme.accent else Theme.primaryText())
            }
        }
    }

    private fun findTextView(view: View): TextView? {
        if (view is TextView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findTextView(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    fun primaryButton(context: Context, label: String, enabled: Boolean, onClick: () -> Unit): TextView {
        return text(context, label, 16f, if (enabled) Theme.accentContrast() else Theme.secondaryText(), bold = true).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(context, 46f))
            background = if (enabled) {
                ripple(rounded(context, Theme.accent, 23f), Theme.withAlpha(Theme.accentContrast(), 40))
            } else {
                rounded(context, Theme.disabledBg(), 23f)
            }
            isEnabled = enabled
            setOnClickListener { onClick() }
        }
    }

    fun disabledState(color: Int): Int = color

    fun backButton(activity: Activity): ImageView {
        return circleIconButton(activity, R.drawable.ic_chevron_left, 40f).apply {
            setOnClickListener { activity.finish() }
        }
    }

    fun headerRow(activity: Activity, title: String): LinearLayout {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(activity, 16f), dp(activity, 10f), dp(activity, 20f), dp(activity, 6f))
        }
        val back = backButton(activity)
        row.addView(back)
        val titleView = text(activity, title, 24f, Theme.primaryText(), bold = true)
        titleView.layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(activity, 10f) }
        row.addView(titleView)
        return row
    }
}
