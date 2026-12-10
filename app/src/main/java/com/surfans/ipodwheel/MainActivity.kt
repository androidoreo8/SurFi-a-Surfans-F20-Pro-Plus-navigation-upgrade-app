package com.surfans.ipodwheel

import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var palette: MaterialYouPalette
    private var compactDisplay: Boolean = false

    private lateinit var pageScrollView: ScrollView
    private lateinit var statusText: TextView
    private lateinit var modeText: TextView
    private lateinit var axisWheelText: TextView
    private lateinit var toggleModeBtn: Button

    private lateinit var themeSummaryText: TextView
    private lateinit var themePickerBtn: Button

    private lateinit var profileChipBtn: Button
    private lateinit var profileMetaBtn: Button
    private lateinit var slot4Btn: Button
    private lateinit var slot8Btn: Button
    private lateinit var wheelPreview: WheelPreviewView

    private lateinit var swipeSeek: SeekBar
    private lateinit var debounceSeek: SeekBar
    private lateinit var longPressSeek: SeekBar
    private lateinit var hapticSeek: SeekBar
    private lateinit var invertCheckbox: CheckBox
    private lateinit var screenOffCheckbox: CheckBox
    private lateinit var autoSwitchCheckbox: CheckBox
    private lateinit var reduceAnimCheckbox: CheckBox
    private lateinit var centerVolBtn: Button

    private lateinit var batteryButton: Button
    private lateinit var notifAccessButton: Button
    private lateinit var logText: TextView

    private var selectedProfileId: String = WheelConfigStore.GLOBAL_PROFILE_ID
    private val localFallbackLogs = ArrayDeque<String>()
    private var latestDiagnosticText: String = "Waiting for physical key press..."

    private val serviceLogListener: (List<String>) -> Unit = { logs ->
        if (logs.isNotEmpty()) {
            latestDiagnosticText = logs.joinToString("\n")
            if (::logText.isInitialized) {
                logText.text = latestDiagnosticText
            }
        }
    }

    private val serviceStateListener: () -> Unit = {
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WheelConfigStore.load(this)
        compactDisplay = WheelConfigStore.isCompactDisplay(this)
        palette = WheelConfigStore.resolvePalette(this)
        buildScreenContent()
        applyRecentsAndTaskAppearance()
    }

    private fun buildScreenContent(restoreScrollY: Int = 0) {
        val d = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * d).toInt()

        val outerPadH = dp(if (compactDisplay) 10 else 16)
        val outerPadTop = dp(if (compactDisplay) 12 else 18)
        val outerPadBottom = dp(if (compactDisplay) 18 else 26)
        val cardPadH = dp(if (compactDisplay) 10 else 14)
        val cardPadV = dp(if (compactDisplay) 10 else 12)
        val cardGap = dp(if (compactDisplay) 9 else 12)

        pageScrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(palette.surfaceDeep)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(outerPadH, outerPadTop, outerPadH, outerPadBottom)
            setBackgroundColor(palette.surfaceDeep)
        }

        // Header
        root.addView(TextView(this).apply {
            text = if (palette.wheelStyle == ThemeWheelStyle.ROCKBOX) "[ SURFI // SYSTEM ]" else "SurFí"
            textSize = if (compactDisplay) 19f else 22f
            typeface = themedTypeface(bold = true)
            setTextColor(palette.textPrimary)
        })
        root.addView(TextView(this).apply {
            text = "System Wheel & Radial Controls"
            textSize = if (compactDisplay) 11f else 12f
            typeface = themedTypeface(bold = false)
            setTextColor(palette.textSecondary)
            setPadding(0, dp(2), 0, cardGap)
        })

        // 1. Live Status & Quick Mode Toggle Card
        val statusCard = createCard(cardPadH, cardPadV).apply {
            layoutParams = marginBottomParams(cardGap)
        }
        statusText = TextView(this).apply {
            textSize = if (compactDisplay) 12.5f else 13.5f
            typeface = themedTypeface(bold = true)
        }
        statusCard.addView(statusText)

        modeText = TextView(this).apply {
            textSize = if (compactDisplay) 12.5f else 13.5f
            typeface = themedTypeface(bold = true)
            setTextColor(palette.accent)
            setPadding(0, dp(5), 0, dp(2))
        }
        statusCard.addView(modeText)

        axisWheelText = TextView(this).apply {
            textSize = if (compactDisplay) 11f else 12f
            typeface = themedTypeface(bold = false)
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, dp(8))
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

        // 2. Appearance & Themes Card (7 Presets including iPod Classic & Rockbox)
        val themeCard = createCard(cardPadH, cardPadV).apply {
            layoutParams = marginBottomParams(cardGap)
        }
        themeCard.addView(sectionHeader("APPEARANCE & THEME"))
        themeSummaryText = TextView(this).apply {
            text = "${palette.themeId.displayName} — ${palette.themeId.subtitle}"
            textSize = if (compactDisplay) 11.5f else 12.5f
            typeface = themedTypeface(bold = false)
            setTextColor(palette.textPrimary)
            setPadding(0, 0, 0, dp(8))
        }
        themeCard.addView(themeSummaryText)

        themePickerBtn = createCompactButton("Choose Theme (7 Presets)", accent = true).apply {
            setOnClickListener { showThemePickerDialog() }
        }
        themeCard.addView(themePickerBtn)
        root.addView(themeCard)

        // 3. Interactive Radial Wheel Card + Profiles
        val wheelCard = createCard(cardPadH, cardPadV).apply {
            layoutParams = marginBottomParams(cardGap)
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

        // 4. Sensitivity, Behavior & Tuning Card
        val tuningCard = createCard(cardPadH, cardPadV).apply {
            layoutParams = marginBottomParams(cardGap)
        }
        tuningCard.addView(sectionHeader("WHEEL FEEL & BEHAVIOR"))

        swipeSeek = addSliderRow(
            parent = tuningCard,
            title = "Swipe Travel & Speed",
            minVal = 10,
            maxVal = 100,
            initial = WheelConfigStore.swipeSensitivity,
            formatter = { "$it%" },
            onChanged = { WheelConfigStore.setSwipeSensitivity(this, it) }
        )
        debounceSeek = addSliderRow(
            parent = tuningCard,
            title = "Focus Step Debounce",
            minVal = 20,
            maxVal = 110,
            initial = WheelConfigStore.wheelDebounceMs,
            formatter = { "${it} ms" },
            onChanged = { WheelConfigStore.setWheelDebounceMs(this, it) }
        )
        longPressSeek = addSliderRow(
            parent = tuningCard,
            title = "Long-Press Hold Delay",
            minVal = 250,
            maxVal = 850,
            initial = WheelConfigStore.longPressDelayMs,
            formatter = { "${it} ms" },
            onChanged = { WheelConfigStore.setLongPressDelayMs(this, it) }
        )
        hapticSeek = addSliderRow(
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

        invertCheckbox = createToggleRow(
            label = "Invert Focus Wheel Scroll Direction",
            checked = WheelConfigStore.invertWheelDirection
        ) { WheelConfigStore.setInvertWheel(this, it) }
        tuningCard.addView(invertCheckbox)

        screenOffCheckbox = createToggleRow(
            label = "Screen-Off Hardware Volume Passthrough",
            checked = WheelConfigStore.screenOffVolumePassthrough
        ) { WheelConfigStore.setScreenOffVolumePassthrough(this, it) }
        tuningCard.addView(screenOffCheckbox)

        autoSwitchCheckbox = createToggleRow(
            label = "Auto-Switch Per-App Profiles",
            checked = WheelConfigStore.autoSwitchPerApp
        ) { WheelConfigStore.setAutoSwitchPerApp(this, it) }
        tuningCard.addView(autoSwitchCheckbox)

        reduceAnimCheckbox = createToggleRow(
            label = "No Animation / Anti-Lag Mode (Snap Overlays)",
            checked = WheelConfigStore.reduceAnimations
        ) { WheelConfigStore.setReduceAnimations(this, it) }
        tuningCard.addView(reduceAnimCheckbox)

        val resetDefaultsBtn = createCompactButton("Reset Wheel Feel to Defaults", accent = false).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            setOnClickListener { resetWheelBehaviorToDefaults() }
        }
        tuningCard.addView(resetDefaultsBtn)

        root.addView(tuningCard)

        // 5. System Integration & Persistence Card
        val sysCard = createCard(cardPadH, cardPadV).apply {
            layoutParams = marginBottomParams(cardGap)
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
            textSize = if (compactDisplay) 11f else 11.5f
            typeface = themedTypeface(bold = false)
            setTextColor(palette.textSecondary)
            setPadding(dp(4), dp(4), dp(4), 0)
        })
        root.addView(sysCard)

        // 6. Collapsible Controls Reference
        val controlsBody = TextView(this).apply {
            text = "• Play/Pause Hold: Toggle Nav <-> Volume / Media (or Unlock)\n" +
                "• Play/Pause Tap: Home (Nav) | Play/Pause (Vol)\n" +
                "• Center Hold (Any Mode): Open / Cancel Radial Wheel\n" +
                "• Center Tap: Select / Smart Vol-Mode Action\n" +
                "• [Nav] Reverse: Back (Tap) | Vertical <-> Horiz (Hold)\n" +
                "• [Nav] Forward: Recents (Tap) | Focus <-> Swipe (Hold)\n" +
                "• [Vol/Media] Reverse / Forward Hold: Seek Backward / Forward\n" +
                "• [Swipe Mode] CCW = Up/Left, CW = Down/Right (dead center)"
            textSize = if (compactDisplay) 11f else 12f
            typeface = themedTypeface(bold = false)
            setLineSpacing(0f, 1.2f)
            setTextColor(palette.textPrimary)
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(createCollapsibleCard("CONTROLS REFERENCE", controlsBody, cardPadH, cardPadV).apply {
            layoutParams = marginBottomParams(cardGap)
        })

        // 7. Collapsible Hardware Keycode Diagnostics
        logText = TextView(this).apply {
            text = latestDiagnosticText
            textSize = if (compactDisplay) 10.5f else 11f
            typeface = Typeface.MONOSPACE
            setTextColor(
                if (palette.isLight) Color.parseColor("#1B5E20") else Color.parseColor("#A5D6A7")
            )
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(createCollapsibleCard("HARDWARE DIAGNOSTICS", logText, cardPadH, cardPadV))

        pageScrollView.addView(root)
        setContentView(pageScrollView)
        refreshWheelPreview()
        updateStatus()

        if (restoreScrollY > 0) {
            pageScrollView.post { pageScrollView.scrollTo(0, restoreScrollY) }
        }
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
        SetupGuide.show(this)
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
            window.statusBarColor = palette.surfaceDeep
            window.navigationBarColor = palette.surfaceDeep
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val flags = if (palette.isLight) {
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                } else {
                    0
                }
                window.insetsController?.setSystemBarsAppearance(
                    flags,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                )
            }

            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            am.appTasks.forEach { it.setExcludeFromRecents(WheelConfigStore.hideFromRecents) }
            val bmp = renderLauncherBitmap(128)
            @Suppress("DEPRECATION")
            setTaskDescription(ActivityManager.TaskDescription("SurFí", bmp, palette.surfaceDeep))
        } catch (_: Throwable) {
        }
    }

    private fun renderLauncherBitmap(sizePx: Int): Bitmap? {
        val drawable = ContextCompat.getDrawable(this, R.mipmap.ic_launcher) ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    private fun showThemePickerDialog() {
        val themes = SurfiThemeId.entries
        val current = WheelConfigStore.selectedTheme
        val labels = themes.map { theme ->
            val mark = if (theme == current) "✓ " else ""
            "$mark${theme.displayName} — ${theme.subtitle}"
        }.toTypedArray()

        val dialogTheme = if (palette.isLight) {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        }
        AlertDialog.Builder(this, dialogTheme)
            .setTitle("Choose SurFí Theme")
            .setItems(labels) { _, idx ->
                val chosen = themes[idx]
                WheelConfigStore.setSelectedTheme(this, chosen)
                palette = WheelConfigStore.resolvePalette(this)
                val scrollY = if (::pageScrollView.isInitialized) pageScrollView.scrollY else 0
                applyRecentsAndTaskAppearance()
                buildScreenContent(restoreScrollY = scrollY)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun resetWheelBehaviorToDefaults() {
        WheelConfigStore.resetWheelBehaviorDefaults(this)
        swipeSeek.progress = (WheelConfigStore.swipeSensitivity - 10).coerceIn(0, swipeSeek.max)
        debounceSeek.progress = (WheelConfigStore.wheelDebounceMs - 20).coerceIn(0, debounceSeek.max)
        longPressSeek.progress = (WheelConfigStore.longPressDelayMs - 250).coerceIn(0, longPressSeek.max)
        hapticSeek.progress = WheelConfigStore.hapticStrength.coerceIn(0, hapticSeek.max)
        invertCheckbox.isChecked = WheelConfigStore.invertWheelDirection
        screenOffCheckbox.isChecked = WheelConfigStore.screenOffVolumePassthrough
        autoSwitchCheckbox.isChecked = WheelConfigStore.autoSwitchPerApp
        reduceAnimCheckbox.isChecked = WheelConfigStore.reduceAnimations
        centerVolBtn.text = "Vol-Mode Center: ${WheelConfigStore.centerVolAction.label}"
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
        val dialogTheme = if (palette.isLight) {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        }
        AlertDialog.Builder(this, dialogTheme)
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
        val dialogTheme = if (palette.isLight) {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        }
        AlertDialog.Builder(this, dialogTheme)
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
        val dialogTheme = if (palette.isLight) {
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        } else {
            android.R.style.Theme_DeviceDefault_Dialog_Alert
        }
        AlertDialog.Builder(this, dialogTheme)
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
                enabled && running && WheelRemapService.isPocketLocked ->
                    if (palette.isLight) Color.parseColor("#9A6700") else Color.parseColor("#FFD54F")
                enabled && running ->
                    if (palette.isLight) Color.parseColor("#1B7A3D") else Color.parseColor("#69F0AE")
                else ->
                    if (palette.isLight) Color.parseColor("#C62828") else Color.parseColor("#FF5252")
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

    private fun themedTypeface(bold: Boolean): Typeface {
        val base = if (palette.useMonospace) Typeface.MONOSPACE else Typeface.SANS_SERIF
        return Typeface.create(base, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun sectionHeader(text: String): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = if (palette.wheelStyle == ThemeWheelStyle.ROCKBOX) "[ $text ]" else text
            textSize = if (compactDisplay) 11f else 11.5f
            typeface = themedTypeface(bold = true)
            setTextColor(palette.accent)
            setPadding(0, 0, 0, (7f * d).toInt())
        }
    }

    private fun createCard(padH: Int, padV: Int): LinearLayout {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = palette.cornerRadiusDp * d
            setColor(palette.surfaceCard)
            setStroke((1f * d).toInt().coerceAtLeast(1), palette.borderColor)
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
            textSize = if (compactDisplay) 11f else 11.5f
            typeface = themedTypeface(bold = true)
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
            cornerRadius = palette.buttonRadiusDp * d
            setColor(if (accent) palette.accent else palette.surfaceElevated)
            if (!accent && (palette.wheelStyle == ThemeWheelStyle.ROCKBOX || palette.isLight)) {
                setStroke((1f * d).toInt().coerceAtLeast(1), palette.borderColor)
            }
        }
        return Button(this).apply {
            text = label
            isAllCaps = false
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            textSize = if (compactDisplay) 12f else 13f
            typeface = themedTypeface(bold = true)
            setTextColor(if (accent) palette.accentTextOnFill else palette.textPrimary)
            background = bg
            minimumHeight = ((if (compactDisplay) 44f else 48f) * d).toInt()
            setPadding((12f * d).toInt(), (8f * d).toInt(), (12f * d).toInt(), (8f * d).toInt())
        }
    }

    private fun createCompactButton(label: String, accent: Boolean): Button {
        val d = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = palette.buttonRadiusDp * d
            setColor(if (accent) palette.accent else palette.surfaceElevated)
            if (!accent && (palette.wheelStyle == ThemeWheelStyle.ROCKBOX || palette.isLight)) {
                setStroke((1f * d).toInt().coerceAtLeast(1), palette.borderColor)
            }
        }
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = if (compactDisplay) 11.5f else 12f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            typeface = themedTypeface(bold = true)
            setTextColor(if (accent) palette.accentTextOnFill else palette.textPrimary)
            background = bg
            minimumHeight = ((if (compactDisplay) 40f else 42f) * d).toInt()
            setPadding((10f * d).toInt(), (6f * d).toInt(), (10f * d).toInt(), (6f * d).toInt())
        }
    }

    private fun styleSegmented(btn: Button, selected: Boolean) {
        val d = resources.displayMetrics.density
        btn.background = GradientDrawable().apply {
            cornerRadius = palette.buttonRadiusDp * d
            setColor(if (selected) palette.accent else palette.surfaceElevated)
            if (!selected && (palette.wheelStyle == ThemeWheelStyle.ROCKBOX || palette.isLight)) {
                setStroke((1f * d).toInt().coerceAtLeast(1), palette.borderColor)
            }
        }
        btn.setTextColor(if (selected) palette.accentTextOnFill else palette.textPrimary)
    }

    private fun createToggleRow(
        label: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): CheckBox {
        val d = resources.displayMetrics.density
        return CheckBox(this).apply {
            text = label
            textSize = if (compactDisplay) 11.5f else 12.5f
            typeface = themedTypeface(bold = false)
            setTextColor(palette.textPrimary)
            buttonTintList = ColorStateList.valueOf(palette.accent)
            isChecked = checked
            minimumHeight = (40f * d).toInt()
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
    ): SeekBar {
        val d = resources.displayMetrics.density
        val rowHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (4f * d).toInt(), 0, (2f * d).toInt())
        }
        val labelView = TextView(this).apply {
            text = title
            textSize = if (compactDisplay) 11.5f else 12.5f
            typeface = themedTypeface(bold = false)
            setTextColor(palette.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valView = TextView(this).apply {
            text = formatter(initial)
            textSize = if (compactDisplay) 11.5f else 12f
            typeface = themedTypeface(bold = true)
            setTextColor(palette.accent)
        }
        rowHeader.addView(labelView)
        rowHeader.addView(valView)
        parent.addView(rowHeader)

        val seek = SeekBar(this).apply {
            max = (maxVal - minVal).coerceAtLeast(1)
            progress = (initial - minVal).coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(palette.accent)
            thumbTintList = ColorStateList.valueOf(palette.accent)
            progressBackgroundTintList =
                ColorStateList.valueOf(WheelConfigStore.withAlpha(palette.textSecondary, 90))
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
        return seek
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
            latestDiagnosticText = localFallbackLogs.joinToString("\n")
            if (::logText.isInitialized) {
                logText.text = latestDiagnosticText
            }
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
