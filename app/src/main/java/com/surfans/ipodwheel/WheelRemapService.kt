package com.surfans.ipodwheel

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

class WheelRemapService : AccessibilityService() {

    companion object {
        private const val PREFS_NAME = "f20_wheel_prefs"
        private const val KEY_INVERT_WHEEL = "invert_wheel"

        @Volatile
        var isNavigationMode: Boolean = true
            private set

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var invertWheelDirection: Boolean = false

        private val mainHandler = Handler(Looper.getMainLooper())
        private val logLock = Any()
        private val recentLogs = ArrayDeque<String>(50)
        private val logListeners = CopyOnWriteArrayList<(List<String>) -> Unit>()
        private val modeListeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

        fun getRecentLogs(): List<String> = synchronized(logLock) { recentLogs.toList() }

        fun addLogListener(listener: (List<String>) -> Unit) {
            logListeners.addIfAbsent(listener)
            listener(getRecentLogs())
        }

        fun removeLogListener(listener: (List<String>) -> Unit) {
            logListeners.remove(listener)
        }

        fun addModeListener(listener: (Boolean) -> Unit) {
            modeListeners.addIfAbsent(listener)
            listener(isNavigationMode)
        }

        fun removeModeListener(listener: (Boolean) -> Unit) {
            modeListeners.remove(listener)
        }

        fun loadPrefs(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            invertWheelDirection = prefs.getBoolean(KEY_INVERT_WHEEL, false)
        }

        fun setInvertWheel(context: Context, invert: Boolean) {
            invertWheelDirection = invert
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_INVERT_WHEEL, invert)
                .apply()
        }

        private fun appendLog(entry: String) {
            val snapshot: List<String>
            synchronized(logLock) {
                recentLogs.addFirst(entry)
                while (recentLogs.size > 40) {
                    recentLogs.removeLast()
                }
                snapshot = recentLogs.toList()
            }
            mainHandler.post {
                for (listener in logListeners) {
                    try {
                        listener(snapshot)
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        private fun notifyModeListeners(navMode: Boolean) {
            mainHandler.post {
                for (listener in modeListeners) {
                    try {
                        listener(navMode)
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var overlayController: OverlayController? = null
    private var audioManager: AudioManager? = null

    private var lastWheelStepTime = 0L
    private val wheelDebounceMs = 45L

    private var lastWheelKeyEventTime = 0L
    private var expectedNavVolume = -1
    private var suppressVolumeBroadcastUntil = 0L

    private var lastFocusedBounds: Rect? = null
    private var lastFocusedWindowId: Int = -1

    private var centerLongPressHandled = false
    private val longPressThresholdMs = 480L

    private val centerLongPressRunnable = Runnable {
        try {
            centerLongPressHandled = true
            isNavigationMode = !isNavigationMode
            if (isNavigationMode) {
                snapshotNavVolume()
            } else {
                lastFocusedBounds = null
                overlayController?.clearFocusHighlight()
            }
            notifyModeChanged(isNavigationMode)
            notifyModeListeners(isNavigationMode)
            logKey("CENTER LONG-PRESS -> ${if (isNavigationMode) "iPod NAV" else "VOLUME/MEDIA"}")
        } catch (_: Throwable) {
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            try {
                when (intent?.action) {
                    "android.media.VOLUME_CHANGED_ACTION" -> {
                        val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                        if (streamType == AudioManager.STREAM_MUSIC) {
                            val newVolume = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
                            val now = SystemClock.uptimeMillis()
                            if (now < suppressVolumeBroadcastUntil) return
                            if (isNavigationMode && now - lastWheelKeyEventTime <= 300L) {
                                restoreNavVolumeIfChanged()
                            } else if (newVolume >= 0) {
                                expectedNavVolume = newVolume
                            }
                        }
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        lastFocusedBounds = null
                        overlayController?.clearFocusHighlight()
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            isServiceRunning = true
            loadPrefs(this)
            audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            overlayController = OverlayController(this)
            snapshotNavVolume()

            serviceInfo = serviceInfo?.apply {
                flags = flags or
                    AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            }

            val filter = IntentFilter().apply {
                addAction("android.media.VOLUME_CHANGED_ACTION")
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(systemReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(systemReceiver, filter)
            }

            notifyModeListeners(isNavigationMode)
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        handler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(systemReceiver)
        } catch (_: Throwable) {
        }
        try {
            overlayController?.destroy()
        } catch (_: Throwable) {
        }
        overlayController = null
        super.onDestroy()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isServiceRunning = false
        try {
            overlayController?.destroy()
        } catch (_: Throwable) {
        }
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        return try {
            handleKeyEventInternal(event)
        } catch (_: Throwable) {
            false
        }
    }

    private fun handleKeyEventInternal(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val scanCode = event.scanCode
        val action = event.action
        val keyName = KeyEvent.keyCodeToString(keyCode)

        // 1. Center Button (inside wheel): Short-press = Select/OK, Long-press = Toggle Mode
        if (isCenterSelectKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    centerLongPressHandled = false
                    handler.removeCallbacks(centerLongPressRunnable)
                    handler.postDelayed(centerLongPressRunnable, longPressThresholdMs)
                    logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> CENTER")
                }
                return true
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(centerLongPressRunnable)
                if (!centerLongPressHandled) {
                    performSelectAction()
                    logKey("UP $keyName -> SELECT / OK")
                }
                return true
            }
            return true
        }

        // 2. If in Volume / Media Mode, pass wheel & media buttons through normally
        if (!isNavigationMode) {
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> [VOLUME MODE PASSTHROUGH]")
            }
            return super.onKeyEvent(event)
        }

        // 3. Navigation Mode: Volume Wheel -> iPod Scroll Up / Down (never change volume)
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            lastWheelKeyEventTime = SystemClock.uptimeMillis()
            restoreNavVolumeIfChanged()
            if (action == KeyEvent.ACTION_DOWN) {
                val now = SystemClock.uptimeMillis()
                if (now - lastWheelStepTime >= wheelDebounceMs) {
                    lastWheelStepTime = now
                    val rawForward = (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                    val moveForward = if (invertWheelDirection) !rawForward else rawForward
                    navigateUI(forward = moveForward)
                    logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> WHEEL ${if (moveForward) "NEXT" else "PREV"}")
                }
            }
            return true
        }

        // 4. Navigation Mode: Play / Pause Button -> Home Button (never launch an app)
        if (isPlayPauseKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                lastFocusedBounds = null
                overlayController?.clearFocusHighlight()
                performGlobalAction(GLOBAL_ACTION_HOME)
                logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> HOME")
            }
            return true
        }

        // 5. Navigation Mode: Forward (skip song) Button -> Recent Apps
        if (isForwardKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                lastFocusedBounds = null
                overlayController?.clearFocusHighlight()
                performGlobalAction(GLOBAL_ACTION_RECENTS)
                logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> RECENTS")
            }
            return true
        }

        // 6. Navigation Mode: Reverse (restart / reverse skip) Button -> Back Button
        if (isReverseKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                lastFocusedBounds = null
                overlayController?.clearFocusHighlight()
                performGlobalAction(GLOBAL_ACTION_BACK)
                logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> BACK")
            }
            return true
        }

        if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> [UNMAPPED]")
        }
        return super.onKeyEvent(event)
    }

    private fun isCenterSelectKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_CAMERA ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_SELECT ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A
    }

    private fun isPlayPauseKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE ||
            keyCode == KeyEvent.KEYCODE_HEADSETHOOK
    }

    private fun isReverseKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
            keyCode == KeyEvent.KEYCODE_MEDIA_REWIND ||
            keyCode == KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD ||
            keyCode == KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_BUTTON_L1
    }

    private fun isForwardKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_MEDIA_NEXT ||
            keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
            keyCode == KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD ||
            keyCode == KeyEvent.KEYCODE_MEDIA_STEP_FORWARD ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            keyCode == KeyEvent.KEYCODE_BUTTON_R1
    }

    private fun snapshotNavVolume() {
        try {
            val am = audioManager ?: return
            expectedNavVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        } catch (_: Throwable) {
        }
    }

    private fun restoreNavVolumeIfChanged() {
        try {
            val am = audioManager ?: return
            if (expectedNavVolume < 0) {
                expectedNavVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                return
            }
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (current != expectedNavVolume) {
                suppressVolumeBroadcastUntil = SystemClock.uptimeMillis() + 200L
                am.setStreamVolume(AudioManager.STREAM_MUSIC, expectedNavVolume, 0)
            }
        } catch (_: Throwable) {
        }
    }

    private fun navigateUI(forward: Boolean) {
        val root = rootInActiveWindow ?: return
        if (root.windowId != lastFocusedWindowId) {
            lastFocusedWindowId = root.windowId
            lastFocusedBounds = null
        }

        val items = collectInteractiveNodes(root)
        if (items.isNotEmpty()) {
            val currentIndex = findCurrentFocusIndex(root, items)
            val targetIndex = when {
                currentIndex == -1 -> if (forward) 0 else items.lastIndex
                forward -> currentIndex + 1
                else -> currentIndex - 1
            }

            if (targetIndex in items.indices) {
                focusItem(items[targetIndex])
                return
            } else {
                val scrollable = findScrollableNode(root)
                if (scrollable != null) {
                    val scrollAction = if (forward) {
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    } else {
                        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    }
                    if (scrollable.performAction(scrollAction)) {
                        handler.postDelayed({
                            try {
                                val updatedRoot = rootInActiveWindow ?: return@postDelayed
                                val updatedItems = collectInteractiveNodes(updatedRoot)
                                val edgeNode = if (forward) {
                                    updatedItems.lastOrNull()
                                } else {
                                    updatedItems.firstOrNull()
                                }
                                if (edgeNode != null) {
                                    focusItem(edgeNode)
                                }
                            } catch (_: Throwable) {
                            }
                        }, 120L)
                        return
                    }
                }
            }
        }

        // Fallback swipe gesture for custom canvas/WebView apps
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

    private fun focusItem(target: AccessibilityNodeInfo) {
        val bounds = Rect()
        target.getBoundsInScreen(bounds)
        lastFocusedBounds = bounds
        target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        if (target.isFocusable) {
            target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        }
        if (!bounds.isEmpty) {
            overlayController?.showFocusHighlight(bounds)
        }
    }

    private fun findCurrentFocusIndex(
        root: AccessibilityNodeInfo,
        items: List<AccessibilityNodeInfo>
    ): Int {
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null) {
            val directIndex = items.indexOf(focused)
            if (directIndex >= 0) return directIndex
            val focusedRect = Rect()
            focused.getBoundsInScreen(focusedRect)
            if (!focusedRect.isEmpty) {
                val rectMatch = items.indexOfFirst {
                    val r = Rect()
                    it.getBoundsInScreen(r)
                    r == focusedRect
                }
                if (rectMatch >= 0) return rectMatch
            }
        }

        val tracked = lastFocusedBounds
        if (tracked != null && !tracked.isEmpty) {
            val trackedIndex = items.indexOfFirst {
                val r = Rect()
                it.getBoundsInScreen(r)
                r == tracked
            }
            if (trackedIndex >= 0) return trackedIndex
        }
        return -1
    }

    private fun collectInteractiveNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val dm = resources.displayMetrics
        val screenBounds = Rect(0, 0, dm.widthPixels, dm.heightPixels)
        val raw = mutableListOf<AccessibilityNodeInfo>()
        traverseInteractive(root, screenBounds, raw, includeFocusableOnly = false)
        if (raw.isEmpty()) {
            traverseInteractive(root, screenBounds, raw, includeFocusableOnly = true)
        }

        val seenBounds = HashSet<Rect>()
        val deduped = ArrayList<AccessibilityNodeInfo>(raw.size)
        for (node in raw) {
            val r = Rect()
            node.getBoundsInScreen(r)
            if (!r.isEmpty && seenBounds.add(r)) {
                deduped.add(node)
            }
        }
        return deduped
    }

    private fun traverseInteractive(
        node: AccessibilityNodeInfo?,
        screenBounds: Rect,
        out: MutableList<AccessibilityNodeInfo>,
        includeFocusableOnly: Boolean
    ) {
        if (node == null || !node.isVisibleToUser) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty && Rect.intersects(rect, screenBounds)) {
            val matches = if (includeFocusableOnly) {
                node.isFocusable && !node.isScrollable
            } else {
                node.isClickable || node.isCheckable
            }
            if (matches) {
                out.add(node)
            }
        }
        for (i in 0 until node.childCount) {
            traverseInteractive(node.getChild(i), screenBounds, out, includeFocusableOnly)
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
        val items = collectInteractiveNodes(root)

        var target: AccessibilityNodeInfo? = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

        if (target == null && lastFocusedBounds != null) {
            target = items.firstOrNull {
                val r = Rect()
                it.getBoundsInScreen(r)
                r == lastFocusedBounds
            }
        }

        if (target != null) {
            if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            var parent = target.parent
            while (parent != null) {
                if (parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
                parent = parent.parent
            }
        } else if (items.isNotEmpty()) {
            focusItem(items.first())
        }
    }

    private fun notifyModeChanged(navMode: Boolean) {
        val label = if (navMode) "iPod Navigation Mode" else "Volume / Media Mode"
        try {
            overlayController?.showModeBanner(label, navMode)
        } catch (_: Throwable) {
        }

        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        if (navMode) 60L else 140L,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            }
        } catch (_: Throwable) {
            // Safe ignore if device has no vibrator or firmware rejects vibration
        }
    }

    private fun logKey(message: String) {
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        appendLog("[$time] $message")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val newWindowId = rootInActiveWindow?.windowId ?: -1
            if (newWindowId != lastFocusedWindowId) {
                lastFocusedWindowId = newWindowId
                lastFocusedBounds = null
                overlayController?.clearFocusHighlight()
            }
        }
    }

    override fun onInterrupt() {
        try {
            overlayController?.clearFocusHighlight()
        } catch (_: Throwable) {
        }
    }
}
