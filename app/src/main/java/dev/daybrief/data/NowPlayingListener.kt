package dev.daybrief.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.KeyEvent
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
 * 1. Active MediaSessions (YouTube, Spotify, YouTube Music, podcasts, etc.) via Android's official
 *    MediaSessionManager API, including play/pause/stop transport controls for Large widgets.
 * 2. Pixel's on-device "Now Playing" ambient song recognition notifications
 *    (Android System Intelligence: com.google.android.as / com.google.intelligence.sense).
 * Notifications from all other apps are ignored immediately without inspecting their contents.
 */
class NowPlayingListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var sessionManager: MediaSessionManager? = null
    private val trackedControllers = mutableMapOf<MediaController, MediaController.Callback>()
    @Volatile
    private var stoppedKey: String? = null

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
        val mediaTrack = currentMediaTrack()
        val track = mediaTrack ?: currentAmbientTrack()
        Log.d(TAG, "Sync Now Playing -> ${track?.title ?: "(none)"} [playing=${track?.isPlaying}, pkg=${track?.sourcePackage ?: "ambient"}]")
        applyTrack(track)
    }

    private fun extractControllerTrack(controller: MediaController, isPlaying: Boolean): NowPlaying? {
        val meta = controller.metadata ?: return null
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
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
            isPlaying = isPlaying,
        )
    }

    private fun trackKey(track: NowPlaying): String =
        "${track.sourcePackage.orEmpty()}|${track.title}"

    private fun currentMediaTrack(): NowPlaying? {
        // 1. Prefer actively playing / buffering sessions (clears any previous Stop dismissal).
        for (controller in trackedControllers.keys) {
            val state = controller.playbackState?.state ?: continue
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                val track = extractControllerTrack(controller, isPlaying = true) ?: continue
                stoppedKey = null
                return track
            }
        }
        // 2. Otherwise surface a paused session (unless explicitly dismissed via Stop) so Large
        //    widgets keep Play/Stop controls available to resume or dismiss.
        for (controller in trackedControllers.keys) {
            val state = controller.playbackState?.state ?: continue
            if (state == PlaybackState.STATE_PAUSED) {
                val track = extractControllerTrack(controller, isPlaying = false) ?: continue
                if (stoppedKey == trackKey(track)) continue
                return track
            }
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

    internal suspend fun handleCommand(context: Context, command: String) {
        val currentSnap = SnapshotStore.load(context).nowPlaying
        val targetPkg = currentSnap?.sourcePackage
        val controllers = trackedControllers.keys.toList()
        val controller = controllers.firstOrNull { targetPkg != null && it.packageName == targetPkg }
            ?: controllers.firstOrNull {
                val st = it.playbackState?.state
                st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_PAUSED || st == PlaybackState.STATE_BUFFERING
            }
            ?: controllers.firstOrNull()

        when (command) {
            CMD_PLAY_PAUSE -> {
                if (controller != null) {
                    val state = controller.playbackState?.state
                    val isNowPlaying = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
                    if (isNowPlaying) {
                        runCatching { controller.transportControls.pause() }
                        currentSnap?.let {
                            SnapshotStore.updateNowPlaying(context, it.copy(isPlaying = false, detectedAt = System.currentTimeMillis()))
                            DayBriefWidget.refreshAll(context)
                        }
                    } else {
                        stoppedKey = null
                        runCatching { controller.transportControls.play() }
                        currentSnap?.let {
                            SnapshotStore.updateNowPlaying(context, it.copy(isPlaying = true, detectedAt = System.currentTimeMillis()))
                            DayBriefWidget.refreshAll(context)
                        }
                    }
                } else {
                    dispatchFallbackMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                }
            }

            CMD_STOP -> {
                if (currentSnap != null) {
                    stoppedKey = trackKey(currentSnap)
                }
                if (controller != null) {
                    runCatching { controller.transportControls.stop() }
                    runCatching { controller.transportControls.pause() }
                } else {
                    dispatchFallbackMediaKey(context, KeyEvent.KEYCODE_MEDIA_STOP)
                }
                if (SnapshotStore.updateNowPlaying(context, null)) {
                    DayBriefWidget.refreshAll(context)
                }
            }
        }
    }

    companion object {
        private const val TAG = "DayBriefNP"
        const val CMD_PLAY_PAUSE = "play_pause"
        const val CMD_STOP = "stop"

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

        /**
         * Triggers a re-check of active media and Pixel Now Playing if connected. Runs on the main thread,
         * where the session callbacks also run, so the tracked controllers are never read mid-rebind.
         * A re-check also refreshes a still-playing track's timestamp, so long playback isn't treated as stale.
         */
        fun requestSync() {
            val svc = instance?.get() ?: return
            svc.mainHandler.post { svc.syncAll() }
        }

        /** Dispatches Play/Pause or Stop from the Large widget's Now Playing media controls. */
        suspend fun dispatchMediaCommand(context: Context, command: String) {
            val svc = instance?.get()
            if (svc != null) {
                svc.handleCommand(context, command)
                return
            }
            when (command) {
                CMD_PLAY_PAUSE -> dispatchFallbackMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                CMD_STOP -> {
                    dispatchFallbackMediaKey(context, KeyEvent.KEYCODE_MEDIA_STOP)
                    if (SnapshotStore.updateNowPlaying(context, null)) {
                        DayBriefWidget.refreshAll(context)
                    }
                }
            }
        }

        private fun dispatchFallbackMediaKey(context: Context, keyCode: Int) {
            val audio = context.getSystemService(AudioManager::class.java) ?: return
            val now = SystemClock.uptimeMillis()
            runCatching {
                audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
                audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            }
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
                isPlaying = true,
            )
        }
    }
}
