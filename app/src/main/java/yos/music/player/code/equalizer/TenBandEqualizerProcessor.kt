// Adapted from MeiloX 2.0.1 (GPL-3.0), TenBandEqualizer.kt.
package yos.music.player.code.equalizer

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Always remains in the supported PCM pipeline so changing settings never rebuilds AudioTrack. */
@UnstableApi
class TenBandEqualizerProcessor(private val snapshot: () -> EqualizerConfiguration) : BaseAudioProcessor() {
    private val engine = EqualizerEngine()
    private var supported = false
    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private var frameBytes = 0
    private var frame = DoubleArray(0)
    private var partialFrame = ByteBuffer.allocate(0)
    private var partialBytes = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        supported = inputAudioFormat.sampleRate > 0 && inputAudioFormat.channelCount in 1..32 &&
            (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT)
        return inputAudioFormat
    }

    override fun isActive(): Boolean = supported

    override fun onFlush() {
        partialBytes = 0
        if (!supported) return
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount
        frameBytes = channels * if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        frame = DoubleArray(channels)
        partialFrame = ByteBuffer.allocate(frameBytes).order(ByteOrder.nativeOrder())
        engine.configure(inputAudioFormat.sampleRate, channels, snapshot())
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        engine.updateConfiguration(snapshot())
        val completeBytes = (partialBytes + inputBuffer.remaining()) / frameBytes * frameBytes
        val output = replaceOutputBuffer(completeBytes).order(ByteOrder.nativeOrder())
        inputBuffer.order(ByteOrder.nativeOrder())
        if (engine.isBypassed && partialBytes == 0 && inputBuffer.remaining() % frameBytes == 0) {
            output.put(inputBuffer)
            output.flip()
            return
        }
        while (partialBytes > 0 || inputBuffer.remaining() >= frameBytes) {
            val source: ByteBuffer
            if (partialBytes > 0) {
                while (partialBytes < frameBytes && inputBuffer.hasRemaining()) {
                    partialFrame.put(partialBytes++, inputBuffer.get())
                }
                if (partialBytes < frameBytes) break
                partialFrame.position(0)
                partialFrame.limit(frameBytes)
                source = partialFrame
                partialBytes = 0
            } else source = inputBuffer
            if (engine.isBypassed) {
                val limit = source.limit()
                source.limit(source.position() + frameBytes)
                output.put(source)
                source.limit(limit)
            } else {
                for (channel in 0 until channels) {
                    frame[channel] = if (encoding == C.ENCODING_PCM_FLOAT) source.float.toDouble() else source.short / 32768.0
                }
                engine.processFrame(frame)
                for (channel in 0 until channels) {
                    if (encoding == C.ENCODING_PCM_FLOAT) output.putFloat(frame[channel].toFloat())
                    else output.putShort((frame[channel] * 32768.0).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        while (inputBuffer.hasRemaining()) partialFrame.put(partialBytes++, inputBuffer.get())
        output.flip()
    }

    override fun onQueueEndOfStream() {
        // A malformed stream ending mid-frame must not silently lose its final bytes.
        if (partialBytes > 0) {
            val output = replaceOutputBuffer(partialBytes)
            for (index in 0 until partialBytes) output.put(partialFrame.get(index))
            partialBytes = 0
            output.flip()
        }
    }

    override fun onReset() {
        supported = false
        encoding = C.ENCODING_INVALID
        channels = 0
        frameBytes = 0
        frame = DoubleArray(0)
        partialFrame = ByteBuffer.allocate(0)
        partialBytes = 0
    }
}
