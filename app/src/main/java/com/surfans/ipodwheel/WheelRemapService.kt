package com.surfans.ipodwheel

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class WheelRemapService : AccessibilityService() {

    companion object {
        @Volatile
        var isNavigationMode: Boolean = true
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastWheelStepTime = 0L
    private val wheelDebounceMs = 45L

    private var centerButtonDownTime = 0L
    private var centerLongPressHandled = false
    private val longPressThresholdMs = 480L

    private val centerLongPressRunnable = Runnable {
        centerLongPressHandled = true
        isNavigationMode = !isNavigationMode
        vibrateFeedback(if (isNavigationMode) 60L else 140L)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val action = event.action

        // 1. Center Wheel Button (OK / Select) -> Short Press = Click, Long Press = Toggle Mode
        if (isCenterSelectKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    centerButtonDownTime = System.currentTimeMillis()
                    centerLongPressHandled = false
                    handler.postDelayed(centerLongPressRunnable, longPressThresholdMs)
                }
                return true
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(centerLongPressRunnable)
                if (!centerLongPressHandled) {
                    if (isNavigationMode) {
                        performSelectAction()
                    } else {
                        // In Volume/Media mode, short press center button acts as Play/Pause
                        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    }
                }
                return true
            }
        }

        // 2. If in Volume / Media Mode, pass wheel & media buttons through natively
        if (!isNavigationMode) {
            return super.onKeyEvent(event)
        }

        // 3. Navigation Mode: Wheel Scroll Up / Down (1 physical detent = 1 UI step)
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (action == KeyEvent.ACTION_DOWN) {
                val now = System.currentTimeMillis()
                if (now - lastWheelStepTime >= wheelDebounceMs) {
                    lastWheelStepTime = now
                    val moveForward = (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                    navigateUI(forward = moveForward)
                }
            }
            return true // Consume event so system volume does not change
        }

        // 4. Navigation Mode: Remap Reverse / Forward buttons to iPod Menu (Back) / Home
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                return true
            }

            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
                return true
            }
        }

        return super.onKeyEvent(event)
    }

    private fun isCenterSelectKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_HEADSETHOOK
    }

    private fun navigateUI(forward: Boolean) {
        val root = rootInActiveWindow ?: return
        val currentFocus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)

        // Try standard focus traversal first (iPod-like item highlighting)
        if (currentFocus != null) {
            val direction = if (forward) {
                AccessibilityNodeInfo.FOCUS_FORWARD
            } else {
                AccessibilityNodeInfo.FOCUS_BACKWARD
            }
            val nextNode = currentFocus.focusSearch(direction)
            if (nextNode != null && nextNode != currentFocus) {
                val focused = nextNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS) ||
                    nextNode.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                if (focused) return
            }
        } else {
            // Initialize focus onto the first clickable/focusable item on screen
            val firstNode = findFirstFocusable(root)
            if (firstNode != null) {
                firstNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                firstNode.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                return
            }
        }

        // Fallback for custom-rendered apps (e.g., Spotify/Tidal): smooth short swipe scroll
        val dm = resources.displayMetrics
        val x = dm.widthPixels * 0.5f
        val startY = if (forward) dm.heightPixels * 0.65f else dm.heightPixels * 0.35f
        val endY = if (forward) dm.heightPixels * 0.35f else dm.heightPixels * 0.65f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 75))
            .build()
        dispatchGesture(gesture, null, null)
    }

    private fun findFirstFocusable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isVisibleToUser && (node.isFocusable || node.isClickable)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findFirstFocusable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun performSelectAction() {
        val root = rootInActiveWindow ?: return
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)

        if (focused != null) {
            if (focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            // Walk up parent hierarchy in case child text view isn't directly clickable
            var parent = focused.parent
            while (parent != null) {
                if (parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
                parent = parent.parent
            }
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun vibrateFeedback(durationMs: Long) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
