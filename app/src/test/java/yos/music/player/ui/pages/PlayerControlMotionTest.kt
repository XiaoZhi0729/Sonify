package yos.music.player.ui.pages

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControlMotionTest {

    @Test
    fun autoHide_hiddenPlayer_neverChangesStateOrSchedulesHide() {
        assertEquals(
            PlayerControlAutoHideAction.NoOp,
            resolvePlayerControlAutoHideAction(
                visible = true,
                lyricsPage = true,
                playing = true,
                landscape = false,
                interacting = false,
                playerVisible = false,
                keepVisible = false,
                manuallyHidden = false,
            ),
        )
    }

    @Test
    fun autoHide_landscapeOrKeepVisibleOrNonLyric_alwaysShowsAndClearsManualHide() {
        assertEquals(
            PlayerControlAutoHideAction.ShowAndClearManualHide,
            resolvePlayerControlAutoHideAction(
                visible = false,
                lyricsPage = true,
                playing = true,
                landscape = true,
                interacting = false,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = true,
            ),
        )
        assertEquals(
            PlayerControlAutoHideAction.ShowAndClearManualHide,
            resolvePlayerControlAutoHideAction(
                visible = false,
                lyricsPage = true,
                playing = true,
                landscape = false,
                interacting = false,
                playerVisible = true,
                keepVisible = true,
                manuallyHidden = true,
            ),
        )
        assertEquals(
            PlayerControlAutoHideAction.ShowAndClearManualHide,
            resolvePlayerControlAutoHideAction(
                visible = false,
                lyricsPage = false,
                playing = true,
                landscape = false,
                interacting = false,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = true,
            ),
        )
    }

    @Test
    fun autoHide_pausedRestoresIdleHiddenPanelButRespectsManualDragHide() {
        assertEquals(
            PlayerControlAutoHideAction.ShowIfNotManuallyHidden,
            resolvePlayerControlAutoHideAction(
                visible = false,
                lyricsPage = true,
                playing = false,
                landscape = false,
                interacting = false,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = false,
            ),
        )
        assertEquals(
            PlayerControlAutoHideAction.NoOp,
            resolvePlayerControlAutoHideAction(
                visible = false,
                lyricsPage = true,
                playing = false,
                landscape = false,
                interacting = false,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = true,
            ),
        )
    }

    @Test
    fun autoHide_playingSchedulesHideOnlyWhenVisibleAndIdle() {
        assertEquals(
            PlayerControlAutoHideAction.ScheduleHide,
            resolvePlayerControlAutoHideAction(
                visible = true,
                lyricsPage = true,
                playing = true,
                landscape = false,
                interacting = false,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = false,
                audioOutputExpanded = false,
            ),
        )
        assertEquals(
            PlayerControlAutoHideAction.NoOp,
            resolvePlayerControlAutoHideAction(
                visible = true,
                lyricsPage = true,
                playing = true,
                landscape = false,
                interacting = true,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = false,
            ),
        )
        assertEquals(
            PlayerControlAutoHideAction.NoOp,
            resolvePlayerControlAutoHideAction(
                visible = true,
                lyricsPage = true,
                playing = true,
                landscape = false,
                interacting = false,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = false,
                audioOutputExpanded = true,
            ),
        )
        assertEquals(
            PlayerControlAutoHideAction.NoOp,
            resolvePlayerControlAutoHideAction(
                visible = false,
                lyricsPage = true,
                playing = true,
                landscape = false,
                interacting = false,
                playerVisible = true,
                keepVisible = false,
                manuallyHidden = false,
            ),
        )
    }

    @Test
    fun fadeHostPhase_retiresLayerAtRestAndSkipsPlacementWhenHidden() {
        assertEquals(0, resolveControlFadePhase(0f))
        assertEquals(0, resolveControlFadePhase(0.001f))
        assertEquals(1, resolveControlFadePhase(0.5f))
        assertEquals(2, resolveControlFadePhase(0.999f))
        assertEquals(2, resolveControlFadePhase(1f))
    }

    @Test
    fun occlusionSplitY_preservesUpperHdrRegionAndClampsToViewport() {
        assertEquals(1000f, computeLyricsOcclusionSplitY(emptyList(), 1000f), 0.01f)
        assertEquals(520f, computeLyricsOcclusionSplitY(listOf(640f, 520f, 700f), 1000f), 0.01f)
        assertEquals(0f, computeLyricsOcclusionSplitY(listOf(-40f, 200f), 1000f), 0.01f)
        assertEquals(1000f, computeLyricsOcclusionSplitY(listOf(1200f), 1000f), 0.01f)
    }

    @Test
    fun placeholderOffsetY_interpolatesSmoothlyBetweenFullPageAndAboveControls() {
        val page = Rect(0f, 0f, 400f, 1000f)
        val viewport = Rect(0f, 100f, 400f, 1000f) // center = 550
        val controlTop = 600f // expanded center = (100 + 600) / 2 = 350, collapsed center = 500
        assertEquals(-50f, lyricsPlaceholderOffsetY(page, viewport, controlTop, 0f), 0.01f)
        assertEquals(-125f, lyricsPlaceholderOffsetY(page, viewport, controlTop, 0.5f), 0.01f)
        assertEquals(-200f, lyricsPlaceholderOffsetY(page, viewport, controlTop, 1f), 0.01f)
    }

    @Test
    fun slideOffsetY_movesFromBottomToRestAndClampsBounds() {
        assertEquals(300f, computeControlSlideOffsetY(0f, 300f), 0.01f)
        assertEquals(150f, computeControlSlideOffsetY(0.5f, 300f), 0.01f)
        assertEquals(0f, computeControlSlideOffsetY(1f, 300f), 0.01f)
        assertEquals(300f, computeControlSlideOffsetY(-0.2f, 300f), 0.01f)
        assertEquals(0f, computeControlSlideOffsetY(1.2f, 300f), 0.01f)
        assertEquals(0f, computeControlSlideOffsetY(0.3f, -50f), 0.01f)
    }

    @Test
    fun motionAlpha_dissolvesCleanlyAtEndsAndIsMonotonic() {
        assertEquals(0f, computeControlMotionAlpha(0f), 0.0001f)
        assertEquals(0f, computeControlMotionAlpha(0.06f), 0.0001f)
        assertEquals(1f, computeControlMotionAlpha(0.88f), 0.0001f)
        assertEquals(1f, computeControlMotionAlpha(1f), 0.0001f)

        var prev = 0f
        for (i in 0..100) {
            val alpha = computeControlMotionAlpha(i / 100f)
            assertTrue("alpha must stay in 0..1", alpha in 0f..1f)
            assertTrue("alpha must be monotonically non-decreasing", alpha >= prev)
            prev = alpha
        }
    }

    @Test
    fun lyricsScrollTracker_downwardRevealsUpwardHidesAndReversalWorksMidGesture() {
        val tracker = PlayerLyricsScrollGestureTracker(thresholdPx = 36f, revealCooldownMs = 300L)

        // Sub-threshold jitter triggers nothing.
        assertEquals(PlayerLyricsScrollAction.None, tracker.onUserScroll(10f, nowMs = 1_000L))
        assertEquals(PlayerLyricsScrollAction.None, tracker.onUserScroll(20f, nowMs = 1_016L))

        // Crossing 36px downward triggers Reveal once.
        assertEquals(PlayerLyricsScrollAction.Reveal, tracker.onUserScroll(10f, nowMs = 1_032L))
        assertEquals(PlayerLyricsScrollAction.None, tracker.onUserScroll(20f, nowMs = 1_100L))
        // Sustained downward drag after 300ms cooldown re-triggers Reveal (refreshes timer).
        assertEquals(PlayerLyricsScrollAction.Reveal, tracker.onUserScroll(10f, nowMs = 1_350L))

        // Mid-gesture reversal upward resets downward state and triggers Hide once past threshold.
        assertEquals(PlayerLyricsScrollAction.None, tracker.onUserScroll(-20f, nowMs = 1_400L))
        assertEquals(PlayerLyricsScrollAction.Hide, tracker.onUserScroll(-20f, nowMs = 1_416L))
        assertEquals(PlayerLyricsScrollAction.None, tracker.onUserScroll(-50f, nowMs = 1_432L))

        // Mid-gesture reversal back downward immediately allows Reveal again.
        assertEquals(PlayerLyricsScrollAction.None, tracker.onUserScroll(18f, nowMs = 1_450L))
        assertEquals(PlayerLyricsScrollAction.Reveal, tracker.onUserScroll(20f, nowMs = 1_466L))

        // Reset after fling clears accumulators so the next upward gesture triggers cleanly.
        tracker.reset()
        assertEquals(PlayerLyricsScrollAction.Hide, tracker.onUserScroll(-40f, nowMs = 1_600L))
    }

    @Test
    fun layeredTiers_maintainZeroCollisionOrderingForEnterAndExit() {
        val structural = listOf(
            PlayerControlMotionTier.Progress,
            PlayerControlMotionTier.Transport,
            PlayerControlMotionTier.Volume,
            PlayerControlMotionTier.BottomDock,
        )
        for (i in 0 until structural.lastIndex) {
            val upper = structural[i]
            val lower = structural[i + 1]
            assertTrue(
                "${lower.name} must travel farther than ${upper.name}",
                lower.slideDistanceDp > upper.slideDistanceDp,
            )
            assertTrue(
                "${lower.name} must enter after ${upper.name}",
                lower.enterDelayMs > upper.enterDelayMs,
            )
            assertTrue(
                "${lower.name} must exit before ${upper.name}",
                lower.exitDelayMs < upper.exitDelayMs,
            )
        }
        assertEquals(0L, PlayerControlMotionTier.FloatingPills.exitDelayMs)
        for (tier in PlayerControlMotionTier.entries) {
            assertTrue(
                "${tier.name} exit stiffness must be brisker than enter",
                tier.exitStiffness > tier.enterStiffness,
            )
        }
    }

    @Test
    fun layeredTierHelpers_scaleBloomAlphaAndAdaptiveStaggerBehaveCleanly() {
        assertEquals(0.92f, computeTierScale(0f, 0.92f), 0.0001f)
        assertEquals(1.0f, computeTierScale(1f, 0.92f), 0.0001f)
        assertTrue(computeTierScale(1.01f, 0.92f) <= 1.0015f)

        assertEquals(0f, computeTierAlpha(0.06f), 0.0001f)
        assertEquals(1f, computeTierAlpha(0.84f), 0.0001f)
        assertEquals(1f, computeTierAlpha(1.01f), 0.0001f)

        // Left pill (-1f) starts shifted inward (+6px) and glides to 0; right pill (+1f) starts at -6px.
        assertEquals(6f, computePillHorizontalBloomPx(0f, 6f, directionSign = -1f), 0.001f)
        assertEquals(-6f, computePillHorizontalBloomPx(0f, 6f, directionSign = 1f), 0.001f)
        assertEquals(0f, computePillHorizontalBloomPx(1f, 6f, directionSign = 1f), 0.001f)

        // Adaptive stagger preserves full wave on rest-to-rest, halves mid-flight, and zeroes at target.
        assertEquals(78L, computeAdaptiveStaggerDelayMs(78L, 0f, 1f))
        assertEquals(39L, computeAdaptiveStaggerDelayMs(78L, 0.5f, 1f))
        assertEquals(0L, computeAdaptiveStaggerDelayMs(78L, 1f, 1f))
    }
}
