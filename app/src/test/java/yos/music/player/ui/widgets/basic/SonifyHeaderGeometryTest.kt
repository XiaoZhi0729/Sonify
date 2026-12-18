package yos.music.player.ui.widgets.basic

import org.junit.Assert.assertEquals
import org.junit.Test

class SonifyHeaderGeometryTest {
    @Test
    fun onlyInteractiveHeaderMotionFollowsPageProgress() {
        assertEquals(1f, headerMotionProgress(.42f, tracking = false), 0f)
        assertEquals(.42f, headerMotionProgress(.42f, tracking = true), 0f)
        assertEquals(0f, headerMotionProgress(-.2f, tracking = true), 0f)
        assertEquals(1f, headerMotionProgress(1.2f, tracking = true), 0f)
    }
}
