package yos.music.player.code.usb

import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.ostrichbat2k.usbdac.writedriven.XorShift32

/**
 * Seam for controller callbacks so [UsbAudioSink] is directly unit-testable in plain JVM tests.
 */
@UnstableApi
internal interface UsbSinkHost {
    val enabled: Boolean
    val adaptiveCompatibility: Boolean
    val state: UsbExclusiveState
    fun deviceReadyToOpen(): Boolean
    fun outputAllowed(): Boolean
    fun open(input: UsbPcmFormat): UsbOutputDriver?
    fun releaseSink(owned: UsbOutputDriver?)
    fun markPlaying()
    fun markPaused()
    fun reportUnsupported(reason: String)
    fun fail(error: Throwable)
}

/**
 * Production Media3 1.4 AudioSink for USB exclusive playback:
 * - Honest monotonic clock driven strictly by USB host-controller completed frames.
 * - Non-destructive [flush] on seek (drains URBs without tearing down or re-enumerating USB).
 * - Safe buffer retry handling compatible with both DecoderAudioRenderer and MediaCodecAudioRenderer.
 * - Strict bit-exact integer path by default; optional Kaiser-Sinc resampler + TPDF dither when enabled.
 */
@UnstableApi
internal class UsbAudioSink(
    private val host: UsbSinkHost = DefaultHost,
) : AudioSink {
    private object DefaultHost : UsbSinkHost {
        override val enabled: Boolean get() = UsbExclusiveController.enabled
        override val adaptiveCompatibility: Boolean get() = UsbExclusiveController.state.value.adaptiveCompatibility
        override val state: UsbExclusiveState get() = UsbExclusiveController.state.value
        override fun deviceReadyToOpen(): Boolean = UsbExclusiveController.deviceReadyToOpen()
        override fun outputAllowed(): Boolean = UsbExclusiveController.outputAllowed()
        override fun open(input: UsbPcmFormat): UsbOutputDriver? = UsbExclusiveController.open(input)
        override fun releaseSink(owned: UsbOutputDriver?) = UsbExclusiveController.releaseSink(owned)
        override fun markPlaying() = UsbExclusiveController.markPlaying()
        override fun markPaused() = UsbExclusiveController.markPaused()
        override fun reportUnsupported(reason: String) = UsbExclusiveController.reportUnsupported(reason)
        override fun fail(error: Throwable) = UsbExclusiveController.fail(error)
    }

    private var listener: AudioSink.Listener? = null
    private var attributes = AudioAttributes.DEFAULT
    private var format: Format? = null
    private var pcm: UsbPcmFormat? = null
    private var sourceIsFloat = false
    private var device: UsbOutputDriver? = null
    private var drainingDevice: UsbOutputDriver? = null
    private var resampler: UsbPcmResampler? = null
    private val ditherRng = XorShift32(0x5EED1234u)

    private var playing = false
    private var endOfStream = false
    private var startTimeUs = AudioSink.CURRENT_POSITION_NOT_SET
    private var lastReportedPositionUs = 0L
    private var discontinuity = false
    private var trimStartBytes = 0
    private var trimEndBytes = 0
    private var tail = ByteArray(0)

    private var staged: ByteBuffer? = null
    private var stagedPtsUs = C.TIME_UNSET
    private var notifiedStart = false
    private var receivedInput = false
    @Volatile private var playerVolume = 1f
    private var lastAppliedGain: Float? = null
    private var pendingFadeInFrames = 0
    private var fadeInTotalFrames = 0

    private companion object {
        private const val START_FADE_IN_MS = 25
        private const val RESUME_FADE_IN_MS = 10
    }

    override fun setListener(listener: AudioSink.Listener) { this.listener = listener }

    override fun supportsFormat(format: Format): Boolean =
        getFormatSupport(format) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY

    override fun getFormatSupport(format: Format): Int {
        if (format.sampleMimeType != MimeTypes.AUDIO_RAW) return AudioSink.SINK_FORMAT_UNSUPPORTED
        val validChannels = format.channelCount in 1..2 || format.channelCount == Format.NO_VALUE
        if (!validChannels) return AudioSink.SINK_FORMAT_UNSUPPORTED
        val supportedEncodings = if (host.adaptiveCompatibility) {
            intArrayOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT)
        } else {
            intArrayOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT)
        }
        return if (format.pcmEncoding in supportedEncodings) {
            AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        } else {
            AudioSink.SINK_FORMAT_UNSUPPORTED
        }
    }

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        if (!supportsFormat(inputFormat) || inputFormat.sampleRate <= 0 || inputFormat.channelCount !in 1..2 ||
            (outputChannels != null && !outputChannels.contentEquals(IntArray(inputFormat.channelCount) { it }))) {
            host.reportUnsupported("Unsupported decoded PCM: ${inputFormat.sampleRate}/${inputFormat.channelCount}/${inputFormat.pcmEncoding}")
            throw AudioSink.ConfigurationException("USB exclusive requires supported PCM mono or stereo", inputFormat)
        }
        val old = device
        val bytes = when (inputFormat.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> throw AudioSink.ConfigurationException("Unsupported PCM encoding", inputFormat)
        }
        val isFloat = inputFormat.pcmEncoding == C.ENCODING_PCM_FLOAT
        val nextPcm = UsbPcmFormat(inputFormat.sampleRate, inputFormat.channelCount, bytes * 8, bytes)

        // Reuse the open USB driver when switching to a track with identical PCM format (gapless!)
        val sameFormat = old != null && !old.closed &&
            old.pcm.sampleRate == nextPcm.sampleRate &&
            old.pcm.channels == nextPcm.channels &&
            old.pcm.validBits == nextPcm.validBits &&
            old.pcm.containerBytes == nextPcm.containerBytes
        if (!sameFormat) {
            if (old != null && old.pending && playing) {
                old.signalEnd()
                drainingDevice = old
                device = null
            } else {
                releaseDevice()
            }
            resampler = null
        }

        format = inputFormat
        pcm = nextPcm
        sourceIsFloat = isFloat
        trimStartBytes = inputFormat.encoderDelay.coerceAtLeast(0) * inputFormat.channelCount * bytes
        trimEndBytes = inputFormat.encoderPadding.coerceAtLeast(0) * inputFormat.channelCount * bytes
        tail = ByteArray(0)
        staged = null
        stagedPtsUs = C.TIME_UNSET
        startTimeUs = AudioSink.CURRENT_POSITION_NOT_SET
        lastReportedPositionUs = 0L
        endOfStream = false
        discontinuity = false
        notifiedStart = false
        receivedInput = false
        lastAppliedGain = null
        tryOpen()
    }

    private fun tryOpen(): UsbOutputDriver? {
        if (!host.enabled || !host.deviceReadyToOpen()) return null
        val previous = drainingDevice
        if (previous != null) {
            if (previous.pending && !previous.closed) return null
            host.releaseSink(previous)
            drainingDevice = null
        }
        val active = device
        if (active != null && !active.closed) {
            ensureResampler(active)
            return active
        }
        return try {
            host.open(pcm ?: return null)?.also { opened ->
                device = opened
                ensureResampler(opened)
                armFadeIn(pcm?.sampleRate ?: opened.targetSampleRate, START_FADE_IN_MS)
                if (playing && host.outputAllowed()) opened.play()
            }
        } catch (error: Exception) {
            host.fail(error)
            null
        }
    }

    private fun armFadeIn(sampleRate: Int, durationMs: Int) {
        val frames = ((sampleRate.toLong() * durationMs) / 1000L).toInt().coerceAtLeast(1)
        pendingFadeInFrames = frames
        fadeInTotalFrames = frames
    }

    private fun ensureResampler(output: UsbOutputDriver) {
        val input = pcm ?: return
        if (output.targetSampleRate != input.sampleRate) {
            val current = resampler
            if (current == null || current.inputRate != input.sampleRate ||
                current.outputRate != output.targetSampleRate || current.channels != input.channels) {
                resampler = UsbPcmResampler(input.sampleRate, output.targetSampleRate, input.channels)
            }
        } else {
            resampler = null
        }
    }

    override fun play() {
        val wasPaused = !playing
        playing = true
        if (wasPaused && device != null && pendingFadeInFrames <= 0) {
            armFadeIn(pcm?.sampleRate ?: device!!.targetSampleRate, RESUME_FADE_IN_MS)
        }
        if (host.outputAllowed()) {
            device?.play()
            host.markPlaying()
        }
    }

    override fun pause() {
        playing = false
        device?.pause()
        drainingDevice?.pause()
        host.markPaused()
    }

    override fun handleDiscontinuity() {
        discontinuity = true
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!host.enabled || !host.outputAllowed()) return false
        val output = tryOpen() ?: return false
        val input = pcm ?: return false
        if (output.closed) return false
        if (playing) output.play()

        // Anchor playback clock on the frame index where this buffer enters the USB stream
        if (startTimeUs == AudioSink.CURRENT_POSITION_NOT_SET || discontinuity) {
            val anchorUs = output.acceptedFrames * 1_000_000L / output.targetSampleRate
            startTimeUs = presentationTimeUs.coerceAtLeast(0L) - anchorUs
            lastReportedPositionUs = presentationTimeUs.coerceAtLeast(0L)
            discontinuity = false
            listener?.onPositionDiscontinuity()
        }

        // 1. Drain any previously staged buffer first (works even if MediaCodec wraps ByteBuffer anew on retry!)
        val existing = staged
        if (existing != null) {
            output.write(existing)
            maybeNotifyPositionAdvancing(output)
            if (existing.hasRemaining()) return false
            staged = null
            if (stagedPtsUs == presentationTimeUs) {
                stagedPtsUs = C.TIME_UNSET
                if (buffer.hasRemaining()) buffer.position(buffer.limit())
                return true
            }
            stagedPtsUs = C.TIME_UNSET
        }

        // 2. Consume incoming PCM buffer
        receivedInput = true
        val skip = minOf(trimStartBytes, buffer.remaining())
        buffer.position(buffer.position() + skip)
        trimStartBytes -= skip

        val combined = ByteArray(tail.size + buffer.remaining())
        tail.copyInto(combined)
        buffer.get(combined, tail.size, buffer.remaining())
        val retained = minOf(trimEndBytes, combined.size)
        val mediaSize = combined.size - retained
        tail = combined.copyOfRange(mediaSize, combined.size)

        if (mediaSize <= 0) return true

        val currentState = host.state
        val targetGain = UsbVolumePolicy.pcmGain(
            path = currentState.volumeControlPath,
            effectiveVolume = currentState.effectiveVolume,
            playerVolume = playerVolume,
            hardwareResidualGain = output.softwareResidualGain,
            targetAttenDbOverride = currentState.volumeAttenuationDb,
        )
        val inputFrameBytes = input.channels * input.containerBytes
        val bufferFrames = if (inputFrameBytes > 0) mediaSize / inputFrameBytes else 0
        val startGain: Float
        val endGain: Float
        if (pendingFadeInFrames > 0 && bufferFrames > 0) {
            val total = fadeInTotalFrames.coerceAtLeast(1).toFloat()
            val progressBefore = (1f - pendingFadeInFrames / total).coerceIn(0f, 1f)
            pendingFadeInFrames = (pendingFadeInFrames - bufferFrames).coerceAtLeast(0)
            val progressAfter = (1f - pendingFadeInFrames / total).coerceIn(0f, 1f)
            startGain = targetGain * progressBefore
            endGain = targetGain * progressAfter
        } else {
            startGain = lastAppliedGain ?: targetGain
            endGain = targetGain
        }
        val packed = packMediaBytes(
            media = combined,
            mediaSize = mediaSize,
            input = input,
            output = output,
            startGain = startGain,
            targetGain = endGain,
        )
        lastAppliedGain = endGain

        if (!packed.hasRemaining()) return true

        staged = packed
        stagedPtsUs = presentationTimeUs
        output.write(packed)
        maybeNotifyPositionAdvancing(output)
        if (packed.hasRemaining()) return false
        staged = null
        stagedPtsUs = C.TIME_UNSET
        return true
    }

    private fun packMediaBytes(
        media: ByteArray,
        mediaSize: Int,
        input: UsbPcmFormat,
        output: UsbOutputDriver,
        startGain: Float,
        targetGain: Float,
    ): ByteBuffer {
        val activeResampler = resampler
        if (sourceIsFloat || activeResampler != null) {
            val floatSamples = if (sourceIsFloat) {
                val sampleCount = mediaSize / 4
                val floats = FloatArray(sampleCount)
                ByteBuffer.wrap(media, 0, mediaSize).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
                floats
            } else {
                UsbPcmPacking.decodeIntegerToFloat(
                    ByteBuffer.wrap(media, 0, mediaSize), input.containerBytes, input.validBits, input.channels,
                )
            }
            val processed = if (activeResampler != null) {
                activeResampler.process(floatSamples, floatSamples.size / input.channels)
            } else {
                floatSamples
            }
            return UsbPcmPacking.packFloat(
                samples = processed,
                sampleCount = processed.size,
                targetBits = output.target.bitResolution,
                subslotBytes = output.target.subslotSize,
                gain = targetGain,
                startGain = startGain,
                channels = input.channels,
                targetChannels = output.targetChannels,
                dither = true,
                rng = ditherRng,
            )
        }

        // Strict bit-exact integer path (or adaptive bit-reduction / mono->stereo without resampling)
        return UsbPcmPacking.pack(
            source = ByteBuffer.wrap(media, 0, mediaSize),
            sourceBytes = input.containerBytes,
            targetBits = output.target.bitResolution,
            subslotBytes = output.target.subslotSize,
            sourceBits = input.validBits,
            gain = targetGain,
            startGain = startGain,
            channels = input.channels,
            targetChannels = output.targetChannels,
            allowBitReduction = output.ditherRequired || host.adaptiveCompatibility,
            dither = output.ditherRequired,
            rng = ditherRng,
        )
    }

    private fun maybeNotifyPositionAdvancing(output: UsbOutputDriver) {
        if (!notifiedStart && output.completedFrames > 0 && playing) {
            notifiedStart = true
            host.markPlaying()
            listener?.onPositionAdvancing(System.currentTimeMillis())
        }
    }

    override fun playToEndOfStream() {
        // Encoder padding held in tail is intentionally discarded; all real staged media must drain.
        endOfStream = true
        tail = ByteArray(0)
        device?.signalEnd()
    }

    override fun isEnded(): Boolean = endOfStream && !hasPendingData()

    override fun hasPendingData(): Boolean =
        staged?.hasRemaining() == true || device?.pending == true || drainingDevice?.pending == true

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val current = device ?: return AudioSink.CURRENT_POSITION_NOT_SET
        if (startTimeUs == AudioSink.CURRENT_POSITION_NOT_SET) return AudioSink.CURRENT_POSITION_NOT_SET
        maybeNotifyPositionAdvancing(current)
        val rawUs = (startTimeUs + current.completedFrames * 1_000_000L / current.targetSampleRate).coerceAtLeast(0L)
        if (rawUs > lastReportedPositionUs) lastReportedPositionUs = rawUs
        return lastReportedPositionUs
    }

    override fun flush() {
        // Non-destructive flush: drain URBs and reset positions WITHOUT tearing down the USB device!
        val current = device
        if (current != null && !current.closed) {
            current.flush()
        } else {
            releaseDevice()
        }
        val draining = drainingDevice
        if (draining != null) {
            drainingDevice = null
            if (draining !== current) host.releaseSink(draining)
        }
        resampler?.reset()
        staged = null
        stagedPtsUs = C.TIME_UNSET
        tail = ByteArray(0)
        startTimeUs = AudioSink.CURRENT_POSITION_NOT_SET
        lastReportedPositionUs = 0L
        endOfStream = false
        notifiedStart = false
        lastAppliedGain = null
        // Seeking is a discontinuity, not another decoder priming delay.
        if (receivedInput) trimStartBytes = 0
    }

    private fun releaseDevice() {
        val old = device
        device = null
        if (old != null) host.releaseSink(old)
        val previous = drainingDevice
        drainingDevice = null
        if (previous != null && previous !== old) host.releaseSink(previous)
    }

    override fun reset() {
        releaseDevice()
        resampler?.reset()
        resampler = null
        staged = null
        stagedPtsUs = C.TIME_UNSET
        tail = ByteArray(0)
        startTimeUs = AudioSink.CURRENT_POSITION_NOT_SET
        lastReportedPositionUs = 0L
        endOfStream = false
        notifiedStart = false
        lastAppliedGain = null
        format = null
        pcm = null
        sourceIsFloat = false
        playing = false
    }

    override fun release() { reset() }
    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) { /* Pure PCM always remains at 1x. */ }
    override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT
    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {}
    override fun getSkipSilenceEnabled(): Boolean = false
    override fun setAudioAttributes(audioAttributes: AudioAttributes) { attributes = audioAttributes }
    override fun getAudioAttributes(): AudioAttributes = attributes
    override fun setAudioSessionId(audioSessionId: Int) {}
    override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) {}
    override fun enableTunnelingV21() { throw UnsupportedOperationException("USB exclusive does not support tunneling") }
    override fun disableTunneling() {}
    override fun setVolume(volume: Float) {
        playerVolume = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 1f
    }
}
