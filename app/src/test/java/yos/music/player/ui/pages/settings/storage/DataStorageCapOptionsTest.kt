package yos.music.player.ui.pages.settings.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.objects.AppStorage

/**
 * 「数据与缓存」页音频/图片缓存上限滑块刻度、无限制哨兵与旧值兼容回归测试。
 */
class DataStorageCapOptionsTest {

    @Test
    fun audioCapPresetsCoverLowHighAndUnlimited() {
        assertEquals(
            listOf(256, 512, 1024, 2048, 5120, 10240, 20480, 51200, AppStorage.CACHE_CAP_UNLIMITED_MB),
            AUDIO_CAP_VALUES
        )
        assertEquals(
            listOf("256 MB", "512 MB", "1 GB", "2 GB", "5 GB", "10 GB", "20 GB", "50 GB", "无限制"),
            AUDIO_CAP_VALUES.map { formatCapStop(it, "无限制") }
        )
    }

    @Test
    fun imageCapPresetsCoverLowHighAndUnlimited() {
        assertEquals(
            listOf(256, 512, 1024, 2048, 5120, 10240, AppStorage.CACHE_CAP_UNLIMITED_MB),
            IMAGE_CAP_VALUES
        )
        assertEquals(
            listOf("256 MB", "512 MB", "1 GB", "2 GB", "5 GB", "10 GB", "无限制"),
            IMAGE_CAP_VALUES.map { formatCapStop(it, "无限制") }
        )
    }

    @Test
    fun capStopIndexRoundTripsEveryPreset() {
        AUDIO_CAP_VALUES.forEachIndexed { index, mb ->
            assertEquals(index, capStopIndex(AUDIO_CAP_VALUES, mb))
        }
        IMAGE_CAP_VALUES.forEachIndexed { index, mb ->
            assertEquals(index, capStopIndex(IMAGE_CAP_VALUES, mb))
        }
    }

    @Test
    fun legacySmallAndUnlimitedValuesMapSafely() {
        // 历史极小正值（128 MB）应落到最低有限档 256 MB，绝不能误落到 0（无限制）
        assertEquals(0, capStopIndex(AUDIO_CAP_VALUES, 128))
        assertEquals(0, capStopIndex(IMAGE_CAP_VALUES, 128))
        assertEquals(256, AppStorage.effectiveAudioCapMb(128))
        assertEquals(256, AppStorage.effectiveImageCapMb(128))
        assertEquals(256, AppStorage.effectiveAudioCapMb(256))
        assertEquals(512, AppStorage.effectiveAudioCapMb(512))

        // <= 0 统一视为无限制
        assertTrue(AppStorage.isUnlimitedCapMb(0))
        assertTrue(AppStorage.isUnlimitedCapMb(-1))
        assertFalse(AppStorage.isUnlimitedCapMb(256))
        assertEquals(AUDIO_CAP_VALUES.lastIndex, capStopIndex(AUDIO_CAP_VALUES, 0))
        assertEquals(AUDIO_CAP_VALUES.lastIndex, capStopIndex(AUDIO_CAP_VALUES, -10))
        assertEquals(IMAGE_CAP_VALUES.lastIndex, capStopIndex(IMAGE_CAP_VALUES, 0))
        assertEquals(0L, AppStorage.audioCapBytes(0))
        assertEquals(0L, AppStorage.imageCapBytes(0))
        assertEquals(Long.MAX_VALUE / 2, AppStorage.imageDiskCacheMaxBytes(0))
    }

    @Test
    fun highCapTiersConvertToBytesWithoutIntOverflow() {
        assertEquals(10L * 1024 * 1024 * 1024, AppStorage.imageCapBytes(10240))
        assertEquals(10L * 1024 * 1024 * 1024, AppStorage.imageDiskCacheMaxBytes(10240))
        assertEquals(20L * 1024 * 1024 * 1024, AppStorage.audioCapBytes(20480))
        assertEquals(50L * 1024 * 1024 * 1024, AppStorage.audioCapBytes(51200))
    }

    @Test
    fun formatBytesMatchesBinaryCapLabelsExactly() {
        assertEquals("0 B", AppStorage.formatBytes(0L))
        assertEquals("512 B", AppStorage.formatBytes(512L))
        assertEquals("1.5 KB", AppStorage.formatBytes(1536L))
        assertEquals("12.5 MB", AppStorage.formatBytes((12.5 * 1024 * 1024).toLong()))
        assertEquals("256 MB", AppStorage.formatBytes(AppStorage.audioCapBytes(256)))
        assertEquals("512 MB", AppStorage.formatBytes(AppStorage.audioCapBytes(512)))
        assertEquals("1 GB", AppStorage.formatBytes(AppStorage.audioCapBytes(1024)))
        assertEquals("2 GB", AppStorage.formatBytes(AppStorage.audioCapBytes(2048)))
        assertEquals("5 GB", AppStorage.formatBytes(AppStorage.audioCapBytes(5120)))
        assertEquals("10 GB", AppStorage.formatBytes(AppStorage.audioCapBytes(10240)))
        assertEquals("20 GB", AppStorage.formatBytes(AppStorage.audioCapBytes(20480)))
        assertEquals("50 GB", AppStorage.formatBytes(AppStorage.audioCapBytes(51200)))
        // 边界进位：1023.96 MB 不应显示为 1024 MB，应进位为 1 GB
        assertEquals("1 GB", AppStorage.formatBytes(1024L * 1024 * 1024 - 1))
    }
}
