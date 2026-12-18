// Adapted from MeiloX 2.0.1 (GPL-3.0); Sonify adds automatic headroom and Double precision.
package yos.music.player.code.equalizer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** The configured curve remains visible while bypassed. Compensation is a positive attenuation. */
object EqualizerResponse {
    fun compensationDb(config: EqualizerConfiguration, sampleRate: Int): Double {
        if (sampleRate <= 0) return 0.0
        val safe = config.sanitized()
        if (safe.isFlat) return 0.0
        val coefficients = coefficients(safe, sampleRate)
        var peakDb = response(coefficients, sampleRate, 0.0) + safe.preampDb
        val upper = sampleRate * 0.49
        val lower = minOf(10.0, upper)
        // The band centres supplement the grid so a peak cannot fall between its nearest bins.
        for (index in 0..256) {
            val frequency = lower * (upper / lower).pow(index / 256.0)
            peakDb = max(peakDb, response(coefficients, sampleRate, frequency) + safe.preampDb)
        }
        for (frequency in EqualizerBands.frequenciesHz) {
            if (frequency < upper) peakDb = max(peakDb, response(coefficients, sampleRate, frequency) + safe.preampDb)
        }
        return if (peakDb > 0.0001) peakDb + 0.5 else 0.0
    }

    fun responseDb(
        config: EqualizerConfiguration,
        sampleRate: Int,
        frequencyHz: Double,
        includeCompensation: Boolean = true,
    ): Double {
        if (sampleRate <= 0 || !frequencyHz.isFinite()) return 0.0
        val safe = config.sanitized()
        val curve = response(coefficients(safe, sampleRate), sampleRate, frequencyHz.coerceIn(0.0, sampleRate * 0.5)) + safe.preampDb
        return curve - if (includeCompensation) compensationDb(safe, sampleRate) else 0.0
    }

    /**
     * Samples the combined ten-band filter response on a log-frequency grid.
     *
     * Preamp and automatic headroom are intentionally excluded: the plot is an
     * editing surface for the band shape, so moving one band must move the drawn
     * curve without a global vertical offset changing underneath the finger.
     */
    fun bandResponseCurve(
        config: EqualizerConfiguration,
        sampleRate: Int,
        sampleCount: Int = 128,
        startHz: Double = 20.0,
        endHz: Double = 20_000.0,
    ): FloatArray {
        if (sampleCount <= 0) return FloatArray(0)
        val result = FloatArray(sampleCount)
        if (sampleRate <= 0 || !startHz.isFinite() || !endHz.isFinite() || startHz <= 0.0 || endHz <= startHz) {
            return result
        }
        val safe = config.sanitized()
        val coefficients = coefficients(safe, sampleRate)
        val ratio = endHz / startHz
        for (index in 0 until sampleCount) {
            val position = if (sampleCount == 1) 0.0 else index.toDouble() / (sampleCount - 1)
            val frequency = startHz * ratio.pow(position)
            val db = response(coefficients, sampleRate, frequency)
            result[index] = db.toFloat()
        }
        return result
    }

    private fun coefficients(config: EqualizerConfiguration, sampleRate: Int): DoubleArray =
        DoubleArray(50).also { result ->
            for (band in 0 until 10) {
                EqualizerFilters.write(result, band * 5, EqualizerBands.frequenciesHz[band], config.gainsDb[band].toDouble(), sampleRate)
            }
        }

    private fun response(coefficients: DoubleArray, sampleRate: Int, frequencyHz: Double): Double {
        val omega = 2.0 * PI * frequencyHz / sampleRate
        val c1 = cos(omega)
        val s1 = sin(omega)
        val c2 = cos(2.0 * omega)
        val s2 = sin(2.0 * omega)
        var db = 0.0
        for (band in 0 until 10) {
            val offset = band * 5
            val realNumerator = coefficients[offset] + coefficients[offset + 1] * c1 + coefficients[offset + 2] * c2
            val imaginaryNumerator = coefficients[offset + 1] * s1 + coefficients[offset + 2] * s2
            val realDenominator = 1.0 + coefficients[offset + 3] * c1 + coefficients[offset + 4] * c2
            val imaginaryDenominator = coefficients[offset + 3] * s1 + coefficients[offset + 4] * s2
            val numerator = realNumerator * realNumerator + imaginaryNumerator * imaginaryNumerator
            val denominator = realDenominator * realDenominator + imaginaryDenominator * imaginaryDenominator
            db += 10.0 * log10((numerator / denominator.coerceAtLeast(1e-30)).coerceAtLeast(1e-30))
        }
        return if (db.isFinite()) db else 0.0
    }
}

internal object EqualizerFilters {
    fun write(destination: DoubleArray, offset: Int, frequency: Double, gainDb: Double, sampleRate: Int) {
        if (frequency >= sampleRate * 0.49 || abs(gainDb) < 0.0001 || sampleRate <= 0) {
            destination[offset] = 1.0
            for (index in 1..4) destination[offset + index] = 0.0
            return
        }
        val amplitude = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * frequency / sampleRate
        val alpha = sin(omega) / (2.0 * 1.4)
        val cosine = cos(omega)
        val a0 = 1.0 + alpha / amplitude
        destination[offset] = (1.0 + alpha * amplitude) / a0
        destination[offset + 1] = -2.0 * cosine / a0
        destination[offset + 2] = (1.0 - alpha * amplitude) / a0
        destination[offset + 3] = -2.0 * cosine / a0
        destination[offset + 4] = (1.0 - alpha / amplitude) / a0
    }
}
