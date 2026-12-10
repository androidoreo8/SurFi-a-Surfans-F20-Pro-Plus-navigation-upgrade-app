package com.surfans.ipodwheel

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
    private var animatedAngleDeg: Float = -90f
    private var angleAnimator: ValueAnimator? = null

    private val density = resources.displayMetrics.density

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(148, 6, 9, 13)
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

    private val arcRect = RectF()
    private val iconPath = Path()

    fun setData(
        newPalette: MaterialYouPalette,
        newSlots: List<RadialSlotConfig>,
        initialIndex: Int
    ) {
        palette = newPalette
        slots = newSlots
        selectedIndex = ((initialIndex % 4) + 4) % 4
        animatedAngleDeg = angleForIndex(selectedIndex)
        invalidate()
    }

    fun setSelectedIndexAnimated(newIndex: Int) {
        val normalized = ((newIndex % 4) + 4) % 4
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
            duration = 120L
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

        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxDiameter = min(w, h) * 0.84f
        val wheelRadius = min(maxDiameter * 0.5f, 168f * density)
        val hubRadius = wheelRadius * 0.37f
        val ringMidRadius = (wheelRadius + hubRadius) * 0.5f
        val ringThickness = wheelRadius - hubRadius

        // Outer iPod-inspired frosted disc
        wheelBgPaint.color = WheelConfigStore.withAlpha(palette.surfaceDeep, 240)
        canvas.drawCircle(cx, cy, wheelRadius, wheelBgPaint)

        wheelRimPaint.color = WheelConfigStore.withAlpha(palette.textSecondary, 70)
        canvas.drawCircle(cx, cy, wheelRadius, wheelRimPaint)

        // Subtle diagonal quadrant dividers (45, 135, 225, 315 degrees)
        dividerPaint.color = WheelConfigStore.withAlpha(palette.textSecondary, 36)
        for (deg in listOf(45f, 135f, 225f, 315f)) {
            val rad = Math.toRadians(deg.toDouble())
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

        // Animated active quadrant arc highlight
        arcRect.set(
            cx - ringMidRadius,
            cy - ringMidRadius,
            cx + ringMidRadius,
            cy + ringMidRadius
        )
        quadrantGlowPaint.color = WheelConfigStore.withAlpha(palette.accent, 42)
        quadrantGlowPaint.strokeWidth = ringThickness * 0.90f
        canvas.drawArc(arcRect, animatedAngleDeg - 38f, 76f, false, quadrantGlowPaint)

        val outerArcRadius = wheelRadius - 5f * density
        arcRect.set(
            cx - outerArcRadius,
            cy - outerArcRadius,
            cx + outerArcRadius,
            cy + outerArcRadius
        )
        quadrantArcPaint.color = palette.accent
        quadrantArcPaint.strokeWidth = 3.5f * density
        canvas.drawArc(arcRect, animatedAngleDeg - 34f, 68f, false, quadrantArcPaint)

        // Draw 4 cardinal slots (Top=0, Right=1, Bottom=2, Left=3)
        for (i in 0 until 4) {
            val slot = slots.getOrNull(i) ?: continue
            val isSelected = (i == selectedIndex)
            val rad = Math.toRadians(angleForIndex(i).toDouble())
            val slotCx = cx + ringMidRadius * cos(rad).toFloat()
            val slotCy = cy + ringMidRadius * sin(rad).toFloat()

            val color = if (isSelected) palette.accent else palette.textSecondary
            val iconScale = if (isSelected) 1.12f else 0.94f
            val iconSize = min(ringThickness * 0.28f, 15f * density) * iconScale

            drawActionIcon(
                canvas = canvas,
                actionType = slot.actionType,
                cx = slotCx,
                cy = slotCy - 8f * density,
                radius = iconSize,
                color = color
            )

            slotLabelPaint.color = if (isSelected) palette.textPrimary else palette.textSecondary
            slotLabelPaint.textSize = (if (isSelected) 11.5f else 10.5f) * density
            val maxTextWidth = ringThickness * 1.15f
            val label = TextUtils.ellipsize(
                slot.displayLabel,
                slotLabelPaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(label, slotCx, slotCy + 14f * density, slotLabelPaint)
        }

        // Center hub (classic iPod center button)
        hubBgPaint.color = palette.surfaceCard
        canvas.drawCircle(cx, cy, hubRadius, hubBgPaint)

        hubRimPaint.color = WheelConfigStore.withAlpha(palette.accent, 150)
        canvas.drawCircle(cx, cy, hubRadius, hubRimPaint)

        val activeSlot = slots.getOrNull(selectedIndex)
        val activeTitle = activeSlot?.displayLabel ?: "Select"
        hubTitlePaint.color = palette.textPrimary
        hubTitlePaint.textSize = 13f * density
        val maxHubTextW = hubRadius * 1.65f
        val ellipsizedTitle = TextUtils.ellipsize(
            activeTitle,
            hubTitlePaint,
            maxHubTextW,
            TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(ellipsizedTitle, cx, cy - 2f * density, hubTitlePaint)

        hubHintPaint.color = palette.accent
        hubHintPaint.textSize = 8.5f * density
        canvas.drawText("OK: Run • Hold: Exit", cx, cy + 15f * density, hubHintPaint)
    }

    private fun angleForIndex(index: Int): Float = when (((index % 4) + 4) % 4) {
        0 -> -90f // Top
        1 -> 0f   // Right
        2 -> 90f  // Bottom
        else -> 180f // Left
    }

    private fun drawActionIcon(
        canvas: Canvas,
        actionType: RadialActionType,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int
    ) {
        iconPaint.color = color
        iconPaint.strokeWidth = 2f * density
        iconFillPaint.color = color
        val r = radius

        when (actionType) {
            RadialActionType.QUICK_SETTINGS -> {
                canvas.drawCircle(cx, cy, r * 0.42f, iconPaint)
                for (i in 0 until 6) {
                    val a = Math.toRadians((i * 60).toDouble())
                    canvas.drawLine(
                        cx + r * 0.58f * cos(a).toFloat(),
                        cy + r * 0.58f * sin(a).toFloat(),
                        cx + r * 0.92f * cos(a).toFloat(),
                        cy + r * 0.92f * sin(a).toFloat(),
                        iconPaint
                    )
                }
            }
            RadialActionType.NOTIFICATIONS -> {
                iconPath.reset()
                iconPath.moveTo(cx - r * 0.55f, cy + r * 0.35f)
                iconPath.lineTo(cx - r * 0.42f, cy - r * 0.20f)
                iconPath.quadTo(cx, cy - r * 0.95f, cx + r * 0.42f, cy - r * 0.20f)
                iconPath.lineTo(cx + r * 0.55f, cy + r * 0.35f)
                iconPath.close()
                canvas.drawPath(iconPath, iconPaint)
                canvas.drawLine(cx - r * 0.72f, cy + r * 0.35f, cx + r * 0.72f, cy + r * 0.35f, iconPaint)
                canvas.drawCircle(cx, cy + r * 0.62f, r * 0.14f, iconFillPaint)
            }
            RadialActionType.LOCK_SCREEN -> {
                arcRect.set(cx - r * 0.68f, cy - r * 0.62f, cx + r * 0.68f, cy + r * 0.74f)
                canvas.drawArc(arcRect, -55f, 290f, false, iconPaint)
                canvas.drawLine(cx, cy - r * 0.85f, cx, cy - r * 0.10f, iconPaint)
            }
            RadialActionType.SCREENSHOT -> {
                val b = r * 0.72f
                val corner = r * 0.34f
                // Top-left corner
                canvas.drawLine(cx - b, cy - b + corner, cx - b, cy - b, iconPaint)
                canvas.drawLine(cx - b, cy - b, cx - b + corner, cy - b, iconPaint)
                // Top-right corner
                canvas.drawLine(cx + b - corner, cy - b, cx + b, cy - b, iconPaint)
                canvas.drawLine(cx + b, cy - b, cx + b, cy - b + corner, iconPaint)
                // Bottom-left corner
                canvas.drawLine(cx - b, cy + b - corner, cx - b, cy + b, iconPaint)
                canvas.drawLine(cx - b, cy + b, cx - b + corner, cy + b, iconPaint)
                // Bottom-right corner
                canvas.drawLine(cx + b - corner, cy + b, cx + b, cy + b, iconPaint)
                canvas.drawLine(cx + b, cy + b - corner, cx + b, cy + b, iconPaint)
                canvas.drawCircle(cx, cy, r * 0.22f, iconPaint)
            }
            RadialActionType.TOGGLE_SWIPE_MODE -> {
                canvas.drawLine(cx - r * 0.75f, cy - r * 0.28f, cx + r * 0.75f, cy - r * 0.28f, iconPaint)
                canvas.drawLine(cx + r * 0.40f, cy - r * 0.58f, cx + r * 0.75f, cy - r * 0.28f, iconPaint)
                canvas.drawLine(cx + r * 0.75f, cy + r * 0.28f, cx - r * 0.75f, cy + r * 0.28f, iconPaint)
                canvas.drawLine(cx - r * 0.40f, cy + r * 0.58f, cx - r * 0.75f, cy + r * 0.28f, iconPaint)
            }
            RadialActionType.TOGGLE_AXIS -> {
                canvas.drawLine(cx, cy - r * 0.75f, cx, cy + r * 0.75f, iconPaint)
                canvas.drawLine(cx - r * 0.32f, cy - r * 0.42f, cx, cy - r * 0.75f, iconPaint)
                canvas.drawLine(cx + r * 0.32f, cy - r * 0.42f, cx, cy - r * 0.75f, iconPaint)
                canvas.drawLine(cx - r * 0.32f, cy + r * 0.42f, cx, cy + r * 0.75f, iconPaint)
                canvas.drawLine(cx + r * 0.32f, cy + r * 0.42f, cx, cy + r * 0.75f, iconPaint)
            }
            RadialActionType.RECENTS -> {
                val b = r * 0.62f
                canvas.drawRoundRect(cx - b, cy - b, cx + b, cy + b, 3f * density, 3f * density, iconPaint)
            }
            RadialActionType.BACK -> {
                canvas.drawLine(cx + r * 0.35f, cy - r * 0.62f, cx - r * 0.42f, cy, iconPaint)
                canvas.drawLine(cx - r * 0.42f, cy, cx + r * 0.35f, cy + r * 0.62f, iconPaint)
            }
            RadialActionType.HOME -> {
                iconPath.reset()
                iconPath.moveTo(cx - r * 0.72f, cy)
                iconPath.lineTo(cx, cy - r * 0.68f)
                iconPath.lineTo(cx + r * 0.72f, cy)
                iconPath.moveTo(cx - r * 0.48f, cy)
                iconPath.lineTo(cx - r * 0.48f, cy + r * 0.64f)
                iconPath.lineTo(cx + r * 0.48f, cy + r * 0.64f)
                iconPath.lineTo(cx + r * 0.48f, cy)
                canvas.drawPath(iconPath, iconPaint)
            }
            RadialActionType.MEDIA_PLAY_PAUSE -> {
                iconPath.reset()
                iconPath.moveTo(cx - r * 0.62f, cy - r * 0.55f)
                iconPath.lineTo(cx + r * 0.05f, cy)
                iconPath.lineTo(cx - r * 0.62f, cy + r * 0.55f)
                iconPath.close()
                canvas.drawPath(iconPath, iconFillPaint)
                canvas.drawLine(cx + r * 0.32f, cy - r * 0.52f, cx + r * 0.32f, cy + r * 0.52f, iconPaint)
                canvas.drawLine(cx + r * 0.65f, cy - r * 0.52f, cx + r * 0.65f, cy + r * 0.52f, iconPaint)
            }
            RadialActionType.MUTE_TOGGLE -> {
                iconPath.reset()
                iconPath.moveTo(cx - r * 0.68f, cy - r * 0.26f)
                iconPath.lineTo(cx - r * 0.32f, cy - r * 0.26f)
                iconPath.lineTo(cx + r * 0.14f, cy - r * 0.62f)
                iconPath.lineTo(cx + r * 0.14f, cy + r * 0.62f)
                iconPath.lineTo(cx - r * 0.32f, cy + r * 0.26f)
                iconPath.lineTo(cx - r * 0.68f, cy + r * 0.26f)
                iconPath.close()
                canvas.drawPath(iconPath, iconPaint)
                canvas.drawLine(cx + r * 0.38f, cy - r * 0.28f, cx + r * 0.78f, cy + r * 0.28f, iconPaint)
                canvas.drawLine(cx + r * 0.78f, cy - r * 0.28f, cx + r * 0.38f, cy + r * 0.28f, iconPaint)
            }
            RadialActionType.LAUNCH_APP -> {
                val b = r * 0.66f
                canvas.drawRoundRect(cx - b, cy - b, cx + b, cy + b, 4f * density, 4f * density, iconPaint)
                canvas.drawLine(cx - r * 0.25f, cy + r * 0.25f, cx + r * 0.30f, cy - r * 0.30f, iconPaint)
                canvas.drawLine(cx - r * 0.05f, cy - r * 0.30f, cx + r * 0.30f, cy - r * 0.30f, iconPaint)
                canvas.drawLine(cx + r * 0.30f, cy - r * 0.30f, cx + r * 0.30f, cy + r * 0.05f, iconPaint)
            }
            RadialActionType.MUSIC_SHUFFLE -> {
                // Crossing shuffle arrows
                canvas.drawLine(cx - r * 0.72f, cy + r * 0.40f, cx + r * 0.72f, cy - r * 0.40f, iconPaint)
                canvas.drawLine(cx - r * 0.72f, cy - r * 0.40f, cx - r * 0.16f, cy - r * 0.09f, iconPaint)
                canvas.drawLine(cx + r * 0.16f, cy + r * 0.09f, cx + r * 0.72f, cy + r * 0.40f, iconPaint)
                canvas.drawLine(cx + r * 0.42f, cy - r * 0.56f, cx + r * 0.72f, cy - r * 0.40f, iconPaint)
                canvas.drawLine(cx + r * 0.48f, cy - r * 0.10f, cx + r * 0.72f, cy - r * 0.40f, iconPaint)
                canvas.drawLine(cx + r * 0.42f, cy + r * 0.56f, cx + r * 0.72f, cy + r * 0.40f, iconPaint)
                canvas.drawLine(cx + r * 0.48f, cy + r * 0.10f, cx + r * 0.72f, cy + r * 0.40f, iconPaint)
            }
            RadialActionType.MUSIC_REPEAT -> {
                arcRect.set(cx - r * 0.68f, cy - r * 0.54f, cx + r * 0.68f, cy + r * 0.54f)
                canvas.drawRoundRect(arcRect, r * 0.35f, r * 0.35f, iconPaint)
                canvas.drawLine(cx + r * 0.18f, cy - r * 0.74f, cx + r * 0.45f, cy - r * 0.54f, iconPaint)
                canvas.drawLine(cx + r * 0.18f, cy - r * 0.34f, cx + r * 0.45f, cy - r * 0.54f, iconPaint)
            }
            RadialActionType.MUSIC_LIKE -> {
                iconPath.reset()
                iconPath.moveTo(cx, cy + r * 0.68f)
                iconPath.cubicTo(
                    cx - r * 0.92f, cy + r * 0.10f,
                    cx - r * 0.72f, cy - r * 0.75f,
                    cx, cy - r * 0.25f
                )
                iconPath.cubicTo(
                    cx + r * 0.72f, cy - r * 0.75f,
                    cx + r * 0.92f, cy + r * 0.10f,
                    cx, cy + r * 0.68f
                )
                iconPath.close()
                canvas.drawPath(iconPath, iconPaint)
            }
            RadialActionType.MUSIC_ADD_PLAYLIST -> {
                canvas.drawLine(cx - r * 0.72f, cy - r * 0.42f, cx + r * 0.28f, cy - r * 0.42f, iconPaint)
                canvas.drawLine(cx - r * 0.72f, cy, cx + r * 0.10f, cy, iconPaint)
                canvas.drawLine(cx - r * 0.72f, cy + r * 0.42f, cx + r * 0.10f, cy + r * 0.42f, iconPaint)
                canvas.drawLine(cx + r * 0.48f, cy - r * 0.10f, cx + r * 0.48f, cy + r * 0.62f, iconPaint)
                canvas.drawLine(cx + r * 0.14f, cy + r * 0.26f, cx + r * 0.82f, cy + r * 0.26f, iconPaint)
            }
            RadialActionType.MUSIC_LIBRARY -> {
                canvas.drawLine(cx - r * 0.55f, cy - r * 0.58f, cx - r * 0.55f, cy + r * 0.58f, iconPaint)
                canvas.drawLine(cx - r * 0.15f, cy - r * 0.58f, cx - r * 0.15f, cy + r * 0.58f, iconPaint)
                canvas.drawLine(cx + r * 0.25f, cy - r * 0.50f, cx + r * 0.62f, cy + r * 0.55f, iconPaint)
            }
            RadialActionType.MUSIC_QUEUE -> {
                canvas.drawLine(cx - r * 0.68f, cy - r * 0.46f, cx + r * 0.68f, cy - r * 0.46f, iconPaint)
                canvas.drawLine(cx - r * 0.68f, cy, cx + r * 0.68f, cy, iconPaint)
                canvas.drawLine(cx - r * 0.68f, cy + r * 0.46f, cx + r * 0.68f, cy + r * 0.46f, iconPaint)
            }
            RadialActionType.MUSIC_SEARCH -> {
                canvas.drawCircle(cx - r * 0.14f, cy - r * 0.14f, r * 0.48f, iconPaint)
                canvas.drawLine(cx + r * 0.20f, cy + r * 0.20f, cx + r * 0.68f, cy + r * 0.68f, iconPaint)
            }
            RadialActionType.MUSIC_CUSTOM_LABEL -> {
                val b = r * 0.68f
                canvas.drawRoundRect(cx - b, cy - r * 0.48f, cx + b, cy + r * 0.48f, 4f * density, 4f * density, iconPaint)
                canvas.drawCircle(cx - r * 0.30f, cy, r * 0.10f, iconFillPaint)
                canvas.drawCircle(cx, cy, r * 0.10f, iconFillPaint)
                canvas.drawCircle(cx + r * 0.30f, cy, r * 0.10f, iconFillPaint)
            }
            RadialActionType.SCREEN_TAP_MACRO -> {
                canvas.drawCircle(cx, cy, r * 0.66f, iconPaint)
                canvas.drawCircle(cx, cy, r * 0.24f, iconFillPaint)
            }
        }
    }
}
