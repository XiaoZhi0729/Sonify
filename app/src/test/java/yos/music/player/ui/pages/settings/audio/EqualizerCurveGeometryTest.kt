package yos.music.player.ui.pages.settings.audio

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.code.equalizer.EqualizerBands
import yos.music.player.code.equalizer.EqualizerConfiguration
import yos.music.player.code.equalizer.EqualizerResponse

class EqualizerCurveGeometryTest {
    @Test
    fun bandFractionsIncreaseWithFrequencyInsidePlotBounds() {
        var previous = -1f
        EqualizerBands.frequenciesHz.forEach { frequency ->
            val fraction = EqualizerCurveGeometry.frequencyFraction(frequency)
            assertTrue("$frequency Hz should be inside the plot", fraction in 0f..1f)
            assertTrue("$frequency Hz should be ordered after the previous band", fraction > previous)
            previous = fraction
        }
    }

    @Test
    fun logFrequencyRoundTripsThroughFraction() {
        listOf(20.0, 31.25, 125.0, 1_000.0, 16_000.0, 20_000.0).forEach { frequency ->
            val fraction = EqualizerCurveGeometry.frequencyFraction(frequency)
            val restored = EqualizerCurveGeometry.frequencyAtFraction(fraction)
            assertEquals(frequency, restored, frequency * 1e-4)
        }
        assertEquals(0f, EqualizerCurveGeometry.frequencyFraction(1.0), 0f)
        assertEquals(1f, EqualizerCurveGeometry.frequencyFraction(40_000.0), 0f)
    }

    @Test
    fun nearestBandFollowsLogarithmicPositions() {
        for (index in EqualizerBands.frequenciesHz.indices) {
            val own = EqualizerCurveGeometry.bandFraction(index)
            assertEquals(index, EqualizerCurveGeometry.bandIndexAtFraction(own))
        }
        val betweenLow = (EqualizerCurveGeometry.bandFraction(0) + EqualizerCurveGeometry.bandFraction(1)) / 2f
        assertEquals(0, EqualizerCurveGeometry.bandIndexAtFraction(betweenLow - 0.01f))
        assertEquals(1, EqualizerCurveGeometry.bandIndexAtFraction(betweenLow + 0.01f))
        assertEquals(0, EqualizerCurveGeometry.bandIndexAtFraction(-1f))
        assertEquals(9, EqualizerCurveGeometry.bandIndexAtFraction(2f))
    }

    @Test
    fun displayGainRoundTripsThroughCanvasFraction() {
        listOf(-12f, -6f, 0f, 6f, 12f).forEach { gain ->
            val fraction = EqualizerCurveGeometry.gainToYFraction(gain)
            assertEquals(gain, EqualizerCurveGeometry.yFractionToGain(fraction), 1e-4f)
        }
        assertEquals(0.5f, EqualizerCurveGeometry.gainToYFraction(0f), 0f)
        assertEquals(0f, EqualizerCurveGeometry.gainToYFraction(30f), 0f)
        assertEquals(1f, EqualizerCurveGeometry.gainToYFraction(-30f), 0f)
    }

    @Test
    fun dragKeepsGrabOffsetAndQuantizesToTenths() {
        val pixelsPerDb = 10f
        assertEquals(3.0f, EqualizerCurveGeometry.draggedGain(0f, -30f, pixelsPerDb), 0f)
        assertEquals(-1.5f, EqualizerCurveGeometry.draggedGain(0f, 15f, pixelsPerDb), 0f)
        assertEquals(-0.3f, EqualizerCurveGeometry.draggedGain(0f, 2.6f, pixelsPerDb), 0f)
        assertEquals(12f, EqualizerCurveGeometry.draggedGain(10f, -1_000f, pixelsPerDb), 0f)
        assertEquals(-12f, EqualizerCurveGeometry.draggedGain(-10f, 1_000f, pixelsPerDb), 0f)
        assertEquals(0f, EqualizerCurveGeometry.draggedGain(Float.NaN, 100f, pixelsPerDb), 0f)
        assertEquals(4.2f, EqualizerCurveGeometry.draggedGain(4.2f, 100f, 0f), 0f)
    }

    @Test
    fun plottedCurveIsFlatWithoutBandsAndIgnoresPreamp() {
        val flat = EqualizerConfiguration(preampDb = -9f, gainsDb = List(10) { 0f })
        val curve = EqualizerResponse.bandResponseCurve(flat, sampleRate = 48_000, sampleCount = 129)
        assertEquals(129, curve.size)
        assertTrue(curve.all { abs(it) < 1e-4f })
    }

    @Test
    fun plottedCurveShowsBandBoostWithoutCompensationOrPreampOffset() {
        val gains = MutableList(10) { 0f }.apply { this[5] = 6f }
        val base = EqualizerConfiguration(preampDb = 0f, gainsDb = gains)
        val shifted = base.copy(preampDb = -6f)
        val baseCurve = EqualizerResponse.bandResponseCurve(base, sampleRate = 48_000, sampleCount = 129)
        val shiftedCurve = EqualizerResponse.bandResponseCurve(shifted, sampleRate = 48_000, sampleCount = 129)

        baseCurve.indices.forEach { index ->
            assertEquals(baseCurve[index], shiftedCurve[index], 1e-4f)
        }
        val atOneKilohertz = baseCurve.indices.minBy { index ->
            val fraction = index.toFloat() / baseCurve.lastIndex
            abs(EqualizerCurveGeometry.frequencyAtFraction(fraction) - 1_000.0)
        }
        assertTrue("1 kHz should rise above 0 dB", baseCurve[atOneKilohertz] > 3f)
        val atThirtyOneHertz = baseCurve.indices.minBy { index ->
            val fraction = index.toFloat() / baseCurve.lastIndex
            abs(EqualizerCurveGeometry.frequencyAtFraction(fraction) - 31.25)
        }
        assertTrue("distant bass should stay near 0 dB", abs(baseCurve[atThirtyOneHertz]) < 0.5f)
    }
}