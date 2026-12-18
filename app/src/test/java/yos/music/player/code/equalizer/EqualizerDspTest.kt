package yos.music.player.code.equalizer

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin

class EqualizerDspTest {
    private fun buffer(bytes: ByteArray): ByteBuffer =
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); flip() }

    private fun shorts(vararg samples: Short): ByteArray =
        ByteBuffer.allocate(samples.size * 2).order(ByteOrder.nativeOrder()).apply { samples.forEach(::putShort) }.array()

    private fun processor(
        state: AtomicReference<EqualizerConfiguration>,
        sampleRate: Int = 44_100,
        channels: Int = 2,
        encoding: Int = C.ENCODING_PCM_16BIT,
    ): TenBandEqualizerProcessor = TenBandEqualizerProcessor(state::get).also {
        it.configure(AudioFormat(sampleRate, channels, encoding))
        it.flush()
    }

    private fun output(processor: TenBandEqualizerProcessor, bytes: ByteArray): ByteArray {
        processor.queueInput(buffer(bytes))
        val result = processor.getOutput()
        return ByteArray(result.remaining()).also(result::get)
    }

    @Test
    fun `disabled and flat preserve every PCM bit including negative full scale and float payloads`() {
        val values = shorts(Short.MIN_VALUE, Short.MAX_VALUE, -1, 0, 1, -12345)
        for (configuration in listOf(EqualizerConfiguration(), EqualizerConfiguration(enabled = true))) {
            val state = AtomicReference(configuration)
            assertArrayEquals(values, output(processor(state), values))
            // Negative zero and a NaN payload prove bypass is a byte copy, not decode/re-encode.
            val floatBits = ByteBuffer.allocate(16).order(ByteOrder.nativeOrder())
                .putInt(0x80000000.toInt()).putInt(0x7fc01234).putInt(0x3f800000).putInt(0xbf800000.toInt()).array()
            assertArrayEquals(floatBits, output(processor(state, encoding = C.ENCODING_PCM_FLOAT), floatBits))
        }
    }

    @Test
    fun `empty buffer is accepted and unsupported formats cannot prevent playback`() {
        val state = AtomicReference(EqualizerConfiguration())
        val eq = processor(state)
        eq.queueInput(ByteBuffer.allocate(0))
        assertFalse(eq.getOutput().hasRemaining())
        for (format in listOf(AudioFormat(48_000, 2, C.ENCODING_PCM_24BIT), AudioFormat(0, 2, C.ENCODING_PCM_16BIT))) {
            eq.configure(format)
            assertFalse(eq.isActive)
        }
        eq.configure(AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT))
        eq.flush()
        assertTrue(eq.isActive)
    }

    @Test
    fun `configuration sanitization detaches gain lists and handles corrupt values`() {
        val source = MutableList(10) { 24f }.apply { this[1] = Float.NaN; this[2] = Float.NEGATIVE_INFINITY }
        val safe = EqualizerConfiguration(true, Float.POSITIVE_INFINITY, source).sanitized()
        source[0] = -12f
        assertEquals(0f, safe.preampDb)
        assertEquals(12f, safe.gainsDb[0])
        assertEquals(0f, safe.gainsDb[1])
        assertEquals(0f, safe.gainsDb[2])
        assertTrue(EqualizerConfiguration(gainsDb = listOf(1f)).sanitized().isFlat)
        assertEquals(EqualizerPreset.entries.size, EqualizerPreset.entries.map { it.id }.distinct().size)
    }

    @Test
    fun `headroom considers overlapping bands and preserves the true flat endpoint`() {
        val curve = EqualizerConfiguration(true, 0f, List(10) { 6f })
        val compensation = EqualizerResponse.compensationDb(curve, 48_000)
        assertTrue("overlapping six dB filters need more than six dB headroom", compensation > 6.5)
        for (frequency in listOf(20.0, 62.5, 200.0, 1_000.0, 5_000.0, 16_000.0, 20_000.0)) {
            assertTrue(EqualizerResponse.responseDb(curve, 48_000, frequency) <= -0.45)
        }
        assertEquals(0.0, EqualizerResponse.compensationDb(EqualizerConfiguration(enabled = true), 48_000), 0.0)
        assertEquals(0.0, EqualizerResponse.responseDb(EqualizerConfiguration(), 48_000, 1_000.0), 0.0)
        val skippedHighBand = EqualizerConfiguration(true, gainsDb = List(10) { if (it == 9) 12f else 0f })
        assertEquals(0.0, EqualizerResponse.responseDb(skippedHighBand, 16_000, 1_000.0), 0.00001)
    }

    @Test
    fun `measured band response matches the requested cut at common and high sample rates`() {
        for (sampleRate in listOf(44_100, 48_000, 96_000, 192_000)) {
            for (band in listOf(0, 5, 8)) {
                val frequency = EqualizerBands.frequenciesHz[band]
                val configuration = EqualizerConfiguration(true, gainsDb = List(10) { if (it == band) -6f else 0f })
                val engine = EqualizerEngine().apply { configure(sampleRate, 1, configuration) }
                val frame = DoubleArray(1)
                var inputEnergy = 0.0
                var outputEnergy = 0.0
                for (index in 0 until sampleRate) {
                    val sample = 0.1 * sin(2.0 * PI * frequency * index / sampleRate)
                    frame[0] = sample
                    engine.processFrame(frame)
                    if (index >= sampleRate / 2) {
                        inputEnergy += sample * sample
                        outputEnergy += frame[0] * frame[0]
                    }
                }
                val measuredDb = 10.0 * log10(outputEnergy / inputEnergy)
                assertEquals("$sampleRate Hz, band $band", -6.0, measuredDb, 0.07)
            }
        }
    }

    @Test
    fun `linked wet protection retains stereo balance and bounds full wet output`() {
        val engine = EqualizerEngine().apply { configure(48_000, 2, EqualizerConfiguration(true, 6f)) }
        val frame = doubleArrayOf(2.0, 0.25)
        engine.processFrame(frame)
        assertTrue(abs(frame[0]) <= 0.980000001)
        assertEquals(8.0, frame[0] / frame[1], 0.000001)
        repeat(24_000) { index ->
            frame[0] = if (index % 2 == 0) 10.0 else -10.0
            frame[1] = frame[0] * 0.25
            engine.processFrame(frame)
            assertTrue(frame.all { it.isFinite() && abs(it) <= 0.980000001 })
        }
    }

    @Test
    fun `rapid edits preserve the running waveform and disabling finishes in exact bypass`() {
        val initial = EqualizerConfiguration(true, -6f, List(10) { if (it == 0) 6f else 0f })
        val engine = EqualizerEngine().apply { configure(44_100, 1, initial) }
        val control = EqualizerEngine().apply { configure(44_100, 1, initial) }
        val frame = DoubleArray(1)
        val reference = DoubleArray(1)
        for (index in 0 until 44_100) {
            val sample = 0.15 * sin(2.0 * PI * 220.0 * index / 44_100)
            frame[0] = sample
            reference[0] = sample
            engine.processFrame(frame)
            control.processFrame(reference)
        }
        engine.updateConfiguration(EqualizerConfiguration(true, 6f, List(10) { 12f }))
        frame[0] = 0.05
        reference[0] = 0.05
        engine.processFrame(frame)
        control.processFrame(reference)
        assertTrue("first sample must retain the previous filter history", abs(frame[0] - reference[0]) < 0.002)
        repeat(8_000) { index ->
            if (index % 64 == 0) engine.updateConfiguration(EqualizerConfiguration(true, gainsDb = List(10) { if (index % 128 == 0) 12f else -12f }))
            frame[0] = 0.2 * sin(index * 0.05)
            engine.processFrame(frame)
            assertTrue(frame[0].isFinite() && abs(frame[0]) <= 0.981)
        }
        engine.updateConfiguration(EqualizerConfiguration(enabled = false))
        repeat(1_400) { frame[0] = 0.125; engine.processFrame(frame) }
        assertTrue(engine.isBypassed)
        assertEquals(0.125, frame[0], 0.0)
    }

    @Test
    fun `frame count and DSP output are independent of byte buffer chunk boundaries`() {
        val configuration = EqualizerConfiguration(true, gainsDb = EqualizerPreset.Rock.gainsDb)
        val state = AtomicReference(configuration)
        val input = ByteBuffer.allocate(4 * 6_000).order(ByteOrder.nativeOrder()).apply {
            repeat(12_000) { putShort((12_000 * sin(it * 0.018)).toInt().toShort()) }
        }.array()
        val expected = output(processor(state), input)
        val split = processor(state)
        val actual = ByteArrayOutputStream()
        var position = 0
        while (position < input.size) {
            val length = minOf((position % 113) + 1, input.size - position)
            actual.write(output(split, input.copyOfRange(position, position + length)))
            position += length
        }
        assertArrayEquals(expected, actual.toByteArray())
    }

    @Test
    fun `flush applies saved settings immediately and removes old track history`() {
        val state = AtomicReference(EqualizerConfiguration(true, -6f))
        val eq = processor(state)
        val first = output(eq, shorts(10_000, 10_000))
        val sample = ByteBuffer.wrap(first).order(ByteOrder.nativeOrder()).short.toInt()
        assertTrue(sample in 5_010..5_014)
        output(eq, shorts(30_000, -30_000))
        eq.flush()
        assertArrayEquals(first, output(eq, shorts(10_000, 10_000)))
    }

    @Test
    fun `shared configuration does not share channel or player filter history`() {
        val state = AtomicReference(EqualizerConfiguration(true, gainsDb = EqualizerPreset.BassBoost.gainsDb))
        val primary = processor(state)
        val secondary = processor(state)
        val impulse = ShortArray(512 * 2).apply { this[0] = 20_000 }
        val impulseBytes = ByteBuffer.allocate(impulse.size * 2).order(ByteOrder.nativeOrder()).apply { impulse.forEach(::putShort) }.array()
        val wet = ByteBuffer.wrap(output(primary, impulseBytes)).order(ByteOrder.nativeOrder())
        while (wet.hasRemaining()) {
            wet.short
            assertEquals(0, wet.short.toInt())
        }
        val silence = ByteArray(1_024)
        assertArrayEquals(silence, output(secondary, silence))
        state.set(EqualizerConfiguration(true, -3f))
        assertTrue(output(primary, silence).size == silence.size)
        assertTrue(output(secondary, silence).size == silence.size)
    }

    @Test
    fun `two playback threads can follow one atomic configuration without sharing mutable state`() {
        val state = AtomicReference(EqualizerConfiguration(true, gainsDb = EqualizerPreset.Rock.gainsDb))
        val start = CountDownLatch(1)
        val threads = Executors.newFixedThreadPool(2)
        try {
            val results = List(2) { channel ->
                threads.submit<Boolean> {
                    val eq = processor(state, channels = 1, encoding = C.ENCODING_PCM_FLOAT)
                    start.await()
                    repeat(100) { block ->
                        val input = ByteBuffer.allocate(512 * 4).order(ByteOrder.nativeOrder()).apply {
                            repeat(512) { sample -> putFloat((0.15 * sin((sample + block * 512) * (0.04 + channel * 0.02))).toFloat()) }
                        }.array()
                        val rendered = ByteBuffer.wrap(output(eq, input)).order(ByteOrder.nativeOrder())
                        while (rendered.hasRemaining()) {
                            val value = rendered.float
                            if (!value.isFinite() || abs(value) > 0.981f) return@submit false
                        }
                    }
                    true
                }
            }
            start.countDown()
            repeat(100) { index ->
                state.set(EqualizerConfiguration(true, gainsDb = List(10) { if ((it + index) % 2 == 0) 12f else -12f }))
            }
            results.forEach { assertTrue(it.get(10, TimeUnit.SECONDS)) }
        } finally {
            threads.shutdownNow()
        }
    }
}
