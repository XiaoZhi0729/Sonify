package yos.music.player.liquidmenu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidMenuContourTest {

    @Test
    fun plainSingleLobeSkipsGaussianFieldAllocation() {
        val workspace = LiquidMenuContourWorkspace()
        val contour = LiquidMenuContour(
            incoming = Rect(0f, 0f, 600f, 480f),
            incomingRadii = Offset(96f, 96f),
            outgoing = null,
            outgoingRadii = Offset.Zero,
            smoothing = 0f,
            workspace = workspace,
        )
        assertNull("Plain single-lobe contour must not allocate Gaussian SDF field", contour.sampledField())
        assertTrue(contour.distance(300f, 240f) < 0f)
        assertTrue(contour.distance(-10f, 240f) > 0f)
    }

    @Test
    fun twoLobeContourBuildsSmoothUnionFieldAndDeactivatesWhenZero() {
        val workspace = LiquidMenuContourWorkspace()
        val contour = LiquidMenuContour(
            incoming = Rect(0f, 0f, 360f, 420f),
            incomingRadii = Offset(96f, 96f),
            outgoing = Rect(240f, -20f, 366f, 106f),
            outgoingRadii = Offset(63f, 63f),
            smoothing = 48f,
            workspace = workspace,
        )
        val field = contour.sampledField()
        assertNotNull("Active smoothed two-lobe contour should produce Gaussian field", field)
        assertTrue(field!!.width >= 4 && field.height >= 4)
        assertTrue(contour.distance(180f, 210f) < 0f)

        val settled = contour.copy(outgoing = null, smoothing = 0f)
        assertNull("Deactivated smoothing must release field", settled.sampledField())
    }
}
