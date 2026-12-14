package net.banatech.app.android.otobana.audio

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Volume(val current: Int, val max: Int)

class VolumeMonitor(private val context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)

    private val _volume = MutableStateFlow(read())
    val volume: StateFlow<Volume> = _volume.asStateFlow()

    // 音量ボタンなど外部からの変更を拾うため、システム設定の変更を監視する
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            _volume.value = read()
        }
    }

    fun start() {
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        _volume.value = read()
    }

    fun stop() {
        context.contentResolver.unregisterContentObserver(observer)
    }

    fun setVolume(value: Int) {
        if (value == _volume.value.current) return
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
        _volume.value = read()
    }

    private fun read() = Volume(
        current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
        max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
    )
}
