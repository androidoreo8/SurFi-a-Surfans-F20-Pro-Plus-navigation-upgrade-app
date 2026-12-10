package com.surfans.ipodwheel

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo

object RadialSlotExecutor {

    fun execute(
        service: AccessibilityService,
        slot: RadialSlotConfig,
        handler: Handler,
        audioManager: AudioManager?,
        overlayController: OverlayController?,
        getScreenBounds: () -> Rect,
        dispatchMediaKey: (Int) -> Unit,
        dispatchTapAt: (Float, Float) -> Unit,
        seekByDelta: (Long) -> Boolean,
        snapshotNavVolume: () -> Unit,
        toggleSwipeMode: () -> Unit,
        toggleAxis: () -> Unit,
        togglePocketLock: () -> Unit,
        logKey: (String) -> Unit
    ) {
        when (slot.actionType) {
            RadialActionType.QUICK_SETTINGS ->
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)

            RadialActionType.NOTIFICATIONS ->
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)

            RadialActionType.LOCK_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                }
            }

            RadialActionType.SCREENSHOT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    handler.postDelayed({
                        try {
                            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                        } catch (_: Throwable) {
                        }
                    }, 160L)
                }
            }

            RadialActionType.TOGGLE_SWIPE_MODE -> toggleSwipeMode()
            RadialActionType.TOGGLE_AXIS -> toggleAxis()
            RadialActionType.RECENTS -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            RadialActionType.BACK -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            RadialActionType.HOME -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)

            RadialActionType.MEDIA_PLAY_PAUSE -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            RadialActionType.MEDIA_NEXT -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            RadialActionType.MEDIA_PREV -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

            RadialActionType.SEEK_FORWARD_15 -> {
                if (!seekByDelta(15000L)) {
                    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
                }
                overlayController?.showModeBanner("Seek +15s", highlightAccent = true)
            }

            RadialActionType.SEEK_BACK_15 -> {
                if (!seekByDelta(-15000L)) {
                    dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_REWIND)
                }
                overlayController?.showModeBanner("Seek -15s", highlightAccent = true)
            }

            RadialActionType.MUTE_TOGGLE -> {
                try {
                    val am = audioManager ?: return
                    am.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_TOGGLE_MUTE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    snapshotNavVolume()
                } catch (_: Throwable) {
                }
            }

            RadialActionType.BRIGHTNESS_UP -> adjustBrightness(service, delta = 28, overlayController)
            RadialActionType.BRIGHTNESS_DOWN -> adjustBrightness(service, delta = -28, overlayController)

            RadialActionType.KEEP_SCREEN_ON -> {
                val active = overlayController?.toggleKeepScreenOn() == true
                overlayController?.showModeBanner(
                    if (active) "Keep Screen Awake: ON" else "Keep Screen Awake: OFF",
                    highlightAccent = active
                )
            }

            RadialActionType.POCKET_LOCK -> togglePocketLock()

            RadialActionType.OPEN_SURFI_SETTINGS -> {
                try {
                    val intent = Intent(service, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    service.startActivity(intent)
                } catch (_: Throwable) {
                }
            }

            RadialActionType.LAUNCH_APP -> {
                val pkg = slot.packageName ?: return
                try {
                    val launchIntent = service.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    }
                    if (launchIntent != null) {
                        service.startActivity(launchIntent)
                    } else {
                        overlayController?.showModeBanner("App not found", highlightAccent = false)
                    }
                } catch (_: Throwable) {
                }
            }

            RadialActionType.MUSIC_SHUFFLE,
            RadialActionType.MUSIC_REPEAT,
            RadialActionType.MUSIC_LIKE,
            RadialActionType.MUSIC_ADD_PLAYLIST,
            RadialActionType.MUSIC_LIBRARY,
            RadialActionType.MUSIC_QUEUE,
            RadialActionType.MUSIC_SEARCH,
            RadialActionType.MUSIC_CUSTOM_LABEL -> {
                handler.postDelayed({
                    try {
                        executeMusicSlot(service, slot, overlayController, dispatchTapAt, logKey)
                    } catch (_: Throwable) {
                    }
                }, 145L)
            }

            RadialActionType.SCREEN_TAP_MACRO -> {
                if (slot.tapXRatio >= 0f && slot.tapYRatio >= 0f) {
                    handler.postDelayed({
                        try {
                            val bounds = getScreenBounds()
                            val x = bounds.left + slot.tapXRatio.coerceIn(0.02f, 0.98f) * bounds.width()
                            val y = bounds.top + slot.tapYRatio.coerceIn(0.02f, 0.98f) * bounds.height()
                            dispatchTapAt(x, y)
                        } catch (_: Throwable) {
                        }
                    }, 145L)
                }
            }
        }
    }

    private fun adjustBrightness(
        service: AccessibilityService,
        delta: Int,
        overlayController: OverlayController?
    ) {
        try {
            if (!Settings.System.canWrite(service)) {
                overlayController?.showModeBanner("Grant Modify System Settings for Brightness", highlightAccent = false)
                val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:${service.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                service.startActivity(intent)
                return
            }
            val cr = service.contentResolver
            Settings.System.putInt(
                cr,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val current = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
            val next = (current + delta).coerceIn(10, 255)
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, next)
            val pct = (next * 100) / 255
            overlayController?.showModeBanner("Brightness $pct%", highlightAccent = true)
        } catch (_: Throwable) {
        }
    }

    private fun executeMusicSlot(
        service: AccessibilityService,
        slot: RadialSlotConfig,
        overlayController: OverlayController?,
        dispatchTapAt: (Float, Float) -> Unit,
        logKey: (String) -> Unit
    ) {
        val root: AccessibilityNodeInfo? = service.rootInActiveWindow
        val clickedOnScreen = MusicActionResolver.tryClickOnScreen(
            root = root,
            actionType = slot.actionType,
            customQuery = slot.matchQuery,
            dispatchTap = dispatchTapAt
        )
        if (clickedOnScreen) {
            overlayController?.showModeBanner(slot.displayLabel, highlightAccent = true)
            logKey("MUSIC SCREEN -> ${slot.displayLabel}")
            return
        }

        val triggeredBg = MediaSessionBridgeService.triggerBackgroundAction(
            context = service,
            actionType = slot.actionType,
            customQuery = slot.matchQuery
        )
        if (triggeredBg) {
            overlayController?.showModeBanner("${slot.displayLabel} (Now Playing)", highlightAccent = true)
            logKey("MUSIC BG -> ${slot.displayLabel}")
            return
        }

        val hint = if (MediaSessionBridgeService.isNotificationAccessEnabled(service)) {
            "Open player for ${slot.displayLabel}"
        } else {
            "Open player (or enable Notif. Access)"
        }
        overlayController?.showModeBanner(hint, highlightAccent = false)
        logKey("MUSIC MISS -> ${slot.displayLabel}")
    }
}
