package yos.music.player.ui.pages.discovery

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import yos.music.player.ui.navigation.TrackBackdropGradient

internal fun fmIntersectsViewport(offset: Int, size: Int, start: Int, end: Int): Boolean =
    size > 0 && end > start && offset < end && offset.toLong() + size > start

internal class FmRotationPhase {
    internal var degrees = 0.0
    val publishedDegrees = mutableFloatStateOf(0f)

    internal fun publish() {
        publishedDegrees.floatValue = degrees.toFloat()
    }
}

/** 离屏时不请求帧；通过速度斜坡的积分在重新可见时一次同步相位。 */
internal class FmRotationClock(initialPlaying: Boolean, nowMs: Long) {
    private var phase: FmRotationPhase? = null
    private var lastMs = nowMs
    private var rampStartMs = nowMs
    private var rampFrom = if (initialPlaying) 1.0 else 0.0
    private var rampTo = rampFrom

    fun update(nextPhase: FmRotationPhase?, playing: Boolean, nowMs: Long) {
        advance(nowMs)
        if (phase !== nextPhase) {
            phase?.publish()
            phase = nextPhase
        }
        val target = if (playing) 1.0 else 0.0
        if (target != rampTo) {
            rampFrom = speedAt(lastMs)
            rampTo = target
            rampStartMs = lastMs
        }
    }

    fun publish(nowMs: Long) {
        advance(nowMs)
        phase?.publish()
    }

    fun isMoving(nowMs: Long): Boolean =
        phase != null && (rampTo > 0.0 || speedAt(nowMs.coerceAtLeast(lastMs)) > 0.0)

    private fun advance(nowMs: Long) {
        val time = nowMs.coerceAtLeast(lastMs)
        phase?.let {
            it.degrees += (integralAt(time) - integralAt(lastMs)) * 0.02
        }
        lastMs = time
    }

    private fun speedAt(timeMs: Long): Double {
        val progress = ((timeMs - rampStartMs).toDouble() / FM_SPIN_FADE_MS).coerceIn(0.0, 1.0)
        return rampFrom + (rampTo - rampFrom) * progress
    }

    private fun integralAt(timeMs: Long): Double {
        val elapsed = (timeMs - rampStartMs).coerceAtLeast(0L).toDouble()
        val ramp = elapsed.coerceAtMost(FM_SPIN_FADE_MS.toDouble())
        return rampFrom * ramp + (rampTo - rampFrom) * ramp * ramp / (2 * FM_SPIN_FADE_MS) +
            rampTo * (elapsed - ramp)
    }
}

internal fun interface FmCaptureVersion {
    fun read(): Long
}

/** 比较采样输入时不构造临时 List，也不把每帧的相位装箱。 */
internal class FmBackdropCaptureInputs {
    private var initialized = false
    private var version = 0L
    private var page = 0
    private var songCount = 0
    private var songKey: String? = null
    private var smear: Brush? = null
    private var dark = false
    private var pageColor = Color.Unspecified
    private var gradient: TrackBackdropGradient? = null
    private var gradientBucket = 0
    private var coverVersion = 0
    private var hasPhase = false
    private var phaseBits = 0

    fun update(
        page: Int,
        songCount: Int,
        songKey: String?,
        smear: Brush?,
        dark: Boolean,
        pageColor: Color,
        gradient: TrackBackdropGradient?,
        gradientBucket: Int,
        coverVersion: Int,
        hasPhase: Boolean,
        phaseDegrees: Float
    ): Long {
        val phaseBits = if (hasPhase) phaseDegrees.toBits() else 0
        if (!initialized || this.page != page || this.songCount != songCount ||
            this.songKey != songKey || this.smear != smear || this.dark != dark ||
            this.pageColor != pageColor || this.gradient != gradient ||
            this.gradientBucket != gradientBucket || this.coverVersion != coverVersion ||
            this.hasPhase != hasPhase || this.phaseBits != phaseBits
        ) {
            initialized = true
            this.page = page
            this.songCount = songCount
            this.songKey = songKey
            this.smear = smear
            this.dark = dark
            this.pageColor = pageColor
            this.gradient = gradient
            this.gradientBucket = gradientBucket
            this.coverVersion = coverVersion
            this.hasPhase = hasPhase
            this.phaseBits = phaseBits
            version++
        }
        return version
    }
}

internal class FmCaptureTracker {
    private var hasCaptured = false
    private var wasLive = false
    private var lastSize = IntSize.Zero
    private var lastVersion = 0L
    private var revision = 0

    fun needsRecord(size: IntSize, version: Long, live: Boolean, sidebarMorphing: Boolean): Boolean =
        !hasCaptured || (!sidebarMorphing &&
            (lastSize != size || lastVersion != version || live || wasLive))

    // 仅在录制成功后提交，侧栏形变期间观察到的新版本不能被提前当作已录制。
    fun recorded(size: IntSize, version: Long, live: Boolean): Int {
        hasCaptured = true
        lastSize = size
        lastVersion = version
        wasLive = live
        return ++revision
    }
}
