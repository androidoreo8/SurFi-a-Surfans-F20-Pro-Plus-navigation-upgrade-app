package com.surfans.ipodwheel

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.KeyEvent
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var modeText: TextView
    private lateinit var batteryButton: Button
    private lateinit var invertWheelCheckbox: CheckBox
    private lateinit var logText: TextView

    private val localFallbackLogs = ArrayDeque<String>()

    private val serviceLogListener: (List<String>) -> Unit = { logs ->
        if (logs.isNotEmpty()) {
            logText.text = logs.joinToString("\n")
        }
    }

    private val serviceModeListener: (Boolean) -> Unit = {
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WheelRemapService.loadPrefs(this)

        val pageScrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#121212"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
            setBackgroundColor(Color.parseColor("#121212"))
        }

        val title = TextView(this).apply {
            text = "Surfans F20 Pro+ iPod Wheel"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        root.addView(title)

        statusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 16, 0, 8)
        }
        root.addView(statusText)

        modeText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(0, 0, 0, 16)
        }
        root.addView(modeText)

        val btnAccessibility = Button(this).apply {
            text = "1. Open Accessibility Settings"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        root.addView(btnAccessibility)

        batteryButton = Button(this).apply {
            text = "2. Disable Battery Optimization"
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

        invertWheelCheckbox = CheckBox(this).apply {
            text = "Invert Wheel Scroll Direction"
            setTextColor(Color.WHITE)
            isChecked = WheelRemapService.invertWheelDirection
            setPadding(8, 12, 8, 8)
            setOnCheckedChangeListener { _, isChecked ->
                WheelRemapService.setInvertWheel(this@MainActivity, isChecked)
            }
        }
        root.addView(invertWheelCheckbox)

        val instructions = TextView(this).apply {
            text = "\nCONTROLS:\n" +
                "• Long-Press Center Button: Toggle iPod Nav <-> Volume/Media Mode\n" +
                "• [Nav Mode] Wheel: Move Highlight / Scroll (1 click = 1 step)\n" +
                "• [Nav Mode] Center Short-Press: Select / OK\n" +
                "• [Nav Mode] Play/Pause Button: Home\n" +
                "• [Nav Mode] Forward Button: Recent Apps\n" +
                "• [Nav Mode] Reverse Button: Back\n" +
                "• [Volume Mode] Wheel & Buttons: Standard Volume & Media\n\n" +
                "LIVE HARDWARE KEYCODE LOGGER (Press any button/wheel):"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, 8, 0, 12)
        }
        root.addView(instructions)

        val minLogHeightPx = (180 * resources.displayMetrics.density).toInt()
        val logContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1E1E1E"))
            setPadding(20, 20, 20, 20)
            minimumHeight = minLogHeightPx
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        logText = TextView(this).apply {
            text = "Waiting for physical key press..."
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#A5D6A7"))
        }
        logContainer.addView(logText)
        root.addView(logContainer)

        pageScrollView.addView(root)
        setContentView(pageScrollView)
    }

    override fun onStart() {
        super.onStart()
        WheelRemapService.addLogListener(serviceLogListener)
        WheelRemapService.addModeListener(serviceModeListener)
    }

    override fun onStop() {
        WheelRemapService.removeLogListener(serviceLogListener)
        WheelRemapService.removeModeListener(serviceModeListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun updateStatus() {
        val enabled = isAccessibilityEnabled()
        val running = WheelRemapService.isServiceRunning
        statusText.text = when {
            enabled && running -> "Service Status: ACTIVE (Persistent)"
            enabled -> "Service Status: ENABLED (Reconnecting...)"
            else -> "Service Status: DISABLED — Tap Button 1 below to enable"
        }
        statusText.setTextColor(
            if (enabled && running) Color.parseColor("#69F0AE") else Color.parseColor("#FF5252")
        )
        modeText.text = "Current Wheel Mode: ${if (WheelRemapService.isNavigationMode) "iPod NAVIGATION" else "VOLUME / MEDIA"}"

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(packageName) == true
        batteryButton.text = if (ignoringBattery) {
            "2. Battery Optimization: EXEMPT (Protected)"
        } else {
            "2. Disable Battery Optimization"
        }
        batteryButton.isEnabled = !ignoringBattery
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
