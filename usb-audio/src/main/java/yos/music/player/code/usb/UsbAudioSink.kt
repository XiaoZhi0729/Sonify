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

/** Media3 1.4 sink with integer PCM transport, bounded backpressure and no system-output fallback. */
@UnstableApi
internal class UsbAudioSink : AudioSink {
    private var listener: AudioSink.Listener? = null
    private var attributes = AudioAttributes.DEFAULT
    private var format: Format? = null
    private var pcm: UsbPcmFormat? = null
    private var device: UsbDeviceDriver? = null
    private var drainingDevice: UsbDeviceDriver? = null
    private var playing = false
    private var endOfStream = false
    private var startTimeUs = AudioSink.CURRENT_POSITION_NOT_SET
    private var discontinuity = false
    private var trimStartBytes = 0
    private var trimEndBytes = 0
    private var tail = ByteArray(0)
    private var staged: ByteBuffer? = null
    private var stagedSource: ByteBuffer? = null
    private var notifiedStart = false
    private var receivedInput = false
    @Volatile private var playerVolume = 1f
    private var lastAppliedGain: Float? = null

    override fun setListener(listener: AudioSink.Listener) { this.listener = listener }
    override fun supportsFormat(format: Format): Boolean = getFormatSupport(format) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
    override fun getFormatSupport(format: Format): Int = if (format.sampleMimeType == MimeTypes.AUDIO_RAW &&
        format.pcmEncoding in intArrayOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT) &&
        (format.channelCount in 1..2 || format.channelCount == Format.NO_VALUE)) AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY else AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        if (!supportsFormat(inputFormat) || inputFormat.sampleRate <= 0 || inputFormat.channelCount !in 1..2 ||
            (outputChannels != null && !outputChannels.contentEquals(IntArray(inputFormat.channelCount) { it }))) {
            UsbExclusiveController.reportUnsupported("Unsupported decoded PCM: ${inputFormat.sampleRate}/${inputFormat.channelCount}/${inputFormat.pcmEncoding}")
            throw AudioSink.ConfigurationException("USB exclusive requires native PCM16/24 mono or stereo", inputFormat)
        }
        val old = device
        if (old != null && old.pending && playing) {
            old.signalEnd()
            drainingDevice = old
            device = null
        } else releaseDevice()
        format = inputFormat
        val bytes = if (inputFormat.pcmEncoding == C.ENCODING_PCM_16BIT) 2 else 3
        pcm = UsbPcmFormat(inputFormat.sampleRate, inputFormat.channelCount, bytes * 8, bytes)
        trimStartBytes = inputFormat.encoderDelay.coerceAtLeast(0) * inputFormat.channelCount * bytes
        trimEndBytes = inputFormat.encoderPadding.coerceAtLeast(0) * inputFormat.channelCount * bytes
        tail = ByteArray(0)
        staged = null
        stagedSource = null
        startTimeUs = AudioSink.CURRENT_POSITION_NOT_SET
        endOfStream = false
        discontinuity = false
        notifiedStart = false
        receivedInput = false
        lastAppliedGain = null
        tryOpen()
    }
    private fun tryOpen(): UsbDeviceDriver? {
        if (!UsbExclusiveController.enabled || !UsbExclusiveController.deviceReadyToOpen()) return null
        val previous = drainingDevice
        if (previous != null) {
            if (previous.pending && !previous.closed) return null
            UsbExclusiveController.releaseSink(previous)
            drainingDevice = null
        }
        if (device?.closed == false) return device
        return try {
            UsbExclusiveController.open(pcm ?: return null)?.also { opened -> device = opened; if (playing && UsbExclusiveController.outputAllowed()) opened.play() }
        } catch (error: Exception) {
            UsbExclusiveController.fail(error)
            null
        }
    }
    override fun play() {
        playing = true
        if (UsbExclusiveController.outputAllowed()) {
            device?.play()
            UsbExclusiveController.markPlaying()
        }
    }
    override fun pause() {
        playing = false
        device?.paused = true
        drainingDevice?.paused = true
        UsbExclusiveController.markPaused()
    }
    override fun handleDiscontinuity() { discontinuity = true }
    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!UsbExclusiveController.enabled || !UsbExclusiveController.outputAllowed()) return false
        val output = tryOpen() ?: return false
        val input = pcm ?: return false
        if (output.closed) return false
        if (playing) output.play()
        if (startTimeUs == AudioSink.CURRENT_POSITION_NOT_SET || discontinuity) {
            startTimeUs = presentationTimeUs.coerceAtLeast(0) - output.completedFrames * 1_000_000L / input.sampleRate
            discontinuity = false
            listener?.onPositionDiscontinuity()
        }
        if (stagedSource !== buffer) {
            receivedInput = true
            check(staged == null) { "Media3 must retry the same partially consumed audio buffer" }
            val skip = minOf(trimStartBytes, buffer.remaining())
            buffer.position(buffer.position() + skip)
            trimStartBytes -= skip
            val combined = ByteArray(tail.size + buffer.remaining())
            tail.copyInto(combined)
            buffer.get(combined, tail.size, buffer.remaining())
            val retained = minOf(trimEndBytes, combined.size)
            val mediaSize = combined.size - retained
            tail = combined.copyOfRange(mediaSize, combined.size)
            val currentVolume = UsbExclusiveController.state.value
            val targetGain = UsbVolumePolicy.pcmGain(
                currentVolume.volumeControlPath,
                currentVolume.effectiveVolume,
                playerVolume,
            )
            staged = UsbPcmPacking.pack(ByteBuffer.wrap(combined, 0, mediaSize), input.containerBytes,
                output.target.bitResolution, output.target.subslotSize, input.validBits,
                gain = targetGain,
                startGain = lastAppliedGain ?: targetGain,
                channels = input.channels)
            lastAppliedGain = targetGain
            stagedSource = buffer
        }
        val pending = staged ?: return true
        output.write(pending)
        if (!notifiedStart && output.acceptedFrames > 0 && playing) {
            notifiedStart = true
            UsbExclusiveController.markPlaying()
            listener?.onPositionAdvancing(System.currentTimeMillis())
        }
        if (pending.hasRemaining()) return false
        staged = null
        stagedSource = null
        return true
    }
    override fun playToEndOfStream() {
        // Encoder padding held in tail is intentionally discarded; all real staged media must drain.
        endOfStream = true
        tail = ByteArray(0)
        device?.signalEnd()
    }
    override fun isEnded(): Boolean = endOfStream && !hasPendingData()
    override fun hasPendingData(): Boolean = staged?.hasRemaining() == true || device?.pending == true || drainingDevice?.pending == true
    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val current = device ?: return AudioSink.CURRENT_POSITION_NOT_SET
        val input = pcm ?: return AudioSink.CURRENT_POSITION_NOT_SET
        if (startTimeUs == AudioSink.CURRENT_POSITION_NOT_SET) return startTimeUs
        return (startTimeUs + current.completedFrames * 1_000_000L / input.sampleRate).coerceAtLeast(0)
    }
    override fun flush() {
        releaseDevice()
        staged = null; stagedSource = null; tail = ByteArray(0)
        startTimeUs = AudioSink.CURRENT_POSITION_NOT_SET
        endOfStream = false
        notifiedStart = false
        // Seeking is a discontinuity, not another decoder priming delay.
        if (receivedInput) trimStartBytes = 0
    }
    private fun releaseDevice() {
        val old = device
        device = null
        if (old != null) UsbExclusiveController.releaseSink(old)
        val previous = drainingDevice
        drainingDevice = null
        if (previous != null && previous !== old) UsbExclusiveController.releaseSink(previous)
    }
    override fun reset() { flush(); format = null; pcm = null; playing = false }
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
