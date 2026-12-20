package yos.music.player.code.usb

import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class UsbPcmPackingTest {
    @Test fun pcm24LowestBitsSurviveThreeAndFourByteSubslots() {
        val samples = intArrayOf(-8388608, -8388607, -1, 0, 1, 8388606, 8388607) + IntArray(10000) { Random(73 + it).nextInt(-8388608, 8388608) }
        for (subslot in 3..4) {
            val raw = ByteBuffer.allocate(samples.size * 3)
            samples.forEach { value -> repeat(3) { raw.put((value shr (8 * it)).toByte()) } }
            raw.flip()
            val encoded = UsbPcmPacking.pack(raw, 3, 24, subslot)
            for (expected in samples) {
                var packed = 0
                repeat(subslot) { packed = packed or ((encoded.get().toInt() and 255) shl (8 * it)) }
                assertEquals(expected, if (subslot == 4) packed shr 8 else (packed shl 8) shr 8)
            }
        }
    }
    @Test fun pcm16ExpandsLosslesslyWithoutChangingAmplitude() {
        for (value in -32768..32767) {
            val input = ByteBuffer.wrap(byteArrayOf(value.toByte(), (value shr 8).toByte()))
            val packed = UsbPcmPacking.pack(input, 2, 24, 4)
            assertArrayEquals(byteArrayOf(0, 0, value.toByte(), (value shr 8).toByte()), packed.array())
        }
    }
    @Test fun softwareGainAttenuatesSignedPcm16AndCanMute() {
        val samples = intArrayOf(-32768, -2000, -1, 0, 1, 2000, 32767)
        val input = ByteBuffer.allocate(samples.size * 2)
        samples.forEach { sample -> repeat(2) { input.put((sample shr (8 * it)).toByte()) } }
        input.flip()

        val halfGain = UsbPcmPacking.pack(input.duplicate(), 2, 16, 2, gain = 0.5f)
        assertArrayEquals(
            byteArrayOf(0, -64, 24, -4, 0, 0, 0, 0, 1, 0, -24, 3, 0, 64),
            halfGain.array(),
        )
        val muted = UsbPcmPacking.pack(input.duplicate(), 2, 16, 2, gain = 0f)
        assertArrayEquals(ByteArray(samples.size * 2), muted.array())
    }
    @Test fun softwareGainAttenuatesSignedPcm24AndSanitizesGain() {
        val samples = intArrayOf(-8388608, -3, -1, 0, 1, 3, 8388607)
        val input = ByteBuffer.allocate(samples.size * 3)
        samples.forEach { sample -> repeat(3) { input.put((sample shr (8 * it)).toByte()) } }
        input.flip()

        val attenuated = UsbPcmPacking.pack(input.duplicate(), 3, 24, 3, gain = 0.5f)
        val actual = IntArray(samples.size) {
            val value = (attenuated.get().toInt() and 255) or
                ((attenuated.get().toInt() and 255) shl 8) or
                ((attenuated.get().toInt() and 255) shl 16)
            (value shl 8) shr 8
        }
        assertArrayEquals(intArrayOf(-4194304, -1, 0, 0, 1, 2, 4194304), actual)
        val invalid = UsbPcmPacking.pack(input.duplicate(), 3, 24, 3, gain = Float.NaN)
        assertArrayEquals(UsbPcmPacking.pack(input.duplicate(), 3, 24, 3).array(), invalid.array())
    }
    @Test fun gainRampsPerStereoFrameWithoutChangingChannelBalance() {
        val samples = intArrayOf(10000, -10000, 10000, -10000)
        val input = ByteBuffer.allocate(samples.size * 2)
        samples.forEach { sample -> repeat(2) { input.put((sample shr (8 * it)).toByte()) } }
        input.flip()

        val packed = UsbPcmPacking.pack(
            input, 2, 16, 2, gain = 1f, startGain = 0f, channels = 2,
        )
        assertArrayEquals(byteArrayOf(0, 0, 0, 0, 0x10, 0x27, 0xF0.toByte(), 0xD8.toByte()), packed.array())
    }
    @Test fun refusesPartialPcmFrames() {
        assertThrows(IllegalArgumentException::class.java) {
            UsbPcmPacking.pack(ByteBuffer.wrap(byteArrayOf(1, 0)), 2, 16, 2, channels = 2)
        }
    }
    @Test fun refusesBitDepthReduction() {
        assertThrows(IllegalArgumentException::class.java) { UsbPcmPacking.pack(ByteBuffer.wrap(byteArrayOf(1, 0, 0)), 3, 16, 2) }
    }
    @Test fun refusesPartialSamples() {
        assertThrows(IllegalArgumentException::class.java) { UsbPcmPacking.pack(ByteBuffer.wrap(byteArrayOf(1, 0, 0, 0)), 3, 24, 3) }
    }
    @Test fun adaptiveModeSupportsMonoToStereoAnd24To16Dither() {
        val mono16 = ByteBuffer.wrap(byteArrayOf(0x34, 0x12, 0x00, 0x40))
        val stereo16 = UsbPcmPacking.pack(mono16, 2, 16, 2, channels = 1, targetChannels = 2)
        assertArrayEquals(byteArrayOf(0x34, 0x12, 0x34, 0x12, 0x00, 0x40, 0x00, 0x40), stereo16.array())

        val pcm24 = ByteBuffer.wrap(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0x7F))
        val rng = org.ostrichbat2k.usbdac.writedriven.XorShift32(42u)
        val reduced = UsbPcmPacking.pack(
            pcm24, 3, 16, 2, sourceBits = 24, allowBitReduction = true, dither = true, rng = rng,
        )
        val sample = (reduced.get().toInt() and 0xFF) or (reduced.get().toInt() shl 8)
        assertTrue("Expected near +32767, got $sample", sample in 32765..32767)
    }
}
