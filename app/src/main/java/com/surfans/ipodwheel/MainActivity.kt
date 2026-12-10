package com.surfans.ipodwheel

import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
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
    private lateinit var toggleModeBtn: Button

    private lateinit var profileChipBtn: Button
    private lateinit var profileMetaBtn: Button
    private lateinit var slot4Btn: Button
    private lateinit var slot8Btn: Button
    private lateinit var wheelPreview: WheelPreviewView

    private lateinit var centerVolBtn: Button
    private lateinit var batteryButton: Button
    private lateinit var notifAccessButton: Button
    private lateinit var logText: TextView

    private var selectedProfileId: String = WheelConfigStore.GLOBAL_PROFILE_ID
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
        applyRecentsAndTaskAppearance()

        val d = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * d).toInt()

        val pageScrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(palette.surfaceDeep)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(26))
            setBackgroundColor(palette.surfaceDeep)
        }

        // Header
        root.addView(TextView(this).apply {
            text = "SurFí"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
        })
        root.addView(TextView(this).apply {
            text = "System Wheel & Radial Controls"
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(0, dp(2), 0, dp(12))
        })

        // 1. Live Status & Quick Mode Toggle Card
        val statusCard = createCard(dp(14), dp(12)).apply {
            layoutParams = marginBottomParams(dp(12))
        }
        statusText = TextView(this).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
        }
        statusCard.addView(statusText)

        modeText = TextView(this).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
            setPadding(0, dp(6), 0, dp(2))
        }
        statusCard.addView(modeText)

        axisWheelText = TextView(this).apply {
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, dp(10))
        }
        statusCard.addView(axisWheelText)

        toggleModeBtn = createPillButton("Switch Mode", accent = true).apply {
            setOnClickListener {
                if (WheelRemapService.isServiceRunning) {
                    WheelRemapService.toggleModeFromExternal()
                } else {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }
        statusCard.addView(toggleModeBtn)
        root.addView(statusCard)

        // 2. Interactive Radial Wheel Card + Profiles
        val wheelCard = createCard(dp(14), dp(12)).apply {
            layoutParams = marginBottomParams(dp(12))
        }
        wheelCard.addView(sectionHeader("RADIAL WHEEL CUSTOMIZER"))

        val profileRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = marginBottomParams(dp(8))
        }
        profileChipBtn = createCompactButton("Profile: Global", accent = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(8)
            }
            setOnClickListener { showProfileSelector() }
        }
        profileMetaBtn = createCompactButton("+ App", accent = true).apply {
            setOnClickListener { onProfileMetaClicked() }
        }
        profileRow.addView(profileChipBtn)
        profileRow.addView(profileMetaBtn)
        wheelCard.addView(profileRow)

        val slotModeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = marginBottomParams(dp(8))
        }
        slot4Btn = createCompactButton("4 Slots", accent = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(8)
            }
            setOnClickListener {
                WheelConfigStore.setWheelSlotCount(this@MainActivity, 4)
                refreshWheelPreview()
            }
        }
        slot8Btn = createCompactButton("8 Slots", accent = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                WheelConfigStore.setWheelSlotCount(this@MainActivity, 8)
                refreshWheelPreview()
            }
        }
        slotModeRow.addView(slot4Btn)
        slotModeRow.addView(slot8Btn)
        wheelCard.addView(slotModeRow)

        wheelPreview = WheelPreviewView(this, palette).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            onSlotTapped = { dir ->
                SlotCustomizerDialogs.showCategoryPicker(
                    activity = this@MainActivity,
                    direction = dir,
                    profileId = selectedProfileId,
                    onUpdated = { refreshWheelPreview() }
                )
            }
        }
        wheelCard.addView(wheelPreview)
        root.addView(wheelCard)

        // 3. Sensitivity, Behavior & Tuning Card
        val tuningCard = createCard(dp(14), dp(12)).apply {
            layoutParams = marginBottomParams(dp(12))
        }
        tuningCard.addView(sectionHeader("WHEEL FEEL & BEHAVIOR"))

        addSliderRow(
            parent = tuningCard,
            title = "Swipe Travel & Speed",
            minVal = 10,
            maxVal = 100,
            initial = WheelConfigStore.swipeSensitivity,
            formatter = { "$it%" },
            onChanged = { WheelConfigStore.setSwipeSensitivity(this, it) }
        )
        addSliderRow(
            parent = tuningCard,
            title = "Focus Step Debounce",
            minVal = 20,
            maxVal = 110,
            initial = WheelConfigStore.wheelDebounceMs,
            formatter = { "${it} ms" },
            onChanged = { WheelConfigStore.setWheelDebounceMs(this, it) }
        )
        addSliderRow(
            parent = tuningCard,
            title = "Long-Press Hold Delay",
            minVal = 250,
            maxVal = 850,
            initial = WheelConfigStore.longPressDelayMs,
            formatter = { "${it} ms" },
            onChanged = { WheelConfigStore.setLongPressDelayMs(this, it) }
        )
        addSliderRow(
            parent = tuningCard,
            title = "Haptic Strength",
            minVal = 0,
            maxVal = 100,
            initial = WheelConfigStore.hapticStrength,
            formatter = { if (it == 0) "Off" else "$it%" },
            onChanged = { WheelConfigStore.setHapticStrength(this, it) }
        )

        centerVolBtn = createCompactButton("Vol-Mode Center: ${WheelConfigStore.centerVolAction.label}", accent = false).apply {
            layoutParams = marginBottomParams(dp(6))
            setOnClickListener { showCenterVolActionDialog() }
        }
        tuningCard.addView(centerVolBtn)

        tuningCard.addView(createToggleRow(
            label = "Invert Focus Wheel Scroll Direction",
            checked = WheelConfigStore.invertWheelDirection
        ) { WheelConfigStore.setInvertWheel(this, it) })

        tuningCard.addView(createToggleRow(
            label = "Screen-Off Hardware Volume Passthrough",
            checked = WheelConfigStore.screenOffVolumePassthrough
        ) { WheelConfigStore.setScreenOffVolumePassthrough(this, it) })

        tuningCard.addView(createToggleRow(
            label = "Auto-Switch Per-App Profiles",
            checked = WheelConfigStore.autoSwitchPerApp
        ) { WheelConfigStore.setAutoSwitchPerApp(this, it) })

        root.addView(tuningCard)

        // 4. System Integration & Persistence Card
        val sysCard = createCard(dp(14), dp(12)).apply {
            layoutParams = marginBottomParams(dp(12))
        }
        sysCard.addView(sectionHeader("SYSTEM INTEGRATION"))

        sysCard.addView(createPillButton("1. Accessibility Service Settings", accent = true).apply {
            layoutParams = marginBottomParams(dp(8))
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        batteryButton = createPillButton("2. Disable Battery Optimization", accent = false).apply {
            layoutParams = marginBottomParams(dp(8))
            setOnClickListener {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                }
            }
        }
        sysCard.addView(batteryButton)

        notifAccessButton = createPillButton("3. Notification Access (Seek & Track HUD)", accent = false).apply {
            layoutParams = marginBottomParams(dp(8))
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Throwable) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }
        sysCard.addView(notifAccessButton)

        sysCard.addView(createToggleRow(
            label = "Hide Settings from Recent Apps",
            checked = WheelConfigStore.hideFromRecents
        ) { hide ->
            WheelConfigStore.setHideFromRecents(this, hide)
            applyRecentsAndTaskAppearance()
        })

        sysCard.addView(TextView(this).apply {
            text = "Tip: Add the SurFí Quick Settings tile in your pull-down shade for instant one-tap mode switching."
            textSize = 11.5f
            setTextColor(palette.textSecondary)
            setPadding(dp(4), dp(4), dp(4), 0)
        })
        root.addView(sysCard)

        // 5. Collapsible Controls Reference
        val controlsBody = TextView(this).apply {
            text = "• Play/Pause Hold: Toggle Nav <-> Volume / Media (or Unlock)\n" +
                "• Play/Pause Tap: Home (Nav) | Play/Pause (Vol)\n" +
                "• Center Hold (Any Mode): Open / Cancel Radial Wheel\n" +
                "• Center Tap: Select / Smart Vol-Mode Action\n" +
                "• [Nav] Reverse: Back (Tap) | Vertical <-> Horiz (Hold)\n" +
                "• [Nav] Forward: Recents (Tap) | Focus <-> Swipe (Hold)\n" +
                "• [Vol/Media] Reverse / Forward Hold: Seek Backward / Forward\n" +
                "• [Swipe Mode] CCW = Up/Left, CW = Down/Right (dead center)"
            textSize = 12f
            setLineSpacing(0f, 1.22f)
            setTextColor(palette.textPrimary)
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(createCollapsibleCard("CONTROLS REFERENCE", controlsBody, dp(14), dp(12)).apply {
            layoutParams = marginBottomParams(dp(12))
        })

        // 6. Collapsible Hardware Keycode Diagnostics
        logText = TextView(this).apply {
            text = "Waiting for physical key press..."
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#A5D6A7"))
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(createCollapsibleCard("HARDWARE DIAGNOSTICS", logText, dp(14), dp(12)))

        pageScrollView.addView(root)
        setContentView(pageScrollView)
        refreshWheelPreview()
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
        applyRecentsAndTaskAppearance()
        refreshWheelPreview()
        updateStatus()
        if (isAccessibilityEnabled()) {
            SurfiForegroundService.sync(this)
            SurfiTileService.requestRefresh(this)
        }
    }

    private fun applyRecentsAndTaskAppearance() {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            am.appTasks.forEach { it.setExcludeFromRecents(WheelConfigStore.hideFromRecents) }
            val bmp = BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
            @Suppress("DEPRECATION")
            setTaskDescription(ActivityManager.TaskDescription("SurFí", bmp, palette.surfaceDeep))
        } catch (_: Throwable) {
        }
    }

    private fun refreshWheelPreview() {
        val profiles = WheelConfigStore.getAppProfiles(this)
        val activeProfile = profiles.firstOrNull { it.packageName == selectedProfileId }
        if (selectedProfileId != WheelConfigStore.GLOBAL_PROFILE_ID && activeProfile == null) {
            selectedProfileId = WheelConfigStore.GLOBAL_PROFILE_ID
        }

        val profileName = activeProfile?.label ?: "Global"
        profileChipBtn.text = "Profile: $profileName"
        profileMetaBtn.text = if (selectedProfileId == WheelConfigStore.GLOBAL_PROFILE_ID) "+ App" else "Options"

        val isEight = WheelConfigStore.wheelSlotCount >= 8
        styleSegmented(slot4Btn, selected = !isEight)
        styleSegmented(slot8Btn, selected = isEight)

        val slots = WheelConfigStore.getSlots(this, selectedProfileId)
        wheelPreview.update(palette, slots, profileName)
    }

    private fun showProfileSelector() {
        val profiles = WheelConfigStore.getAppProfiles(this)
        val names = mutableListOf("Global Default")
        val ids = mutableListOf(WheelConfigStore.GLOBAL_PROFILE_ID)
        for (p in profiles) {
            names.add(p.label)
            ids.add(p.packageName)
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Select Wheel Profile")
            .setItems(names.toTypedArray()) { _, idx ->
                selectedProfileId = ids[idx]
                refreshWheelPreview()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun onProfileMetaClicked() {
        if (selectedProfileId == WheelConfigStore.GLOBAL_PROFILE_ID) {
            SlotCustomizerDialogs.showAddProfileDialog(this) { newPkg ->
                selectedProfileId = newPkg
                refreshWheelPreview()
            }
            return
        }

        val currentMode = WheelConfigStore.getProfilePreferredWheelMode(this, selectedProfileId)
        val items = arrayOf(
            "Default Wheel: Inherit Global",
            "Default Wheel: Force Focus Highlight",
            "Default Wheel: Force Swipe Gesture",
            "Delete This App Profile",
            "+ Add Another App Profile..."
        )
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("App Profile (${currentMode?.label ?: "Inherit"})")
            .setItems(items) { _, idx ->
                when (idx) {
                    0 -> WheelConfigStore.setProfilePreferredWheelMode(this, selectedProfileId, null)
                    1 -> WheelConfigStore.setProfilePreferredWheelMode(this, selectedProfileId, WheelMode.FOCUS)
                    2 -> WheelConfigStore.setProfilePreferredWheelMode(this, selectedProfileId, WheelMode.SWIPE)
                    3 -> {
                        WheelConfigStore.deleteAppProfile(this, selectedProfileId)
                        selectedProfileId = WheelConfigStore.GLOBAL_PROFILE_ID
                    }
                    else -> SlotCustomizerDialogs.showAddProfileDialog(this) { newPkg ->
                        selectedProfileId = newPkg
                    }
                }
                refreshWheelPreview()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showCenterVolActionDialog() {
        val options = CenterVolAction.entries
        val labels = options.map { it.label }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Center Tap in Volume / Media Mode")
            .setItems(labels) { _, idx ->
                val chosen = options[idx]
                WheelConfigStore.setCenterVolAction(this, chosen)
                centerVolBtn.text = "Vol-Mode Center: ${chosen.label}"
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateStatus() {
        val enabled = isAccessibilityEnabled()
        val running = WheelRemapService.isServiceRunning
        statusText.text = when {
            enabled && running && WheelRemapService.isPocketLocked -> "Status: POCKET LOCKED (Hold Play/Pause)"
            enabled && running -> "Status: ACTIVE (Persistent Service)"
            enabled -> "Status: ENABLED (Binding...)"
            else -> "Status: DISABLED — Enable Accessibility below"
        }
        statusText.setTextColor(
            when {
                enabled && running && WheelRemapService.isPocketLocked -> Color.parseColor("#FFD54F")
                enabled && running -> Color.parseColor("#69F0AE")
                else -> Color.parseColor("#FF5252")
            }
        )

        val nav = WheelRemapService.isNavigationMode
        modeText.text = "Mode: ${if (nav) "Navigation Mode" else "Volume / Media Mode"}"
        axisWheelText.text = "Axis: ${WheelRemapService.scrollAxis.label}  •  Wheel: ${WheelRemapService.wheelMode.label}"
        toggleModeBtn.text = if (running) {
            if (nav) "Switch to Volume / Media Mode" else "Switch to Navigation Mode"
        } else {
            "Enable SurFí Accessibility Service"
        }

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
            "3. Notification Access: GRANTED (Seek & HUD)"
        } else {
            "3. Notification Access (Seek & Track HUD)"
        }
        notifAccessButton.alpha = if (notifGranted) 0.78f else 1f
    }

    private fun sectionHeader(text: String): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = text
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
            setPadding(0, 0, 0, (8f * d).toInt())
        }
    }

    private fun createCard(padH: Int, padV: Int): LinearLayout {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 16f * d
            setColor(palette.surfaceCard)
            setStroke((1f * d).toInt().coerceAtLeast(1), WheelConfigStore.withAlpha(palette.textSecondary, 38))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(padH, padV, padH, padV)
        }
    }

    private fun createCollapsibleCard(
        titleText: String,
        bodyView: View,
        padH: Int,
        padV: Int
    ): LinearLayout {
        val card = createCard(padH, padV)
        val header = TextView(this).apply {
            text = "$titleText  ▸"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
            minimumHeight = (36f * resources.displayMetrics.density).toInt()
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                val expand = bodyView.visibility != View.VISIBLE
                bodyView.visibility = if (expand) View.VISIBLE else View.GONE
                text = if (expand) "$titleText  ▾" else "$titleText  ▸"
            }
        }
        card.addView(header)
        card.addView(bodyView)
        return card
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
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (accent) Color.parseColor("#081318") else palette.textPrimary)
            background = bg
            minimumHeight = (48f * d).toInt()
            setPadding((14f * d).toInt(), (9f * d).toInt(), (14f * d).toInt(), (9f * d).toInt())
        }
    }

    private fun createCompactButton(label: String, accent: Boolean): Button {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 12f * d
            setColor(if (accent) palette.accent else palette.surfaceElevated)
        }
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (accent) Color.parseColor("#081318") else palette.textPrimary)
            background = bg
            minimumHeight = (42f * d).toInt()
            setPadding((12f * d).toInt(), (6f * d).toInt(), (12f * d).toInt(), (6f * d).toInt())
        }
    }

    private fun styleSegmented(btn: Button, selected: Boolean) {
        val d = resources.displayMetrics.density
        btn.background = GradientDrawable().apply {
            cornerRadius = 12f * d
            setColor(if (selected) palette.accent else palette.surfaceElevated)
        }
        btn.setTextColor(if (selected) Color.parseColor("#081318") else palette.textPrimary)
    }

    private fun createToggleRow(
        label: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): CheckBox {
        val d = resources.displayMetrics.density
        return CheckBox(this).apply {
            text = label
            textSize = 12.5f
            setTextColor(palette.textPrimary)
            isChecked = checked
            minimumHeight = (42f * d).toInt()
            setPadding((4f * d).toInt(), (4f * d).toInt(), (4f * d).toInt(), (4f * d).toInt())
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }
    }

    private fun addSliderRow(
        parent: LinearLayout,
        title: String,
        minVal: Int,
        maxVal: Int,
        initial: Int,
        formatter: (Int) -> String,
        onChanged: (Int) -> Unit
    ) {
        val d = resources.displayMetrics.density
        val rowHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (4f * d).toInt(), 0, (2f * d).toInt())
        }
        val labelView = TextView(this).apply {
            text = title
            textSize = 12.5f
            setTextColor(palette.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valView = TextView(this).apply {
            text = formatter(initial)
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.accent)
        }
        rowHeader.addView(labelView)
        rowHeader.addView(valView)
        parent.addView(rowHeader)

        val seek = SeekBar(this).apply {
            max = (maxVal - minVal).coerceAtLeast(1)
            progress = (initial - minVal).coerceIn(0, max)
            setPadding((6f * d).toInt(), (4f * d).toInt(), (6f * d).toInt(), (8f * d).toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = minVal + p
                    valView.text = formatter(v)
                    if (fromUser) onChanged(v)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        parent.addView(seek)
    }

    private fun marginBottomParams(bottomPx: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = bottomPx
        }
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
