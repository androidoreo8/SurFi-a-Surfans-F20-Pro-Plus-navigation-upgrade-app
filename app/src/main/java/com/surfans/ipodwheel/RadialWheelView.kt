package com.surfans.ipodwheel

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class RadialWheelView(
    context: Context,
    private var palette: MaterialYouPalette
) : View(context) {

    private var slots: List<RadialSlotConfig> = emptyList()
    private var selectedIndex: Int = 0
    private var nowPlayingText: String? = null
    private var isPlayingNow: Boolean = false
    private var animatedAngleDeg: Float = -90f
    private var angleAnimator: ValueAnimator? = null

    private val density = resources.displayMetrics.density

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(152, 6, 9, 13)
    }

    private val wheelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val wheelRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    private val quadrantArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val quadrantGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val hubBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val hubRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
    }

    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }

    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val slotLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val hubTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val hubHintPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }

    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }

    private val nowPlayingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val arcRect = RectF()
    private val pillRect = RectF()

    fun setData(
        newPalette: MaterialYouPalette,
        newSlots: List<RadialSlotConfig>,
        initialIndex: Int,
        nowPlaying: Pair<String, Boolean>? = null
    ) {
        palette = newPalette
        slots = newSlots
        val count = slots.size.coerceAtLeast(1)
        selectedIndex = ((initialIndex % count) + count) % count
        nowPlayingText = nowPlaying?.first
        isPlayingNow = nowPlaying?.second == true
        animatedAngleDeg = angleForIndex(selectedIndex)
        invalidate()
    }

    fun setSelectedIndexAnimated(newIndex: Int) {
        val count = slots.size.coerceAtLeast(1)
        val normalized = ((newIndex % count) + count) % count
        if (normalized == selectedIndex) return
        selectedIndex = normalized

        val target = angleForIndex(normalized)
        val start = animatedAngleDeg
        var delta = (target - start) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        val end = start + delta

        angleAnimator?.cancel()
        angleAnimator = ValueAnimator.ofFloat(start, end).apply {
            duration = 110L
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { anim ->
                animatedAngleDeg = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        angleAnimator?.cancel()
        angleAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, scrimPaint)

        val slotCount = slots.size.coerceAtLeast(4)
        val isEight = slotCount >= 8

        val cx = w * 0.5f
        val cy = h * 0.5f + (if (!nowPlayingText.isNullOrBlank()) 10f * density else 0f)
        val maxDiameter = min(w, h) * 0.86f
        val wheelRadius = min(maxDiameter * 0.5f, 174f * density)
        val hubRadius = wheelRadius * (if (isEight) 0.33f else 0.37f)
        val ringMidRadius = (wheelRadius + hubRadius) * 0.5f
        val ringThickness = wheelRadius - hubRadius

        // Optional Now Playing pill above wheel
        val np = nowPlayingText
        if (!np.isNullOrBlank()) {
            val pillTop = (cy - wheelRadius - 40f * density).coerceAtLeast(18f * density)
            val pillW = min(w * 0.84f, 300f * density)
            val pillH = 28f * density
            pillRect.set(cx - pillW * 0.5f, pillTop, cx + pillW * 0.5f, pillTop + pillH)
            pillBgPaint.color = WheelConfigStore.withAlpha(palette.surfaceCard, 236)
            pillStrokePaint.color = WheelConfigStore.withAlpha(palette.accent, 130)
            canvas.drawRoundRect(pillRect, 14f * density, 14f * density, pillBgPaint)
            canvas.drawRoundRect(pillRect, 14f * density, 14f * density, pillStrokePaint)

            nowPlayingPaint.color = palette.textPrimary
            nowPlayingPaint.textSize = 11f * density
            val prefix = if (isPlayingNow) "▶  " else "❚❚ "
            val ellipsized = TextUtils.ellipsize(
                prefix + np,
                nowPlayingPaint,
                pillW - 24f * density,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(ellipsized, cx, pillTop + pillH * 0.65f, nowPlayingPaint)
        }

        // Outer frosted radial disc
        wheelBgPaint.color = WheelConfigStore.withAlpha(palette.surfaceDeep, 240)
        canvas.drawCircle(cx, cy, wheelRadius, wheelBgPaint)

        wheelRimPaint.color = WheelConfigStore.withAlpha(palette.textSecondary, 70)
        canvas.drawCircle(cx, cy, wheelRadius, wheelRimPaint)

        // Sector dividers
        dividerPaint.color = WheelConfigStore.withAlpha(palette.textSecondary, 34)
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

        // Animated active sector arc highlight
        val glowSweep = if (isEight) 38f else 76f
        val outerSweep = if (isEight) 34f else 68f
        arcRect.set(cx - ringMidRadius, cy - ringMidRadius, cx + ringMidRadius, cy + ringMidRadius)
        quadrantGlowPaint.color = WheelConfigStore.withAlpha(palette.accent, 44)
        quadrantGlowPaint.strokeWidth = ringThickness * 0.90f
        canvas.drawArc(arcRect, animatedAngleDeg - glowSweep * 0.5f, glowSweep, false, quadrantGlowPaint)

        val outerArcRadius = wheelRadius - 5f * density
        arcRect.set(cx - outerArcRadius, cy - outerArcRadius, cx + outerArcRadius, cy + outerArcRadius)
        quadrantArcPaint.color = palette.accent
        quadrantArcPaint.strokeWidth = 3.5f * density
        canvas.drawArc(arcRect, animatedAngleDeg - outerSweep * 0.5f, outerSweep, false, quadrantArcPaint)

        // Draw slots
        for (i in 0 until slotCount) {
            val slot = slots.getOrNull(i) ?: continue
            val isSelected = (i == selectedIndex)
            val rad = Math.toRadians(angleForIndex(i).toDouble())
            val slotRadius = if (isEight) ringMidRadius * 1.03f else ringMidRadius
            val slotCx = cx + slotRadius * cos(rad).toFloat()
            val slotCy = cy + slotRadius * sin(rad).toFloat()

            val color = if (isSelected) palette.accent else palette.textSecondary
            val iconScale = if (isSelected) 1.12f else 0.94f
            val baseIcon = if (isEight) min(ringThickness * 0.21f, 11.5f * density) else min(ringThickness * 0.27f, 14.5f * density)
            val iconSize = baseIcon * iconScale
            val iconOffsetY = if (isEight) -6f * density else -8f * density

            RadialIconDrawer.drawActionIcon(
                canvas = canvas,
                actionType = slot.actionType,
                cx = slotCx,
                cy = slotCy + iconOffsetY,
                radius = iconSize,
                color = color,
                density = density,
                iconPaint = iconPaint,
                iconFillPaint = iconFillPaint
            )

            slotLabelPaint.color = if (isSelected) palette.textPrimary else palette.textSecondary
            slotLabelPaint.textSize = when {
                isEight && isSelected -> 9.6f * density
                isEight -> 8.8f * density
                isSelected -> 11.5f * density
                else -> 10.5f * density
            }
            val maxTextWidth = if (isEight) ringThickness * 0.78f else ringThickness * 1.15f
            val label = TextUtils.ellipsize(
                slot.displayLabel,
                slotLabelPaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val textOffsetY = if (isEight) 11.5f * density else 14f * density
            canvas.drawText(label, slotCx, slotCy + textOffsetY, slotLabelPaint)
        }

        // Center selection hub
        hubBgPaint.color = palette.surfaceCard
        canvas.drawCircle(cx, cy, hubRadius, hubBgPaint)

        hubRimPaint.color = WheelConfigStore.withAlpha(palette.accent, 150)
        canvas.drawCircle(cx, cy, hubRadius, hubRimPaint)

        val activeSlot = slots.getOrNull(selectedIndex)
        val activeTitle = activeSlot?.displayLabel ?: "Select"
        hubTitlePaint.color = palette.textPrimary
        hubTitlePaint.textSize = (if (isEight) 11.5f else 13f) * density
        val maxHubTextW = hubRadius * 1.65f
        val ellipsizedTitle = TextUtils.ellipsize(
            activeTitle,
            hubTitlePaint,
            maxHubTextW,
            TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(ellipsizedTitle, cx, cy - 2f * density, hubTitlePaint)

        hubHintPaint.color = palette.accent
        hubHintPaint.textSize = (if (isEight) 7.8f else 8.5f) * density
        canvas.drawText("OK: Run • Hold: Exit", cx, cy + 14f * density, hubHintPaint)
    }

    private fun angleForIndex(index: Int): Float {
        val count = slots.size.coerceAtLeast(4)
        val slot = slots.getOrNull(((index % count) + count) % count)
        if (slot != null) return slot.direction.angleDeg
        return -90f + index * (360f / count)
    }
}
