package dev.mehedi.buzhidao.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MediaCustomAction(
    val action: String,
    val name: String,
)

data class NowPlayingState(
    val hasSession: Boolean = false,
    val listenerPermissionGranted: Boolean = false,
    val packageName: String = "",
    val title: String = "Not Playing",
    val artist: String = "Open Spotify to start",
    val album: String = "",
    val artwork: Bitmap? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val customActions: List<MediaCustomAction> = emptyList(),
)

object SpotifyMediaBridgeHolder {
    @Volatile
    var onConnectedCallback: (() -> Unit)? = null

    fun notifyListenerConnected() {
        onConnectedCallback?.invoke()
    }
}

class SpotifyMediaBridge(private val context: Context) {
    companion object {
        const val SPOTIFY_PACKAGE = "com.spotify.music"
    }

    private val handler = Handler(Looper.getMainLooper())
    private val mediaSessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val listenerComponent =
        ComponentName(context, BuzhidaoNotificationListener::class.java)

    private val _state = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = _state.asStateFlow()

    private var activeController: MediaController? = null
    private var lastPlaybackState: PlaybackState? = null
    private var isListeningSessions = false

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            selectController(controllers.orEmpty())
        }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishState()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            lastPlaybackState = state
            publishState()
        }

        override fun onSessionDestroyed() {
            refreshSessions()
        }
    }

    private val positionTicker = object : Runnable {
        override fun run() {
            updateLivePosition()
            handler.postDelayed(this, 400L)
        }
    }

    fun start() {
        SpotifyMediaBridgeHolder.onConnectedCallback = {
            handler.post { refreshSessions() }
        }
        refreshSessions()
        handler.removeCallbacks(positionTicker)
        handler.post(positionTicker)
    }

    fun stop() {
        handler.removeCallbacks(positionTicker)
        SpotifyMediaBridgeHolder.onConnectedCallback = null
        detachController()
        if (isListeningSessions) {
            runCatching {
                mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            }
            isListeningSessions = false
        }
    }

    fun refreshSessions() {
        try {
            val controllers = mediaSessionManager.getActiveSessions(listenerComponent)
            if (!isListeningSessions) {
                mediaSessionManager.addOnActiveSessionsChangedListener(
                    sessionsChangedListener,
                    listenerComponent,
                    handler,
                )
                isListeningSessions = true
            }
            _state.value = _state.value.copy(listenerPermissionGranted = true)
            selectController(controllers)
        } catch (_: SecurityException) {
            detachController()
            _state.value = NowPlayingState(listenerPermissionGranted = false)
        }
    }

    private fun selectController(controllers: List<MediaController>) {
        // Prefer Spotify (actively playing first, then any Spotify session), otherwise any playing media session.
        val preferred = controllers.firstOrNull {
            it.packageName == SPOTIFY_PACKAGE && it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.packageName == SPOTIFY_PACKAGE
        } ?: controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull()

        if (preferred?.sessionToken == activeController?.sessionToken) {
            lastPlaybackState = preferred?.playbackState
            publishState()
            return
        }

        detachController()
        activeController = preferred
        lastPlaybackState = preferred?.playbackState
        preferred?.registerCallback(controllerCallback, handler)
        publishState()
    }

    private fun detachController() {
        activeController?.let { ctrl ->
            runCatching { ctrl.unregisterCallback(controllerCallback) }
        }
        activeController = null
        lastPlaybackState = null
    }

    private fun publishState() {
        val ctrl = activeController
        if (ctrl == null) {
            _state.value = NowPlayingState(
                hasSession = false,
                listenerPermissionGranted = _state.value.listenerPermissionGranted,
            )
            return
        }
        val meta = ctrl.metadata
        val pb = ctrl.playbackState ?: lastPlaybackState
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: "Unknown Track"
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION)
            ?: ""
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val duration = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING || pb?.state == PlaybackState.STATE_BUFFERING
        val pos = computePositionMs(pb, duration)
        val actions = pb?.customActions?.map {
            MediaCustomAction(
                action = it.action,
                name = it.name?.toString().orEmpty().ifBlank { it.action },
            )
        }.orEmpty()

        _state.value = NowPlayingState(
            hasSession = true,
            listenerPermissionGranted = true,
            packageName = ctrl.packageName.orEmpty(),
            title = title,
            artist = artist,
            album = album,
            artwork = art,
            isPlaying = isPlaying,
            positionMs = pos,
            durationMs = duration,
            customActions = actions,
        )
    }

    private fun updateLivePosition() {
        val ctrl = activeController ?: return
        val pb = ctrl.playbackState ?: lastPlaybackState ?: return
        if (pb.state != PlaybackState.STATE_PLAYING) return
        val duration = _state.value.durationMs
        val pos = computePositionMs(pb, duration)
        if (pos != _state.value.positionMs) {
            _state.value = _state.value.copy(positionMs = pos)
        }
    }

    private fun computePositionMs(pb: PlaybackState?, durationMs: Long): Long {
        if (pb == null) return 0L
        var pos = pb.position
        if (pb.state == PlaybackState.STATE_PLAYING && pb.lastPositionUpdateTime > 0L) {
            val delta = SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime
            pos += (delta * pb.playbackSpeed).toLong()
        }
        return if (durationMs > 0L) pos.coerceIn(0L, durationMs) else pos.coerceAtLeast(0L)
    }

    fun playPause() {
        val ctrl = activeController
        if (ctrl != null) {
            val isPlaying = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            if (isPlaying) {
                ctrl.transportControls.pause()
            } else {
                ctrl.transportControls.play()
            }
        } else {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }

    fun next() {
        val ctrl = activeController
        if (ctrl != null) {
            ctrl.transportControls.skipToNext()
        } else {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
    }

    fun previous() {
        val ctrl = activeController
        if (ctrl != null) {
            val pos = computePositionMs(ctrl.playbackState, _state.value.durationMs)
            if (pos > 4000L) {
                ctrl.transportControls.seekTo(0L)
            } else {
                ctrl.transportControls.skipToPrevious()
            }
        } else {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = activeController ?: return
        val duration = _state.value.durationMs
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        ctrl.transportControls.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun triggerCustomAction(action: String) {
        activeController?.transportControls?.sendCustomAction(action, null)
    }

    fun openSpotify() {
        val launch = context.packageManager.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
        }
    }

    private fun sendMediaKey(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }
}
