package yos.music.player.code.usb

import java.nio.ByteBuffer
import kotlin.math.roundToLong

/** Integer-only, little-endian PCM transport packing. USB valid bits are left aligned in a subslot. */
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
    ): ByteBuffer {
        require(sourceBits in listOf(16, 24) && sourceBytes in 2..4)
        require(targetBits >= sourceBits && targetBits <= subslotBytes * 8)
        require(channels in 1..2 && source.remaining() % (sourceBytes * channels) == 0)
        val safeGain = if (gain.isFinite()) gain.coerceIn(0f, 1f) else 1f
        val safeStartGain = if (startGain.isFinite()) startGain.coerceIn(0f, 1f) else safeGain
        val frameCount = source.remaining() / (sourceBytes * channels)
        val out = ByteBuffer.allocate(source.remaining() / sourceBytes * subslotBytes)
        val shift = subslotBytes * 8 - sourceBits
        for (frame in 0 until frameCount) {
            val progress = if (frameCount <= 1) 1f else frame.toFloat() / (frameCount - 1)
            val frameGain = safeStartGain + (safeGain - safeStartGain) * progress
            repeat(channels) {
                var value = 0
                repeat(sourceBytes) { byte -> value = value or ((source.get().toInt() and 255) shl (byte * 8)) }
                // Source integer PCM is right aligned for native 16/24-bit containers.
                val sourceSample = (value shl (32 - sourceBits)) shr (32 - sourceBits)
                val signed = if (frameGain == 1f) sourceSample else {
                    (sourceSample.toDouble() * frameGain).toLongRoundedAndClamped(sourceBits)
                }
                val packed = signed.toLong() shl shift
                repeat(subslotBytes) { byte -> out.put((packed shr (byte * 8)).toByte()) }
            }
        }
        out.flip()
        return out
    }

    private fun Double.toLongRoundedAndClamped(bits: Int): Long {
        val minimum = -(1L shl (bits - 1))
        val maximum = (1L shl (bits - 1)) - 1
        return roundToLong().coerceIn(minimum, maximum)
    }
}
