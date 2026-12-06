package yos.music.player.ui.pages.settings.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMotionPreviewClockTest {
    @Test
    fun theClockOnlyAdvancesWhileItsPageIsActiveAndPlaying() {
        val clock = LyricsMotionPreviewClock()
        clock.onFrame(1_000_000_000L)
        clock.onFrame(2_000_000_000L)
        assertEquals(0, clock.positionMs)

        clock.setActive(true)
        clock.onFrame(3_000_000_000L)
        clock.onFrame(3_250_000_000L)
        assertEquals(250, clock.positionMs)

        clock.togglePlaying()
        clock.onFrame(4_000_000_000L)
        assertEquals(250, clock.positionMs)
        assertFalse(clock.playing)
    }

    @Test
    fun returningFromTheBackgroundDoesNotConsumeTimeSpentAway() {
        val clock = LyricsMotionPreviewClock()
        clock.setActive(true)
        clock.onFrame(1_000_000_000L)
        clock.onFrame(1_100_000_000L)
        clock.setActive(false)
        clock.onFrame(30_000_000_000L)
        assertEquals(100, clock.positionMs)

        clock.setActive(true)
        clock.onFrame(31_000_000_000L)
        clock.onFrame(31_200_000_000L)
        assertEquals(300, clock.positionMs)
    }

    @Test
    fun replayResetsPositionStartsPlayingAndBumpsGeneration() {
        val clock = LyricsMotionPreviewClock()
        clock.setActive(true)
        clock.seek(9_000)
        clock.togglePlaying()
        val generation = clock.generation

        repeat(3) { replay ->
            clock.replay()
            assertEquals(0, clock.positionMs)
            assertTrue(clock.playing)
            assertEquals(generation + replay + 1, clock.generation)
        }
        clock.onFrame(50_000_000_000L)
        assertEquals(0, clock.positionMs)
    }

    @Test
    fun callbacksFromAnEarlierReplayCannotAdvanceTheNewTimeline() {
        val clock = LyricsMotionPreviewClock()
        clock.setActive(true)
        val oldGeneration = clock.generation
        clock.onFrame(1_000_000_000L, oldGeneration)
        clock.replay()

        clock.onFrame(2_000_000_000L, oldGeneration)
        clock.onFrame(3_000_000_000L, oldGeneration)
        assertEquals(0, clock.positionMs)
        clock.onFrame(4_000_000_000L, clock.generation)
        clock.onFrame(4_100_000_000L, clock.generation)
        assertEquals(100, clock.positionMs)
    }

    @Test
    fun theTwentyFourSecondSampleStopsAtItsEndAndPlayRestartsIt() {
        val clock = LyricsMotionPreviewClock()
        clock.setActive(true)
        clock.onFrame(0L)
        clock.onFrame(25_000_000_000L)
        assertEquals(24_000, clock.positionMs)
        assertFalse(clock.playing)
        clock.onFrame(30_000_000_000L)
        assertEquals(24_000, clock.positionMs)

        clock.togglePlaying()
        assertEquals(0, clock.positionMs)
        assertTrue(clock.playing)
    }

    @Test
    fun seekIsClampedAndDoesNotShareStateWithAnotherPreview() {
        val first = LyricsMotionPreviewClock()
        val second = LyricsMotionPreviewClock()
        first.seek(9_000)
        assertEquals(9_000, first.positionMs)
        assertEquals(0, second.positionMs)
        first.seek(-1)
        assertEquals(0, first.positionMs)
        first.seek(Int.MAX_VALUE)
        assertEquals(24_000, first.positionMs)
    }

    @Test
    fun fractionalFrameTimesAccumulateWithoutRefreshRateDependentDrift() {
        for (refreshRate in listOf(60, 90, 120)) {
            val clock = LyricsMotionPreviewClock()
            clock.setActive(true)
            for (frame in 0..refreshRate * 10) {
                clock.onFrame(frame * 1_000_000_000L / refreshRate)
            }
            assertEquals("$refreshRate Hz", 10_000, clock.positionMs)
        }
    }
}
