package yos.music.player.code.utils.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVolumePolicyTest {

    @Test
    fun sanitizeSliderVolume_clampsAndGuardsNonFinite() {
        assertEquals(0f, AppVolumePolicy.sanitizeSliderVolume(-0.5f), 1e-6f)
        assertEquals(0.42f, AppVolumePolicy.sanitizeSliderVolume(0.42f), 1e-6f)
        assertEquals(1f, AppVolumePolicy.sanitizeSliderVolume(1.5f), 1e-6f)
        assertEquals(1f, AppVolumePolicy.sanitizeSliderVolume(Float.NaN), 1e-6f)
        assertEquals(0f, AppVolumePolicy.sanitizeSliderVolume(Float.NaN, fallback = 0f), 1e-6f)
        assertEquals(1f, AppVolumePolicy.sanitizeSliderVolume(Float.POSITIVE_INFINITY), 1e-6f)
        assertEquals(0.5f, AppVolumePolicy.sanitizeSliderVolume(Float.NEGATIVE_INFINITY, fallback = 0.5f), 1e-6f)
    }

    @Test
    fun sliderToGain_isMonotonicWithExactEndpoints() {
        assertEquals(0f, AppVolumePolicy.sliderToGain(0f), 1e-6f)
        assertEquals(0.25f, AppVolumePolicy.sliderToGain(0.5f), 1e-6f)
        assertEquals(1f, AppVolumePolicy.sliderToGain(1f), 1e-6f)
        assertEquals(0f, AppVolumePolicy.sliderToGain(Float.NaN), 1e-6f)

        var previous = -1f
        for (i in 0..20) {
            val gain = AppVolumePolicy.sliderToGain(i / 20f)
            assertTrue("gain must be strictly non-decreasing at step $i", gain >= previous)
            previous = gain
        }
    }

    @Test
    fun effectiveMasterGain_returnsUnityWhenFeatureDisabled() {
        assertEquals(1f, AppVolumePolicy.effectiveMasterGain(useAppSoftwareVolume = false, sliderFraction = 0f), 1e-6f)
        assertEquals(1f, AppVolumePolicy.effectiveMasterGain(useAppSoftwareVolume = false, sliderFraction = 0.3f), 1e-6f)
        assertEquals(0.09f, AppVolumePolicy.effectiveMasterGain(useAppSoftwareVolume = true, sliderFraction = 0.3f), 1e-6f)
        assertEquals(0f, AppVolumePolicy.effectiveMasterGain(useAppSoftwareVolume = true, sliderFraction = 0f), 1e-6f)
    }

    @Test
    fun scaleVolume_multipliesEnvelopeAndMasterGainSafely() {
        assertEquals(0f, AppVolumePolicy.scaleVolume(0f, 0.5f), 1e-6f)
        assertEquals(0.125f, AppVolumePolicy.scaleVolume(0.5f, 0.25f), 1e-6f)
        assertEquals(0.25f, AppVolumePolicy.scaleVolume(1f, 0.25f), 1e-6f)
        assertEquals(0f, AppVolumePolicy.scaleVolume(Float.NaN, 0.8f), 1e-6f)
        assertEquals(0.6f, AppVolumePolicy.scaleVolume(0.6f, Float.NaN), 1e-6f)
        assertEquals(1f, AppVolumePolicy.scaleVolume(2f, 2f), 1e-6f)
    }
}
