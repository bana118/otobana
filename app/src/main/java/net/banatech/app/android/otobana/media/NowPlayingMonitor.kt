package net.banatech.app.android.otobana.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class NowPlaying(
    val title: String,
    val artist: String,
    val albumArt: Bitmap?,
    val durationMs: Long,
    val isPlaying: Boolean,
    val positionMs: Long,
    val positionUpdatedAt: Long,
    val playbackSpeed: Float,
    val packageName: String,
) {
    fun currentPositionMs(now: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPlaying) return positionMs
        val elapsed = ((now - positionUpdatedAt).coerceAtLeast(0) * playbackSpeed).toLong()
        val position = positionMs + elapsed
        return if (durationMs > 0) position.coerceIn(0, durationMs) else position.coerceAtLeast(0)
    }
}

/**
 * シークを頼んでからプレーヤーが移動し終えるまでは、移動前の位置が報告されることがある。
 * その間に表示が元の位置へ戻らないよう、頼んだ位置で置き換えるために覚えておく
 */
internal data class PendingSeek(
    val positionMs: Long,
    val requestedAt: Long,
    val title: String,
    val packageName: String,
) {
    fun isFinished(reported: NowPlaying, now: Long): Boolean {
        if (reported.title != title || reported.packageName != packageName) return true
        if (now - requestedAt >= TIMEOUT_MS) return true
        if (reported.positionUpdatedAt < requestedAt) return false
        return abs(reported.currentPositionMs(now) - applyTo(reported).currentPositionMs(now)) < TOLERANCE_MS
    }

    fun applyTo(reported: NowPlaying) = reported.copy(positionMs = positionMs, positionUpdatedAt = requestedAt)

    companion object {
        const val TIMEOUT_MS = 3000L
        const val TOLERANCE_MS = 2000L
    }
}

class NowPlayingMonitor(private val context: Context) {
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, NowPlayingListenerService::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private var controllers: List<MediaController> = emptyList()
    private var activeController: MediaController? = null
    private var started = false
    private var pendingSeek: PendingSeek? = null
    private val seekTimeout = Runnable { refresh() }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        updateControllers(list.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() = refresh()
    }

    fun hasPermission(): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        return enabled?.split(":")?.any { ComponentName.unflattenFromString(it) == listenerComponent } == true
    }

    fun start() {
        if (started || !hasPermission()) return
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler)
            updateControllers(sessionManager.getActiveSessions(listenerComponent))
            started = true
        } catch (_: SecurityException) {
            // 設定画面で権限を外された直後などに発生しうる
        }
    }

    fun stop() {
        if (!started) return
        sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        controllers.forEach { it.unregisterCallback(controllerCallback) }
        controllers = emptyList()
        activeController = null
        started = false
        pendingSeek = null
        handler.removeCallbacks(seekTimeout)
    }

    fun seekTo(positionMs: Long) {
        val controller = activeController ?: return
        val current = _nowPlaying.value ?: return
        val seek = PendingSeek(positionMs, SystemClock.elapsedRealtime(), current.title, current.packageName)
        pendingSeek = seek
        _nowPlaying.value = seek.applyTo(current)
        controller.transportControls.seekTo(positionMs)
        // シークできないプレーヤーでは何も報告されないことがあるため、時間切れで実際の位置に戻す
        handler.removeCallbacks(seekTimeout)
        handler.postDelayed(seekTimeout, PendingSeek.TIMEOUT_MS)
    }

    fun togglePlayPause() {
        val controller = activeController ?: return
        if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
            controller.transportControls.pause()
        } else {
            controller.transportControls.play()
        }
    }

    fun skipToNext() {
        activeController?.transportControls?.skipToNext()
    }

    fun skipToPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    private fun updateControllers(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(controllerCallback) }
        controllers = list
        controllers.forEach { it.registerCallback(controllerCallback, handler) }
        refresh()
    }

    private fun refresh() {
        // 再生中のセッションを優先し、なければ最も新しいセッションを表示する
        val controller = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
        activeController = controller
        val reported = controller?.toNowPlaying()
        val seek = pendingSeek
        if (reported != null && seek != null && !seek.isFinished(reported, SystemClock.elapsedRealtime())) {
            _nowPlaying.value = seek.applyTo(reported)
        } else {
            pendingSeek = null
            _nowPlaying.value = reported
        }
    }

    private fun MediaController.toNowPlaying(): NowPlaying? {
        val metadata = metadata ?: return null
        val state = playbackState
        return NowPlaying(
            title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
            albumArt = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART),
            durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION),
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            positionMs = state?.position ?: 0L,
            positionUpdatedAt = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            playbackSpeed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            packageName = packageName,
        )
    }
}
