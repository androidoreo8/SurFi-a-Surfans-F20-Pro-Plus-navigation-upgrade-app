package com.surfans.ipodwheel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

class SurfiForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "surfi_wheel_anchor"
        private const val NOTIF_ID = 4201
        private const val ACTION_TOGGLE_MODE = "com.surfans.ipodwheel.ACTION_TOGGLE_MODE"

        fun sync(context: Context) {
            try {
                val intent = Intent(context, SurfiForegroundService::class.java)
                context.startForegroundService(intent)
            } catch (_: Throwable) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, SurfiForegroundService::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_MODE) {
            WheelRemapService.toggleModeFromExternal()
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SurFí Wheel Service",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps SurFí physical wheel remapping active in the background."
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        WheelConfigStore.load(this)
        val nav = WheelRemapService.isNavigationMode
        val wheelLabel = if (nav) {
            "Navigation Mode • ${WheelRemapService.wheelMode.label} (${WheelRemapService.scrollAxis.label})"
        } else {
            "Volume / Media Mode"
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, SurfiForegroundService::class.java).apply {
            action = ACTION_TOGGLE_MODE
        }
        val togglePending = PendingIntent.getService(
            this,
            11,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_surfi)
            .setContentTitle("SurFí Active")
            .setContentText(wheelLabel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(
                Notification.Action.Builder(
                    null,
                    if (nav) "Switch to Volume" else "Switch to Nav",
                    togglePending
                ).build()
            )
            .build()
    }
}
