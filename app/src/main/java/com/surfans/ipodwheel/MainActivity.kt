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
    private lateinit var logText: TextView
    private val keyLogs = ArrayDeque<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 36)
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
            setPadding(0, 0, 0, 20)
        }
        root.addView(modeText)

        val btnAccessibility = Button(this).apply {
            text = "1. Open Accessibility Settings"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        root.addView(btnAccessibility)

        val btnBattery = Button(this).apply {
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
        root.addView(btnBattery)

        val instructions = TextView(this).apply {
            text = "\nCONTROLS:\n" +
                "• Long-Press Center Button: Toggle Navigation <-> Volume Mode\n" +
                "• [Nav Mode] Wheel: Move Highlight / Scroll (1 click = 1 step)\n" +
                "• [Nav Mode] Center Short-Press: Select / OK\n" +
                "• [Nav Mode] Reverse: Back / Menu | Forward: Home\n" +
                "• [Volume Mode] Wheel & Buttons: Standard Volume & Media\n\n" +
                "LIVE HARDWARE KEYCODE LOGGER (Press any button/wheel):"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, 16, 0, 12)
        }
        root.addView(instructions)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#1E1E1E"))
            setPadding(20, 20, 20, 20)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        logText = TextView(this).apply {
            text = "Waiting for physical key press..."
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#A5D6A7"))
        }
        scrollView.addView(logText)
        root.addView(scrollView)

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun updateStatus() {
        val enabled = isAccessibilityEnabled()
        statusText.text = if (enabled) {
            "Service Status: ACTIVE (Persistent)"
        } else {
            "Service Status: DISABLED — Tap Button 1 below to enable"
        }
        statusText.setTextColor(if (enabled) Color.parseColor("#69F0AE") else Color.parseColor("#FF5252"))
        modeText.text = "Current Wheel Mode: ${if (WheelRemapService.isNavigationMode) "iPod NAVIGATION" else "VOLUME / MEDIA"}"
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val actionStr = when (event.action) {
            KeyEvent.ACTION_DOWN -> "DOWN"
            KeyEvent.ACTION_UP -> "UP"
            else -> event.action.toString()
        }
        val keyName = KeyEvent.keyCodeToString(event.keyCode)
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "[$time] $actionStr | $keyName (code=${event.keyCode}, rep=${event.repeatCount})"

        keyLogs.addFirst(line)
        if (keyLogs.size > 40) keyLogs.removeLast()
        logText.text = keyLogs.joinToString("\n")
        updateStatus()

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
