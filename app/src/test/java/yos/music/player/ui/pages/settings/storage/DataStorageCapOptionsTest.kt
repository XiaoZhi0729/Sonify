package yos.music.player.ui.pages.settings.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import yos.music.player.data.objects.AppStorage

/**
 * 「数据与缓存」页音频/图片缓存上限档位与旧值兼容回归测试。
 */
class DataStorageCapOptionsTest {

    @Test
    fun audioCapPresetsMatchExpectedTiers() {
        assertEquals(listOf("1 GB", "2 GB", "5 GB", "10 GB"), AUDIO_CAP_LABELS)
        assertEquals(listOf(1024, 2048, 5120, 10240), AUDIO_CAP_VALUES)
        assertFalse(AUDIO_CAP_LABELS.contains("256 MB"))
        assertFalse(AUDIO_CAP_LABELS.contains("512 MB"))
    }

    @Test
    fun imageCapPresetsMatchExpectedTiers() {
        assertEquals(listOf("512 MB", "1 GB", "2 GB", "5 GB"), IMAGE_CAP_LABELS)
        assertEquals(listOf(512, 1024, 2048, 5120), IMAGE_CAP_VALUES)
        assertFalse(IMAGE_CAP_LABELS.contains("128 MB"))
        assertFalse(IMAGE_CAP_LABELS.contains("256 MB"))
    }

    @Test
    fun capLabelRoundTripsEveryPreset() {
        AUDIO_CAP_VALUES.forEachIndexed { index, mb ->
            assertEquals(AUDIO_CAP_LABELS[index], capLabel(AUDIO_CAP_LABELS, AUDIO_CAP_VALUES, mb))
        }
        IMAGE_CAP_VALUES.forEachIndexed { index, mb ->
            assertEquals(IMAGE_CAP_LABELS[index], capLabel(IMAGE_CAP_LABELS, IMAGE_CAP_VALUES, mb))
        }
    }

    @Test
    fun legacyRemovedPresetsFallBackToLowestTierConsistently() {
        // 老用户曾选过的旧小档位：UI 回显与底层有效下限均对齐到新最低档
        assertEquals("1 GB", capLabel(AUDIO_CAP_LABELS, AUDIO_CAP_VALUES, 256))
        assertEquals("1 GB", capLabel(AUDIO_CAP_LABELS, AUDIO_CAP_VALUES, 512))
        assertEquals(1024, AppStorage.effectiveAudioCapMb(256))
        assertEquals(1024, AppStorage.effectiveAudioCapMb(512))

        assertEquals("512 MB", capLabel(IMAGE_CAP_LABELS, IMAGE_CAP_VALUES, 128))
        assertEquals("512 MB", capLabel(IMAGE_CAP_LABELS, IMAGE_CAP_VALUES, 256))
        assertEquals(512, AppStorage.effectiveImageCapMb(128))
        assertEquals(512, AppStorage.effectiveImageCapMb(256))
    }

    @Test
    fun highCapTiersConvertToBytesWithoutIntOverflow() {
        val fiveGbBytes = AppStorage.effectiveImageCapMb(5120).toLong() * 1024 * 1024
        val tenGbBytes = AppStorage.effectiveAudioCapMb(10240).toLong() * 1024 * 1024
        assertEquals(5L * 1024 * 1024 * 1024, fiveGbBytes)
        assertEquals(10L * 1024 * 1024 * 1024, tenGbBytes)
    }
}
