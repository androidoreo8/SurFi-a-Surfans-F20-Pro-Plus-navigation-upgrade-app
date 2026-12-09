package com.surfans.ipodwheel

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class WheelRemapService : AccessibilityService() {

    companion object {
        @Volatile
        var isNavigationMode: Boolean = true
        const val ACTION_KEY_LOGGED = "com.surfans.ipodwheel.KEY_LOGGED"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastWheelStepTime = 0L
    private val wheelDebounceMs = 45L

    private var centerLongPressHandled = false
    private val longPressThresholdMs = 480L

    private val centerLongPressRunnable = Runnable {
        centerLongPressHandled = true
        isNavigationMode = !isNavigationMode
        notifyModeChanged(isNavigationMode)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val scanCode = event.scanCode
        val action = event.action

        // Broadcast every hardware key press so MainActivity's Live Keycode Logger can display it
        if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            sendBroadcast(Intent(ACTION_KEY_LOGGED).apply {
                setPackage(packageName)
                putExtra("keyCode", keyCode)
                putExtra("scanCode", scanCode)
                putExtra("keyName", KeyEvent.keyCodeToString(keyCode))
            })
        }

        // 1. Center Wheel Button (Removed KEYCODE_HEADSETHOOK so Play button doesn't open apps!)
        if (isCenterSelectKey(keyCode, scanCode)) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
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
                        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    }
                }
                return true
            }
            return true
        }

        // 2. Play / Pause Button: Always keep as Play/Pause and consume so DAP doesn't launch default app
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE ||
            keyCode == KeyEvent.KEYCODE_HEADSETHOOK
        ) {
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            }
            return true
        }

        // 3. If in Volume / Media Mode, let wheel & track buttons work normally
        if (!isNavigationMode) {
            return super.onKeyEvent(event)
        }

        // 4. Navigation Mode: Wheel Scroll Up / Down
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (action == KeyEvent.ACTION_DOWN) {
                val now = System.currentTimeMillis()
                if (now - lastWheelStepTime >= wheelDebounceMs) {
                    lastWheelStepTime = now
                    val moveForward = (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                    navigateUI(forward = moveForward)
                }
            }
            return true
        }

        // 5. Navigation Mode: Reverse / Previous -> Back
        if (isReverseKey(keyCode, scanCode)) {
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            return true
        }

        // 6. Navigation Mode: Forward / Next -> Home
        if (isForwardKey(keyCode, scanCode)) {
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            return true
        }

        return super.onKeyEvent(event)
    }

    private fun isCenterSelectKey(keyCode: Int, scanCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_SELECT ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A
    }

    private fun isReverseKey(keyCode: Int, scanCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
            keyCode == KeyEvent.KEYCODE_MEDIA_REWIND ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_BUTTON_L1
    }

    private fun isForwardKey(keyCode: Int, scanCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_MEDIA_NEXT ||
            keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == KeyEvent.KEYCODE_BUTTON_R1
    }

    private fun navigateUI(forward: Boolean) {
        val root = rootInActiveWindow ?: return

        // Gather all visible, clickable/focusable items in screen order
        val items = mutableListOf<AccessibilityNodeInfo>()
        collectInteractiveNodes(root, items)

        if (items.isNotEmpty()) {
            val current = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
                ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

            val currentIndex = if (current != null) items.indexOf(current) else -1
            val targetIndex = when {
                currentIndex == -1 -> 0
                forward -> currentIndex + 1
                else -> currentIndex - 1
            }

            if (targetIndex in items.indices) {
                val target = items[targetIndex]
                target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                return
            } else {
                // Reached top or bottom of visible items: scroll the container natively
                val scrollable = findScrollableNode(root)
                if (scrollable != null) {
                    val scrollAction = if (forward) {
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    } else {
                        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    }
                    if (scrollable.performAction(scrollAction)) {
                        handler.postDelayed({
                            val updatedRoot = rootInActiveWindow ?: return@postDelayed
                            val updatedItems = mutableListOf<AccessibilityNodeInfo>()
                            collectInteractiveNodes(updatedRoot, updatedItems)
                            val edgeNode = if (forward) updatedItems.lastOrNull() else updatedItems.firstOrNull()
                            edgeNode?.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                        }, 120L)
                        return
                    }
                }
            }
        }

        // Fallback swipe gesture for custom canvas apps (e.g., Spotify)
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

    private fun collectInteractiveNodes(node: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>) {
        if (node == null || !node.isVisibleToUser) return
        if (node.isClickable || node.isCheckable) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            collectInteractiveNodes(node.getChild(i), out)
        }
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findScrollableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun performSelectAction() {
        val root = rootInActiveWindow ?: return
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

        if (focused != null) {
            if (focused.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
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

    private fun notifyModeChanged(navMode: Boolean) {
        val label = if (navMode) "iPod Navigation Mode" else "Volume / Media Mode"
        handler.post {
            Toast.makeText(applicationContext, label, Toast.LENGTH_SHORT).show()
        }
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(if (navMode) 60L else 140L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
            // Device has no vibrator or permission omitted; Toast above already notified the user
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
