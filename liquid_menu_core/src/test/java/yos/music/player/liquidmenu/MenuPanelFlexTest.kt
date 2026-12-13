package yos.music.player.liquidmenu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuPanelFlexTest {

    @Test
    fun targetSoftSaturationClampsExtremeStretch() {
        val target = menuPanelTarget(
            translation = Offset(1200f, 2400f),
            internalTranslation = Offset(300f, 600f),
            size = Size(600f, 800f),
            verticalVelocity = 8000f,
            pivotY = 0f,
            density = 3f,
        )
        assertTrue("scaleX must remain bounded by tanh soft shoulder", target.scale.x in 0.8f..1.25f)
        assertTrue("scaleY must remain bounded by tanh soft shoulder", target.scale.y in 0.8f..1.25f)
        assertTrue(target.translation.x.isFinite() && target.translation.y.isFinite())
    }

    @Test
    fun dragAndReleaseSettlesBackToIdentity() {
        val flex = MenuPanelFlex(density = 3f, opensAbove = false)
        val bounds = Rect(100f, 200f, 700f, 900f)
        flex.bounds = bounds
        flex.update(MenuPanelInput(Offset(400f, 300f), Offset(450f, 620f), bounds))
        assertFalse(flex.isSettled)

        repeat(20) { flex.stepForTest(1f / 120f) }
        assertTrue("Dragging vertically should deform scaleY", flex.frame.scale.y != 1f)

        flex.update(null)
        var settled = false
        repeat(240) { if (!settled) settled = flex.stepForTest(1f / 120f) }
        assertTrue("Release should settle back to rest", settled)
        assertEquals(1f, flex.frame.scale.x, 0.001f)
        assertEquals(1f, flex.frame.scale.y, 0.001f)
        assertEquals(0f, flex.frame.translation.x, 0.01f)
        assertEquals(0f, flex.frame.translation.y, 0.01f)
    }
}
