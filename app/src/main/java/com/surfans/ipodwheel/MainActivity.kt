package com.surfans.ipodwheel

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var palette: MaterialYouPalette
    private lateinit var statusText: TextView
    private lateinit var modeText: TextView
    private lateinit var axisWheelText: TextView
    private lateinit var batteryButton: Button
    private lateinit var notifAccessButton: Button
    private lateinit var invertWheelCheckbox: CheckBox
    private lateinit var logText: TextView

    private val slotValueViews = mutableMapOf<CardinalDirection, TextView>()
    private val localFallbackLogs = ArrayDeque<String>()

    private val serviceLogListener: (List<String>) -> Unit = { logs ->
        if (logs.isNotEmpty()) {
            logText.text = logs.joinToString("\n")
        }
    }

    private val serviceStateListener: () -> Unit = {
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WheelConfigStore.load(this)
        palette = WheelConfigStore.resolvePalette(this)

        val d = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * d).toInt()

        val pageScrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(palette.surfaceDeep)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(24))
            setBackgroundColor(palette.surfaceDeep)
        }

        // Header
        val title = TextView(this).apply {
            text = "F20 Pro+ iPod Wheel"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "iPod Click-Wheel & Customizable Radial Controls"
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(0, dp(2), 0, dp(12))
        }
        root.addView(subtitle)

        // Status Card
        val statusCard = createCard(dp(14), dp(12)).apply {
            layoutParams = marginBottomParams(dp(12))
        }
        statusText = TextView(this).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
        }
        statusCard.addView(statusText)

        modeText = TextView(this).apply {
            textSize = 13f
            setTextColor(palette.accent)
            setPadding(0, dp(6), 0, dp(2))
        }
        statusCard.addView(modeText)

        axisWheelText = TextView(this).apply {
            textSize = 12.5f
            setTextColor(palette.textSecondary)
        }
        statusCard.addView(axisWheelText)
        root.addView(statusCard)

        // Setup Buttons
        val btnAccessibility = createPillButton("1. Open Accessibility Settings", accent = true).apply {
            layoutParams = marginBottomParams(dp(8))
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        root.addView(btnAccessibility)

        batteryButton = createPillButton("2. Disable Battery Optimization", accent = false).apply {
            layoutParams = marginBottomParams(dp(8))
            setOnClickListener {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                }
            }
        }
        root.addView(batteryButton)

        notifAccessButton = createPillButton("3. Optional: Notification Access (Seek & BG)", accent = false).apply {
            layoutParams = marginBottomParams(dp(8))
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Throwable) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }
        root.addView(notifAccessButton)

        invertWheelCheckbox = CheckBox(this).apply {
            text = "Invert Focus Wheel Scroll Direction"
            textSize = 13f
            setTextColor(palette.textPrimary)
            isChecked = WheelConfigStore.invertWheelDirection
            setPadding(dp(4), dp(6), dp(4), dp(10))
            setOnCheckedChangeListener { _, isChecked ->
                WheelConfigStore.setInvertWheel(this@MainActivity, isChecked)
            }
        }
        root.addView(invertWheelCheckbox)

        // Radial UI Wheel Customization Section
        val radialHeader = TextView(this).apply {
            text = "RADIAL UI WHEEL (HOLD CENTER)"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(radialHeader)

        val radialHint = TextView(this).apply {
            text = "Tap any direction to assign a music action, system control, tap spot, or app:"
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(radialHint)

        val gridTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = marginBottomParams(dp(8))
        }
        gridTop.addView(createDirectionTile(CardinalDirection.TOP, dp(12), dp(10), rightMargin = dp(8)))
        gridTop.addView(createDirectionTile(CardinalDirection.RIGHT, dp(12), dp(10), rightMargin = 0))
        root.addView(gridTop)

        val gridBottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = marginBottomParams(dp(12))
        }
        gridBottom.addView(createDirectionTile(CardinalDirection.BOTTOM, dp(12), dp(10), rightMargin = dp(8)))
        gridBottom.addView(createDirectionTile(CardinalDirection.LEFT, dp(12), dp(10), rightMargin = 0))
        root.addView(gridBottom)

        // Controls Reference Card
        val controlsCard = createCard(dp(14), dp(12)).apply {
            layoutParams = marginBottomParams(dp(12))
        }
        val controlsHeader = TextView(this).apply {
            text = "CONTROLS"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
            setPadding(0, 0, 0, dp(6))
        }
        controlsCard.addView(controlsHeader)

        val instructions = TextView(this).apply {
            text = "• Play/Pause Hold: Toggle iPod Nav <-> Volume/Media\n" +
                "• Play/Pause Tap: Home (Nav) | Play/Pause (Vol)\n" +
                "• Center Hold (Any Mode): Open / Cancel Radial Wheel\n" +
                "• Center Tap: Select / OK (or Confirm in Wheel)\n" +
                "• [Nav] Reverse: Back (Tap) | Vertical <-> Horiz (Hold)\n" +
                "• [Nav] Forward: Recents (Tap) | Focus <-> Swipe (Hold)\n" +
                "• [Vol/Media] Reverse / Forward Hold: Seek Backward / Forward\n" +
                "• [Swipe Mode] CCW = Up/Left, CW = Down/Right"
            textSize = 12.5f
            setLineSpacing(0f, 1.22f)
            setTextColor(palette.textPrimary)
        }
        controlsCard.addView(instructions)
        root.addView(controlsCard)

        // Live Keycode Logger
        val loggerHeader = TextView(this).apply {
            text = "LIVE HARDWARE KEYCODE LOGGER"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
            setPadding(0, dp(2), 0, dp(6))
        }
        root.addView(loggerHeader)

        val logContainer = createCard(dp(12), dp(12)).apply {
            minimumHeight = dp(160)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        logText = TextView(this).apply {
            text = "Waiting for physical key press..."
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#A5D6A7"))
        }
        logContainer.addView(logText)
        root.addView(logContainer)

        pageScrollView.addView(root)
        setContentView(pageScrollView)
        refreshRadialTiles()
    }

    override fun onStart() {
        super.onStart()
        WheelRemapService.addLogListener(serviceLogListener)
        WheelRemapService.addStateListener(serviceStateListener)
    }

    override fun onStop() {
        WheelRemapService.removeLogListener(serviceLogListener)
        WheelRemapService.removeStateListener(serviceStateListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        WheelConfigStore.load(this)
        refreshRadialTiles()
        updateStatus()
    }

    private fun createCard(padH: Int, padV: Int): LinearLayout {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 16f * d
            setColor(palette.surfaceCard)
            setStroke((1f * d).toInt().coerceAtLeast(1), WheelConfigStore.withAlpha(palette.textSecondary, 40))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(padH, padV, padH, padV)
        }
    }

    private fun createPillButton(label: String, accent: Boolean): Button {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 14f * d
            setColor(if (accent) palette.accent else palette.surfaceElevated)
        }
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (accent) Color.parseColor("#081318") else palette.textPrimary)
            background = bg
            minimumHeight = (48f * d).toInt()
            setPadding((14f * d).toInt(), (10f * d).toInt(), (14f * d).toInt(), (10f * d).toInt())
        }
    }

    private fun createDirectionTile(
        direction: CardinalDirection,
        padH: Int,
        padV: Int,
        rightMargin: Int
    ): LinearLayout {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 14f * d
            setColor(palette.surfaceCard)
            setStroke((1f * d).toInt().coerceAtLeast(1), WheelConfigStore.withAlpha(palette.accent, 85))
        }
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(padH, padV, padH, padV)
            minimumHeight = (56f * d).toInt()
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                this.rightMargin = rightMargin
            }
            setOnClickListener { showCategoryPicker(direction) }
        }

        val dirLabel = TextView(this).apply {
            text = direction.label.uppercase(Locale.US)
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
        }
        val valLabel = TextView(this).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, (2f * d).toInt(), 0, 0)
        }
        slotValueViews[direction] = valLabel
        tile.addView(dirLabel)
        tile.addView(valLabel)
        return tile
    }

    private fun marginBottomParams(bottomPx: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = bottomPx
        }
    }

    private fun refreshRadialTiles() {
        val slots = WheelConfigStore.getSlots(this)
        for (slot in slots) {
            slotValueViews[slot.direction]?.text = slot.displayLabel
        }
    }

    private fun showCategoryPicker(direction: CardinalDirection) {
        val categories = arrayOf(
            "Music Player Actions...",
            "System & Navigation Controls...",
            "Launch an App..."
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("${direction.label} Direction")
            .setItems(categories) { _, idx ->
                when (idx) {
                    0 -> showMusicActionPicker(direction)
                    1 -> showSystemActionPicker(direction)
                    else -> showAppPicker(direction)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMusicActionPicker(direction: CardinalDirection) {
        val options = listOf(
            RadialActionType.MUSIC_SHUFFLE,
            RadialActionType.MUSIC_REPEAT,
            RadialActionType.MUSIC_LIKE,
            RadialActionType.MUSIC_ADD_PLAYLIST,
            RadialActionType.MUSIC_LIBRARY,
            RadialActionType.MUSIC_QUEUE,
            RadialActionType.MUSIC_SEARCH,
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

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("${direction.label}: Music Action")
            .setItems(labels) { _, which ->
                when (val chosen = options[which]) {
                    RadialActionType.MUSIC_CUSTOM_LABEL -> showCustomLabelDialog(direction)
                    RadialActionType.SCREEN_TAP_MACRO -> showTapCaptureDialog(direction)
                    else -> {
                        WheelConfigStore.saveSlot(this, direction, chosen)
                        refreshRadialTiles()
                    }
                }
            }
            .setNegativeButton("Back") { _, _ -> showCategoryPicker(direction) }
            .show()
    }

    private fun showSystemActionPicker(direction: CardinalDirection) {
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
            RadialActionType.MUTE_TOGGLE
        )
        val labels = options.map { it.defaultLabel }.toTypedArray()

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("${direction.label}: System Control")
            .setItems(labels) { _, which ->
                WheelConfigStore.saveSlot(this, direction, options[which])
                refreshRadialTiles()
            }
            .setNegativeButton("Back") { _, _ -> showCategoryPicker(direction) }
            .show()
    }

    private fun showCustomLabelDialog(direction: CardinalDirection) {
        val d = resources.displayMetrics.density
        val pad = (16f * d).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val queryInput = EditText(this).apply {
            hint = "Button label/text to match (e.g. Lyrics, EQ)"
        }
        val titleInput = EditText(this).apply {
            hint = "Wheel display name (optional)"
        }
        container.addView(queryInput)
        container.addView(titleInput)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Custom Button Match (${direction.label})")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val query = queryInput.text?.toString()?.trim().orEmpty()
                if (query.isNotEmpty()) {
                    val customName = titleInput.text?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: query
                    WheelConfigStore.saveSlot(
                        context = this,
                        direction = direction,
                        actionType = RadialActionType.MUSIC_CUSTOM_LABEL,
                        customLabel = customName,
                        matchQuery = query
                    )
                    refreshRadialTiles()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTapCaptureDialog(direction: CardinalDirection) {
        val items = arrayOf(
            "Floating Tap Capture (Tap Over Player)",
            "Enter X% / Y% Coordinates Manually"
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Screen Tap Spot (${direction.label})")
            .setItems(items) { _, idx ->
                if (idx == 0) {
                    val started = WheelRemapService.requestTapCapture(direction) { _, _ ->
                        runOnUiThread { refreshRadialTiles() }
                    }
                    if (started) {
                        moveTaskToBack(true)
                    } else {
                        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Accessibility Service Required")
                            .setMessage("Enable F20 iPod Wheel in Accessibility Settings first to capture a screen tap over other apps.")
                            .setPositiveButton("OK", null)
                            .show()
                    }
                } else {
                    showManualCoordinatesDialog(direction)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showManualCoordinatesDialog(direction: CardinalDirection) {
        val d = resources.displayMetrics.density
        val pad = (16f * d).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val xInput = EditText(this).apply {
            hint = "Horizontal X% (0 - 100)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val yInput = EditText(this).apply {
            hint = "Vertical Y% (0 - 100)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        container.addView(xInput)
        container.addView(yInput)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Tap Coordinates (${direction.label})")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val xPct = xInput.text?.toString()?.toIntOrNull()?.coerceIn(2, 98) ?: 50
                val yPct = yInput.text?.toString()?.toIntOrNull()?.coerceIn(2, 98) ?: 50
                WheelConfigStore.saveSlot(
                    context = this,
                    direction = direction,
                    actionType = RadialActionType.SCREEN_TAP_MACRO,
                    customLabel = "Tap ($xPct%,$yPct%)",
                    tapXRatio = xPct / 100f,
                    tapYRatio = yPct / 100f
                )
                refreshRadialTiles()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAppPicker(direction: CardinalDirection) {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isEmpty()) null else (label to pkg)
            }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase(Locale.US) }

        if (apps.isEmpty()) {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("No Launcher Apps Found")
                .setMessage("No launchable apps were returned by Android.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val appNames = apps.map { it.first }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Choose App for ${direction.label}")
            .setItems(appNames) { _, index ->
                val (appLabel, pkg) = apps[index]
                WheelConfigStore.saveSlot(
                    context = this,
                    direction = direction,
                    actionType = RadialActionType.LAUNCH_APP,
                    customLabel = appLabel,
                    packageName = pkg
                )
                refreshRadialTiles()
            }
            .setNegativeButton("Back") { _, _ -> showCategoryPicker(direction) }
            .show()
    }

    private fun updateStatus() {
        val enabled = isAccessibilityEnabled()
        val running = WheelRemapService.isServiceRunning
        statusText.text = when {
            enabled && running -> "Service: ACTIVE (Persistent)"
            enabled -> "Service: ENABLED (Reconnecting...)"
            else -> "Service: DISABLED — Tap Button 1 to enable"
        }
        statusText.setTextColor(
            if (enabled && running) Color.parseColor("#69F0AE") else Color.parseColor("#FF5252")
        )

        modeText.text = "Mode: ${if (WheelRemapService.isNavigationMode) "iPod Navigation" else "Volume / Media"}"
        axisWheelText.text = "Axis: ${WheelRemapService.scrollAxis.label}  •  Wheel: ${WheelRemapService.wheelMode.label}"

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(packageName) == true
        batteryButton.text = if (ignoringBattery) {
            "2. Battery Optimization: EXEMPT (Protected)"
        } else {
            "2. Disable Battery Optimization"
        }
        batteryButton.isEnabled = !ignoringBattery
        batteryButton.alpha = if (ignoringBattery) 0.65f else 1f

        val notifGranted = MediaSessionBridgeService.isNotificationAccessEnabled(this)
        notifAccessButton.text = if (notifGranted) {
            "3. Notification Access: GRANTED (Seek & BG)"
        } else {
            "3. Optional: Notification Access (Seek & BG)"
        }
        notifAccessButton.alpha = if (notifGranted) 0.78f else 1f
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!WheelRemapService.isServiceRunning) {
            val actionStr = when (event.action) {
                KeyEvent.ACTION_DOWN -> "DOWN"
                KeyEvent.ACTION_UP -> "UP"
                else -> event.action.toString()
            }
            val keyName = KeyEvent.keyCodeToString(event.keyCode)
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            val line = "[$time] $actionStr | $keyName (code=${event.keyCode}, scan=${event.scanCode}, rep=${event.repeatCount})"

            localFallbackLogs.addFirst(line)
            if (localFallbackLogs.size > 40) localFallbackLogs.removeLast()
            logText.text = localFallbackLogs.joinToString("\n")
            updateStatus()
            if (event.keyCode == KeyEvent.KEYCODE_CAMERA) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expectedComponent = "$packageName/${WheelRemapService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expectedComponent, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
