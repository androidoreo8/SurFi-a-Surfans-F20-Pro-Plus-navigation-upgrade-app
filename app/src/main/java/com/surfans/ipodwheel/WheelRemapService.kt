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
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

class WheelRemapService : AccessibilityService() {

    companion object {
        @Volatile
        var isNavigationMode: Boolean = true
            private set

        @Volatile
        var scrollAxis: ScrollAxis = ScrollAxis.VERTICAL
            private set

        @Volatile
        var wheelMode: WheelMode = WheelMode.FOCUS
            private set

        @Volatile
        var isPocketLocked: Boolean = false
            private set

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        @Volatile
        private var activeInstance: WheelRemapService? = null

        private val mainHandler = Handler(Looper.getMainLooper())
        private val logLock = Any()
        private val recentLogs = ArrayDeque<String>(50)
        private val logListeners = CopyOnWriteArrayList<(List<String>) -> Unit>()
        private val stateListeners = CopyOnWriteArrayList<() -> Unit>()

        fun toggleModeFromExternal() {
            val svc = activeInstance
            if (svc != null) {
                svc.handler.post { svc.toggleNavigationModeInternal() }
            }
        }

        fun requestTapCapture(
            direction: CardinalDirection,
            profileId: String = WheelConfigStore.GLOBAL_PROFILE_ID,
            onCaptured: (Float, Float) -> Unit
        ): Boolean {
            val svc = activeInstance ?: return false
            svc.startTapCaptureInternal(direction, profileId, onCaptured)
            return true
        }

        fun getRecentLogs(): List<String> = synchronized(logLock) { recentLogs.toList() }

        fun addLogListener(listener: (List<String>) -> Unit) {
            logListeners.addIfAbsent(listener)
            listener(getRecentLogs())
        }

        fun removeLogListener(listener: (List<String>) -> Unit) {
            logListeners.remove(listener)
        }

        fun addStateListener(listener: () -> Unit) {
            stateListeners.addIfAbsent(listener)
            listener()
        }

        fun removeStateListener(listener: () -> Unit) {
            stateListeners.remove(listener)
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

        private fun notifyStateListeners() {
            mainHandler.post {
                for (listener in stateListeners) {
                    try {
                        listener()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var overlayController: OverlayController? = null
    private var audioManager: AudioManager? = null
    private var powerManager: PowerManager? = null

    private var lastWheelStepTime = 0L
    private val swipeBurstWindowMs = 55L
    private val radialDebounceMs = 60L
    private val gestureWatchdogBaseMs = 240L

    @Volatile
    private var lastWheelKeyEventTime = 0L

    @Volatile
    private var expectedNavVolume = -1

    @Volatile
    private var suppressVolumeBroadcastUntil = 0L

    @Volatile
    private var isGestureInProgress = false

    private var pendingRadialDelta = 0
    private var radialWorkerScheduled = false

    private var pendingFocusDelta = 0
    private var focusWorkerScheduled = false
    private var lastFocusDispatchTime = 0L

    private var pendingSwipeBurstCount = 0
    private var pendingSwipeClockwise = true
    private var swipeBurstScheduled = false
    private var queuedSwipeBurstCount = 0
    private var queuedSwipeClockwise = true

    private var restoreNavPending = false

    private var lastFocusedBounds: Rect? = null
    private var lastFocusedWindowId: Int = -1

    private val seekHoldDelayMs = 420L
    private val seekRepeatMs = 320L

    private var centerLongPressHandled = false
    private var playPauseLongPressHandled = false
    private var reverseLongPressHandled = false
    private var forwardLongPressHandled = false

    private var isRadialWheelOpen = false
    private var radialSelectedIndex = 0
    private var activeRadialSlots: List<RadialSlotConfig> = emptyList()

    private val mediaSeekForwardRunnable = object : Runnable {
        override fun run() {
            try {
                if (isNavigationMode || isRadialWheelOpen || isPocketLocked) return
                forwardLongPressHandled = true
                performSeekStep(forward = true)
                vibratePulse(18L)
                handler.postDelayed(this, seekRepeatMs)
            } catch (_: Throwable) {
            }
        }
    }

    private val mediaSeekBackwardRunnable = object : Runnable {
        override fun run() {
            try {
                if (isNavigationMode || isRadialWheelOpen || isPocketLocked) return
                reverseLongPressHandled = true
                performSeekStep(forward = false)
                vibratePulse(18L)
                handler.postDelayed(this, seekRepeatMs)
            } catch (_: Throwable) {
            }
        }
    }

    private val centerOpenRadialRunnable = Runnable {
        try {
            if (isPocketLocked) return@Runnable
            centerLongPressHandled = true
            openRadialWheel()
        } catch (_: Throwable) {
        }
    }

    private val centerCancelRadialRunnable = Runnable {
        try {
            centerLongPressHandled = true
            closeRadialWheel(cancelled = true)
        } catch (_: Throwable) {
        }
    }

    private val restoreNavRunnable = Runnable {
        restoreNavPending = false
        restoreNavVolumeIfChanged()
    }

    private val processRadialWheelRunnable = Runnable {
        radialWorkerScheduled = false
        try {
            if (!isRadialWheelOpen || activeRadialSlots.isEmpty()) {
                pendingRadialDelta = 0
                return@Runnable
            }
            val delta = pendingRadialDelta
            pendingRadialDelta = 0
            if (delta == 0) return@Runnable

            val now = SystemClock.uptimeMillis()
            if (now - lastWheelStepTime >= radialDebounceMs) {
                lastWheelStepTime = now
                val count = activeRadialSlots.size
                val step = if (delta > 0) 1 else (count - 1)
                radialSelectedIndex = (radialSelectedIndex + step) % count
                overlayController?.updateRadialSelection(radialSelectedIndex)
                vibratePulse(18L)
                val slot = activeRadialSlots[radialSelectedIndex]
                logKey("RADIAL WHEEL -> ${slot.direction.label}: ${slot.displayLabel}")
            }
        } catch (_: Throwable) {
        }
    }

    private val processFocusWorkerRunnable = Runnable {
        focusWorkerScheduled = false
        try {
            if (!isNavigationMode || isRadialWheelOpen || isPocketLocked || wheelMode != WheelMode.FOCUS) {
                pendingFocusDelta = 0
                return@Runnable
            }
            val steps = pendingFocusDelta
            pendingFocusDelta = 0
            if (steps == 0) return@Runnable

            lastFocusDispatchTime = SystemClock.uptimeMillis()
            navigateUI(steps = steps)
            val stepLabel = if (steps > 0) "NEXT x$steps" else "PREV x${-steps}"
            logKey("WHEEL -> FOCUS $stepLabel (${scrollAxis.label})")
        } catch (_: Throwable) {
        }
    }

    private val flushSwipeBurstRunnable = Runnable {
        swipeBurstScheduled = false
        try {
            val count = pendingSwipeBurstCount
            val cw = pendingSwipeClockwise
            pendingSwipeBurstCount = 0
            if (count > 0 && isNavigationMode && !isRadialWheelOpen && !isPocketLocked && wheelMode == WheelMode.SWIPE) {
                performDirectionalSwipe(isClockwise = cw, burstCount = count)
            }
        } catch (_: Throwable) {
        }
    }

    private val gestureWatchdogRunnable = Runnable {
        isGestureInProgress = false
        drainQueuedSwipeAfterFrame()
    }

    private val playPauseModeToggleRunnable = Runnable {
        try {
            playPauseLongPressHandled = true
            if (isPocketLocked) {
                isPocketLocked = false
                overlayController?.showModeBanner("SurFí Unlocked", highlightAccent = true)
                vibratePulse(65L)
                notifyStateAndForeground()
                logKey("PLAY/PAUSE LONG -> POCKET UNLOCKED")
                return@Runnable
            }
            toggleNavigationModeInternal()
        } catch (_: Throwable) {
        }
    }

    private val reverseAxisToggleRunnable = Runnable {
        try {
            reverseLongPressHandled = true
            toggleScrollAxisInternal()
        } catch (_: Throwable) {
        }
    }

    private val forwardWheelModeToggleRunnable = Runnable {
        try {
            forwardLongPressHandled = true
            toggleWheelModeInternal()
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
                            if (!isScreenInteractive() && WheelConfigStore.screenOffVolumePassthrough && !isPocketLocked) {
                                if (newVolume >= 0) expectedNavVolume = newVolume
                                return
                            }
                            if (isNavigationMode || isRadialWheelOpen) {
                                if (now - lastWheelKeyEventTime <= 650L) {
                                    restoreNavVolumeIfChanged()
                                } else if (newVolume >= 0 && now - lastWheelKeyEventTime > 1200L) {
                                    expectedNavVolume = newVolume
                                }
                            } else if (newVolume >= 0 && now - lastWheelKeyEventTime > 350L) {
                                expectedNavVolume = newVolume
                            }
                        }
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        lastFocusedBounds = null
                        overlayController?.clearFocusHighlight()
                        stopSeekTimers()
                        resetWheelQueues()
                        if (isRadialWheelOpen) {
                            closeRadialWheel(cancelled = true)
                        }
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
            activeInstance = this
            WheelConfigStore.load(this)
            isNavigationMode = WheelConfigStore.persistedNavMode
            scrollAxis = WheelConfigStore.persistedScrollAxis
            wheelMode = WheelConfigStore.persistedWheelMode

            audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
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

            notifyStateAndForeground()
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        if (activeInstance === this) activeInstance = null
        isRadialWheelOpen = false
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
        SurfiForegroundService.stop(this)
        SurfiTileService.requestRefresh(this)
        super.onDestroy()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isServiceRunning = false
        if (activeInstance === this) activeInstance = null
        isRadialWheelOpen = false
        try {
            overlayController?.destroy()
        } catch (_: Throwable) {
        }
        SurfiTileService.requestRefresh(this)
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
        val longPressMs = WheelConfigStore.longPressDelayMs.toLong()

        // 0. Pocket Lock Guard (Play/Pause Hold unlocks; all other buttons ignored safely)
        if (isPocketLocked) {
            if (isPlayPauseKey(keyCode)) {
                if (action == KeyEvent.ACTION_DOWN) {
                    if (event.repeatCount == 0) {
                        playPauseLongPressHandled = false
                        handler.removeCallbacks(playPauseModeToggleRunnable)
                        handler.postDelayed(playPauseModeToggleRunnable, longPressMs)
                    }
                    return true
                } else if (action == KeyEvent.ACTION_UP) {
                    handler.removeCallbacks(playPauseModeToggleRunnable)
                    if (!playPauseLongPressHandled && isScreenInteractive()) {
                        overlayController?.showModeBanner("Locked — Hold Play/Pause to Unlock", highlightAccent = false)
                    }
                    return true
                }
                return true
            }
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && isScreenInteractive()) {
                overlayController?.showModeBanner("Pocket Locked (Hold Play/Pause)", highlightAccent = false)
            }
            return true
        }

        // 1. Play / Pause Button:
        //    - Long-press (ANY mode): Toggle Navigation <-> Volume/Media Mode
        //    - Short-press (Nav Mode): Home
        //    - Short-press (Volume/Media Mode): Standard Play/Pause media key
        if (isPlayPauseKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    playPauseLongPressHandled = false
                    handler.removeCallbacks(playPauseModeToggleRunnable)
                    handler.postDelayed(playPauseModeToggleRunnable, longPressMs)
                }
                return true
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(playPauseModeToggleRunnable)
                if (!playPauseLongPressHandled) {
                    if (isRadialWheelOpen) {
                        closeRadialWheel(cancelled = true)
                    } else if (isNavigationMode) {
                        lastFocusedBounds = null
                        overlayController?.clearFocusHighlight()
                        performGlobalAction(GLOBAL_ACTION_HOME)
                        logKey("UP $keyName (code=$keyCode) -> HOME")
                    } else {
                        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                        logKey("UP $keyName (code=$keyCode) -> MEDIA PLAY/PAUSE")
                    }
                }
                return true
            }
            return true
        }

        // 2. Center Button (KEYCODE_CAMERA / DPAD_CENTER / ENTER):
        //    - Wheel Open: Short-press = Confirm slot, Long-press = Cancel & close
        //    - Wheel Closed: Short-press = Smart Select / Vol Center Action, Long-press = Open Radial Wheel
        if (isCenterSelectKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    centerLongPressHandled = false
                    handler.removeCallbacks(centerOpenRadialRunnable)
                    handler.removeCallbacks(centerCancelRadialRunnable)
                    val runnable = if (isRadialWheelOpen) {
                        centerCancelRadialRunnable
                    } else {
                        centerOpenRadialRunnable
                    }
                    handler.postDelayed(runnable, longPressMs)
                }
                return true
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(centerOpenRadialRunnable)
                handler.removeCallbacks(centerCancelRadialRunnable)
                if (!centerLongPressHandled) {
                    if (isRadialWheelOpen) {
                        val chosenIndex = radialSelectedIndex
                        closeRadialWheel(cancelled = false)
                        executeRadialSlot(chosenIndex)
                    } else if (!isNavigationMode) {
                        performVolumeModeCenterAction()
                        logKey("UP $keyName -> VOL CENTER (${WheelConfigStore.centerVolAction.name})")
                    } else if (wheelMode == WheelMode.SWIPE) {
                        performSelectOrCenterTap()
                        logKey("UP $keyName -> SELECT / TAP")
                    } else {
                        performSelectAction()
                        logKey("UP $keyName -> SELECT / OK")
                    }
                }
                return true
            }
            return true
        }

        // 3. When Radial UI Wheel is open, capture Volume Wheel & Reverse/Forward instantly
        if (isRadialWheelOpen) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                lastWheelKeyEventTime = SystemClock.uptimeMillis()
                scheduleRestoreNavVolume()
                if (action == KeyEvent.ACTION_DOWN) {
                    pendingRadialDelta += if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 1 else -1
                    if (!radialWorkerScheduled) {
                        radialWorkerScheduled = true
                        handler.post(processRadialWheelRunnable)
                    }
                }
                return true
            }
            if (isReverseKey(keyCode)) {
                if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    closeRadialWheel(cancelled = true)
                }
                return true
            }
            if (isForwardKey(keyCode)) {
                return true
            }
        }

        // 4. Volume / Media Mode:
        //    - Forward: Short = Next Track | Long = Seek Forward
        //    - Reverse: Short = Prev Track | Long = Seek Backward
        //    - Wheel: Hardware volume passthrough
        if (!isNavigationMode) {
            if (isForwardKey(keyCode)) {
                if (action == KeyEvent.ACTION_DOWN) {
                    if (event.repeatCount == 0) {
                        forwardLongPressHandled = false
                        handler.removeCallbacks(mediaSeekForwardRunnable)
                        handler.postDelayed(mediaSeekForwardRunnable, seekHoldDelayMs)
                    }
                    return true
                } else if (action == KeyEvent.ACTION_UP) {
                    handler.removeCallbacks(mediaSeekForwardRunnable)
                    if (!forwardLongPressHandled) {
                        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
                        logKey("UP $keyName (code=$keyCode) -> MEDIA NEXT")
                    } else {
                        logKey("UP $keyName -> SEEK FORWARD END")
                    }
                    return true
                }
                return true
            }

            if (isReverseKey(keyCode)) {
                if (action == KeyEvent.ACTION_DOWN) {
                    if (event.repeatCount == 0) {
                        reverseLongPressHandled = false
                        handler.removeCallbacks(mediaSeekBackwardRunnable)
                        handler.postDelayed(mediaSeekBackwardRunnable, seekHoldDelayMs)
                    }
                    return true
                } else if (action == KeyEvent.ACTION_UP) {
                    handler.removeCallbacks(mediaSeekBackwardRunnable)
                    if (!reverseLongPressHandled) {
                        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                        logKey("UP $keyName (code=$keyCode) -> MEDIA PREV")
                    } else {
                        logKey("UP $keyName -> SEEK BACKWARD END")
                    }
                    return true
                }
                return true
            }

            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> [VOLUME MODE PASSTHROUGH]")
            }
            return super.onKeyEvent(event)
        }

        // 5. Navigation Mode: Screen-Off Volume Passthrough OR Instant Wheel Capture
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (!isScreenInteractive() && WheelConfigStore.screenOffVolumePassthrough) {
                expectedNavVolume = -1
                return super.onKeyEvent(event)
            }
            lastWheelKeyEventTime = SystemClock.uptimeMillis()
            scheduleRestoreNavVolume()
            if (action == KeyEvent.ACTION_DOWN) {
                val isClockwise = (keyCode == KeyEvent.KEYCODE_VOLUME_UP)
                if (wheelMode == WheelMode.SWIPE) {
                    enqueueSwipeWheelTick(isClockwise)
                } else {
                    val rawForward = (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
                    val moveForward = if (WheelConfigStore.invertWheelDirection) !rawForward else rawForward
                    pendingFocusDelta = (pendingFocusDelta + if (moveForward) 1 else -1).coerceIn(-4, 4)
                    scheduleFocusWorker()
                }
            }
            return true
        }

        // 6. Navigation Mode: Reverse Skip Button -> Short: Back | Long: Vertical <-> Horizontal
        if (isReverseKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    reverseLongPressHandled = false
                    handler.removeCallbacks(reverseAxisToggleRunnable)
                    handler.postDelayed(reverseAxisToggleRunnable, longPressMs)
                }
                return true
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(reverseAxisToggleRunnable)
                if (!reverseLongPressHandled) {
                    lastFocusedBounds = null
                    overlayController?.clearFocusHighlight()
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    logKey("UP $keyName (code=$keyCode) -> BACK")
                }
                return true
            }
            return true
        }

        // 7. Navigation Mode: Forward Skip Button -> Short: Recents | Long: Focus <-> Swipe Mode
        if (isForwardKey(keyCode)) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    forwardLongPressHandled = false
                    handler.removeCallbacks(forwardWheelModeToggleRunnable)
                    handler.postDelayed(forwardWheelModeToggleRunnable, longPressMs)
                }
                return true
            } else if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(forwardWheelModeToggleRunnable)
                if (!forwardLongPressHandled) {
                    lastFocusedBounds = null
                    overlayController?.clearFocusHighlight()
                    performGlobalAction(GLOBAL_ACTION_RECENTS)
                    logKey("UP $keyName (code=$keyCode) -> RECENTS")
                }
                return true
            }
            return true
        }

        if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            logKey("DOWN $keyName (code=$keyCode, scan=$scanCode) -> [UNMAPPED]")
        }
        return super.onKeyEvent(event)
    }

    private fun toggleNavigationModeInternal() {
        if (isRadialWheelOpen) {
            closeRadialWheel(cancelled = true)
        }
        resetWheelQueues()
        isNavigationMode = !isNavigationMode
        WheelConfigStore.setPersistedModes(this, isNavigationMode = isNavigationMode)
        if (isNavigationMode) {
            snapshotNavVolume()
        } else {
            lastFocusedBounds = null
            overlayController?.clearFocusHighlight()
        }
        val label = if (isNavigationMode) "Navigation Mode" else "Volume / Media Mode"
        overlayController?.showModeBanner(label, highlightAccent = isNavigationMode)
        vibratePulse(if (isNavigationMode) 55L else 110L)
        notifyStateAndForeground()
        logKey("MODE -> ${if (isNavigationMode) "NAV" else "VOLUME/MEDIA"}")
    }

    private fun toggleScrollAxisInternal() {
        scrollAxis = if (scrollAxis == ScrollAxis.VERTICAL) ScrollAxis.HORIZONTAL else ScrollAxis.VERTICAL
        WheelConfigStore.setPersistedModes(this, scrollAxis = scrollAxis)
        lastFocusedBounds = null
        overlayController?.clearFocusHighlight()
        overlayController?.showModeBanner("Axis: ${scrollAxis.label}", highlightAccent = true)
        vibratePulse(45L)
        notifyStateAndForeground()
        logKey("AXIS -> ${scrollAxis.label.uppercase(Locale.US)}")
    }

    private fun toggleWheelModeInternal() {
        wheelMode = if (wheelMode == WheelMode.FOCUS) WheelMode.SWIPE else WheelMode.FOCUS
        WheelConfigStore.setPersistedModes(this, wheelMode = wheelMode)
        if (wheelMode == WheelMode.SWIPE) {
            lastFocusedBounds = null
            overlayController?.clearFocusHighlight()
        }
        overlayController?.showModeBanner("Wheel: ${wheelMode.label}", highlightAccent = true)
        vibratePulse(45L)
        notifyStateAndForeground()
        logKey("WHEEL MODE -> ${wheelMode.label.uppercase(Locale.US)}")
    }

    private fun togglePocketLockInternal() {
        isPocketLocked = !isPocketLocked
        if (isPocketLocked) {
            resetWheelQueues()
            stopSeekTimers()
            if (isRadialWheelOpen) closeRadialWheel(cancelled = true)
            lastFocusedBounds = null
            overlayController?.clearFocusHighlight()
            overlayController?.showModeBanner("Pocket Lock ON (Hold Play/Pause to Unlock)", highlightAccent = false)
            vibrateEdgeTick()
        } else {
            overlayController?.showModeBanner("SurFí Unlocked", highlightAccent = true)
            vibratePulse(55L)
        }
        notifyStateAndForeground()
        logKey("POCKET LOCK -> ${if (isPocketLocked) "ON" else "OFF"}")
    }

    private fun notifyStateAndForeground() {
        notifyStateListeners()
        SurfiForegroundService.sync(this)
        SurfiTileService.requestRefresh(this)
    }

    private fun openRadialWheel() {
        snapshotNavVolume()
        lastFocusedBounds = null
        overlayController?.clearFocusHighlight()
        val effectiveProfile = WheelConfigStore.getEffectiveProfileId(this, currentForegroundPackage)
        val slots = WheelConfigStore.getSlots(this, effectiveProfile)
        activeRadialSlots = slots
        radialSelectedIndex = 0
        isRadialWheelOpen = true
        val nowPlaying = MediaSessionBridgeService.getNowPlayingSummary(this)
        overlayController?.showRadialWheel(slots, radialSelectedIndex, nowPlaying)
        vibratePulse(40L)
        logKey("CENTER LONG -> RADIAL WHEEL OPEN ($effectiveProfile)")
    }

    private fun closeRadialWheel(cancelled: Boolean) {
        isRadialWheelOpen = false
        overlayController?.hideRadialWheel()
        if (cancelled) {
            vibratePulse(25L)
            logKey("RADIAL WHEEL -> CANCELLED")
        }
    }

    private fun executeRadialSlot(index: Int) {
        val slots = activeRadialSlots.ifEmpty { WheelConfigStore.getSlots(this) }
        val count = slots.size.coerceAtLeast(1)
        val slot = slots.getOrElse(((index % count) + count) % count) { return }
        vibratePulse(35L)
        logKey("RADIAL CONFIRM -> ${slot.displayLabel}")

        RadialSlotExecutor.execute(
            service = this,
            slot = slot,
            handler = handler,
            audioManager = audioManager,
            overlayController = overlayController,
            getScreenBounds = { getScreenBounds() },
            dispatchMediaKey = { code -> dispatchMediaKey(code) },
            dispatchTapAt = { x, y -> dispatchTapAt(x, y) },
            seekByDelta = { delta -> MediaSessionBridgeService.seekByDelta(this, delta) },
            snapshotNavVolume = { snapshotNavVolume() },
            toggleSwipeMode = { toggleWheelModeInternal() },
            toggleAxis = { toggleScrollAxisInternal() },
            togglePocketLock = { togglePocketLockInternal() },
            logKey = { msg -> logKey(msg) }
        )
    }

    private fun performSeekStep(forward: Boolean) {
        val deltaMs = if (forward) 5000L else -5000L
        if (MediaSessionBridgeService.seekByDelta(this, deltaMs)) {
            logKey("SEEK ${if (forward) "+5s" else "-5s"} (MediaSession)")
            return
        }
        val key = if (forward) KeyEvent.KEYCODE_MEDIA_FAST_FORWARD else KeyEvent.KEYCODE_MEDIA_REWIND
        dispatchMediaKey(key)
        logKey("SEEK ${if (forward) "FFWD" else "REW"} (MediaKey)")
    }

    private fun performVolumeModeCenterAction() {
        when (WheelConfigStore.centerVolAction) {
            CenterVolAction.PLAY_PAUSE -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            CenterVolAction.CENTER_TAP -> {
                val b = getScreenBounds()
                dispatchTapAt(b.exactCenterX(), b.exactCenterY())
            }
            CenterVolAction.SMART_FOCUS_OR_PLAY -> {
                val root = rootInActiveWindow
                val focused = root?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
                    ?: root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                if (focused != null && clickNodeOrParent(focused)) {
                    return
                }
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            }
        }
    }

    private fun stopSeekTimers() {
        handler.removeCallbacks(mediaSeekForwardRunnable)
        handler.removeCallbacks(mediaSeekBackwardRunnable)
    }

    private fun startTapCaptureInternal(
        direction: CardinalDirection,
        profileId: String,
        onCaptured: (Float, Float) -> Unit
    ) {
        overlayController?.startTapCapture(
            direction = direction,
            onCaptured = { xRatio, yRatio ->
                WheelConfigStore.saveSlot(
                    context = this,
                    direction = direction,
                    actionType = RadialActionType.SCREEN_TAP_MACRO,
                    customLabel = "Tap (${(xRatio * 100).toInt()}%,${(yRatio * 100).toInt()}%)",
                    tapXRatio = xRatio,
                    tapYRatio = yRatio,
                    profileId = profileId
                )
                onCaptured(xRatio, yRatio)
            },
            onCancelled = {}
        )
    }

    private fun isScreenInteractive(): Boolean =
        powerManager?.isInteractive ?: true

    private fun scheduleRestoreNavVolume() {
        if (!restoreNavPending) {
            restoreNavPending = true
            handler.post(restoreNavRunnable)
        }
    }

    private fun scheduleFocusWorker() {
        if (focusWorkerScheduled) return
        focusWorkerScheduled = true
        val debounce = WheelConfigStore.wheelDebounceMs.toLong()
        val elapsed = SystemClock.uptimeMillis() - lastFocusDispatchTime
        val delay = (debounce - elapsed).coerceAtLeast(0L)
        if (delay == 0L) {
            handler.post(processFocusWorkerRunnable)
        } else {
            handler.postDelayed(processFocusWorkerRunnable, delay)
        }
    }

    private fun enqueueSwipeWheelTick(isClockwise: Boolean) {
        if (isGestureInProgress) {
            if (queuedSwipeBurstCount == 0 || queuedSwipeClockwise == isClockwise) {
                queuedSwipeClockwise = isClockwise
                queuedSwipeBurstCount = (queuedSwipeBurstCount + 1).coerceAtMost(4)
            } else {
                queuedSwipeClockwise = isClockwise
                queuedSwipeBurstCount = 1
            }
            return
        }

        if (pendingSwipeBurstCount == 0 || pendingSwipeClockwise == isClockwise) {
            pendingSwipeClockwise = isClockwise
            pendingSwipeBurstCount = (pendingSwipeBurstCount + 1).coerceAtMost(4)
        } else {
            pendingSwipeClockwise = isClockwise
            pendingSwipeBurstCount = 1
        }

        if (pendingSwipeBurstCount >= 4) {
            handler.removeCallbacks(flushSwipeBurstRunnable)
            swipeBurstScheduled = false
            flushSwipeBurstRunnable.run()
        } else if (!swipeBurstScheduled) {
            swipeBurstScheduled = true
            handler.postDelayed(flushSwipeBurstRunnable, swipeBurstWindowMs)
        }
    }

    private fun drainQueuedSwipeAfterFrame() {
        if (queuedSwipeBurstCount > 0 && isNavigationMode && !isRadialWheelOpen && !isPocketLocked && wheelMode == WheelMode.SWIPE) {
            val nextCount = queuedSwipeBurstCount
            val nextCw = queuedSwipeClockwise
            queuedSwipeBurstCount = 0
            handler.postDelayed({
                if (!isGestureInProgress && isNavigationMode && !isRadialWheelOpen && !isPocketLocked && wheelMode == WheelMode.SWIPE) {
                    performDirectionalSwipe(isClockwise = nextCw, burstCount = nextCount)
                }
            }, 16L)
        } else {
            queuedSwipeBurstCount = 0
        }
    }

    private fun resetWheelQueues() {
        pendingRadialDelta = 0
        radialWorkerScheduled = false
        pendingFocusDelta = 0
        focusWorkerScheduled = false
        pendingSwipeBurstCount = 0
        queuedSwipeBurstCount = 0
        swipeBurstScheduled = false
        handler.removeCallbacks(processRadialWheelRunnable)
        handler.removeCallbacks(processFocusWorkerRunnable)
        handler.removeCallbacks(flushSwipeBurstRunnable)
    }

    private fun getScreenBounds(): Rect {
        val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (wm != null) {
            val b = wm.currentWindowMetrics.bounds
            if (!b.isEmpty) {
                return b
            }
        }
        val dm = resources.displayMetrics
        return Rect(0, 0, dm.widthPixels, dm.heightPixels)
    }

    private fun dispatchSingleFlightGesture(gesture: GestureDescription, durationMs: Long) {
        if (isGestureInProgress) return
        isGestureInProgress = true
        handler.removeCallbacks(gestureWatchdogRunnable)
        handler.postDelayed(gestureWatchdogRunnable, durationMs + gestureWatchdogBaseMs)

        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    handler.removeCallbacks(gestureWatchdogRunnable)
                    isGestureInProgress = false
                    drainQueuedSwipeAfterFrame()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    handler.removeCallbacks(gestureWatchdogRunnable)
                    isGestureInProgress = false
                    queuedSwipeBurstCount = 0
                }
            },
            handler
        )
        if (!accepted) {
            handler.removeCallbacks(gestureWatchdogRunnable)
            isGestureInProgress = false
            queuedSwipeBurstCount = 0
        }
    }

    private fun dispatchTapAt(x: Float, y: Float) {
        if (isGestureInProgress) return
        val bounds = getScreenBounds()
        val safeX = x.coerceIn(bounds.left + 2f, bounds.right - 2f)
        val safeY = y.coerceIn(bounds.top + 2f, bounds.bottom - 2f)
        val path = Path().apply { moveTo(safeX, safeY) }
        val tap = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 45L))
            .build()
        dispatchSingleFlightGesture(tap, 45L)
    }

    private fun performDirectionalSwipe(isClockwise: Boolean, burstCount: Int) {
        if (isGestureInProgress) return
        val bounds = getScreenBounds()
        val w = bounds.width().toFloat().coerceAtLeast(100f)
        val h = bounds.height().toFloat().coerceAtLeast(100f)
        val cx = bounds.left + w * 0.5f
        val cy = bounds.top + h * 0.5f

        val sens = (WheelConfigStore.swipeSensitivity - 50) / 50f // -0.8 .. +1.0
        val clampedBurst = burstCount.coerceIn(1, 4)
        val baseFraction = (0.24f + sens * 0.08f).coerceIn(0.14f, 0.34f)
        val burstStep = 0.06f + (sens.coerceAtLeast(0f) * 0.015f)
        val travelFraction = (baseFraction + (clampedBurst - 1) * burstStep).coerceAtMost(0.43f)
        val durationMs = (165L - (clampedBurst - 1) * 16L - (sens * 22f).toLong()).coerceIn(95L, 210L)

        val minX = bounds.left + w * 0.07f
        val maxX = bounds.right - w * 0.07f
        val minY = bounds.top + h * 0.07f
        val maxY = bounds.bottom - h * 0.07f

        val path = Path().apply { moveTo(cx, cy) }
        val directionLabel: String
        if (scrollAxis == ScrollAxis.VERTICAL) {
            val travelY = h * travelFraction
            if (!isClockwise) {
                val endY = (cy - travelY).coerceAtLeast(minY)
                path.lineTo(cx, endY)
                directionLabel = "SWIPE UP"
            } else {
                val endY = (cy + travelY).coerceAtMost(maxY)
                path.lineTo(cx, endY)
                directionLabel = "SWIPE DOWN"
            }
        } else {
            val travelX = w * travelFraction
            if (isClockwise) {
                val endX = (cx + travelX).coerceAtMost(maxX)
                path.lineTo(endX, cy)
                directionLabel = "SWIPE RIGHT"
            } else {
                val endX = (cx - travelX).coerceAtLeast(minX)
                path.lineTo(endX, cy)
                directionLabel = "SWIPE LEFT"
            }
        }

        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build()
        dispatchSingleFlightGesture(gesture, durationMs)
        logKey("WHEEL x$clampedBurst -> $directionLabel")
    }

    private fun performSelectOrCenterTap() {
        val root = rootInActiveWindow
        if (root != null) {
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
                ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && clickNodeOrParent(focused)) {
                return
            }
        }
        val bounds = getScreenBounds()
        dispatchTapAt(bounds.exactCenterX(), bounds.exactCenterY())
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

    private fun dispatchMediaKey(keyCode: Int) {
        try {
            val am = audioManager ?: return
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (_: Throwable) {
        }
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

    private fun navigateUI(steps: Int) {
        if (steps == 0) return
        val forward = steps > 0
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
                forward && currentIndex < items.lastIndex -> (currentIndex + steps).coerceAtMost(items.lastIndex)
                !forward && currentIndex > 0 -> (currentIndex + steps).coerceAtLeast(0)
                else -> currentIndex + steps
            }

            if (targetIndex in items.indices) {
                focusItem(items[targetIndex])
                vibratePulse(14L)
                return
            } else {
                val scrollable = findScrollableNode(root, scrollAxis) ?: findScrollableNode(root, null)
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
                                val edgeNode = if (forward) updatedItems.lastOrNull() else updatedItems.firstOrNull()
                                if (edgeNode != null) {
                                    focusItem(edgeNode)
                                }
                            } catch (_: Throwable) {
                            }
                        }, 120L)
                        return
                    }
                }
                // Boundary reached with no scrollable container remaining
                vibrateEdgeTick()
                return
            }
        }

        // Smooth dead-center axis-aware fallback swipe when no scrollable node responds
        if (isGestureInProgress) return
        val bounds = getScreenBounds()
        val w = bounds.width().toFloat().coerceAtLeast(100f)
        val h = bounds.height().toFloat().coerceAtLeast(100f)
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val path = Path().apply { moveTo(cx, cy) }
        if (scrollAxis == ScrollAxis.HORIZONTAL) {
            val endX = if (forward) (cx - w * 0.28f).coerceAtLeast(bounds.left + w * 0.08f) else (cx + w * 0.28f).coerceAtMost(bounds.right - w * 0.08f)
            path.lineTo(endX, cy)
        } else {
            val endY = if (forward) (cy - h * 0.28f).coerceAtLeast(bounds.top + h * 0.08f) else (cy + h * 0.28f).coerceAtMost(bounds.bottom - h * 0.08f)
            path.lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 140L))
            .build()
        dispatchSingleFlightGesture(gesture, 140L)
    }

    private fun focusItem(target: AccessibilityNodeInfo) {
        target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id)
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
        val screenBounds = getScreenBounds()
        val raw = mutableListOf<AccessibilityNodeInfo>()
        traverseInteractive(root, screenBounds, raw, includeFocusableOnly = false, depth = 0)
        if (raw.isEmpty()) {
            traverseInteractive(root, screenBounds, raw, includeFocusableOnly = true, depth = 0)
        }

        val seenBounds = HashSet<Rect>()
        val deduped = ArrayList<Pair<AccessibilityNodeInfo, Rect>>(raw.size)
        for (node in raw) {
            val r = Rect()
            node.getBoundsInScreen(r)
            if (!r.isEmpty && seenBounds.add(r)) {
                deduped.add(node to r)
            }
        }

        val sorted = if (scrollAxis == ScrollAxis.HORIZONTAL) {
            deduped.sortedWith(compareBy({ it.second.left / 18 }, { it.second.top / 18 }))
        } else {
            deduped.sortedWith(compareBy({ it.second.top / 18 }, { it.second.left / 18 }))
        }
        return sorted.map { it.first }
    }

    private fun traverseInteractive(
        node: AccessibilityNodeInfo?,
        screenBounds: Rect,
        out: MutableList<AccessibilityNodeInfo>,
        includeFocusableOnly: Boolean,
        depth: Int
    ) {
        if (node == null || depth > 18 || out.size >= 160 || !node.isVisibleToUser) return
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
            if (out.size >= 160) break
            traverseInteractive(node.getChild(i), screenBounds, out, includeFocusableOnly, depth + 1)
        }
    }

    private fun findScrollableNode(
        node: AccessibilityNodeInfo?,
        preferredAxis: ScrollAxis?,
        depth: Int = 0
    ): AccessibilityNodeInfo? {
        if (node == null || depth > 18 || !node.isVisibleToUser) return null
        if (node.isScrollable) {
            if (preferredAxis == null) return node
            val r = Rect()
            node.getBoundsInScreen(r)
            val looksHorizontal = r.width() > r.height()
            if ((preferredAxis == ScrollAxis.HORIZONTAL && looksHorizontal) ||
                (preferredAxis == ScrollAxis.VERTICAL && !looksHorizontal)
            ) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val found = findScrollableNode(node.getChild(i), preferredAxis, depth + 1)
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
            clickNodeOrParent(target)
        } else if (items.isNotEmpty()) {
            focusItem(items.first())
        }
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        var parent = node.parent
        var hops = 0
        while (parent != null && hops < 5) {
            if (parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            parent = parent.parent
            hops++
        }
        return false
    }

    private fun getVibrator(): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun vibratePulse(baseDurationMs: Long) {
        val strength = WheelConfigStore.hapticStrength
        if (strength <= 0) return
        try {
            val vibrator = getVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val amplitude = if (vibrator.hasAmplitudeControl()) {
                ((strength * 255) / 100).coerceIn(20, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            val scaledDuration = ((baseDurationMs * (0.6f + 0.6f * (strength / 100f))).toLong()).coerceAtLeast(10L)
            vibrator.vibrate(VibrationEffect.createOneShot(scaledDuration, amplitude))
        } catch (_: Throwable) {
        }
    }

    private fun vibrateEdgeTick() {
        val strength = WheelConfigStore.hapticStrength
        if (strength <= 0) return
        try {
            val vibrator = getVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val amplitude = if (vibrator.hasAmplitudeControl()) {
                ((strength * 255) / 100).coerceIn(24, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            val timings = longArrayOf(0, 14, 42, 14)
            val amps = intArrayOf(0, amplitude, 0, amplitude)
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
        } catch (_: Throwable) {
        }
    }

    private fun logKey(message: String) {
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        appendLog("[$time] $message")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() &&
                pkg != packageName &&
                pkg != "com.android.systemui" &&
                pkg != "android"
            ) {
                if (pkg != currentForegroundPackage) {
                    currentForegroundPackage = pkg
                    if (WheelConfigStore.autoSwitchPerApp && WheelConfigStore.hasProfile(this, pkg)) {
                        val preferred = WheelConfigStore.getProfilePreferredWheelMode(this, pkg)
                        if (preferred != null && preferred != wheelMode) {
                            wheelMode = preferred
                            if (wheelMode == WheelMode.SWIPE) {
                                lastFocusedBounds = null
                                overlayController?.clearFocusHighlight()
                            }
                            notifyStateAndForeground()
                            logKey("AUTO PROFILE ($pkg) -> ${wheelMode.label}")
                        }
                    }
                }
            }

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
            isRadialWheelOpen = false
            overlayController?.destroy()
        } catch (_: Throwable) {
        }
    }
}
