package net.banatech.app.android.otobana.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingSeekTest {
    private val seek = PendingSeek(positionMs = 120_000, requestedAt = 10_000, title = "曲", packageName = "player")

    private fun reported(positionMs: Long, updatedAt: Long, isPlaying: Boolean = true, title: String = "曲") = NowPlaying(
        title = title,
        artist = "",
        albumArt = null,
        durationMs = 180_000,
        isPlaying = isPlaying,
        positionMs = positionMs,
        positionUpdatedAt = updatedAt,
        playbackSpeed = 1f,
        packageName = "player",
    )

    @Test
    fun 移動前の位置が報告されても移動先を保つ() {
        val old = reported(30_000, updatedAt = 10_100)
        assertFalse(seek.isFinished(old, now = 10_200))
        assertEquals(120_200, seek.applyTo(old).currentPositionMs(now = 10_200))
    }

    @Test
    fun 一時停止中は移動先から動かない() {
        val old = reported(30_000, updatedAt = 10_100, isPlaying = false)
        assertFalse(seek.isFinished(old, now = 10_200))
        assertEquals(120_000, seek.applyTo(old).currentPositionMs(now = 10_200))
    }

    @Test
    fun シークを頼む前の報告では移動したとみなさない() {
        assertFalse(seek.isFinished(reported(119_500, updatedAt = 9_900), now = 10_200))
    }

    @Test
    fun 移動先の位置が報告されたら終わる() {
        assertTrue(seek.isFinished(reported(120_000, updatedAt = 10_300), now = 10_300))
    }

    @Test
    fun 曲が変わるか時間切れになったら終わる() {
        assertTrue(seek.isFinished(reported(0, updatedAt = 10_100, title = "次の曲"), now = 10_200))
        assertTrue(seek.isFinished(reported(30_000, updatedAt = 10_100), now = 13_000))
    }
}
