package yos.music.player.liquidmenu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LiquidMenuMorphMotionTest {

    @Test
    fun expandAndCollapseSettleCleanlyWithFiniteFrames() {
        val motion = LiquidMenuMorphMotion()
        val source = Rect(900f, 120f, 1026f, 246f)
        val target = Rect(450f, 120f, 1050f, 720f)
        motion.initialize(source = source, target = target, targetRadius = 102f, density = 3f)
        assertTrue(motion.initialized)
        assertFalse(motion.isExpandedSettled)

        motion.retarget(expanded = true)
        var settled = false
        var steps = 0
        while (!settled && steps < 240) {
            settled = motion.advanceBy(1f / 120f)
            steps++
            val frame = motion.frame
            assertTrue(frame.bounds.width.isFinite() && frame.bounds.width > 0f)
            assertTrue(frame.bounds.height.isFinite() && frame.bounds.height > 0f)
            assertTrue(frame.radiusX.isFinite() && frame.radiusY.isFinite())
        }
        assertTrue("Expected expand to settle within 2s, steps=$steps", settled)
        assertTrue(motion.isExpandedSettled)
        assertTrue(abs(motion.frame.bounds.width - target.width) < 1f)
        assertTrue(abs(motion.frame.bounds.height - target.height) < 1f)
        assertTrue(motion.frame.contentProgress > 0.99f)

        motion.retarget(expanded = false)
        assertFalse(motion.isExpandedSettled)
        settled = false
        steps = 0
        while (!settled && steps < 240) {
            settled = motion.advanceBy(1f / 120f)
            steps++
        }
        assertTrue("Expected collapse to settle within 2s, steps=$steps", settled)
        assertTrue(motion.frame.contentProgress < 0.02f)
    }

    @Test
    fun midFlightReversalPreservesContinuityWithoutJumping() {
        val motion = LiquidMenuMorphMotion()
        val source = Rect(800f, 100f, 926f, 226f)
        val target = Rect(326f, 100f, 926f, 680f)
        motion.initialize(source = source, target = target, targetRadius = 102f, density = 3f)
        motion.retarget(expanded = true)

        repeat(15) { motion.advanceBy(1f / 120f) }
        val midWidth = motion.frame.bounds.width
        val midHeight = motion.frame.bounds.height

        motion.retarget(expanded = false)
        val afterRetarget = motion.frame
        assertTrue("Width must stay continuous on interruption", abs(afterRetarget.bounds.width - midWidth) < 0.5f)
        assertTrue("Height must stay continuous on interruption", abs(afterRetarget.bounds.height - midHeight) < 0.5f)

        var settled = false
        var steps = 0
        while (!settled && steps < 240) {
            settled = motion.advanceBy(1f / 120f)
            steps++
        }
        assertTrue("Interrupted collapse should settle cleanly", settled)
    }

    @Test
    fun dynamicTargetResizeConvergesWithoutResettingContentProgress() {
        val motion = LiquidMenuMorphMotion()
        val source = Rect(800f, 100f, 926f, 226f)
        val targetSmall = Rect(326f, 100f, 926f, 460f)
        val targetTall = Rect(326f, 100f, 926f, 920f)
        motion.initialize(source = source, target = targetSmall, targetRadius = 102f, density = 3f)
        motion.retarget(expanded = true)
        var settled = false
        repeat(240) { if (!settled) settled = motion.advanceBy(1f / 120f) }
        assertTrue(settled)

        assertTrue(motion.updateTarget(targetTall, 102f))
        assertTrue(motion.frame.contentProgress > 0.99f)
        settled = false
        repeat(240) {
            if (!settled) settled = motion.advanceBy(1f / 120f)
            assertTrue(motion.frame.contentProgress > 0.99f)
        }
        assertTrue(settled)
        assertTrue(abs(motion.frame.bounds.height - targetTall.height) < 1f)
    }
}
