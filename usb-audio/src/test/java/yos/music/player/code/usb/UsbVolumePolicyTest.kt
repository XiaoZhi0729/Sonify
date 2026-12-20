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
        // Shallow DAC: -30 dB .. 0 dB with 1 dB (256) steps -> safeMinDb = -29 dB (avoids min hard-mute)
        val range = UsbAudioController.VolumeRange(min = -30 * 256, max = 0, res = 256)

        // At 50% (-20.3 dB): inside hardware range -> PCM stays bit-perfect 1.0f
        val mid = UsbVolumePolicy.computeVolumeSplit(UsbVolumeControlPath.HARDWARE, 0.5f, range)
        assertEquals(-20 * 256, mid.hardwareRaw)
        assertEquals(1f, mid.pcmGain, 1e-6f)

        // At 10% (-43.45 dB): hardware stops safely at -29 dB, software trims remaining ~-14.45 dB (~0.189)
        val low = UsbVolumePolicy.computeVolumeSplit(UsbVolumeControlPath.HARDWARE, 0.1f, range)
        assertEquals(-29 * 256, low.hardwareRaw)
        assertEquals(0.189f, low.pcmGain, 0.01f)
    }

    @Test
    fun kt02h20MinRawHardMuteIsAvoidedWhileAudible() {
        // KT02H20: -50.0 dB (-12800) .. 0 dB (0), res = 0.5 dB (128). Exact -12800 hard-mutes!
        val kt02h20 = UsbAudioController.VolumeRange(min = -12800, max = 0, res = 128)
        assertEquals(-12672, kt02h20.safeMinRaw) // -49.5 dB

        // Requesting -50.0 dB or -56.0 dB while still audible (>0%) MUST keep hardware at -12672
        // and use smooth software residual gain rather than tripping -12800 hard-mute!
        val atFloor = UsbVolumePolicy.computeVolumeSplit(
            path = UsbVolumeControlPath.HARDWARE,
            effectiveVolume = 0.2f,
            hardwareRange = kt02h20,
            targetAttenDbOverride = -50.0f,
        )
        assertEquals(-12672, atFloor.hardwareRaw)
        assertFalse(atFloor.hardwareMuted)
        assertEquals(UsbVolumePolicy.gainFromDb(-0.5f), atFloor.pcmGain, 0.01f)

        val deep = UsbVolumePolicy.computeVolumeSplit(
            path = UsbVolumeControlPath.HARDWARE,
            effectiveVolume = 0.05f,
            hardwareRange = kt02h20,
            targetAttenDbOverride = -56.0f,
        )
        assertEquals(-12672, deep.hardwareRaw)
        assertFalse(deep.hardwareMuted)
        assertEquals(UsbVolumePolicy.gainFromDb(-6.5f), deep.pcmGain, 0.01f)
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

    @Test
    fun safeProbeRawNeverWritesZeroDbWhenAttenuatedOrUnknown() {
        val kt02h20 = UsbAudioController.VolumeRange(min = -12800, max = 0, res = 128) // -50..0 dB, 0.5 dB step
        val attenuatedProbe = UsbVolumePolicy.computeSafeProbeRaw(
            initialEffectiveVolume = 0.225f,
            hardwareRange = kt02h20,
            targetAttenDbOverride = -35.0f,
        )
        assertEquals(-35 * 256, attenuatedProbe)
        assertTrue(attenuatedProbe < 0)

        val unknownProbe = UsbVolumePolicy.computeSafeProbeRaw(
            initialEffectiveVolume = null,
            hardwareRange = kt02h20,
        )
        assertEquals(-25 * 256, unknownProbe)
        assertTrue(unknownProbe < 0)
    }

    @Test
    fun resolveSystemAttenuationDbUsesValidOemCurveAndFallsBackCleanly() {
        // Valid negative OEM dB from AudioManager.getStreamVolumeDb is honored directly
        assertEquals(-31.5f, UsbVolumePolicy.resolveSystemAttenuationDb(0.25f, -31.5f), 1e-4f)
        // Bogus 0 dB at 25% volume falls back to AOSP curve
        assertEquals(
            UsbVolumePolicy.perceptualAttenuationDb(0.25f),
            UsbVolumePolicy.resolveSystemAttenuationDb(0.25f, 0f),
            1e-4f,
        )
        // NaN or null falls back to AOSP curve
        assertEquals(
            UsbVolumePolicy.perceptualAttenuationDb(0.5f),
            UsbVolumePolicy.resolveSystemAttenuationDb(0.5f, Float.NaN),
            1e-4f,
        )
        // 0% always mutes, 100% always 0 dB
        assertTrue(UsbVolumePolicy.resolveSystemAttenuationDb(0f, -10f).isInfinite())
        assertEquals(0f, UsbVolumePolicy.resolveSystemAttenuationDb(1f, -5f), 1e-4f)
    }

    @Test
    fun combineAttenuationDbMatchesSystemAtUnitySliderAndScalesProportionally() {
        // At 100% USB volume slider, total attenuation matches system dB 1:1
        assertEquals(-35.0f, UsbVolumePolicy.combineAttenuationDb(-35.0f, 1f), 1e-4f)
        // At 50% USB volume slider, proportional acoustic scaling is -6.02 dB
        assertEquals(-41.02f, UsbVolumePolicy.combineAttenuationDb(-35.0f, 0.5f), 0.1f)
        // At 0% slider, mutes
        assertTrue(UsbVolumePolicy.combineAttenuationDb(-35.0f, 0f).isInfinite())
    }

    @Test
    fun resolveProportionalAttenuationDbInterpolatesOemStepsSmoothly() {
        // Simulate ColorOS 160-step OEM curve around index 36 (-46.5 dB) down to index 1 (-60 dB)
        fun oemStepDb(step: Int): Float = -60f + (step / 160f) * 60f

        // 100% slider at index 36 matches exact OEM dB at step 36
        assertEquals(oemStepDb(36), UsbVolumePolicy.resolveProportionalAttenuationDb(36, 160, 1f, ::oemStepDb), 1e-4f)
        // 91% slider at index 36 -> effIndex = 32.76, only ~1.2 dB quieter (NOT -50 dB cutoff!)
        val at91 = UsbVolumePolicy.resolveProportionalAttenuationDb(36, 160, 0.91f, ::oemStepDb)
        assertEquals(oemStepDb(36) - 1.215f, at91, 0.05f)
        // 50% slider at index 36 -> exact OEM dB at step 18
        assertEquals(oemStepDb(18), UsbVolumePolicy.resolveProportionalAttenuationDb(36, 160, 0.5f, ::oemStepDb), 1e-4f)
        // 1% slider at index 36 -> effIndex = 0.36 (< 1), smoothly fades below step 1 instead of muting
        val at1 = UsbVolumePolicy.resolveProportionalAttenuationDb(36, 160, 0.01f, ::oemStepDb)
        assertTrue(at1.isFinite() && at1 < oemStepDb(1))
        // 0% slider mutes cleanly
        assertTrue(UsbVolumePolicy.resolveProportionalAttenuationDb(36, 160, 0f, ::oemStepDb).isInfinite())
    }

    @Test
    fun computeVolumeSplitHonorsTargetAttenDbOverride() {
        val kt02h20 = UsbAudioController.VolumeRange(min = -12800, max = 0, res = 128)
        val split = UsbVolumePolicy.computeVolumeSplit(
            path = UsbVolumeControlPath.HARDWARE,
            effectiveVolume = 0.225f,
            hardwareRange = kt02h20,
            targetAttenDbOverride = -32.0f,
        )
        assertEquals(-32 * 256, split.hardwareRaw)
        assertEquals(1f, split.pcmGain, 1e-6f)
        assertEquals(-32.0f, split.effectiveDb, 1e-4f)
    }
}
