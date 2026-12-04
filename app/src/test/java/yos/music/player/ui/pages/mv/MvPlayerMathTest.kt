package yos.music.player.ui.pages.mv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.objects.MvPlayerState
import yos.music.player.data.repositories.KugouMvItem

class MvPlayerMathTest {

    @Test
    fun swipeDismissProjection_commitsOnFastFlickOrPastThreshold_reboundsOtherwise() {
        val h = 2400f
        // 轻微慢拖：不应误关闭
        assertFalse(MvPlayerMath.shouldCommitSwipeDismiss(offsetY = 180f, velocityY = 100f, viewportHeightPx = h))
        // 明显上甩：即使位移已较大也应取消关闭
        assertFalse(MvPlayerMath.shouldCommitSwipeDismiss(offsetY = 700f, velocityY = -600f, viewportHeightPx = h))
        // 快速下甩：小位移也能立即提交关闭
        assertTrue(MvPlayerMath.shouldCommitSwipeDismiss(offsetY = 160f, velocityY = 1400f, viewportHeightPx = h))
        // 缓慢拖过 26% 阈值：提交关闭
        assertTrue(MvPlayerMath.shouldCommitSwipeDismiss(offsetY = 660f, velocityY = 0f, viewportHeightPx = h))
    }

    @Test
    fun swipeDismissVisualCurves_stayWithinAppleBounds() {
        val h = 2000f
        assertEquals(1f, MvPlayerMath.swipeDismissScale(0f, h), 0.001f)
        assertEquals(0.80f, MvPlayerMath.swipeDismissScale(2000f, h), 0.001f)

        assertEquals(1f, MvPlayerMath.swipeDismissScrimAlpha(0f, h), 0.001f)
        assertEquals(0.12f, MvPlayerMath.swipeDismissScrimAlpha(2000f, h), 0.001f)

        assertEquals(0f, MvPlayerMath.swipeDismissCornerDp(0f, h), 0.001f)
        assertEquals(28f, MvPlayerMath.swipeDismissCornerDp(1000f, h), 0.001f)
    }

    @Test
    fun computeVideoMatrixScale_fitAndFillPreserveExactAspectRatio() {
        // 竖屏 1000x2000 播放 16:9 (1920x1080)
        val (fitX, fitY) = MvPlayerMath.computeVideoMatrixScale(
            viewWidth = 1000f,
            viewHeight = 2000f,
            videoWidth = 1920f,
            videoHeight = 1080f,
            fillMode = false
        )
        assertEquals(1f, fitX, 0.001f)
        // 1000 * (1080/1920) = 562.5px -> 562.5 / 2000 = 0.28125
        assertEquals(0.28125f, fitY, 0.001f)

        val (fillX, fillY) = MvPlayerMath.computeVideoMatrixScale(
            viewWidth = 1000f,
            viewHeight = 2000f,
            videoWidth = 1920f,
            videoHeight = 1080f,
            fillMode = true
        )
        assertEquals(1f, fillY, 0.001f)
        assertTrue(fillX > 3.5f)
    }

    @Test
    fun mvPlayerState_queueNavigationAndResetWorkCorrectly() {
        val mv1 = KugouMvItem(1L, "HASH1", "MV 1", "Artist A", 180, null)
        val mv2 = KugouMvItem(2L, "HASH2", "MV 2", "Artist B", 210, null)

        MvPlayerState.open(mv1, listOf(mv1, mv2))
        assertEquals("HASH1", MvPlayerState.activeItem?.mvHash)
        assertFalse(MvPlayerState.hasPrevious)
        assertTrue(MvPlayerState.hasNext)

        assertTrue(MvPlayerState.playNext())
        assertEquals("HASH2", MvPlayerState.activeItem?.mvHash)
        assertTrue(MvPlayerState.hasPrevious)
        assertFalse(MvPlayerState.hasNext)
        assertFalse(MvPlayerState.playNext())

        assertTrue(MvPlayerState.playPrevious())
        assertEquals("HASH1", MvPlayerState.activeItem?.mvHash)

        MvPlayerState.close()
        assertNull(MvPlayerState.activeItem)
        assertFalse(MvPlayerState.hasNext)
        assertFalse(MvPlayerState.hasPrevious)
    }

    @Test
    fun applyRelativeScrubDelta_adjustsProgressByDragDeltaAndClamps() {
        // 从 30% 处向右滑 200px（总宽 1000px）-> 50%
        assertEquals(0.50f, MvPlayerMath.applyRelativeScrubDelta(0.30f, 200f, 1000f), 0.0001f)
        // 从 50% 处向左滑 150px -> 35%
        assertEquals(0.35f, MvPlayerMath.applyRelativeScrubDelta(0.50f, -150f, 1000f), 0.0001f)
        // 超出边界时严密夹紧到 [0, 1]
        assertEquals(1.0f, MvPlayerMath.applyRelativeScrubDelta(0.90f, 500f, 1000f), 0.0001f)
        assertEquals(0.0f, MvPlayerMath.applyRelativeScrubDelta(0.10f, -500f, 1000f), 0.0001f)
        // 宽度异常时保持原值
        assertEquals(0.42f, MvPlayerMath.applyRelativeScrubDelta(0.42f, 100f, 0f), 0.0001f)
    }

    @Test
    fun formatFileSizeMb_formatsReadableSizes() {
        assertEquals("", MvPlayerMath.formatFileSizeMb(0L))
        assertEquals("76.8 MB", MvPlayerMath.formatFileSizeMb(80_567_372L))
        assertEquals("141 MB", MvPlayerMath.formatFileSizeMb(148_530_841L))
    }
}
