package com.surfans.ipodwheel

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class WheelPreviewView(
    context: Context,
    private var palette: MaterialYouPalette
) : View(context) {

    private var slots: List<RadialSlotConfig> = emptyList()
    private var profileTitle: String = "Global"
    private var pressedIndex: Int = -1
    var onSlotTapped: ((CardinalDirection) -> Unit)? = null

    private val density = resources.displayMetrics.density

    private val wheelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val wheelRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val highlightArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val hubBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val hubRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val hubTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val hubSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    private val arcRect = RectF()
    private var lastCx = 0f
    private var lastCy = 0f
    private var lastWheelR = 0f
    private var lastHubR = 0f

    fun update(newPalette: MaterialYouPalette, newSlots: List<RadialSlotConfig>, profileLabel: String) {
        palette = newPalette
        slots = newSlots
        profileTitle = profileLabel
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = (268f * density).toInt()
        val w = resolveSize(desired, widthMeasureSpec)
        val h = resolveSize(desired, heightMeasureSpec)
        val side = min(w, desired.coerceAtLeast((248f * density).toInt()))
        setMeasuredDimension(w, min(h.coerceAtLeast(desired), side + (16f * density).toInt()))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val slotCount = slots.size.coerceAtLeast(4)
        val isEight = slotCount >= 8

        val cx = w * 0.5f
        val cy = h * 0.5f
        val wheelRadius = min(w, h) * 0.46f
        val hubRadius = wheelRadius * (if (isEight) 0.31f else 0.35f)
        val ringMidRadius = (wheelRadius + hubRadius) * 0.5f
        val ringThickness = wheelRadius - hubRadius

        lastCx = cx
        lastCy = cy
        lastWheelR = wheelRadius
        lastHubR = hubRadius

        wheelBgPaint.color = WheelConfigStore.withAlpha(palette.surfaceDeep, 235)
        canvas.drawCircle(cx, cy, wheelRadius, wheelBgPaint)

        wheelRimPaint.color = WheelConfigStore.withAlpha(palette.accent, 95)
        canvas.drawCircle(cx, cy, wheelRadius, wheelRimPaint)

        // Highlight pressed wedge if touching
        if (pressedIndex in slots.indices) {
            val sweep = 360f / slotCount
            val angle = slots[pressedIndex].direction.angleDeg
            arcRect.set(cx - ringMidRadius, cy - ringMidRadius, cx + ringMidRadius, cy + ringMidRadius)
            highlightArcPaint.color = WheelConfigStore.withAlpha(palette.accent, 68)
            highlightArcPaint.strokeWidth = ringThickness * 0.92f
            canvas.drawArc(arcRect, angle - sweep * 0.5f, sweep, false, highlightArcPaint)
        }

        // Dividers
        dividerPaint.color = WheelConfigStore.withAlpha(palette.textSecondary, 45)
        val sectorDeg = 360f / slotCount
        val startDivDeg = -90f + sectorDeg * 0.5f
        for (i in 0 until slotCount) {
            val rad = Math.toRadians((startDivDeg + i * sectorDeg).toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            canvas.drawLine(
                cx + hubRadius * cosA,
                cy + hubRadius * sinA,
                cx + wheelRadius * cosA,
                cy + wheelRadius * sinA,
                dividerPaint
            )
        }

        // Slots
        for (i in 0 until slotCount) {
            val slot = slots.getOrNull(i) ?: continue
            val rad = Math.toRadians(slot.direction.angleDeg.toDouble())
            val slotR = if (isEight) ringMidRadius * 1.03f else ringMidRadius
            val sx = cx + slotR * cos(rad).toFloat()
            val sy = cy + slotR * sin(rad).toFloat()

            val isPressed = (i == pressedIndex)
            val iconSize = if (isEight) min(ringThickness * 0.21f, 10.5f * density) else min(ringThickness * 0.27f, 13.5f * density)
            RadialIconDrawer.drawActionIcon(
                canvas = canvas,
                actionType = slot.actionType,
                cx = sx,
                cy = sy - (if (isEight) 5f else 7f) * density,
                radius = iconSize,
                color = if (isPressed) palette.textPrimary else palette.accent,
                density = density,
                iconPaint = iconPaint,
                iconFillPaint = iconFillPaint
            )

            labelPaint.color = palette.textPrimary
            labelPaint.textSize = (if (isEight) 8.5f else 10.5f) * density
            val maxW = if (isEight) ringThickness * 0.78f else ringThickness * 1.15f
            val txt = TextUtils.ellipsize(slot.displayLabel, labelPaint, maxW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(txt, sx, sy + (if (isEight) 10.5f else 13f) * density, labelPaint)
        }

        // Hub
        hubBgPaint.color = palette.surfaceCard
        canvas.drawCircle(cx, cy, hubRadius, hubBgPaint)
        hubRimPaint.color = WheelConfigStore.withAlpha(palette.accent, 145)
        canvas.drawCircle(cx, cy, hubRadius, hubRimPaint)

        hubTitlePaint.color = palette.textPrimary
        hubTitlePaint.textSize = (if (isEight) 10.5f else 11.5f) * density
        val hubTxt = TextUtils.ellipsize(profileTitle, hubTitlePaint, hubRadius * 1.65f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(hubTxt, cx, cy - 1f * density, hubTitlePaint)

        hubSubPaint.color = palette.accent
        hubSubPaint.textSize = 8.5f * density
        canvas.drawText("Tap Wedge", cx, cy + 12f * density, hubSubPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val hit = findSlotAt(event.x, event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hit >= 0) {
                    pressedIndex = hit
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (hit != pressedIndex) {
                    pressedIndex = hit
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val chosen = hit.takeIf { it in slots.indices } ?: pressedIndex
                pressedIndex = -1
                invalidate()
                if (chosen in slots.indices) {
                    performClick()
                    onSlotTapped?.invoke(slots[chosen].direction)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedIndex = -1
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun findSlotAt(x: Float, y: Float): Int {
        if (slots.isEmpty() || lastWheelR <= 0f) return -1
        val dx = x - lastCx
        val dy = y - lastCy
        val dist = hypot(dx, dy)
        if (dist < lastHubR * 0.7f || dist > lastWheelR * 1.10f) return -1

        // Convert to degrees where Top (-90) = 0, clockwise 0..360
        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
        if (deg < 0f) deg += 360f

        val count = slots.size
        val sector = 360f / count
        val idx = (((deg + sector * 0.5f) / sector).toInt()) % count
        return idx.coerceIn(0, count - 1)
    }
}
