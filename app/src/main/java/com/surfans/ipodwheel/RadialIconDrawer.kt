package com.surfans.ipodwheel

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

object RadialIconDrawer {

    private val arcRect = RectF()
    private val iconPath = Path()

    fun drawActionIcon(
        canvas: Canvas,
        actionType: RadialActionType,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        density: Float,
        iconPaint: Paint,
        iconFillPaint: Paint
    ) {
        iconPaint.color = color
        iconPaint.strokeWidth = 1.9f * density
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
                canvas.drawLine(cx - b, cy - b + corner, cx - b, cy - b, iconPaint)
                canvas.drawLine(cx - b, cy - b, cx - b + corner, cy - b, iconPaint)
                canvas.drawLine(cx + b - corner, cy - b, cx + b, cy - b, iconPaint)
                canvas.drawLine(cx + b, cy - b, cx + b, cy - b + corner, iconPaint)
                canvas.drawLine(cx - b, cy + b - corner, cx - b, cy + b, iconPaint)
                canvas.drawLine(cx - b, cy + b, cx - b + corner, cy + b, iconPaint)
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
            RadialActionType.MEDIA_NEXT,
            RadialActionType.SEEK_FORWARD_15 -> {
                iconPath.reset()
                iconPath.moveTo(cx - r * 0.64f, cy - r * 0.50f)
                iconPath.lineTo(cx - r * 0.05f, cy)
                iconPath.lineTo(cx - r * 0.64f, cy + r * 0.50f)
                iconPath.close()
                canvas.drawPath(iconPath, iconFillPaint)
                if (actionType == RadialActionType.SEEK_FORWARD_15) {
                    iconPath.reset()
                    iconPath.moveTo(cx + r * 0.05f, cy - r * 0.50f)
                    iconPath.lineTo(cx + r * 0.64f, cy)
                    iconPath.lineTo(cx + r * 0.05f, cy + r * 0.50f)
                    iconPath.close()
                    canvas.drawPath(iconPath, iconFillPaint)
                } else {
                    canvas.drawLine(cx + r * 0.45f, cy - r * 0.48f, cx + r * 0.45f, cy + r * 0.48f, iconPaint)
                }
            }
            RadialActionType.MEDIA_PREV,
            RadialActionType.SEEK_BACK_15 -> {
                iconPath.reset()
                iconPath.moveTo(cx + r * 0.64f, cy - r * 0.50f)
                iconPath.lineTo(cx + r * 0.05f, cy)
                iconPath.lineTo(cx + r * 0.64f, cy + r * 0.50f)
                iconPath.close()
                canvas.drawPath(iconPath, iconFillPaint)
                if (actionType == RadialActionType.SEEK_BACK_15) {
                    iconPath.reset()
                    iconPath.moveTo(cx - r * 0.05f, cy - r * 0.50f)
                    iconPath.lineTo(cx - r * 0.64f, cy)
                    iconPath.lineTo(cx - r * 0.05f, cy + r * 0.50f)
                    iconPath.close()
                    canvas.drawPath(iconPath, iconFillPaint)
                } else {
                    canvas.drawLine(cx - r * 0.45f, cy - r * 0.48f, cx - r * 0.45f, cy + r * 0.48f, iconPaint)
                }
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
            RadialActionType.BRIGHTNESS_UP,
            RadialActionType.BRIGHTNESS_DOWN -> {
                canvas.drawCircle(cx, cy, r * 0.36f, iconPaint)
                for (i in 0 until 8) {
                    val a = Math.toRadians((i * 45).toDouble())
                    val inner = r * 0.54f
                    val outer = if (actionType == RadialActionType.BRIGHTNESS_UP) r * 0.85f else r * 0.68f
                    canvas.drawLine(
                        cx + inner * cos(a).toFloat(),
                        cy + inner * sin(a).toFloat(),
                        cx + outer * cos(a).toFloat(),
                        cy + outer * sin(a).toFloat(),
                        iconPaint
                    )
                }
            }
            RadialActionType.KEEP_SCREEN_ON -> {
                arcRect.set(cx - r * 0.48f, cy - r * 0.58f, cx + r * 0.48f, cy + r * 0.38f)
                canvas.drawArc(arcRect, 125f, 290f, false, iconPaint)
                canvas.drawLine(cx - r * 0.24f, cy + r * 0.46f, cx + r * 0.24f, cy + r * 0.46f, iconPaint)
                canvas.drawLine(cx - r * 0.18f, cy + r * 0.68f, cx + r * 0.18f, cy + r * 0.68f, iconPaint)
            }
            RadialActionType.POCKET_LOCK -> {
                val b = r * 0.58f
                canvas.drawRoundRect(cx - b, cy - r * 0.08f, cx + b, cy + r * 0.68f, 3f * density, 3f * density, iconPaint)
                arcRect.set(cx - r * 0.36f, cy - r * 0.66f, cx + r * 0.36f, cy + r * 0.10f)
                canvas.drawArc(arcRect, 180f, 180f, false, iconPaint)
            }
            RadialActionType.OPEN_SURFI_SETTINGS -> {
                canvas.drawLine(cx - r * 0.72f, cy - r * 0.40f, cx + r * 0.72f, cy - r * 0.40f, iconPaint)
                canvas.drawLine(cx - r * 0.72f, cy, cx + r * 0.72f, cy, iconPaint)
                canvas.drawLine(cx - r * 0.72f, cy + r * 0.40f, cx + r * 0.72f, cy + r * 0.40f, iconPaint)
                canvas.drawCircle(cx - r * 0.25f, cy - r * 0.40f, r * 0.15f, iconFillPaint)
                canvas.drawCircle(cx + r * 0.25f, cy, r * 0.15f, iconFillPaint)
                canvas.drawCircle(cx - r * 0.15f, cy + r * 0.40f, r * 0.15f, iconFillPaint)
            }
            RadialActionType.LAUNCH_APP -> {
                val b = r * 0.66f
                canvas.drawRoundRect(cx - b, cy - b, cx + b, cy + b, 4f * density, 4f * density, iconPaint)
                canvas.drawLine(cx - r * 0.25f, cy + r * 0.25f, cx + r * 0.30f, cy - r * 0.30f, iconPaint)
                canvas.drawLine(cx - r * 0.05f, cy - r * 0.30f, cx + r * 0.30f, cy - r * 0.30f, iconPaint)
                canvas.drawLine(cx + r * 0.30f, cy - r * 0.30f, cx + r * 0.30f, cy + r * 0.05f, iconPaint)
            }
            RadialActionType.MUSIC_SHUFFLE -> {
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
