package yos.music.player.ui.widgets.basic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** SwiftUI `Spring(duration:bounce:)` expressed in seconds and logical units (1:1 Glasmio 0.1.6). */
internal data class HeaderMotionSpring(val duration: Float, val bounce: Float) {
    val omega = (2.0 * PI / duration).toFloat()
    val damping = if (bounce >= 0f) 1f - bounce else 1f / (1f + bounce)
}

internal object HeaderMotionSprings {
    val geometry = HeaderMotionSpring(.416f, .25f)
    val interactive = HeaderMotionSpring(.2f, 0f)
    val up = HeaderMotionSpring(.292f, .5f)
    val downHeight = HeaderMotionSpring(.416f, .416f)
    val downWidth = HeaderMotionSpring(.416f, .5f)
    val kick = HeaderMotionSpring(.25f, 0f)
    val returning = HeaderMotionSpring(.5f, .166f)
}

/** Exact damped oscillator integration; retargeting preserves both position and velocity. */
internal class HeaderMotionTrack(
    initial: Float,
    private val positionTolerance: Float = .001f,
    private val velocityTolerance: Float = .015f,
) {
    var value by mutableFloatStateOf(initial)
        private set
    var velocity = 0f
        private set
    var target = initial
    var spring = HeaderMotionSprings.geometry
    var delay = 0f
    val settled
        get() = abs(value - target) < positionTolerance &&
            abs(velocity) < velocityTolerance &&
            delay <= 0f

    fun snap(value: Float, velocity: Float = 0f) {
        this.value = value
        this.velocity = velocity
        target = value
        delay = 0f
    }

    fun advance(seconds: Float, reduceMotion: Boolean = false) {
        val dt = (seconds - delay.coerceAtLeast(0f)).coerceAtLeast(0f)
        delay = (delay - seconds).coerceAtLeast(0f)
        if (dt == 0f) return
        if (settled) return
        val w = spring.omega
        val z = if (reduceMotion) 1f else spring.damping
        val x = value - target
        val v = velocity
        val decay = exp(-z * w * dt)
        if (z < 1f) {
            val wd = w * sqrt(1f - z * z)
            val c = cos(wd * dt)
            val s = sin(wd * dt)
            value = target + decay * (x * c + (v + z * w * x) / wd * s)
            velocity = decay * (v * c - (z * w * v + w * w * x) / wd * s)
        } else {
            val b = v + w * x
            value = target + decay * (x + b * dt)
            velocity = decay * (v - w * b * dt)
        }
        if (settled) {
            value = target
            velocity = 0f
        }
    }
}

/** Two overlapping spring channels preserve the Glasmio pulse when changes arrive mid-flight. */
internal class HeaderMotionPulse {
    private val x = arrayOf(HeaderMotionTrack(0f), HeaderMotionTrack(1f))
    private val y = arrayOf(HeaderMotionTrack(0f), HeaderMotionTrack(1f))
    private var rising = 0

    fun trigger() {
        val up = rising
        val down = 1 - up
        for (channels in listOf(x, y)) {
            channels[up].target = 1f
            channels[up].spring = HeaderMotionSprings.up
            channels[up].delay = 0f
            channels[down].target = 0f
        }
        x[down].spring = HeaderMotionSprings.downWidth
        x[down].delay = .142f
        y[down].spring = HeaderMotionSprings.downHeight
        y[down].delay = .113f
        rising = down
    }

    fun snap() {
        (x + y).forEach { it.snap(it.target) }
    }

    fun advance(dt: Float, reduced: Boolean) {
        (x + y).forEach { it.advance(dt, reduced) }
    }

    fun scale(size: Float, pointLimit: Float, horizontal: Boolean): Float {
        val r = min(sqrt(1.2f), sqrt(1f + pointLimit / size.coerceAtLeast(1f)))
        val channels = if (horizontal) x else y
        fun l(p: Float) = 1f / r + (r - 1f / r) * p
        return l(channels[0].value) * l(channels[1].value)
    }

    val settled get() = (x + y).all { it.settled }
}

/**
 * Exact Glasmio `HeaderGroup` shell appearance scale (`1.2 -> 1.0` on enter, `1.0 -> 1.2` on exit).
 */
internal fun headerGroupAppearScale(presence: Float, reduceMotion: Boolean): Float =
    if (reduceMotion) 1f else 1.2f - .2f * presence.coerceIn(0f, 1f)
