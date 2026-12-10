package com.surfans.ipodwheel

import android.app.AlertDialog
import android.content.Intent
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import java.util.Locale

object SlotCustomizerDialogs {

    fun showCategoryPicker(
        activity: MainActivity,
        direction: CardinalDirection,
        profileId: String,
        onUpdated: () -> Unit
    ) {
        val categories = arrayOf(
            "Music Player Actions...",
            "System & Playback Controls...",
            "Launch an App..."
        )
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("${direction.label} Slot")
            .setItems(categories) { _, idx ->
                when (idx) {
                    0 -> showMusicActionPicker(activity, direction, profileId, onUpdated)
                    1 -> showSystemActionPicker(activity, direction, profileId, onUpdated)
                    else -> showAppPicker(activity, direction, profileId, onUpdated)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMusicActionPicker(
        activity: MainActivity,
        direction: CardinalDirection,
        profileId: String,
        onUpdated: () -> Unit
    ) {
        val options = listOf(
            RadialActionType.MUSIC_SHUFFLE,
            RadialActionType.MUSIC_REPEAT,
            RadialActionType.MUSIC_LIKE,
            RadialActionType.MUSIC_ADD_PLAYLIST,
            RadialActionType.MUSIC_LIBRARY,
            RadialActionType.MUSIC_QUEUE,
            RadialActionType.MUSIC_SEARCH,
            RadialActionType.MEDIA_NEXT,
            RadialActionType.MEDIA_PREV,
            RadialActionType.SEEK_FORWARD_15,
            RadialActionType.SEEK_BACK_15,
            RadialActionType.MUSIC_CUSTOM_LABEL,
            RadialActionType.SCREEN_TAP_MACRO
        )
        val labels = options.map {
            when (it) {
                RadialActionType.MUSIC_CUSTOM_LABEL -> "Custom Button Label..."
                RadialActionType.SCREEN_TAP_MACRO -> "Capture Screen Tap Spot..."
                else -> it.defaultLabel
            }
        }.toTypedArray()

        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("${direction.label}: Music Action")
            .setItems(labels) { _, which ->
                when (val chosen = options[which]) {
                    RadialActionType.MUSIC_CUSTOM_LABEL ->
                        showCustomLabelDialog(activity, direction, profileId, onUpdated)
                    RadialActionType.SCREEN_TAP_MACRO ->
                        showTapCaptureDialog(activity, direction, profileId, onUpdated)
                    else -> {
                        WheelConfigStore.saveSlot(activity, direction, chosen, profileId = profileId)
                        onUpdated()
                    }
                }
            }
            .setNegativeButton("Back") { _, _ ->
                showCategoryPicker(activity, direction, profileId, onUpdated)
            }
            .show()
    }

    private fun showSystemActionPicker(
        activity: MainActivity,
        direction: CardinalDirection,
        profileId: String,
        onUpdated: () -> Unit
    ) {
        val options = listOf(
            RadialActionType.QUICK_SETTINGS,
            RadialActionType.NOTIFICATIONS,
            RadialActionType.LOCK_SCREEN,
            RadialActionType.SCREENSHOT,
            RadialActionType.TOGGLE_SWIPE_MODE,
            RadialActionType.TOGGLE_AXIS,
            RadialActionType.RECENTS,
            RadialActionType.BACK,
            RadialActionType.HOME,
            RadialActionType.MEDIA_PLAY_PAUSE,
            RadialActionType.MUTE_TOGGLE,
            RadialActionType.BRIGHTNESS_UP,
            RadialActionType.BRIGHTNESS_DOWN,
            RadialActionType.KEEP_SCREEN_ON,
            RadialActionType.POCKET_LOCK,
            RadialActionType.OPEN_SURFI_SETTINGS
        )
        val labels = options.map { it.defaultLabel }.toTypedArray()

        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("${direction.label}: System Control")
            .setItems(labels) { _, which ->
                WheelConfigStore.saveSlot(activity, direction, options[which], profileId = profileId)
                onUpdated()
            }
            .setNegativeButton("Back") { _, _ ->
                showCategoryPicker(activity, direction, profileId, onUpdated)
            }
            .show()
    }

    private fun showCustomLabelDialog(
        activity: MainActivity,
        direction: CardinalDirection,
        profileId: String,
        onUpdated: () -> Unit
    ) {
        val d = activity.resources.displayMetrics.density
        val pad = (16f * d).toInt()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val queryInput = EditText(activity).apply {
            hint = "Button label/text to match (e.g. Lyrics, EQ)"
        }
        val titleInput = EditText(activity).apply {
            hint = "Wheel display name (optional)"
        }
        container.addView(queryInput)
        container.addView(titleInput)

        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Custom Button Match (${direction.label})")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val query = queryInput.text?.toString()?.trim().orEmpty()
                if (query.isNotEmpty()) {
                    val customName = titleInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: query
                    WheelConfigStore.saveSlot(
                        context = activity,
                        direction = direction,
                        actionType = RadialActionType.MUSIC_CUSTOM_LABEL,
                        customLabel = customName,
                        matchQuery = query,
                        profileId = profileId
                    )
                    onUpdated()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTapCaptureDialog(
        activity: MainActivity,
        direction: CardinalDirection,
        profileId: String,
        onUpdated: () -> Unit
    ) {
        val items = arrayOf(
            "Floating Tap Capture (Tap Over Player)",
            "Enter X% / Y% Coordinates Manually"
        )
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Screen Tap Spot (${direction.label})")
            .setItems(items) { _, idx ->
                if (idx == 0) {
                    val started = WheelRemapService.requestTapCapture(direction, profileId) { _, _ ->
                        activity.runOnUiThread { onUpdated() }
                    }
                    if (started) {
                        activity.moveTaskToBack(true)
                    } else {
                        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Accessibility Service Required")
                            .setMessage("Enable SurFí in Accessibility Settings first to capture a screen tap over other apps.")
                            .setPositiveButton("OK", null)
                            .show()
                    }
                } else {
                    showManualCoordinatesDialog(activity, direction, profileId, onUpdated)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showManualCoordinatesDialog(
        activity: MainActivity,
        direction: CardinalDirection,
        profileId: String,
        onUpdated: () -> Unit
    ) {
        val d = activity.resources.displayMetrics.density
        val pad = (16f * d).toInt()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val xInput = EditText(activity).apply {
            hint = "Horizontal X% (0 - 100)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val yInput = EditText(activity).apply {
            hint = "Vertical Y% (0 - 100)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        container.addView(xInput)
        container.addView(yInput)

        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Tap Coordinates (${direction.label})")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val xPct = xInput.text?.toString()?.toIntOrNull()?.coerceIn(2, 98) ?: 50
                val yPct = yInput.text?.toString()?.toIntOrNull()?.coerceIn(2, 98) ?: 50
                WheelConfigStore.saveSlot(
                    context = activity,
                    direction = direction,
                    actionType = RadialActionType.SCREEN_TAP_MACRO,
                    customLabel = "Tap ($xPct%,$yPct%)",
                    tapXRatio = xPct / 100f,
                    tapYRatio = yPct / 100f,
                    profileId = profileId
                )
                onUpdated()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAppPicker(
        activity: MainActivity,
        direction: CardinalDirection,
        profileId: String,
        onUpdated: () -> Unit
    ) {
        val apps = queryLauncherApps(activity)
        if (apps.isEmpty()) {
            AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("No Launcher Apps Found")
                .setMessage("No launchable apps were returned by Android.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val appNames = apps.map { it.first }.toTypedArray()
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Choose App for ${direction.label}")
            .setItems(appNames) { _, index ->
                val (appLabel, pkg) = apps[index]
                WheelConfigStore.saveSlot(
                    context = activity,
                    direction = direction,
                    actionType = RadialActionType.LAUNCH_APP,
                    customLabel = appLabel,
                    packageName = pkg,
                    profileId = profileId
                )
                onUpdated()
            }
            .setNegativeButton("Back") { _, _ ->
                showCategoryPicker(activity, direction, profileId, onUpdated)
            }
            .show()
    }

    fun showAddProfileDialog(
        activity: MainActivity,
        onCreated: (String) -> Unit
    ) {
        val apps = queryLauncherApps(activity)
        if (apps.isEmpty()) return
        val names = apps.map { it.first }.toTypedArray()
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Create Per-App Wheel Profile")
            .setItems(names) { _, idx ->
                val (label, pkg) = apps[idx]
                WheelConfigStore.createAppProfile(activity, pkg, label, copyFromGlobal = true)
                onCreated(pkg)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun queryLauncherApps(activity: MainActivity): List<Pair<String, String>> {
        val pm = activity.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        return pm.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == activity.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isEmpty()) null else (label to pkg)
            }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase(Locale.US) }
    }
}
