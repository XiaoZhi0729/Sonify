package yos.music.player.ui.pages.settings.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import yos.music.player.code.equalizer.EqualizerBands

/** Pure coordinate math for the interactive ten-band curve, kept free of Compose for JVM tests. */
internal object EqualizerCurveGeometry {
    const val MIN_FREQUENCY_HZ = 20.0
    const val MAX_FREQUENCY_HZ = 20_000.0
    const val MIN_DISPLAY_DB = -18f
    const val MAX_DISPLAY_DB = 18f
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f
    const val HIT_RADIUS_DP = 26f

    private val frequencySpan = log10(MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ)

    fun frequencyFraction(frequencyHz: Double): Float {
        if (!frequencyHz.isFinite()) return 0f
        val clamped = frequencyHz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
        return (log10(clamped / MIN_FREQUENCY_HZ) / frequencySpan).toFloat().coerceIn(0f, 1f)
    }

    fun bandFraction(index: Int): Float =
        frequencyFraction(EqualizerBands.frequenciesHz[index.coerceIn(0, EqualizerBands.frequenciesHz.lastIndex)])

    fun bandIndexAtFraction(fraction: Float): Int {
        val target = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
        return EqualizerBands.frequenciesHz.indices.minBy { index -> abs(bandFraction(index) - target) }
    }

    /** Canvas fraction: 0 is the top edge (+18 dB), 1 is the bottom edge (-18 dB). */
    fun gainToYFraction(gainDb: Float, minDb: Float = MIN_DISPLAY_DB, maxDb: Float = MAX_DISPLAY_DB): Float {
        if (maxDb <= minDb) return 0.5f
        val safeGain = if (gainDb.isFinite()) gainDb else 0f
        return ((maxDb - safeGain) / (maxDb - minDb)).coerceIn(0f, 1f)
    }

    fun yFractionToGain(yFraction: Float, minDb: Float = MIN_DISPLAY_DB, maxDb: Float = MAX_DISPLAY_DB): Float {
        if (maxDb <= minDb) return minDb
        val safeFraction = if (yFraction.isFinite()) yFraction.coerceIn(0f, 1f) else 0.5f
        return maxDb - safeFraction * (maxDb - minDb)
    }

    /**
     * Keeps the grab offset: [dragDistancePx] is measured from the pointer-down
     * position, so the node moves by the same delta instead of jumping under the finger.
     */
    fun draggedGain(startGainDb: Float, dragDistancePx: Float, pixelsPerDb: Float): Float {
        if (!startGainDb.isFinite()) return 0f
        if (!dragDistancePx.isFinite() || !pixelsPerDb.isFinite() || pixelsPerDb <= 0f) {
            return quantizeGain(startGainDb)
        }
        return quantizeGain(startGainDb - dragDistancePx / pixelsPerDb)
    }

    fun quantizeGain(gainDb: Float): Float {
        if (!gainDb.isFinite()) return 0f
        val clamped = gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        return (round(clamped * 10f) / 10f).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
    }

    fun frequencyAtFraction(fraction: Float): Double {
        val safe = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
        return MIN_FREQUENCY_HZ * (MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ).pow(safe.toDouble())
    }
}