package yos.music.player.code.usb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ostrichbat2k.usbdac.protocol.UsbAudioController

class UsbVolumePolicyTest {
    @Test
    fun systemVolumeRatioUsesUnityWhenMaximumIsUnavailable() {
        assertEquals(1f, UsbVolumePolicy.systemVolumeRatio(0, 0), 1e-6f)
        assertEquals(0f, UsbVolumePolicy.systemVolumeRatio(0, 15), 1e-6f)
        assertEquals(0.5f, UsbVolumePolicy.systemVolumeRatio(8, 16), 1e-6f)
        assertEquals(1f, UsbVolumePolicy.systemVolumeRatio(20, 16), 1e-6f)
    }

    @Test
    fun effectiveVolumeCombinesSystemVolumeAndUsbAttenuation() {
        assertEquals(0.3f, UsbVolumePolicy.effectiveVolume(0.6f, 0.5f), 1e-6f)
    }

    @Test
    fun effectiveVolumeClampsInputsAndTreatsNonFiniteSystemVolumeAsUnity() {
        assertEquals(0f, UsbVolumePolicy.effectiveVolume(Float.NaN, 0f), 1e-6f)
        assertEquals(0.5f, UsbVolumePolicy.effectiveVolume(Float.NaN, 0.5f), 1e-6f)
        assertEquals(1f, UsbVolumePolicy.effectiveVolume(2f, Float.POSITIVE_INFINITY), 1e-6f)
    }

    @Test
    fun perceptualCurveMatchesAospHeadphoneTable() {
        assertEquals(0f, UsbVolumePolicy.perceptualGain(0f), 1e-6f)
        assertEquals(1f, UsbVolumePolicy.perceptualGain(1f), 1e-6f)

        assertEquals(0f, UsbVolumePolicy.perceptualAttenuationDb(1f), 1e-4f)
        assertEquals(-13.0f, UsbVolumePolicy.perceptualAttenuationDb(0.66f), 0.1f)
        assertEquals(-20.27f, UsbVolumePolicy.perceptualAttenuationDb(0.5f), 0.15f)
        assertEquals(-28.0f, UsbVolumePolicy.perceptualAttenuationDb(0.33f), 0.1f)
        // Low quiet listening (7.5%, e.g. ColorOS 12/160 steps) stays gently audible (~-45 dB), not silent -68 dB
        assertEquals(-45.13f, UsbVolumePolicy.perceptualAttenuationDb(0.075f), 0.2f)
        assertEquals(-49.5f, UsbVolumePolicy.perceptualAttenuationDb(0.01f), 0.1f)
        assertTrue(UsbVolumePolicy.perceptualAttenuationDb(0f).isInfinite())
    }

    @Test
    fun hardwareVolumeCapsAtZeroDbAndSnapsToResolutionStep() {
        // DAC advertises -60 dB .. +12 dB with 0.5 dB (128) steps
        val range = UsbAudioController.VolumeRange(min = -60 * 256, max = 12 * 256, res = 128)
        assertEquals(0, range.ceilingRaw)

        // At 100%, must NOT boost to +12 dB!
        val full = UsbVolumePolicy.computeVolumeSplit(UsbVolumeControlPath.HARDWARE, 1f, range)
        assertEquals(0, full.hardwareRaw)
        assertFalse(full.hardwareMuted)
        assertEquals(1f, full.pcmGain, 1e-6f)

        // At 50% (-20.27 dB), snaps cleanly to -20.5 dB (-5248) with PCM bit-perfect at 1.0f
        val half = UsbVolumePolicy.computeVolumeSplit(UsbVolumeControlPath.HARDWARE, 0.5f, range)
        assertEquals((-20.5f * 256).toInt(), half.hardwareRaw)
        assertFalse(half.hardwareMuted)
        assertEquals(1f, half.pcmGain, 1e-6f)

        // At 0%, mutes both hardware and PCM
        val zero = UsbVolumePolicy.computeVolumeSplit(UsbVolumeControlPath.HARDWARE, 0f, range)
        assertTrue(zero.hardwareMuted)
        assertEquals(0f, zero.pcmGain, 1e-6f)
    }

    @Test
    fun shallowHardwareRangeUsesSoftwareResidualTrimOnlyBelowFloor() {
        // Shallow DAC: -30 dB .. 0 dB with 1 dB (256) steps
        val range = UsbAudioController.VolumeRange(min = -30 * 256, max = 0, res = 256)

        // At 50% (-20.3 dB): inside hardware range -> PCM stays bit-perfect 1.0f
        val mid = UsbVolumePolicy.computeVolumeSplit(UsbVolumeControlPath.HARDWARE, 0.5f, range)
        assertEquals(-20 * 256, mid.hardwareRaw)
        assertEquals(1f, mid.pcmGain, 1e-6f)

        // At 10% (-43.45 dB): hardware bottoms out at -30 dB, software trims remaining ~-13.45 dB (~0.212)
        val low = UsbVolumePolicy.computeVolumeSplit(UsbVolumeControlPath.HARDWARE, 0.1f, range)
        assertEquals(-30 * 256, low.hardwareRaw)
        assertEquals(0.212f, low.pcmGain, 0.01f)
    }

    @Test
    fun hardwarePathKeepsPcmAtUnityAndSoftwarePathUsesPerceptualGain() {
        assertEquals(1f, UsbVolumePolicy.pcmGain(UsbVolumeControlPath.HARDWARE, 0.5f, 0.4f), 1e-6f)
        assertEquals(0f, UsbVolumePolicy.pcmGain(UsbVolumeControlPath.HARDWARE, 0f, 1f), 1e-6f)
        assertEquals(UsbVolumePolicy.perceptualGain(0.5f), UsbVolumePolicy.pcmGain(UsbVolumeControlPath.SOFTWARE, 0.5f, 1f), 1e-6f)
    }

    @Test
    fun initialHardwareVolumeIsWrittenBeforeHardwarePathIsSelected() {
        var writtenLevel: Float? = null

        val initial = UsbVolumePolicy.initializeControlPath(
            effectiveVolume = 0.36f,
            hardwareVolumeAvailable = true,
            writeHardwareVolume = { level -> writtenLevel = level; true },
        )

        assertEquals(0.36f, writtenLevel!!, 1e-6f)
        assertEquals(UsbVolumeControlPath.HARDWARE, initial.path)
        assertEquals(0.36f, initial.hardwareVolume!!, 1e-6f)
    }

    @Test
    fun failedInitialHardwareWriteSelectsPcmAttenuationBeforePlayback() {
        val initial = UsbVolumePolicy.initializeControlPath(
            effectiveVolume = 0.5f,
            hardwareVolumeAvailable = true,
            writeHardwareVolume = { false },
        )

        assertEquals(UsbVolumeControlPath.SOFTWARE, initial.path)
        assertEquals(null, initial.hardwareVolume)
        assertEquals(UsbVolumePolicy.perceptualGain(0.5f), UsbVolumePolicy.pcmGain(initial.path, 0.5f, 1f), 1e-6f)
    }

    @Test
    fun fixedVolumeDeviceUsesSoftwareControlWithoutAttemptingHardwareWrite() {
        var attemptedHardwareWrite = false

        val initial = UsbVolumePolicy.initializeControlPath(
            effectiveVolume = 0.4f,
            hardwareVolumeAvailable = false,
            writeHardwareVolume = { attemptedHardwareWrite = true; true },
        )

        assertEquals(UsbVolumeControlPath.SOFTWARE, initial.path)
        assertEquals(null, initial.hardwareVolume)
        assertEquals(false, attemptedHardwareWrite)
    }

    @Test
    fun missingControlPathUsesPerceptualPlayerGainWhileStreamIsOpening() {
        assertEquals(UsbVolumePolicy.perceptualGain(0.5f), UsbVolumePolicy.pcmGain(null, 0.2f, 0.5f), 1e-6f)
    }
}
