package com.surfans.ipodwheel

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import rikka.shizuku.Shizuku

/** First-run checklist. Shown until every step is done. */
object SetupGuide {
    private const val SHIZUKU = "moe.shizuku.privileged.api"
    private var dialog: AlertDialog? = null

    fun show(activity: Activity) {
        dialog?.dismiss()
        val launch = activity.packageManager.getLaunchIntentForPackage(SHIZUKU)
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val allowed = running && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val service = WheelRemapService.isServiceRunning
        if (allowed && service) return

        fun mark(done: Boolean, text: String) = (if (done) "✓  " else "○  ") + text
        val steps = arrayOf(
            mark(launch != null || running, "1. Install Shizuku"),
            mark(running, "2. Turn on Wireless debugging (needs Wi-Fi)"),
            mark(running, "3. Pair and start Shizuku"),
            mark(allowed, "4. Allow SurFí to use Shizuku"),
            mark(service, "5. Turn on SurFí in Accessibility")
        )
        dialog = AlertDialog.Builder(activity)
            .setTitle("SurFí setup: tap a step")
            .setItems(steps) { _, step ->
                try {
                    when (step) {
                        0 -> activity.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                        )
                        1 -> activity.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                        2 -> launch?.let { activity.startActivity(it) }
                        3 -> if (running) Shizuku.requestPermission(7)
                        4 -> activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                } catch (_: Throwable) {
                }
            }
            .setNegativeButton("Later", null)
            .show()
    }
}
