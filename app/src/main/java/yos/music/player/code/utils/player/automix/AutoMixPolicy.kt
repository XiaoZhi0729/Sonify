// Adapted from MeiloX 2.0.1 (GPL-3.0). See assets/licenses/automix-NOTICE.txt.
package yos.music.player.code.utils.player.automix

import androidx.media3.common.Player
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

internal enum class AutoMixFadeCurve { EqualPower, Smooth, Linear }

internal data class AutoMixConfig(
    val smart: Boolean = true,
    val durationMs: Long = 8_000L,
    val fadeCurve: AutoMixFadeCurve = AutoMixFadeCurve.EqualPower,
    val tempoMatching: Boolean = true,
    val maxTempoPercent: Int = 8,
    val bars: Int = 8,
    val tailBars: Int = 0,
)

internal class AutoMixEndPauseRecovery {
    private var pendingMediaId: String? = null
    private var pendingEntryId: String? = null

    fun arm(mediaId: String, entryId: String?) {
        pendingMediaId = mediaId
        pendingEntryId = entryId
    }

    fun cancel() {
        pendingMediaId = null
        pendingEntryId = null
    }

    fun consume(mediaId: String?, entryId: String?, playWhenReady: Boolean, reason: Int): Boolean {
        val shouldResume = pendingMediaId != null && pendingMediaId == mediaId &&
            pendingEntryId == entryId && !playWhenReady &&
            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM
        cancel()
        return shouldResume
    }
}

internal fun autoMixTransitionProgress(
    lastProgress: Float,
    outgoingPositionMs: Long,
    incomingPositionMs: Long,
    outgoingStartPositionMs: Long,
    incomingStartPositionMs: Long,
    durationMs: Long,
    outgoingEndRate: Float,
    incomingStartRate: Float,
): Float {
    val outgoingProgress = autoMixTempoProgress(
        contentDurationMs = (outgoingPositionMs - outgoingStartPositionMs).coerceAtLeast(0L),
        wallClockDurationMs = durationMs,
        startRate = 1f,
        endRate = outgoingEndRate,
    )
    val incomingProgress = autoMixTempoProgress(
        contentDurationMs = (incomingPositionMs - incomingStartPositionMs).coerceAtLeast(0L),
        wallClockDurationMs = durationMs,
        startRate = incomingStartRate,
        endRate = 1f,
    )
    return max(lastProgress, min(outgoingProgress, incomingProgress)).coerceIn(0f, 1f)
}

internal fun autoMixTempoPlaybackRate(
    progress: Float,
    startRate: Float,
    endRate: Float,
): Float = max(startRate + (endRate - startRate) * autoMixSmoothstep(progress), 0.01f)

internal fun autoMixTempoContentDuration(
    wallClockDurationMs: Long,
    startRate: Float,
    endRate: Float,
    throughProgress: Float = 1f,
): Double {
    val progress = throughProgress.coerceIn(0f, 1f).toDouble()
    val start = max(startRate, 0.01f).toDouble()
    val end = max(endRate, 0.01f).toDouble()
    val smoothstepIntegral = progress.pow(3) - progress.pow(4) / 2.0
    return wallClockDurationMs.coerceAtLeast(0L) *
        (start * progress + (end - start) * smoothstepIntegral)
}

internal fun autoMixTempoProgress(
    contentDurationMs: Long,
    wallClockDurationMs: Long,
    startRate: Float,
    endRate: Float,
): Float {
    val elapsedContent = contentDurationMs.coerceAtLeast(0L).toDouble()
    val totalContent = autoMixTempoContentDuration(
        wallClockDurationMs,
        startRate,
        endRate,
    )
    if (totalContent <= 0.0 || elapsedContent >= totalContent) return 1f
    var lowerBound = 0f
    var upperBound = 1f
    repeat(18) {
        val midpoint = (lowerBound + upperBound) / 2f
        val consumed = autoMixTempoContentDuration(
            wallClockDurationMs,
            startRate,
            endRate,
            midpoint,
        )
        if (consumed < elapsedContent) lowerBound = midpoint else upperBound = midpoint
    }
    return (lowerBound + upperBound) / 2f
}

internal fun autoMixGains(
    rawProgress: Float,
    curve: AutoMixFadeCurve,
): Pair<Float, Float> {
    val progress = rawProgress.coerceIn(0f, 1f)
    return when (curve) {
        AutoMixFadeCurve.EqualPower -> {
            val smoothed = autoMixSmoothstep(progress)
            val angle = smoothed * (PI / 2.0)
            cos(angle).toFloat() to sin(angle).toFloat()
        }
        AutoMixFadeCurve.Smooth -> {
            val smoothed = autoMixSmoothstep(progress)
            (1f - smoothed) to smoothed
        }
        AutoMixFadeCurve.Linear -> (1f - progress) to progress
    }
}

internal fun autoMixSmoothstep(value: Float): Float {
    val clamped = value.coerceIn(0f, 1f)
    return clamped * clamped * (3f - 2f * clamped)
}
