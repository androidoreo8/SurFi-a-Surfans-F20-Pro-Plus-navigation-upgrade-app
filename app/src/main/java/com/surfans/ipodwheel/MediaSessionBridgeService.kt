package com.surfans.ipodwheel

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import java.util.Locale

class MediaSessionBridgeService : NotificationListenerService() {

    companion object {
        @Volatile
        private var instance: MediaSessionBridgeService? = null

        fun isNotificationAccessEnabled(context: Context): Boolean {
            return try {
                val flat = ComponentName(context, MediaSessionBridgeService::class.java).flattenToString()
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    "enabled_notification_listeners"
                ) ?: return false
                enabled.split(':').any { it.equals(flat, ignoreCase = true) }
            } catch (_: Throwable) {
                false
            }
        }

        fun getActiveMediaController(context: Context): MediaController? {
            if (!isNotificationAccessEnabled(context)) return null
            return try {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                    ?: return null
                val component = ComponentName(context, MediaSessionBridgeService::class.java)
                val sessions = msm.getActiveSessions(component)
                if (sessions.isEmpty()) return null
                sessions.firstOrNull { controller ->
                    val st = controller.playbackState?.state
                    st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
                } ?: sessions.firstOrNull()
            } catch (_: Throwable) {
                null
            }
        }

        fun getNowPlayingSummary(context: Context): Pair<String, Boolean>? {
            val controller = getActiveMediaController(context) ?: return null
            return try {
                val md = controller.metadata
                val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
                val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim().orEmpty()
                if (title.isEmpty()) return null
                val summary = if (artist.isNotEmpty()) "$title • $artist" else title
                val st = controller.playbackState?.state
                val playing = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
                summary to playing
            } catch (_: Throwable) {
                null
            }
        }

        fun seekByDelta(context: Context, deltaMs: Long): Boolean {
            val controller = getActiveMediaController(context) ?: return false
            return try {
                val state = controller.playbackState ?: return false
                val canSeek = (state.actions and PlaybackState.ACTION_SEEK_TO) != 0L
                if (!canSeek || state.position < 0L) return false

                var target = (state.position + deltaMs).coerceAtLeast(0L)
                val duration = controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                if (duration > 0L) {
                    target = target.coerceAtMost(duration)
                }
                controller.transportControls.seekTo(target)
                true
            } catch (_: Throwable) {
                false
            }
        }

        fun triggerBackgroundAction(
            context: Context,
            actionType: RadialActionType,
            customQuery: String?
        ): Boolean {
            val keywords = keywordsForBackground(actionType, customQuery)
            if (keywords.isEmpty()) return false

            val controller = getActiveMediaController(context)
            if (controller != null) {
                try {
                    val customActions = controller.playbackState?.customActions.orEmpty()
                    for (ca in customActions) {
                        val hay = "${ca.action} ${ca.name}".lowercase(Locale.US)
                        if (keywords.any { hay.contains(it) }) {
                            controller.transportControls.sendCustomAction(ca, null)
                            return true
                        }
                    }
                } catch (_: Throwable) {
                }
            }

            // Fallback: inspect active media notification action buttons
            val svc = instance ?: return false
            return try {
                val activePkg = controller?.packageName
                val notifications = svc.activeNotifications ?: return false
                val sorted = notifications.sortedByDescending { sbn ->
                    val isMedia = sbn.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
                    val pkgMatch = activePkg != null && sbn.packageName == activePkg
                    (if (pkgMatch) 2 else 0) + (if (isMedia) 1 else 0)
                }
                for (sbn in sorted) {
                    val isMedia = sbn.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
                        (activePkg != null && sbn.packageName == activePkg)
                    if (!isMedia) continue
                    val actions = sbn.notification.actions ?: continue
                    for (act in actions) {
                        val title = act.title?.toString()?.lowercase(Locale.US) ?: continue
                        if (keywords.any { title.contains(it) }) {
                            act.actionIntent?.send()
                            return true
                        }
                    }
                }
                false
            } catch (_: Throwable) {
                false
            }
        }

        private fun keywordsForBackground(
            actionType: RadialActionType,
            customQuery: String?
        ): List<String> = when (actionType) {
            RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle", "random")
            RadialActionType.MUSIC_REPEAT -> listOf("repeat", "loop")
            RadialActionType.MUSIC_LIKE -> listOf("like", "favorite", "favourite", "heart", "love", "thumb_up", "thumbs up", "save")
            RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("playlist")
            RadialActionType.MUSIC_CUSTOM_LABEL -> customQuery
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { listOf(it.lowercase(Locale.US)) }
                ?: emptyList()
            else -> emptyList()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) {
            instance = null
        }
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }
}
