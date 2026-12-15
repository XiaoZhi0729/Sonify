package yos.music.player.ui.widgets.dropdown

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class SonifyCascadingSubmenuTest {
    private val source = Rect(30f, 140f, 130f, 180f)
    private val anchorPivot = Offset(0.75f, 0.5f)

    @Test
    fun firstAndLastFramesStayOnTheSourceRowWhenTheTargetChanges() {
        val loadingTarget = Rect(20f, 130f, 140f, 220f)
        val loadedTarget = Rect(20f, 60f, 140f, 220f)

        assertEquals(source, cascadingSubmenuFrame(source, loadingTarget, anchorPivot, 1f, 0f))
        assertEquals(source, cascadingSubmenuFrame(source, loadedTarget, anchorPivot, 0f, 0f))
        assertEquals(loadedTarget, cascadingSubmenuFrame(source, loadedTarget, anchorPivot, 0f, 1f))
    }

    @Test
    fun currentTargetDrivesHeightAndPlacementAtTheSameProgress() {
        val loadingTarget = Rect(20f, 130f, 140f, 220f)
        val loadedTarget = Rect(20f, 60f, 140f, 220f)

        val loadingFrame = cascadingSubmenuFrame(source, loadingTarget, anchorPivot, 0.25f, 0.5f)
        val loadedFrame = cascadingSubmenuFrame(source, loadedTarget, anchorPivot, 0.25f, 0.5f)

        assertEquals(Rect(24.375f, 131.875f, 134.375f, 196.875f), loadingFrame)
        assertEquals(Rect(24.375f, 92.5f, 134.375f, 192.5f), loadedFrame)
    }
}
