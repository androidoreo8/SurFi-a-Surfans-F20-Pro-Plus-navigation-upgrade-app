package com.surfans.ipodwheel

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView

class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var highlightView: FocusHighlightView? = null
    private var bannerView: TextView? = null

    private val hideHighlightRunnable = Runnable { clearFocusHighlight() }
    private val hideBannerRunnable = Runnable { hideBanner() }

    fun showFocusHighlight(screenRect: Rect) {
        handler.post {
            try {
                val wm = windowManager ?: return@post
                val view = highlightView ?: FocusHighlightView(context).also { v ->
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
                view.updateTargetRect(screenRect)
                handler.removeCallbacks(hideHighlightRunnable)
                handler.postDelayed(hideHighlightRunnable, 4000L)
            } catch (_: Throwable) {
                // Ignore overlay errors on restricted windows
            }
        }
    }

    fun clearFocusHighlight() {
        handler.post {
            try {
                handler.removeCallbacks(hideHighlightRunnable)
                highlightView?.let { v ->
                    windowManager?.removeViewImmediate(v)
                }
            } catch (_: Throwable) {
            } finally {
                highlightView = null
            }
        }
    }

    fun showModeBanner(text: String, isNavMode: Boolean) {
        handler.post {
            try {
                val wm = windowManager ?: return@post
                hideBannerInternal()

                val bg = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 48f
                    setColor(
                        if (isNavMode) Color.parseColor("#E600607A")
                        else Color.parseColor("#E637474F")
                    )
                }
                val pill = TextView(context).apply {
                    this.text = text
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    setPadding(40, 20, 40, 20)
                    background = bg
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
                    y = 96
                }

                wm.addView(pill, params)
                bannerView = pill

                handler.removeCallbacks(hideBannerRunnable)
                handler.postDelayed(hideBannerRunnable, 1600L)
            } catch (_: Throwable) {
            }
        }
    }

    fun destroy() {
        clearFocusHighlight()
        hideBanner()
    }

    private fun hideBanner() {
        handler.post { hideBannerInternal() }
    }

    private fun hideBannerInternal() {
        try {
            handler.removeCallbacks(hideBannerRunnable)
            bannerView?.let { v ->
                windowManager?.removeViewImmediate(v)
            }
        } catch (_: Throwable) {
        } finally {
            bannerView = null
        }
    }

    private class FocusHighlightView(context: Context) : View(context) {
        private val targetScreenRect = Rect()
        private val drawRect = RectF()
        private val locationOnScreen = IntArray(2)

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.parseColor("#00E5FF")
        }

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#2200E5FF")
        }

        fun updateTargetRect(rect: Rect) {
            targetScreenRect.set(rect)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (targetScreenRect.isEmpty) return
            getLocationOnScreen(locationOnScreen)
            val offsetX = -locationOnScreen[0].toFloat()
            val offsetY = -locationOnScreen[1].toFloat()
            drawRect.set(
                targetScreenRect.left + offsetX,
                targetScreenRect.top + offsetY,
                targetScreenRect.right + offsetX,
                targetScreenRect.bottom + offsetY
            )
            canvas.drawRoundRect(drawRect, 14f, 14f, fillPaint)
            canvas.drawRoundRect(drawRect, 14f, 14f, strokePaint)
        }
    }
}
