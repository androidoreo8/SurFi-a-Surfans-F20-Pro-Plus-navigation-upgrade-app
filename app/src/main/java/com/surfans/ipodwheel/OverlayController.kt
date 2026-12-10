package com.surfans.ipodwheel

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView

class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var highlightView: FocusHighlightView? = null
    private var bannerView: TextView? = null
    private var radialWheelView: RadialWheelView? = null

    @Volatile
    var isRadialWheelShowing: Boolean = false
        private set

    private val hideHighlightRunnable = Runnable { clearFocusHighlight() }
    private val hideBannerRunnable = Runnable { hideBanner() }

    fun showFocusHighlight(screenRect: Rect) {
        handler.post {
            try {
                val wm = windowManager ?: return@post
                val palette = WheelConfigStore.resolvePalette(context)
                val view = highlightView ?: FocusHighlightView(context, palette).also { v ->
                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.START
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                    wm.addView(v, params)
                    highlightView = v
                }
                view.updatePalette(palette)
                view.animateToTargetRect(screenRect)
                handler.removeCallbacks(hideHighlightRunnable)
                handler.postDelayed(hideHighlightRunnable, 4000L)
            } catch (_: Throwable) {
            }
        }
    }

    fun clearFocusHighlight() {
        handler.post {
            try {
                handler.removeCallbacks(hideHighlightRunnable)
                highlightView?.let { v ->
                    v.cancelAnimations()
                    windowManager?.removeViewImmediate(v)
                }
            } catch (_: Throwable) {
            } finally {
                highlightView = null
            }
        }
    }

    fun showModeBanner(text: String, highlightAccent: Boolean = true) {
        handler.post {
            try {
                val wm = windowManager ?: return@post
                hideBannerInternal()

                val palette = WheelConfigStore.resolvePalette(context)
                val density = context.resources.displayMetrics.density
                val bg = GradientDrawable().apply {
                    cornerRadius = 24f * density
                    setColor(
                        if (highlightAccent) WheelConfigStore.withAlpha(palette.surfaceCard, 240)
                        else WheelConfigStore.withAlpha(palette.surfaceDeep, 240)
                    )
                    setStroke(
                        (1.5f * density).toInt().coerceAtLeast(1),
                        if (highlightAccent) palette.accent else palette.textSecondary
                    )
                }

                val pill = TextView(context).apply {
                    this.text = text
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(palette.textPrimary)
                    setPadding(
                        (18f * density).toInt(),
                        (9f * density).toInt(),
                        (18f * density).toInt(),
                        (9f * density).toInt()
                    )
                    background = bg
                    alpha = 0f
                    scaleX = 0.92f
                    scaleY = 0.92f
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = (36f * density).toInt()
                }

                wm.addView(pill, params)
                bannerView = pill
                pill.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(150L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()

                handler.removeCallbacks(hideBannerRunnable)
                handler.postDelayed(hideBannerRunnable, 1500L)
            } catch (_: Throwable) {
            }
        }
    }

    fun showRadialWheel(slots: List<RadialSlotConfig>, initialIndex: Int) {
        isRadialWheelShowing = true
        handler.post {
            try {
                val wm = windowManager ?: return@post
                removeRadialViewImmediate()

                val palette = WheelConfigStore.resolvePalette(context)
                val view = RadialWheelView(context, palette).apply {
                    setData(palette, slots, initialIndex)
                    alpha = 0f
                    scaleX = 0.86f
                    scaleY = 0.86f
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }

                wm.addView(view, params)
                radialWheelView = view
                view.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(OvershootInterpolator(1.05f))
                    .start()
            } catch (_: Throwable) {
                isRadialWheelShowing = false
            }
        }
    }

    fun updateRadialSelection(index: Int) {
        handler.post {
            try {
                radialWheelView?.setSelectedIndexAnimated(index)
            } catch (_: Throwable) {
            }
        }
    }

    fun hideRadialWheel() {
        isRadialWheelShowing = false
        handler.post {
            try {
                val view = radialWheelView ?: return@post
                view.animate().cancel()
                view.animate()
                    .alpha(0f)
                    .scaleX(0.90f)
                    .scaleY(0.90f)
                    .setDuration(120L)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction {
                        try {
                            if (radialWheelView === view) {
                                windowManager?.removeViewImmediate(view)
                                radialWheelView = null
                            }
                        } catch (_: Throwable) {
                            radialWheelView = null
                        }
                    }
                    .start()
            } catch (_: Throwable) {
                removeRadialViewImmediate()
            }
        }
    }

    fun destroy() {
        clearFocusHighlight()
        hideBanner()
        isRadialWheelShowing = false
        handler.post { removeRadialViewImmediate() }
    }

    private fun removeRadialViewImmediate() {
        try {
            radialWheelView?.let { v ->
                v.animate().cancel()
                windowManager?.removeViewImmediate(v)
            }
        } catch (_: Throwable) {
        } finally {
            radialWheelView = null
        }
    }

    private fun hideBanner() {
        handler.post { hideBannerInternal() }
    }

    private fun hideBannerInternal() {
        try {
            handler.removeCallbacks(hideBannerRunnable)
            bannerView?.let { v ->
                v.animate().cancel()
                windowManager?.removeViewImmediate(v)
            }
        } catch (_: Throwable) {
        } finally {
            bannerView = null
        }
    }

    private class FocusHighlightView(
        context: Context,
        private var palette: MaterialYouPalette
    ) : View(context) {

        private val density = resources.displayMetrics.density
        private val currentScreenRect = RectF()
        private val startScreenRect = RectF()
        private val targetScreenRect = RectF()
        private val drawRect = RectF()
        private val locationOnScreen = IntArray(2)
        private var rectAnimator: ValueAnimator? = null

        private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f * density
        }

        private val midGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5.5f * density
        }

        private val coreStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
        }

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        init {
            applyPalettePaints()
        }

        fun updatePalette(newPalette: MaterialYouPalette) {
            palette = newPalette
            applyPalettePaints()
        }

        private fun applyPalettePaints() {
            outerGlowPaint.color = WheelConfigStore.withAlpha(palette.accent, 34)
            midGlowPaint.color = WheelConfigStore.withAlpha(palette.accent, 78)
            coreStrokePaint.color = palette.accent
            fillPaint.color = WheelConfigStore.withAlpha(palette.accent, 28)
        }

        fun animateToTargetRect(rect: Rect) {
            rectAnimator?.cancel()
            val newTarget = RectF(rect)
            if (currentScreenRect.isEmpty) {
                currentScreenRect.set(newTarget)
                targetScreenRect.set(newTarget)
                alpha = 0f
                animate().alpha(1f).setDuration(110L).start()
                invalidate()
                return
            }

            startScreenRect.set(currentScreenRect)
            targetScreenRect.set(newTarget)
            rectAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 125L
                interpolator = DecelerateInterpolator(1.8f)
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    currentScreenRect.set(
                        lerp(startScreenRect.left, targetScreenRect.left, t),
                        lerp(startScreenRect.top, targetScreenRect.top, t),
                        lerp(startScreenRect.right, targetScreenRect.right, t),
                        lerp(startScreenRect.bottom, targetScreenRect.bottom, t)
                    )
                    invalidate()
                }
                start()
            }
        }

        fun cancelAnimations() {
            rectAnimator?.cancel()
            rectAnimator = null
            animate().cancel()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (currentScreenRect.isEmpty) return
            getLocationOnScreen(locationOnScreen)
            val offsetX = -locationOnScreen[0].toFloat()
            val offsetY = -locationOnScreen[1].toFloat()
            drawRect.set(
                currentScreenRect.left + offsetX,
                currentScreenRect.top + offsetY,
                currentScreenRect.right + offsetX,
                currentScreenRect.bottom + offsetY
            )
            val radius = 12f * density
            canvas.drawRoundRect(drawRect, radius, radius, fillPaint)
            canvas.drawRoundRect(drawRect, radius, radius, outerGlowPaint)
            canvas.drawRoundRect(drawRect, radius, radius, midGlowPaint)
            canvas.drawRoundRect(drawRect, radius, radius, coreStrokePaint)
        }

        private fun lerp(start: Float, end: Float, t: Float): Float =
            start + (end - start) * t
    }
}
