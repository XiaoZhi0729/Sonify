package yos.music.player.ui.pages.settings.performance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal const val LyricsMotionPreviewDurationMs = 24_000

/** Owns only the preview timeline; it never reads or seeks the playback service. */
internal class LyricsMotionPreviewClock {
    var positionMs by mutableIntStateOf(0)
        private set
    var playing by mutableStateOf(true)
        private set
    private var pageActive by mutableStateOf(false)
    val active: Boolean get() = pageActive
    var generation by mutableIntStateOf(0)
        private set

    private var elapsedNanos = 0L
    private var lastFrameNanos: Long? = null

    fun setActive(value: Boolean) {
        if (pageActive == value) return
        pageActive = value
        lastFrameNanos = null
    }

    fun togglePlaying() {
        if (!playing && positionMs == LyricsMotionPreviewDurationMs) {
            replay()
        } else {
            playing = !playing
            lastFrameNanos = null
        }
    }

    fun replay() {
        elapsedNanos = 0L
        positionMs = 0
        lastFrameNanos = null
        generation++
        playing = true
    }

    fun seek(positionMs: Int) {
        this.positionMs = positionMs.coerceIn(0, LyricsMotionPreviewDurationMs)
        elapsedNanos = this.positionMs * NanosPerMillisecond
        lastFrameNanos = null
        if (this.positionMs == LyricsMotionPreviewDurationMs) playing = false
    }

    fun onFrame(frameNanos: Long, expectedGeneration: Int = generation) {
        if (!active || !playing || expectedGeneration != generation) return
        val previous = lastFrameNanos
        if (previous == null) {
            lastFrameNanos = frameNanos
            return
        }
        if (frameNanos < previous) return
        lastFrameNanos = frameNanos
        val remaining = LyricsMotionPreviewDurationMs * NanosPerMillisecond - elapsedNanos
        elapsedNanos += (frameNanos - previous).coerceAtMost(remaining)
        positionMs = (elapsedNanos / NanosPerMillisecond).toInt()
        if (positionMs == LyricsMotionPreviewDurationMs) {
            playing = false
            lastFrameNanos = null
        }
    }

    private companion object {
        const val NanosPerMillisecond = 1_000_000L
    }
}
