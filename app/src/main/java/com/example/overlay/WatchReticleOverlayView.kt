package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import kotlin.math.min

/**
 * Non-touchable, translucent corner-bracket reticle showing the live monitored screen region
 * during Continuous Watch Mode without blocking user interaction with the underlying website/app.
 */
@SuppressLint("ViewConstructor")
class WatchReticleOverlayView(
    context: Context,
    private val watchRect: Rect,
) : View(context) {

    private val density = context.resources.displayMetrics.density

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 184, 255, 59) // LaserLime subtle border
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(184, 255, 59) // LaserLime
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
        strokeCap = Paint.Cap.SQUARE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val l = watchRect.left.toFloat()
        val t = watchRect.top.toFloat()
        val r = watchRect.right.toFloat()
        val b = watchRect.bottom.toFloat()

        canvas.drawRect(l, t, r, b, framePaint)

        val bracket = min(18f * density, min(watchRect.width().toFloat(), watchRect.height().toFloat()) * 0.35f)
        if (bracket >= 4f) {
            canvas.drawLine(l, t, l + bracket, t, cornerPaint)
            canvas.drawLine(l, t, l, t + bracket, cornerPaint)

            canvas.drawLine(r, t, r - bracket, t, cornerPaint)
            canvas.drawLine(r, t, r, t + bracket, cornerPaint)

            canvas.drawLine(l, b, l + bracket, b, cornerPaint)
            canvas.drawLine(l, b, l, b - bracket, cornerPaint)

            canvas.drawLine(r, b, r - bracket, b, cornerPaint)
            canvas.drawLine(r, b, r, b - bracket, cornerPaint)
        }
    }
}
