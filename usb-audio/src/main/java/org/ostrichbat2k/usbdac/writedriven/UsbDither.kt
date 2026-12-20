package org.ostrichbat2k.usbdac.writedriven

import kotlin.math.floor

/** xorshift32：确定性 32 位 PRNG。原样移植自 md3Music。 */
internal class XorShift32(seed: UInt) {
    private var state: UInt = if (seed == 0u) 0x9E3779B9u else seed
    fun nextUInt(): UInt {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x shr 17)
        x = x xor (x shl 5)
        state = x
        return x
    }
    fun nextUniform(): Double = (nextUInt() shr 8).toDouble() / 16777216.0
}

/** USB 独占降位路径的「音量缩放 + TPDF 抖动 + 量化」。原样移植自 md3Music。 */
internal object UsbDither {
    fun isReducing(inputBitDepth: Int, dacBitDepth: Int): Boolean = inputBitDepth > dacBitDepth
    fun sourceLsb(inputBitDepth: Int, dacBitDepth: Int): Long =
        1L shl (inputBitDepth - dacBitDepth).coerceAtLeast(0)
    fun tpdfOffset(lsb: Long, rng: XorShift32): Double =
        (rng.nextUniform() + rng.nextUniform() - 1.0) * lsb.toDouble()

    fun scaleAndQuantize(
        sample: Long, inputBitDepth: Int, dacBitDepth: Int, volume: Double, dither: Boolean, rng: XorShift32,
    ): Long {
        var y: Double = sample * volume
        val shift = (inputBitDepth - dacBitDepth).coerceAtLeast(0)
        if (dither && shift > 0) {
            val lsb = 1L shl shift
            y += tpdfOffset(lsb, rng) + (lsb / 2.0)
            return clampSigned(floor(y).toLong(), inputBitDepth)
        }
        return clampSigned(y.toLong(), inputBitDepth)
    }

    fun applyVolumeAndDitherInPlace(
        buffer: ByteArray, inputBitDepth: Int, dacBitDepth: Int, volume: Float, dither: Boolean, rng: XorShift32,
    ) {
        val needScale = volume < 0.999f
        if (!needScale && !(dither && isReducing(inputBitDepth, dacBitDepth))) return
        val v = volume.toDouble()
        val bytesPerSample = inputBitDepth / 8
        var i = 0
        while (i + bytesPerSample <= buffer.size) {
            writeSample(buffer, i, inputBitDepth,
                scaleAndQuantize(readSample(buffer, i, inputBitDepth).toLong(),
                    inputBitDepth, dacBitDepth, v, dither, rng))
            i += bytesPerSample
        }
    }

    internal fun readSample(b: ByteArray, o: Int, bits: Int): Int = when (bits) {
        16 -> {
            val u = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
            if (u and 0x8000 != 0) u - 0x10000 else u
        }
        24 -> {
            val u = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
                    ((b[o + 2].toInt() and 0xFF) shl 16)
            if (u and 0x800000 != 0) u - 0x1000000 else u
        }
        else -> (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
                ((b[o + 2].toInt() and 0xFF) shl 16) or (b[o + 3].toInt() shl 24)
    }

    internal fun writeSample(b: ByteArray, o: Int, bits: Int, v: Long) {
        val x = v.toInt()
        b[o] = (x and 0xFF).toByte()
        if (bits >= 16) b[o + 1] = ((x shr 8) and 0xFF).toByte()
        if (bits >= 24) b[o + 2] = ((x shr 16) and 0xFF).toByte()
        if (bits >= 32) b[o + 3] = ((x shr 24) and 0xFF).toByte()
    }

    private fun clampSigned(v: Long, bitDepth: Int): Long {
        val lo = -(1L shl (bitDepth - 1))
        val hi = (1L shl (bitDepth - 1)) - 1
        return v.coerceIn(lo, hi)
    }
}
