package com.openauthenticator.android.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

class CountdownRingView(context: Context) : View(context) {
    private var progress: Float = 1f
    private var label: String = ""
    private var lowTime: Boolean = false
    private var hotp: Boolean = false
    private val strokeWidth = Ui.dp(context, 4f).toFloat()
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        strokeWidth = this@CountdownRingView.strokeWidth
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val rect = RectF()

    fun setState(progress: Float, label: String, lowTime: Boolean, hotp: Boolean) {
        if (this.progress == progress && this.label == label && this.lowTime == lowTime && this.hotp == hotp) {
            return
        }
        this.progress = progress
        this.label = label
        this.lowTime = lowTime
        this.hotp = hotp
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return
        val centerX = width / 2f
        val centerY = height / 2f
        val radius = (size - strokeWidth) / 2f

        if (hotp) {
            arcPaint.color = Theme.withAlpha(Theme.secondaryText(), 50)
            canvas.drawCircle(centerX, centerY, radius, arcPaint)
        } else {
            arcPaint.color = if (lowTime) Theme.withAlpha(Theme.lowTimeColor(), 70) else Theme.accentSoft()
            canvas.drawCircle(centerX, centerY, radius, arcPaint)
            arcPaint.color = if (lowTime) Theme.lowTimeColor() else Theme.accent
            rect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
            canvas.drawArc(rect, -90f, 360f * progress.coerceIn(0f, 1f), false, arcPaint)
        }

        val text = if (hotp) "HOTP" else label
        textPaint.textSize = (if (hotp) 8f else 12f) * resources.displayMetrics.scaledDensity
        textPaint.color = when {
            hotp -> Theme.secondaryText()
            lowTime -> Theme.lowTimeColor()
            else -> Theme.accent
        }
        val baseline = centerY - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, centerX, baseline, textPaint)
    }
}
