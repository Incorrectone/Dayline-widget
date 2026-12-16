package dev.daybrief.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import dev.daybrief.ui.MainActivity
import dev.daybrief.widget.DayBriefWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Tracks currently playing audio from two privacy-scoped sources:
 * 1. Active MediaSessions (YouTube, Spotify, YouTube Music, podcasts, etc. while STATE_PLAYING)
 *    via Android's official MediaSessionManager API.
 * 2. Pixel's on-device "Now Playing" ambient song recognition notifications
 *    (Android System Intelligence: com.google.android.as / com.google.intelligence.sense).
 * Notifications from all other apps are ignored immediately without inspecting their contents.
 */
class NowPlayingListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var sessionManager: MediaSessionManager? = null
    private val trackedControllers = mutableMapOf<MediaController, MediaController.Callback>()

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        rebindControllers(controllers.orEmpty())
        syncAll()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = WeakReference(this)
        setupMediaSessions()
        syncAll()
    }

    override fun onListenerDisconnected() {
        teardownMediaSessions()
        if (instance?.get() === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if ((sbn == null) || (sbn.packageName !in ALLOWED_PACKAGES)) return
        if (!isNowPlayingNotification(sbn)) return
        syncAll()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if ((sbn == null) || (sbn.packageName !in ALLOWED_PACKAGES)) return
        if (!isNowPlayingNotification(sbn)) return
        syncAll()
    }

    override fun onDestroy() {
        teardownMediaSessions()
        if (instance?.get() === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    private fun setupMediaSessions() {
        val mgr = getSystemService(MediaSessionManager::class.java) ?: return
        sessionManager = mgr
        val component = ComponentName(this, NowPlayingListener::class.java)
        runCatching {
            mgr.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            mgr.addOnActiveSessionsChangedListener(sessionsChangedListener, component, mainHandler)
            rebindControllers(mgr.getActiveSessions(component))
        }.onFailure { e ->
            Log.w(TAG, "Unable to attach MediaSessionManager listener: ${e.message}")
        }
    }

    private fun teardownMediaSessions() {
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        for ((controller, cb) in trackedControllers) {
            runCatching { controller.unregisterCallback(cb) }
        }
        trackedControllers.clear()
        sessionManager = null
    }

    private fun rebindControllers(controllers: List<MediaController>) {
        for ((controller, cb) in trackedControllers) {
            runCatching { controller.unregisterCallback(cb) }
        }
        trackedControllers.clear()
        for (controller in controllers) {
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = syncAll()
                override fun onMetadataChanged(metadata: MediaMetadata?) = syncAll()
                override fun onSessionDestroyed() = syncAll()
            }
            runCatching {
                controller.registerCallback(cb, mainHandler)
                trackedControllers[controller] = cb
            }
        }
    }

    internal fun syncAll() {
        val mediaTrack = currentPlayingMedia()
        val track = mediaTrack ?: currentAmbientTrack()
        Log.d(TAG, "Sync Now Playing -> ${track?.title ?: "(none)"} [${track?.sourcePackage ?: "ambient"}]")
        applyTrack(track)
    }

    private fun currentPlayingMedia(): NowPlaying? {
        for (controller in trackedControllers.keys) {
            val state = controller.playbackState?.state ?: continue
            if (state != PlaybackState.STATE_PLAYING && state != PlaybackState.STATE_BUFFERING) continue
            val meta = controller.metadata ?: continue
            val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: continue
            val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.trim()
                ?.takeIf { it.isNotEmpty() }
            return NowPlaying(
                title = title,
                artist = artist,
                detectedAt = System.currentTimeMillis(),
                sourcePackage = controller.packageName,
            )
        }
        return null
    }

    private fun currentAmbientTrack(): NowPlaying? {
        val active = runCatching { activeNotifications }.getOrNull().orEmpty()
        return active
            .asSequence()
            .filter { it.packageName in ALLOWED_PACKAGES }
            .sortedByDescending { it.postTime }
            .firstNotNullOfOrNull(::extractTrack)
    }

    private fun applyTrack(track: NowPlaying?) {
        val ctx = applicationContext
        scope.launch {
            val showNowPlaying = SettingsStore.read(ctx).showNowPlaying
            val effective = if (showNowPlaying) track else null
            if (SnapshotStore.updateNowPlaying(ctx, effective)) {
                DayBriefWidget.refreshAll(ctx)
            }
        }
    }

    companion object {
        private const val TAG = "DayBriefNP"
        @Volatile
        private var instance: WeakReference<NowPlayingListener>? = null

        private val ALLOWED_PACKAGES = setOf(
            "com.google.android.as",
            "com.google.intelligence.sense",
        )
        private val CHANNEL_HINTS = listOf(
            "ambientmusic",
            "ambient_music",
            "now_playing",
            "nowplaying",
            "music_recognition",
            "musicnotification",
        )
        private val PLACEHOLDER_TITLES = setOf(
            "now playing",
            "identifying",
            "identifying…",
            "identifying...",
            "listening",
            "listening…",
            "listening...",
            "downloading",
        )
        private val BOILERPLATE_TEXT = listOf(
            "tap to",
            "song history",
            "now playing",
            "recognized",
            "favorite",
            "favourite",
        )

        fun hasPermission(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        /** Triggers an immediate re-check of active media and Pixel Now Playing if connected. */
        fun requestSync() {
            instance?.get()?.syncAll()
        }

        fun tapIntent(context: Context, track: NowPlaying): Intent {
            track.sourcePackage?.let { pkg ->
                context.packageManager.getLaunchIntentForPackage(pkg)?.let { launch ->
                    return launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            return historyIntent(context)
        }

        fun historyIntent(context: Context): Intent {
            val candidates = listOf(
                ComponentName("com.google.android.as", "com.google.intelligence.sense.ambientmusic.history.HistoryActivity"),
                ComponentName("com.google.intelligence.sense", "com.google.intelligence.sense.ambientmusic.history.HistoryActivity"),
            )
            for (cn in candidates) {
                val intent = Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (context.packageManager.resolveActivity(intent, 0) != null) return intent
            }
            return Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        internal fun isNowPlayingNotification(sbn: StatusBarNotification): Boolean {
            if (sbn.packageName !in ALLOWED_PACKAGES) return false
            val channel = sbn.notification.channelId.orEmpty().lowercase()
            val tag = sbn.tag.orEmpty().lowercase()
            if (CHANNEL_HINTS.any { it in channel || it in tag }) return true

            val extras = sbn.notification.extras ?: return false
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().lowercase()
            val sub = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().lowercase()
            return "song history" in text || "now playing" in text || "now playing" in sub
        }

        internal fun extractTrack(sbn: StatusBarNotification): NowPlaying? {
            if (!isNowPlayingNotification(sbn)) return null
            val extras = sbn.notification.extras ?: return null
            val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            if (rawTitle.isBlank() || rawTitle.lowercase() in PLACEHOLDER_TITLES) return null

            val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            val byIndex = rawTitle.lastIndexOf(" by ")
            val title: String
            val artist: String?
            if (byIndex > 0 && byIndex + 4 < rawTitle.length) {
                title = rawTitle.substring(0, byIndex).trim()
                artist = rawTitle.substring(byIndex + 4).trim().takeIf { it.isNotEmpty() }
            } else {
                title = rawTitle
                val lowerText = rawText.lowercase()
                artist = rawText.takeIf { it.isNotEmpty() && BOILERPLATE_TEXT.none { b -> b in lowerText } }
            }
            if (title.isBlank()) return null
            return NowPlaying(
                title = title,
                artist = artist,
                detectedAt = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
                sourcePackage = null,
            )
        }
    }
}
