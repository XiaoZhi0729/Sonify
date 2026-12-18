package yos.music.player.code.usb

import org.junit.Assert.assertEquals
import org.junit.Test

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
    fun hardwarePathKeepsPcmAtUnityAndSoftwarePathUsesEffectiveGain() {
        assertEquals(1f, UsbVolumePolicy.pcmGain(UsbVolumeControlPath.HARDWARE, 0.2f, 0.4f), 1e-6f)
        assertEquals(0f, UsbVolumePolicy.pcmGain(UsbVolumeControlPath.HARDWARE, 0f, 1f), 1e-6f)
        assertEquals(0.2f, UsbVolumePolicy.pcmGain(UsbVolumeControlPath.SOFTWARE, 0.2f, 1f), 1e-6f)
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
            effectiveVolume = 0.36f,
            hardwareVolumeAvailable = true,
            writeHardwareVolume = { false },
        )

        assertEquals(UsbVolumeControlPath.SOFTWARE, initial.path)
        assertEquals(null, initial.hardwareVolume)
        assertEquals(0.36f, UsbVolumePolicy.pcmGain(initial.path, 0.36f, 1f), 1e-6f)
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
    fun missingControlPathLeavesPlayerGainUnchangedWhileStreamIsOpening() {
        assertEquals(0.4f, UsbVolumePolicy.pcmGain(null, 0.2f, 0.4f), 1e-6f)
    }
}
