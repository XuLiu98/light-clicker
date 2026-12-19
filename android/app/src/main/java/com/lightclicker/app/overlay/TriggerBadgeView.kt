package com.lightclicker.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

@SuppressLint("ViewConstructor")
class TriggerBadgeView(
    context: Context,
    var orderNumber: Int,
    var pointEnabled: Boolean = true
) : View(context) {

    var isClickingMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var isPulsing: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val density = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outerRadius = (width.coerceAtMost(height) / 2f) - 3f * density

        val primaryColor = when {
            !pointEnabled -> Color.parseColor("#64748B")
            isPulsing -> Color.parseColor("#10B981")
            isClickingMode -> Color.parseColor("#0F766E")
            else -> Color.parseColor("#0D9488")
        }

        // Translucent fill so underlying target stays legible
        haloPaint.color = if (isPulsing) {
            Color.argb(120, 16, 185, 129)
        } else if (!pointEnabled) {
            Color.argb(135, 71, 85, 105)
        } else {
            Color.argb(165, 13, 148, 136)
        }
        canvas.drawCircle(cx, cy, outerRadius - 2f * density, haloPaint)

        // Dark contrast outer border for visibility on bright white backgrounds
        ringPaint.strokeWidth = 3f * density
        ringPaint.color = Color.argb(150, 15, 23, 42)
        canvas.drawCircle(cx, cy, outerRadius, ringPaint)

        // Crisp inner white/accent ring
        ringPaint.strokeWidth = 2f * density
        ringPaint.color = if (isPulsing) Color.WHITE else Color.argb(235, 240, 253, 250)
        canvas.drawCircle(cx, cy, outerRadius - 1.5f * density, ringPaint)

        // Subtle crosshair ticks at cardinal points
        crosshairPaint.strokeWidth = 1.6f * density
        crosshairPaint.color = primaryColor
        val tickInner = outerRadius - 6.5f * density
        val tickOuter = outerRadius + 1f * density
        canvas.drawLine(cx, cy - tickOuter, cx, cy - tickInner, crosshairPaint)
        canvas.drawLine(cx, cy + tickInner, cx, cy + tickOuter, crosshairPaint)
        canvas.drawLine(cx - tickOuter, cy, cx - tickInner, cy, crosshairPaint)
        canvas.drawLine(cx + tickInner, cy, cx + tickOuter, cy, crosshairPaint)

        // Order number label
        textPaint.textSize = 15f * density
        val textOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(orderNumber.toString(), cx, cy - textOffset, textPaint)
    }

    fun updatePointState(order: Int, enabled: Boolean) {
        orderNumber = order
        pointEnabled = enabled
        contentDescription = "触发按钮 $order"
        invalidate()
    }
}
