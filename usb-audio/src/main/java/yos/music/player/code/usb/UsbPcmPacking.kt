package yos.music.player.code.usb

import java.nio.ByteBuffer
import kotlin.math.roundToLong
import org.ostrichbat2k.usbdac.writedriven.XorShift32

/**
 * Little-endian PCM transport packing. USB valid bits are left-aligned in a subslot.
 *
 * - Default strict mode: integer-only, zero quantization, bit-exact expansion into wider subslots.
 * - Optional adaptive mode: supports mono->stereo duplication, 24->16bit TPDF dither reduction,
 *   and normalized float32 packing (from resampler or float sources).
 */
internal object UsbPcmPacking {
    fun pack(
        source: ByteBuffer,
        sourceBytes: Int,
        targetBits: Int,
        subslotBytes: Int,
        sourceBits: Int = sourceBytes * 8,
        gain: Float = 1f,
        startGain: Float = gain,
        channels: Int = 1,
        targetChannels: Int = channels,
        allowBitReduction: Boolean = false,
        dither: Boolean = false,
        rng: XorShift32? = null,
    ): ByteBuffer {
        require(sourceBits in listOf(16, 24, 32) && sourceBytes in 2..4)
        require(targetBits in listOf(16, 24, 32) && subslotBytes in 2..4 && targetBits <= subslotBytes * 8)
        if (!allowBitReduction) require(targetBits >= sourceBits)
        require(channels in 1..2 && targetChannels in channels..2)
        require(source.remaining() % (sourceBytes * channels) == 0)

        val safeGain = if (gain.isFinite()) gain.coerceIn(0f, 1f) else 1f
        val safeStartGain = if (startGain.isFinite()) startGain.coerceIn(0f, 1f) else safeGain
        val frameCount = source.remaining() / (sourceBytes * channels)
        val out = ByteBuffer.allocate(frameCount * targetChannels * subslotBytes)

        val reducing = targetBits < sourceBits
        val useDither = reducing && dither && rng != null
        val shiftDown = if (reducing) sourceBits - targetBits else 0
        val targetShift = subslotBytes * 8 - if (reducing) targetBits else sourceBits
        val lsb = if (reducing) (1L shl shiftDown) else 1L

        for (frame in 0 until frameCount) {
            val progress = if (frameCount <= 1) 1f else frame.toFloat() / (frameCount - 1)
            val frameGain = safeStartGain + (safeGain - safeStartGain) * progress
            var monoPacked = 0L
            for (ch in 0 until channels) {
                var value = 0
                repeat(sourceBytes) { byte -> value = value or ((source.get().toInt() and 255) shl (byte * 8)) }
                // Source integer PCM is right-aligned for native 16/24/32-bit containers.
                val sourceSample: Long = if (sourceBits == 32) {
                    value.toLong()
                } else {
                    ((value shl (32 - sourceBits)) shr (32 - sourceBits)).toLong()
                }
                val packed: Long = if (!reducing) {
                    val signed = if (frameGain == 1f) sourceSample else {
                        (sourceSample.toDouble() * frameGain).toLongRoundedAndClamped(sourceBits)
                    }
                    signed shl targetShift
                } else {
                    var scaled = sourceSample.toDouble() * frameGain
                    if (useDither) {
                        val noise = (rng!!.nextUniform() - rng.nextUniform()) * lsb.toDouble()
                        scaled += noise
                    }
                    val quantized = (scaled / lsb.toDouble()).toLongRoundedAndClamped(targetBits)
                    quantized shl targetShift
                }
                if (ch == 0) monoPacked = packed
                repeat(subslotBytes) { byte -> out.put((packed shr (byte * 8)).toByte()) }
            }
            if (channels == 1 && targetChannels == 2) {
                repeat(subslotBytes) { byte -> out.put((monoPacked shr (byte * 8)).toByte()) }
            }
        }
        out.flip()
        return out
    }

    /**
     * Converts normalized interleaved float32 samples (`[-1, 1]`) directly into USB subslot-aligned
     * integer PCM with per-frame gain ramp and optional TPDF dither.
     */
    fun packFloat(
        samples: FloatArray,
        sampleCount: Int,
        targetBits: Int,
        subslotBytes: Int,
        gain: Float = 1f,
        startGain: Float = gain,
        channels: Int = 2,
        targetChannels: Int = channels,
        dither: Boolean = true,
        rng: XorShift32? = null,
    ): ByteBuffer {
        require(targetBits in listOf(16, 24, 32) && subslotBytes in 2..4 && targetBits <= subslotBytes * 8)
        require(channels in 1..2 && targetChannels in channels..2)
        require(sampleCount % channels == 0 && sampleCount <= samples.size)

        val safeGain = if (gain.isFinite()) gain.coerceIn(0f, 1f) else 1f
        val safeStartGain = if (startGain.isFinite()) startGain.coerceIn(0f, 1f) else safeGain
        val frameCount = sampleCount / channels
        val out = ByteBuffer.allocate(frameCount * targetChannels * subslotBytes)
        val scale = (1L shl (targetBits - 1)).toDouble()
        val shift = subslotBytes * 8 - targetBits
        val useDither = dither && rng != null && targetBits < 32

        for (frame in 0 until frameCount) {
            val progress = if (frameCount <= 1) 1f else frame.toFloat() / (frameCount - 1)
            val frameGain = safeStartGain + (safeGain - safeStartGain) * progress
            var monoPacked = 0L
            for (ch in 0 until channels) {
                val raw = samples[frame * channels + ch].let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                var scaled = raw.toDouble() * frameGain * scale
                if (useDither) {
                    scaled += (rng!!.nextUniform() - rng.nextUniform())
                }
                val quantized = scaled.toLongRoundedAndClamped(targetBits)
                val packed = quantized shl shift
                if (ch == 0) monoPacked = packed
                repeat(subslotBytes) { byte -> out.put((packed shr (byte * 8)).toByte()) }
            }
            if (channels == 1 && targetChannels == 2) {
                repeat(subslotBytes) { byte -> out.put((monoPacked shr (byte * 8)).toByte()) }
            }
        }
        out.flip()
        return out
    }

    /** Decodes integer little-endian PCM bytes into interleaved normalized float32 (`[-1, 1]`) for resampling. */
    fun decodeIntegerToFloat(source: ByteBuffer, sourceBytes: Int, sourceBits: Int, channels: Int): FloatArray {
        require(sourceBytes in 2..4 && sourceBits in listOf(16, 24, 32) && channels in 1..2)
        val sampleCount = source.remaining() / sourceBytes
        val out = FloatArray(sampleCount)
        val invScale = 1.0 / (1L shl (sourceBits - 1)).toDouble()
        for (i in 0 until sampleCount) {
            var value = 0
            repeat(sourceBytes) { byte -> value = value or ((source.get().toInt() and 255) shl (byte * 8)) }
            val signed: Long = if (sourceBits == 32) {
                value.toLong()
            } else {
                ((value shl (32 - sourceBits)) shr (32 - sourceBits)).toLong()
            }
            out[i] = (signed.toDouble() * invScale).toFloat().coerceIn(-1f, 1f)
        }
        return out
    }

    private fun Double.toLongRoundedAndClamped(bits: Int): Long {
        val minimum = -(1L shl (bits - 1))
        val maximum = (1L shl (bits - 1)) - 1
        return roundToLong().coerceIn(minimum, maximum)
    }
}
