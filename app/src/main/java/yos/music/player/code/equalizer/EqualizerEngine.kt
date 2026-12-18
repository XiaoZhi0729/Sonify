// Adapted from MeiloX 2.0.1 (GPL-3.0); Sonify adds smoothing, linked protection and exact bypass.
package yos.music.player.code.equalizer

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/** Pure Kotlin, one instance per playback stream. All mutable state belongs to its audio thread. */
internal class EqualizerEngine {
    private var sampleRate = 44_100
    private var channelCount = 0
    private var configuration: EqualizerConfiguration? = null
    private var sourceConfiguration: EqualizerConfiguration? = null
    private val coefficients = DoubleArray(50)
    private val currentGains = DoubleArray(10)
    private val targetGains = DoubleArray(10)
    private var firstDelays = DoubleArray(0)
    private var secondDelays = DoubleArray(0)
    private var wetFrame = DoubleArray(0)
    private var currentPreamp = 0.0
    private var targetPreamp = 0.0
    private var multiplier = 1.0
    private var wet = 0.0
    private var targetWet = 0.0
    private var wetStep = 1.0
    private var smoothing = 1.0
    private var framesUntilControl = 0
    private var limiterEnvelope = 0.0
    private var limiterRelease = 0.999

    val isBypassed: Boolean get() = wet == 0.0 && targetWet == 0.0

    fun configure(sampleRate: Int, channelCount: Int, configuration: EqualizerConfiguration) {
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        firstDelays = DoubleArray(10 * channelCount)
        secondDelays = DoubleArray(10 * channelCount)
        wetFrame = DoubleArray(channelCount)
        wetStep = 1.0 / max(1.0, sampleRate * 0.030)
        smoothing = 1.0 - exp(-32.0 / (sampleRate * 0.040))
        limiterRelease = exp(-1.0 / (sampleRate * 0.100))
        this.configuration = null
        sourceConfiguration = null
        updateConfiguration(configuration, immediate = true)
    }

    fun updateConfiguration(next: EqualizerConfiguration, immediate: Boolean = false) {
        if (!immediate && next === sourceConfiguration) return
        sourceConfiguration = next
        val safe = next.sanitized()
        if (!immediate && safe == configuration) return
        configuration = safe
        for (band in 0 until 10) targetGains[band] = safe.gainsDb[band].toDouble()
        targetPreamp = safe.preampDb - EqualizerResponse.compensationDb(safe, sampleRate)
        val hasEffectiveBand = (0 until 10).any {
            EqualizerBands.frequenciesHz[it] < sampleRate * 0.49 && abs(targetGains[it]) >= 0.0001
        }
        targetWet = if (safe.enabled && (abs(safe.preampDb) >= 0.0001 || hasEffectiveBand)) 1.0 else 0.0
        // A newly prepared stream starts with its current settings, not a buffered dry introduction.
        // Re-enabling a bypassed stream starts the configured wet chain under a dry-to-wet fade.
        if (immediate || wet == 0.0) {
            currentGains.indices.forEach { currentGains[it] = targetGains[it] }
            currentPreamp = targetPreamp
            clearHistory()
            updateCoefficients()
            if (immediate) wet = targetWet
        }
        framesUntilControl = 0
    }

    /** Processes one complete interleaved frame without allocating or locking. */
    fun processFrame(frame: DoubleArray) {
        if (isBypassed) return
        if (framesUntilControl == 0) {
            var changed = false
            for (band in 0 until 10) {
                val difference = targetGains[band] - currentGains[band]
                if (difference != 0.0) {
                    currentGains[band] = if (abs(difference) < 0.00001) targetGains[band] else currentGains[band] + difference * smoothing
                    changed = true
                }
            }
            val difference = targetPreamp - currentPreamp
            if (difference != 0.0) {
                currentPreamp = if (abs(difference) < 0.00001) targetPreamp else currentPreamp + difference * smoothing
                changed = true
            }
            if (changed) updateCoefficients()
            framesUntilControl = 32
        }
        framesUntilControl--
        wet = when {
            wet < targetWet -> minOf(targetWet, wet + wetStep)
            wet > targetWet -> maxOf(targetWet, wet - wetStep)
            else -> wet
        }
        var peak = 0.0
        for (channel in 0 until channelCount) {
            val input = if (frame[channel].isFinite()) frame[channel] else 0.0
            var sample = input * multiplier
            for (band in 0 until 10) {
                val coefficient = band * 5
                val delay = band * channelCount + channel
                val output = coefficients[coefficient] * sample + firstDelays[delay]
                firstDelays[delay] = coefficients[coefficient + 1] * sample - coefficients[coefficient + 3] * output + secondDelays[delay]
                secondDelays[delay] = coefficients[coefficient + 2] * sample - coefficients[coefficient + 4] * output
                sample = output
            }
            if (!sample.isFinite()) {
                sample = 0.0
                for (band in 0 until 10) {
                    firstDelays[band * channelCount + channel] = 0.0
                    secondDelays[band * channelCount + channel] = 0.0
                }
            }
            wetFrame[channel] = sample
            peak = max(peak, abs(sample))
            frame[channel] = input
        }
        limiterEnvelope = max(peak, limiterEnvelope * limiterRelease)
        val limiterGain = if (limiterEnvelope > 0.98) 0.98 / limiterEnvelope else 1.0
        for (channel in 0 until channelCount) {
            // Limit wet only: the dry endpoint must reproduce the original samples exactly.
            frame[channel] = frame[channel] * (1.0 - wet) + wetFrame[channel] * limiterGain * wet
        }
        if (isBypassed) clearHistory()
    }

    private fun updateCoefficients() {
        for (band in 0 until 10) {
            EqualizerFilters.write(coefficients, band * 5, EqualizerBands.frequenciesHz[band], currentGains[band], sampleRate)
        }
        multiplier = 10.0.pow(currentPreamp / 20.0)
    }

    private fun clearHistory() {
        firstDelays.fill(0.0)
        secondDelays.fill(0.0)
        limiterEnvelope = 0.0
    }
}
