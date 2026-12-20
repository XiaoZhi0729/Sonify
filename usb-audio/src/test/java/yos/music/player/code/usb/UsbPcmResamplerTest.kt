package yos.music.player.code.usb

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbPcmResamplerTest {
    @Test
    fun resamples44100To48000WithAccurateFrameCountAndCleanSineTone() {
        val inRate = 44100
        val outRate = 48000
        val channels = 2
        val freq = 1000.0
        val totalInFrames = 4410 // 100 ms
        val resampler = UsbPcmResampler(inRate, outRate, channels)

        // Feed in realistic chunks to test seamless cross-boundary filter history
        val chunkSize = 512
        val output = mutableListOf<Float>()
        var frameIdx = 0
        while (frameIdx < totalInFrames) {
            val n = minOf(chunkSize, totalInFrames - frameIdx)
            val chunk = FloatArray(n * channels)
            for (i in 0 until n) {
                val t = (frameIdx + i).toDouble() / inRate
                val s = (0.8 * sin(2.0 * PI * freq * t)).toFloat()
                chunk[i * 2] = s
                chunk[i * 2 + 1] = -s
            }
            val res = resampler.process(chunk, n)
            for (v in res) output.add(v)
            frameIdx += n
        }

        val outFrames = output.size / channels
        assertEquals(4800.0, outFrames.toDouble(), 2.0)

        // Measure 1 kHz tone fidelity over an exact integer number of cycles (90 * 48 = 4320 frames)
        // in the steady-state middle region using point-by-point least-squares sine residual.
        val start = 240
        val count = 90 * 48 // exact 90 cycles of 1 kHz at 48 kHz (zero spectral leakage)
        val end = start + count
        var sinSum = 0.0
        var cosSum = 0.0
        for (i in start until end) {
            val sample = output[i * 2].toDouble()
            val angle = 2.0 * PI * freq * i / outRate
            sinSum += sample * sin(angle)
            cosSum += sample * cos(angle)
            // Right channel must remain exact mirror of left
            assertEquals(-output[i * 2], output[i * 2 + 1], 1e-5f)
        }
        val aSin = 2.0 * sinSum / count
        val bCos = 2.0 * cosSum / count
        val amp = sqrt(aSin * aSin + bCos * bCos)
        assertEquals(0.8, amp, 0.005)

        var signalEnergy = 0.0
        var noiseEnergy = 0.0
        for (i in start until end) {
            val sample = output[i * 2].toDouble()
            val angle = 2.0 * PI * freq * i / outRate
            val fitted = aSin * sin(angle) + bCos * cos(angle)
            val err = sample - fitted
            signalEnergy += fitted * fitted
            noiseEnergy += err * err
        }
        val snrDb = 10.0 * kotlin.math.log10(signalEnergy / noiseEnergy.coerceAtLeast(1e-18))
        assertTrue("Expected SNR > 80 dB, got $snrDb dB", snrDb > 80.0)
    }

    @Test
    fun resetClearsHistoryCleanly() {
        val resampler = UsbPcmResampler(44100, 48000, 1)
        val ones = FloatArray(256) { 0.5f }
        resampler.process(ones, 256)
        resampler.reset()
        val zeros = FloatArray(256) { 0f }
        val out = resampler.process(zeros, 256)
        assertTrue(out.all { abs(it) < 1e-6f })
    }
}
