package yos.music.player.code.usb

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ostrichbat2k.usbdac.protocol.UacStreamFormat
import org.ostrichbat2k.usbdac.protocol.UsbAudioController
import org.ostrichbat2k.usbdac.protocol.UsbAudioSession

class UsbAudioSinkTest {
    private class FakeDriver(
        override val pcm: UsbPcmFormat,
        override val targetSampleRate: Int = pcm.sampleRate,
        override val targetChannels: Int = pcm.channels,
        subslotSize: Int = pcm.containerBytes,
        bitResolution: Int = pcm.validBits,
        override val resamplingActive: Boolean = targetSampleRate != pcm.sampleRate,
        override val ditherRequired: Boolean = bitResolution < pcm.validBits,
        var maxAcceptBytesPerWrite: Int = Int.MAX_VALUE,
    ) : UsbOutputDriver {
        override val session: UsbAudioSession get() = throw UnsupportedOperationException("not needed in sink test")
        override val target = UacStreamFormat(
            alternateSetting = 1,
            bitResolution = bitResolution,
            subslotSize = subslotSize,
            clusterDescriptorId = -1,
            endpointAddress = 0x01,
            maxPacketSize = 512,
        )
        override val volumeChannels: List<Int> = emptyList()
        override val volumeRange: UsbAudioController.VolumeRange? = null
        override val currentVolume: Float? = null
        override val softwareResidualGain: Float = 1f
        override val speed: Int = 3
        override var acceptedFrames: Long = 0L
        override var completedFrames: Long = 0L
        override val pending: Boolean get() = completedFrames < acceptedFrames
        override var closed: Boolean = false
        override var paused: Boolean = true
        override val bufferedBytes: Int get() = 0

        var flushCount = 0
        var stopCount = 0
        var playCount = 0
        var pauseCount = 0
        val writtenBytes = mutableListOf<Byte>()
        private val frameBytes = targetChannels * subslotSize

        override fun write(buffer: ByteBuffer): Int {
            val avail = minOf(buffer.remaining(), maxAcceptBytesPerWrite) / frameBytes * frameBytes
            if (avail <= 0) return 0
            val chunk = ByteArray(avail)
            buffer.get(chunk)
            for (b in chunk) writtenBytes.add(b)
            acceptedFrames += avail / frameBytes
            return avail
        }

        override fun play() { paused = false; playCount++ }
        override fun pause() { paused = true; pauseCount++ }
        override fun flush() {
            flushCount++
            acceptedFrames = 0L
            completedFrames = 0L
            writtenBytes.clear()
        }
        override fun signalEnd() {}
        override fun stop(releaseToSystem: Boolean): Boolean { closed = true; stopCount++; return true }
        override fun setVolume(effectiveLevel: Float, targetAttenuationDb: Float?): Boolean = false
        override fun diagnosticSummary(): String = "fake"
    }

    private class FakeHost(
        val driverFactory: (UsbPcmFormat) -> FakeDriver,
    ) : UsbSinkHost {
        override var enabled: Boolean = true
        override var adaptiveCompatibility: Boolean = false
        override var state: UsbExclusiveState = UsbExclusiveState(
            enabled = true,
            status = UsbExclusiveStatus.READY,
            volumeControlPath = UsbVolumeControlPath.SOFTWARE,
            effectiveVolume = 1f,
        )
        var openedDriver: FakeDriver? = null
        var releaseSinkCalls = 0

        override fun deviceReadyToOpen(): Boolean = true
        override fun outputAllowed(): Boolean = true
        override fun open(input: UsbPcmFormat): UsbOutputDriver {
            return driverFactory(input).also { openedDriver = it }
        }
        override fun releaseSink(owned: UsbOutputDriver?) {
            releaseSinkCalls++
            owned?.stop(false)
        }
        override fun markPlaying() {}
        override fun markPaused() {}
        override fun reportUnsupported(reason: String) {}
        override fun fail(error: Throwable) { throw error }
    }

    private fun pcm16Stereo(sampleRate: Int): Format = Format.Builder()
        .setSampleMimeType(MimeTypes.AUDIO_RAW)
        .setPcmEncoding(C.ENCODING_PCM_16BIT)
        .setSampleRate(sampleRate)
        .setChannelCount(2)
        .build()

    @Test
    fun positionDoesNotAdvanceWhenUsbHasNotCompletedAnyUrbs() {
        val host = FakeHost { input -> FakeDriver(input) }
        val sink = UsbAudioSink(host)
        sink.configure(pcm16Stereo(48000), 0, null)
        sink.play()

        // Feed 1 second of audio (48000 frames * 4 bytes), but USB completes 0 frames (e.g. stalled DAC)
        val oneSec = ByteBuffer.allocate(48000 * 4)
        assertTrue(sink.handleBuffer(oneSec, /* presentationTimeUs = */ 10_000_000L, 1))
        assertEquals(48000L, host.openedDriver!!.acceptedFrames)
        assertEquals(0L, host.openedDriver!!.completedFrames)

        // Position MUST remain anchored at 10.0s, NOT jump ahead to 11.0s and snap back!
        assertEquals(10_000_000L, sink.getCurrentPositionUs(false))

        // Once USB actually completes 24000 frames (0.5s), position advances to 10.5s
        host.openedDriver!!.completedFrames = 24000L
        assertEquals(10_500_000L, sink.getCurrentPositionUs(false))
    }

    @Test
    fun flushDrainsDriverInPlaceWithoutClosingUsbDevice() {
        val host = FakeHost { input -> FakeDriver(input) }
        val sink = UsbAudioSink(host)
        sink.configure(pcm16Stereo(48000), 0, null)
        sink.play()

        val buf = ByteBuffer.allocate(480 * 4)
        assertTrue(sink.handleBuffer(buf, 5_000_000L, 1))
        val driver = host.openedDriver!!
        driver.completedFrames = 480L

        // Seek triggers flush() -> must call driver.flush() and NOT stop/release the USB device!
        sink.flush()
        assertEquals(1, driver.flushCount)
        assertEquals(0, driver.stopCount)
        assertEquals(0, host.releaseSinkCalls)
        assertFalse(driver.closed)
        assertEquals(AudioSink.CURRENT_POSITION_NOT_SET, sink.getCurrentPositionUs(false))

        // Seek to 30s and continue on the exact same open driver
        val afterSeek = ByteBuffer.allocate(480 * 4)
        assertTrue(sink.handleBuffer(afterSeek, 30_000_000L, 1))
        driver.completedFrames = 480L
        assertEquals(30_010_000L, sink.getCurrentPositionUs(false))
    }

    @Test
    fun backpressureRetrySucceedsEvenWhenRendererPassesNewByteBufferWrapper() {
        val host = FakeHost { input -> FakeDriver(input, maxAcceptBytesPerWrite = 16) }
        val sink = UsbAudioSink(host)
        sink.configure(pcm16Stereo(48000), 0, null)
        sink.play()

        // 40 bytes = 10 stereo 16-bit frames; driver accepts only 16 bytes per call -> needs 3 calls
        val raw = ByteArray(40) { (it + 1).toByte() }
        assertFalse(sink.handleBuffer(ByteBuffer.wrap(raw), 1_000_000L, 1))
        // Simulate MediaCodecAudioRenderer passing a BRAND NEW ByteBuffer instance on retry!
        assertFalse(sink.handleBuffer(ByteBuffer.wrap(raw), 1_000_000L, 1))
        assertTrue(sink.handleBuffer(ByteBuffer.wrap(raw), 1_000_000L, 1))

        assertEquals(40, host.openedDriver!!.writtenBytes.size)
        assertEquals(10L, host.openedDriver!!.acceptedFrames)
    }

    @Test
    fun adaptiveResamplingTracksPositionByOutputSampleRate() {
        val host = FakeHost { input ->
            FakeDriver(
                pcm = input,
                targetSampleRate = 48000,
                targetChannels = 2,
                subslotSize = 3,
                bitResolution = 24,
            )
        }.apply { adaptiveCompatibility = true }

        val sink = UsbAudioSink(host)
        sink.configure(pcm16Stereo(44100), 0, null)
        sink.play()

        val buf = ByteBuffer.allocate(4410 * 4) // 100ms at 44.1 kHz
        assertTrue(sink.handleBuffer(buf, 0L, 1))
        val driver = host.openedDriver!!
        // Output should be ~4800 frames at 48 kHz (each frame 6 bytes for 24-bit stereo)
        assertEquals(4800.0, driver.acceptedFrames.toDouble(), 4.0)
        driver.completedFrames = 4800L
        assertEquals(100_000L, sink.getCurrentPositionUs(false))
    }

    @Test
    fun freshOpenAppliesSoftFadeInThenReturnsToFullScale() {
        val host = FakeHost { input -> FakeDriver(input) }
        val sink = UsbAudioSink(host)
        sink.configure(pcm16Stereo(48000), 0, null)
        sink.play()

        // First buffer (10ms = 480 frames, within 25ms start fade-in): sample 0 should be ramped near 0
        val first = ByteBuffer.allocate(480 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        repeat(480 * 2) { first.putShort(20000) }
        first.flip()
        assertTrue(sink.handleBuffer(first, 0L, 1))
        val driver = host.openedDriver!!
        val firstSample = (driver.writtenBytes[0].toInt() and 0xFF) or (driver.writtenBytes[1].toInt() shl 8)
        assertEquals(0, firstSample.toShort().toInt())

        // Feed another 30ms (1440 frames) to finish fade-in, then a steady-state buffer should be bit-exact 20000
        val second = ByteBuffer.allocate(1440 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        repeat(1440 * 2) { second.putShort(20000) }
        second.flip()
        assertTrue(sink.handleBuffer(second, 10_000L, 1))

        driver.writtenBytes.clear()
        val steady = ByteBuffer.allocate(240 * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        repeat(240 * 2) { steady.putShort(20000) }
        steady.flip()
        assertTrue(sink.handleBuffer(steady, 40_000L, 1))
        val steadySample = (driver.writtenBytes[0].toInt() and 0xFF) or (driver.writtenBytes[1].toInt() shl 8)
        assertEquals(20000, steadySample.toShort().toInt())
    }
}
