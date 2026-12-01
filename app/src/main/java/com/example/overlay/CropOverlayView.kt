package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Zero-animation, hardware-accelerated fullscreen selection overlay.
 * Fires [onRegionSelected] the exact millisecond ACTION_UP occurs after dragging a valid box.
 */
@SuppressLint("ViewConstructor")
class CropOverlayView(
    context: Context,
    private val isWatchMode: Boolean = false,
    private val onRegionSelected: (Rect) -> Unit,
    private val onCancel: () -> Unit,
) : View(context) {

    private val density = context.resources.displayMetrics.density

    private val scrimPaint = Paint().apply {
        color = Color.argb(148, 9, 11, 16)
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 229, 255) // VoltCyan
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(184, 255, 59) // LaserLime
        style = Paint.Style.STROKE
        strokeWidth = 4.5f * density
        strokeCap = Paint.Cap.SQUARE
    }

    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(232, 16, 20, 29)
        style = Paint.Style.FILL
    }

    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 0, 229, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.25f * density
    }

    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(243, 246, 252)
        textSize = 13f * density
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }

    private val dimBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(184, 255, 59)
        textSize = 11.5f * density
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }

    private var startX = 0f
    private var startY = 0f
    private var currentX = 0f
    private var currentY = 0f
    private var startRawX = 0f
    private var startRawY = 0f
    private var currentRawX = 0f
    private var currentRawY = 0f
    private var isDragging = false

    private val selectionRectF = RectF()
    private val pillRectF = RectF()
    private val minDragPx = 28f * density

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()

        if (!isDragging) {
            canvas.drawRect(0f, 0f, w, h, scrimPaint)
            drawTopHintPill(canvas, w)
            return
        }

        val left = min(startX, currentX).coerceIn(0f, w)
        val top = min(startY, currentY).coerceIn(0f, h)
        val right = max(startX, currentX).coerceIn(0f, w)
        val bottom = max(startY, currentY).coerceIn(0f, h)
        selectionRectF.set(left, top, right, bottom)

        // Draw 4 surrounding scrim rects around selection to keep cutout crisp at 120fps on GPU.
        canvas.drawRect(0f, 0f, w, top, scrimPaint)
        canvas.drawRect(0f, bottom, w, h, scrimPaint)
        canvas.drawRect(0f, top, left, bottom, scrimPaint)
        canvas.drawRect(right, top, w, bottom, scrimPaint)

        // Selection neon frame
        canvas.drawRect(selectionRectF, borderPaint)

        // High-contrast precision L-shaped corner reticles
        val bracketLen = min(22f * density, min(selectionRectF.width(), selectionRectF.height()) * 0.4f)
        if (bracketLen >= 4f) {
            // Top-left
            canvas.drawLine(left, top, left + bracketLen, top, cornerPaint)
            canvas.drawLine(left, top, left, top + bracketLen, cornerPaint)
            // Top-right
            canvas.drawLine(right, top, right - bracketLen, top, cornerPaint)
            canvas.drawLine(right, top, right, top + bracketLen, cornerPaint)
            // Bottom-left
            canvas.drawLine(left, bottom, left + bracketLen, bottom, cornerPaint)
            canvas.drawLine(left, bottom, left, bottom - bracketLen, cornerPaint)
            // Bottom-right
            canvas.drawLine(right, bottom, right - bracketLen, bottom, cornerPaint)
            canvas.drawLine(right, bottom, right, bottom - bracketLen, cornerPaint)
        }

        // Live crop size badge
        val boxW = selectionRectF.width().roundToInt()
        val boxH = selectionRectF.height().roundToInt()
        if (boxW > 12 && boxH > 12) {
            val actionSuffix = if (isWatchMode) "RELEASE TO WATCH LIVE" else "RELEASE TO SOLVE"
            val badgeText = "${boxW}×${boxH} px  •  $actionSuffix"
            val textWidth = dimBadgeTextPaint.measureText(badgeText)
            val padH = 12f * density
            val badgeH = 26f * density
            val centerX = selectionRectF.centerX().coerceIn(textWidth / 2f + padH + 8f, w - textWidth / 2f - padH - 8f)
            val badgeTop = if (top > badgeH + 18f * density) top - badgeH - 10f * density else bottom + 10f * density
            pillRectF.set(
                centerX - textWidth / 2f - padH,
                badgeTop,
                centerX + textWidth / 2f + padH,
                badgeTop + badgeH,
            )
            val radius = badgeH / 2f
            canvas.drawRoundRect(pillRectF, radius, radius, pillBgPaint)
            canvas.drawRoundRect(pillRectF, radius, radius, pillBorderPaint)
            val baseline = pillRectF.centerY() - (dimBadgeTextPaint.descent() + dimBadgeTextPaint.ascent()) / 2f
            canvas.drawText(badgeText, pillRectF.centerX(), baseline, dimBadgeTextPaint)
        }
    }

    private fun drawTopHintPill(canvas: Canvas, viewWidth: Float) {
        val hint = if (isWatchMode) {
            "DRAG WATCH AREA  •  AUTO-SOLVES ON CHANGE"
        } else {
            "DRAG BOX TO SOLVE  •  TAP TO CANCEL"
        }
        val textWidth = labelTextPaint.measureText(hint)
        val padH = 18f * density
        val pillH = 38f * density
        val topY = 56f * density
        pillRectF.set(
            viewWidth / 2f - textWidth / 2f - padH,
            topY,
            viewWidth / 2f + textWidth / 2f + padH,
            topY + pillH,
        )
        val radius = pillH / 2f
        canvas.drawRoundRect(pillRectF, radius, radius, pillBgPaint)
        canvas.drawRoundRect(pillRectF, radius, radius, pillBorderPaint)
        val baseline = pillRectF.centerY() - (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f
        canvas.drawText(hint, pillRectF.centerX(), baseline, labelTextPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                currentX = event.x
                currentY = event.y
                startRawX = event.rawX
                startRawY = event.rawY
                currentRawX = event.rawX
                currentRawY = event.rawY
                isDragging = true
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                currentX = event.x
                currentY = event.y
                currentRawX = event.rawX
                currentRawY = event.rawY
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                currentX = event.x
                currentY = event.y
                currentRawX = event.rawX
                currentRawY = event.rawY
                isDragging = false

                val dragWidth = abs(currentRawX - startRawX)
                val dragHeight = abs(currentRawY - startRawY)
                if (dragWidth >= minDragPx && dragHeight >= minDragPx) {
                    val cropRect = Rect(
                        min(startRawX, currentRawX).roundToInt(),
                        min(startRawY, currentRawY).roundToInt(),
                        max(startRawX, currentRawX).roundToInt(),
                        max(startRawY, currentRawY).roundToInt(),
                    )
                    onRegionSelected(cropRect)
                } else {
                    onCancel()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                onCancel()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onCancel()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
