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
    }
    private val wheelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val wheelRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val activeSectorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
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
    }
    private val hubTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val hubHintPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * density
    }
    private val nowPlayingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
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
        applyTypefaces()
        invalidate()
    }

    fun setSelectedIndexAnimated(newIndex: Int) {
        val count = slots.size.coerceAtLeast(1)
        val normalized = ((newIndex % count) + count) % count
        if (normalized == selectedIndex) return
        selectedIndex = normalized

        val target = angleForIndex(normalized)
        if (WheelConfigStore.reduceAnimations) {
            angleAnimator?.cancel()
            animatedAngleDeg = target
            invalidate()
            return
        }
        val start = animatedAngleDeg
        var delta = (target - start) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        val end = start + delta

        angleAnimator?.cancel()
        angleAnimator = ValueAnimator.ofFloat(start, end).apply {
            duration = if (palette.wheelStyle == ThemeWheelStyle.ROCKBOX) 65L else 110L
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { anim ->
                animatedAngleDeg = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun applyTypefaces() {
        val base = if (palette.useMonospace) Typeface.MONOSPACE else Typeface.DEFAULT
        val bold = Typeface.create(base, Typeface.BOLD)
        val normal = Typeface.create(base, Typeface.NORMAL)
        slotLabelPaint.typeface = bold
        hubTitlePaint.typeface = bold
        hubHintPaint.typeface = normal
        nowPlayingPaint.typeface = bold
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

        val compact = w <= 540f || WheelConfigStore.isCompactDisplay(context)
        scrimPaint.color = if (palette.isLight) Color.argb(148, 12, 16, 22) else Color.argb(164, 5, 8, 12)
        canvas.drawRect(0f, 0f, w, h, scrimPaint)

        val slotCount = slots.size.coerceAtLeast(4)
        val isEight = slotCount >= 8
        val style = palette.wheelStyle

        val cx = w * 0.5f
        val cy = h * 0.5f + (if (!nowPlayingText.isNullOrBlank()) (if (compact) 14f else 12f) * density else 0f)
        val maxDiameter = min(w, h) * (if (compact) 0.80f else 0.85f)
        val wheelRadius = min(maxDiameter * 0.5f, (if (compact) 148f else 174f) * density)
        val hubRadius = wheelRadius * (if (isEight) 0.32f else 0.37f)
        val ringMidRadius = (wheelRadius + hubRadius) * 0.5f
        val ringThickness = wheelRadius - hubRadius

        // Optional Now Playing HUD bar above wheel
        val np = nowPlayingText
        if (!np.isNullOrBlank()) {
            val pillH = (if (compact) 24f else 28f) * density
            val pillTop = (cy - wheelRadius - pillH - 10f * density).coerceAtLeast(10f * density)
            val pillW = min(w * 0.88f, 300f * density)
            val pillRadius = when (style) {
                ThemeWheelStyle.ROCKBOX -> 2f * density
                ThemeWheelStyle.IPOD_CLASSIC -> 7f * density
                ThemeWheelStyle.STANDARD -> pillH * 0.5f
            }
            pillRect.set(cx - pillW * 0.5f, pillTop, cx + pillW * 0.5f, pillTop + pillH)
            pillBgPaint.color = WheelConfigStore.withAlpha(palette.surfaceCard, 244)
            pillStrokePaint.color = if (style == ThemeWheelStyle.ROCKBOX) palette.accent else WheelConfigStore.withAlpha(palette.accent, 160)
            canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBgPaint)
            canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillStrokePaint)

            nowPlayingPaint.color = palette.textPrimary
            nowPlayingPaint.textSize = (if (compact) 10f else 11f) * density
            val prefix = when {
                style == ThemeWheelStyle.ROCKBOX && isPlayingNow -> "[>] "
                style == ThemeWheelStyle.ROCKBOX -> "[||] "
                isPlayingNow -> "▶  "
                else -> "❚❚ "
            }
            val ellipsized = TextUtils.ellipsize(
                prefix + np,
                nowPlayingPaint,
                pillW - 20f * density,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(ellipsized, cx, pillTop + pillH * 0.66f, nowPlayingPaint)
        }

        // Outer disc
        wheelBgPaint.color = WheelConfigStore.withAlpha(palette.wheelDiscColor, if (palette.isLight) 248 else 242)
        canvas.drawCircle(cx, cy, wheelRadius, wheelBgPaint)

        wheelRimPaint.color = palette.wheelRimColor
        wheelRimPaint.strokeWidth = (if (style == ThemeWheelStyle.IPOD_CLASSIC) 2.6f else 2f) * density
        canvas.drawCircle(cx, cy, wheelRadius, wheelRimPaint)

        // Subtle inner groove on iPod Classic click wheel
        if (style == ThemeWheelStyle.IPOD_CLASSIC) {
            dividerPaint.color = Color.argb(45, 0, 0, 0)
            canvas.drawCircle(cx, cy, wheelRadius - 2.5f * density, dividerPaint)
        }

        // Dividers
        dividerPaint.color = when (style) {
            ThemeWheelStyle.ROCKBOX -> WheelConfigStore.withAlpha(palette.borderColor, 180)
            ThemeWheelStyle.IPOD_CLASSIC -> Color.argb(42, 40, 50, 65)
            ThemeWheelStyle.STANDARD -> WheelConfigStore.withAlpha(palette.textSecondary, 36)
        }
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

        // Active selection highlight
        arcRect.set(cx - ringMidRadius, cy - ringMidRadius, cx + ringMidRadius, cy + ringMidRadius)
        if (style == ThemeWheelStyle.IPOD_CLASSIC || style == ThemeWheelStyle.ROCKBOX) {
            // Solid glossy selection wedge matching Apple blue bar or Rockbox amber highlight bar
            val sweep = sectorDeg - (if (style == ThemeWheelStyle.ROCKBOX) 3f else 6f)
            activeSectorPaint.color = palette.accent
            activeSectorPaint.strokeWidth = ringThickness * 0.92f
            canvas.drawArc(arcRect, animatedAngleDeg - sweep * 0.5f, sweep, false, activeSectorPaint)
        } else {
            val glowSweep = if (isEight) 38f else 76f
            val outerSweep = if (isEight) 34f else 68f
            quadrantGlowPaint.color = palette.accentSoft
            quadrantGlowPaint.strokeWidth = ringThickness * 0.90f
            canvas.drawArc(arcRect, animatedAngleDeg - glowSweep * 0.5f, glowSweep, false, quadrantGlowPaint)

            val outerArcRadius = wheelRadius - 4.5f * density
            arcRect.set(cx - outerArcRadius, cy - outerArcRadius, cx + outerArcRadius, cy + outerArcRadius)
            quadrantArcPaint.color = palette.accent
            quadrantArcPaint.strokeWidth = 3.5f * density
            canvas.drawArc(arcRect, animatedAngleDeg - outerSweep * 0.5f, outerSweep, false, quadrantArcPaint)
        }

        // Draw slots
        val solidBarTheme = (style == ThemeWheelStyle.IPOD_CLASSIC || style == ThemeWheelStyle.ROCKBOX)
        for (i in 0 until slotCount) {
            val slot = slots.getOrNull(i) ?: continue
            val isSelected = (i == selectedIndex)
            val rad = Math.toRadians(angleForIndex(i).toDouble())
            val slotRadius = if (isEight) ringMidRadius * 1.03f else ringMidRadius
            val sx = cx + slotRadius * cos(rad).toFloat()
            val sy = cy + slotRadius * sin(rad).toFloat()

            val iconColor = when {
                isSelected && solidBarTheme -> palette.accentTextOnFill
                isSelected -> palette.accent
                else -> palette.textSecondary
            }
            val labelColor = when {
                isSelected && solidBarTheme -> palette.accentTextOnFill
                isSelected -> palette.textPrimary
                else -> palette.textSecondary
            }

            val iconScale = if (isSelected) 1.10f else 0.94f
            val baseIcon = when {
                isEight && compact -> min(ringThickness * 0.19f, 9.5f * density)
                isEight -> min(ringThickness * 0.21f, 11.5f * density)
                compact -> min(ringThickness * 0.25f, 12.5f * density)
                else -> min(ringThickness * 0.27f, 14.5f * density)
            }
            val iconSize = baseIcon * iconScale
            val iconOffsetY = if (isEight) -5.5f * density else -7.5f * density

            RadialIconDrawer.drawActionIcon(
                canvas = canvas,
                actionType = slot.actionType,
                cx = sx,
                cy = sy + iconOffsetY,
                radius = iconSize,
                color = iconColor,
                density = density,
                iconPaint = iconPaint,
                iconFillPaint = iconFillPaint
            )

            slotLabelPaint.color = labelColor
            slotLabelPaint.textSize = when {
                isEight && compact -> (if (isSelected) 8.2f else 7.6f) * density
                isEight -> (if (isSelected) 9.4f else 8.6f) * density
                compact -> (if (isSelected) 10.2f else 9.4f) * density
                else -> (if (isSelected) 11.5f else 10.5f) * density
            }
            val maxTextWidth = if (isEight) ringThickness * 0.78f else ringThickness * 1.12f
            val label = TextUtils.ellipsize(
                slot.displayLabel,
                slotLabelPaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val textOffsetY = if (isEight) 10.5f * density else 13.5f * density
            canvas.drawText(label, sx, sy + textOffsetY, slotLabelPaint)
        }

        // Center hub
        hubBgPaint.color = palette.wheelHubColor
        canvas.drawCircle(cx, cy, hubRadius, hubBgPaint)

        hubRimPaint.color = if (style == ThemeWheelStyle.IPOD_CLASSIC) palette.wheelRimColor else WheelConfigStore.withAlpha(palette.accent, 165)
        canvas.drawCircle(cx, cy, hubRadius, hubRimPaint)

        val activeSlot = slots.getOrNull(selectedIndex)
        val activeTitle = activeSlot?.displayLabel ?: "Select"
        hubTitlePaint.color = palette.textPrimary
        hubTitlePaint.textSize = when {
            isEight && compact -> 9.8f * density
            isEight -> 11f * density
            compact -> 11.2f * density
            else -> 12.8f * density
        }
        val maxHubTextW = hubRadius * 1.64f
        val ellipsizedTitle = TextUtils.ellipsize(
            activeTitle,
            hubTitlePaint,
            maxHubTextW,
            TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(ellipsizedTitle, cx, cy - 1.5f * density, hubTitlePaint)

        hubHintPaint.color = palette.accent
        hubHintPaint.textSize = (if (compact || isEight) 7.4f else 8.4f) * density
        val hintText = if (style == ThemeWheelStyle.ROCKBOX) "[OK] RUN  [HOLD] ESC" else "OK: Run • Hold: Exit"
        canvas.drawText(hintText, cx, cy + 13f * density, hubHintPaint)
    }

    private fun angleForIndex(index: Int): Float {
        val count = slots.size.coerceAtLeast(4)
        val slot = slots.getOrNull(((index % count) + count) % count)
        if (slot != null) return slot.direction.angleDeg
        return -90f + index * (360f / count)
    }
}
