package com.surfans.ipodwheel

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView

class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var highlightView: FocusHighlightView? = null
    private var bannerView: TextView? = null
    private var radialWheelView: RadialWheelView? = null
    private var tapCaptureBar: View? = null
    private var tapCaptureScrim: View? = null
    private var keepAwakeView: View? = null

    @Volatile
    var isRadialWheelShowing: Boolean = false
        private set

    @Volatile
    var isTapCaptureActive: Boolean = false
        private set

    @Volatile
    var isKeepScreenOnActive: Boolean = false
        private set

    private val highlightLock = Any()
    private val pendingHighlightRect = Rect()
    private var highlightUpdatePending = false

    private val hideHighlightRunnable = Runnable { clearFocusHighlight() }
    private val hideBannerRunnable = Runnable { hideBanner() }

    private val clearHighlightRunnable = Runnable {
        try {
            handler.removeCallbacks(hideHighlightRunnable)
            highlightView?.let { v ->
                v.cancelAnimations()
                v.resetRect()
                v.invalidate()
            }
        } catch (_: Throwable) {
        }
    }

    private val showHighlightRunnable = Runnable {
        highlightUpdatePending = false
        val targetCopy = synchronized(highlightLock) {
            Rect(pendingHighlightRect)
        }
        if (targetCopy.isEmpty) return@Runnable
        try {
            val wm = windowManager ?: return@Runnable
            val palette = WheelConfigStore.resolvePalette(context)
            val view = highlightView ?: FocusHighlightView(context, palette).also { v ->
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                }
                wm.addView(v, params)
                highlightView = v
            }
            view.updatePalette(palette)
            view.animateToTargetRect(targetCopy, snapImmediately = WheelConfigStore.reduceAnimations)
            handler.removeCallbacks(hideHighlightRunnable)
            handler.postDelayed(hideHighlightRunnable, 4000L)
        } catch (_: Throwable) {
        }
    }

    fun showFocusHighlight(screenRect: Rect) {
        synchronized(highlightLock) {
            pendingHighlightRect.set(screenRect)
            if (highlightUpdatePending) return
            highlightUpdatePending = true
        }
        handler.removeCallbacks(clearHighlightRunnable)
        handler.post(showHighlightRunnable)
    }

    fun clearFocusHighlight() {
        synchronized(highlightLock) {
            pendingHighlightRect.setEmpty()
            highlightUpdatePending = false
        }
        handler.removeCallbacks(showHighlightRunnable)
        handler.removeCallbacks(clearHighlightRunnable)
        handler.post(clearHighlightRunnable)
    }

    fun showModeBanner(text: String, highlightAccent: Boolean = true) {
        handler.post {
            try {
                val wm = windowManager ?: return@post
                hideBannerInternal()

                val palette = WheelConfigStore.resolvePalette(context)
                val density = context.resources.displayMetrics.density
                val compact = WheelConfigStore.isCompactDisplay(context)
                val style = palette.wheelStyle
                val corner = when (style) {
                    ThemeWheelStyle.ROCKBOX -> 2f * density
                    ThemeWheelStyle.IPOD_CLASSIC -> 8f * density
                    ThemeWheelStyle.STANDARD -> 24f * density
                }
                val bg = GradientDrawable().apply {
                    cornerRadius = corner
                    setColor(
                        if (highlightAccent) WheelConfigStore.withAlpha(palette.surfaceCard, 244)
                        else WheelConfigStore.withAlpha(palette.surfaceDeep, 244)
                    )
                    setStroke(
                        (1.5f * density).toInt().coerceAtLeast(1),
                        if (highlightAccent) palette.accent else palette.borderColor
                    )
                }

                val reduceAnim = WheelConfigStore.reduceAnimations
                val formattedText = if (style == ThemeWheelStyle.ROCKBOX) "[ ${text.uppercase()} ]" else text
                val pill = TextView(context).apply {
                    this.text = formattedText
                    textSize = if (compact) 11.5f else 13f
                    typeface = Typeface.create(
                        if (palette.useMonospace) Typeface.MONOSPACE else Typeface.DEFAULT,
                        Typeface.BOLD
                    )
                    setTextColor(palette.textPrimary)
                    setPadding(
                        ((if (compact) 14f else 18f) * density).toInt(),
                        ((if (compact) 7f else 9f) * density).toInt(),
                        ((if (compact) 14f else 18f) * density).toInt(),
                        ((if (compact) 7f else 9f) * density).toInt()
                    )
                    background = bg
                    if (reduceAnim) {
                        alpha = 1f
                        scaleX = 1f
                        scaleY = 1f
                    } else {
                        alpha = 0f
                        scaleX = 0.92f
                        scaleY = 0.92f
                    }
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
                    y = ((if (compact) 22f else 36f) * density).toInt()
                }

                wm.addView(pill, params)
                bannerView = pill
                if (!reduceAnim) {
                    pill.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(140L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }

                handler.removeCallbacks(hideBannerRunnable)
                handler.postDelayed(hideBannerRunnable, 1500L)
            } catch (_: Throwable) {
            }
        }
    }

    fun showRadialWheel(
        slots: List<RadialSlotConfig>,
        initialIndex: Int,
        nowPlaying: Pair<String, Boolean>? = null
    ) {
        isRadialWheelShowing = true
        handler.post {
            try {
                val wm = windowManager ?: return@post
                removeRadialViewImmediate()

                val palette = WheelConfigStore.resolvePalette(context)
                val reduceAnim = WheelConfigStore.reduceAnimations
                val view = RadialWheelView(context, palette).apply {
                    setData(palette, slots, initialIndex, nowPlaying)
                    if (reduceAnim) {
                        alpha = 1f
                        scaleX = 1f
                        scaleY = 1f
                    } else {
                        alpha = 0f
                        scaleX = 0.86f
                        scaleY = 0.86f
                    }
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                }

                wm.addView(view, params)
                radialWheelView = view
                if (!reduceAnim) {
                    view.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(160L)
                        .setInterpolator(OvershootInterpolator(1.05f))
                        .start()
                }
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
                if (WheelConfigStore.reduceAnimations) {
                    windowManager?.removeViewImmediate(view)
                    radialWheelView = null
                    return@post
                }
                view.animate()
                    .alpha(0f)
                    .scaleX(0.90f)
                    .scaleY(0.90f)
                    .setDuration(110L)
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

    fun startTapCapture(
        direction: CardinalDirection,
        onCaptured: (Float, Float) -> Unit,
        onCancelled: () -> Unit
    ) {
        isTapCaptureActive = true
        handler.post {
            try {
                val wm = windowManager ?: return@post
                removeTapCaptureViewsImmediate()

                val palette = WheelConfigStore.resolvePalette(context)
                val d = context.resources.displayMetrics.density

                val barBg = GradientDrawable().apply {
                    cornerRadius = 22f * d
                    setColor(WheelConfigStore.withAlpha(palette.surfaceDeep, 244))
                    setStroke((1.5f * d).toInt().coerceAtLeast(1), palette.accent)
                }

                val bar = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = barBg
                    setPadding((14f * d).toInt(), (8f * d).toInt(), (10f * d).toInt(), (8f * d).toInt())
                }

                val armBg = GradientDrawable().apply {
                    cornerRadius = 16f * d
                    setColor(palette.accent)
                }
                val armBtn = TextView(context).apply {
                    text = "Arm Tap (${direction.label})"
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#081318"))
                    background = armBg
                    setPadding((12f * d).toInt(), (7f * d).toInt(), (12f * d).toInt(), (7f * d).toInt())
                    setOnClickListener {
                        showTapCaptureScrim(direction, onCaptured, onCancelled)
                    }
                }

                val cancelBtn = TextView(context).apply {
                    text = "Cancel"
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(palette.textSecondary)
                    setPadding((12f * d).toInt(), (7f * d).toInt(), (8f * d).toInt(), (7f * d).toInt())
                    setOnClickListener {
                        cancelTapCapture()
                        onCancelled()
                    }
                }

                bar.addView(armBtn)
                bar.addView(cancelBtn)

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = (28f * d).toInt()
                }

                wm.addView(bar, params)
                tapCaptureBar = bar
            } catch (_: Throwable) {
                isTapCaptureActive = false
            }
        }
    }

    private fun showTapCaptureScrim(
        direction: CardinalDirection,
        onCaptured: (Float, Float) -> Unit,
        onCancelled: () -> Unit
    ) {
        try {
            val wm = windowManager ?: return
            removeTapCaptureViewsImmediate()

            val palette = WheelConfigStore.resolvePalette(context)
            val d = context.resources.displayMetrics.density

            val scrim = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.argb(120, 6, 12, 18))
            }

            val promptBg = GradientDrawable().apply {
                cornerRadius = 18f * d
                setColor(WheelConfigStore.withAlpha(palette.surfaceCard, 240))
                setStroke((1.5f * d).toInt().coerceAtLeast(1), palette.accent)
            }
            val prompt = TextView(context).apply {
                text = "Tap the exact button for ${direction.label}"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(palette.textPrimary)
                background = promptBg
                setPadding((18f * d).toInt(), (10f * d).toInt(), (18f * d).toInt(), (10f * d).toInt())
            }
            scrim.addView(prompt)

            scrim.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    val b = wm.currentWindowMetrics.bounds
                    val w = b.width().toFloat().coerceAtLeast(1f)
                    val h = b.height().toFloat().coerceAtLeast(1f)
                    val xRatio = ((event.rawX - b.left) / w).coerceIn(0.02f, 0.98f)
                    val yRatio = ((event.rawY - b.top) / h).coerceIn(0.02f, 0.98f)
                    cancelTapCapture()
                    onCaptured(xRatio, yRatio)
                    val pctX = (xRatio * 100).toInt()
                    val pctY = (yRatio * 100).toInt()
                    showModeBanner("Saved ${direction.label} Tap ($pctX%, $pctY%)", highlightAccent = true)
                    true
                } else {
                    true
                }
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }

            wm.addView(scrim, params)
            tapCaptureScrim = scrim
        } catch (_: Throwable) {
            cancelTapCapture()
            onCancelled()
        }
    }

    fun cancelTapCapture() {
        isTapCaptureActive = false
        handler.post { removeTapCaptureViewsImmediate() }
    }

    fun toggleKeepScreenOn(): Boolean {
        val next = !isKeepScreenOnActive
        isKeepScreenOnActive = next
        handler.post {
            try {
                val wm = windowManager ?: return@post
                keepAwakeView?.let {
                    try {
                        wm.removeViewImmediate(it)
                    } catch (_: Throwable) {
                    }
                    keepAwakeView = null
                }
                if (next) {
                    val v = View(context)
                    val params = WindowManager.LayoutParams(
                        1,
                        1,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.START
                    }
                    wm.addView(v, params)
                    keepAwakeView = v
                }
            } catch (_: Throwable) {
                isKeepScreenOnActive = false
            }
        }
        return next
    }

    fun destroy() {
        hideBanner()
        isRadialWheelShowing = false
        isTapCaptureActive = false
        isKeepScreenOnActive = false
        handler.post {
            handler.removeCallbacks(hideHighlightRunnable)
            try {
                highlightView?.let { v ->
                    v.cancelAnimations()
                    windowManager?.removeViewImmediate(v)
                }
            } catch (_: Throwable) {
            } finally {
                highlightView = null
            }
            removeRadialViewImmediate()
            removeTapCaptureViewsImmediate()
            try {
                keepAwakeView?.let { windowManager?.removeViewImmediate(it) }
            } catch (_: Throwable) {
            } finally {
                keepAwakeView = null
            }
        }
    }

    private fun removeTapCaptureViewsImmediate() {
        try {
            tapCaptureBar?.let { windowManager?.removeViewImmediate(it) }
        } catch (_: Throwable) {
        } finally {
            tapCaptureBar = null
        }
        try {
            tapCaptureScrim?.let { windowManager?.removeViewImmediate(it) }
        } catch (_: Throwable) {
        } finally {
            tapCaptureScrim = null
        }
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

        private val rectAnimator: ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 95L
            interpolator = DecelerateInterpolator(1.6f)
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
        }

        init {
            applyPalettePaints()
        }

        fun updatePalette(newPalette: MaterialYouPalette) {
            if (palette.themeId == newPalette.themeId && palette.accent == newPalette.accent) {
                return
            }
            palette = newPalette
            applyPalettePaints()
        }

        private fun applyPalettePaints() {
            midGlowPaint.color = WheelConfigStore.withAlpha(palette.accent, 78)
            coreStrokePaint.color = palette.accent
            fillPaint.color = WheelConfigStore.withAlpha(palette.accent, 28)
        }

        fun animateToTargetRect(rect: Rect, snapImmediately: Boolean) {
            val newTarget = RectF(rect)
            if (snapImmediately) {
                rectAnimator.cancel()
                animate().cancel()
                currentScreenRect.set(newTarget)
                targetScreenRect.set(newTarget)
                alpha = 1f
                invalidate()
                return
            }

            if (currentScreenRect.isEmpty) {
                rectAnimator.cancel()
                currentScreenRect.set(newTarget)
                targetScreenRect.set(newTarget)
                alpha = 0f
                animate().alpha(1f).setDuration(90L).start()
                invalidate()
                return
            }

            if (newTarget == targetScreenRect) {
                return
            }

            rectAnimator.cancel()
            startScreenRect.set(currentScreenRect)
            targetScreenRect.set(newTarget)
            rectAnimator.start()
        }

        fun cancelAnimations() {
            rectAnimator.cancel()
            animate().cancel()
        }

        fun resetRect() {
            currentScreenRect.setEmpty()
            targetScreenRect.setEmpty()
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
            val radius = when (palette.wheelStyle) {
                ThemeWheelStyle.ROCKBOX -> 2f * density
                ThemeWheelStyle.IPOD_CLASSIC -> 6f * density
                ThemeWheelStyle.STANDARD -> 12f * density
            }
            canvas.drawRoundRect(drawRect, radius, radius, fillPaint)
            if (palette.wheelStyle != ThemeWheelStyle.ROCKBOX) {
                canvas.drawRoundRect(drawRect, radius, radius, midGlowPaint)
            }
            canvas.drawRoundRect(drawRect, radius, radius, coreStrokePaint)
        }

        private fun lerp(start: Float, end: Float, t: Float): Float =
            start + (end - start) * t
    }
}
