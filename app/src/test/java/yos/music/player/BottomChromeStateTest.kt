package yos.music.player

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.ui.navigation.HouseId

class BottomChromeStateTest {
    @Test
    fun stableAnchorStopsAfterOneKeyWithoutReadingFallbackState() {
        val snapshot = LazyScrollSnapshot().apply {
            firstKey = 0
            firstOffset = -10
            lastKey = 19
        }
        var reads = 0
        val delta = snapshot.delta(
            items = (0..19).toList(),
            reverseLayout = false,
            consumedY = -5f,
            afterIndex = { error("unnecessary index read") },
            afterOffset = { error("unnecessary offset read") },
            key = { reads++; it },
            offset = { -15 },
        )
        assertEquals(-5f, delta, 0f)
        assertEquals(1, reads)
    }

    @Test
    fun reverseLayoutPrefersFirstAnchorAndFallsBackWhenItLeaves() {
        val snapshot = LazyScrollSnapshot().apply {
            firstKey = "head"
            firstOffset = 5
            lastKey = "tail"
            lastOffset = 100
        }
        fun delta(vararg items: Pair<String, Int>) = snapshot.delta(
            items = items.toList(), reverseLayout = true, consumedY = -30f,
            afterIndex = { 1 }, afterOffset = { 0 },
            key = { it.first }, offset = { it.second },
        )
        assertEquals(10f, delta("tail" to 80, "head" to -5), 0f)
        assertEquals(20f, delta("tail" to 80), 0f)
        assertEquals(30f, delta("new" to 40), 0f)
    }

    @Test
    fun originTracksNonRightHousesAndSanitizesWhenTabsHide() {
        val scope = CoroutineScope(Job())
        try {
            val allHouses = listOf(HouseId.Home, HouseId.Favorites, HouseId.Library, HouseId.Search)
            val state = BottomChromeState(scope, HouseId.Library)
            assertEquals(0f, state.progress, 0f)
            assertEquals(HouseId.Library, state.origin)
            state.recordHouse(HouseId.Search, allHouses)
            assertEquals(HouseId.Library, state.origin)
            state.recordHouse(HouseId.Favorites, allHouses)
            assertEquals(HouseId.Favorites, state.origin)
            state.recordHouse(HouseId.Home, allHouses)
            state.recordHouse(HouseId.Search, allHouses)
            assertEquals(HouseId.Home, state.origin)
            assertEquals(HouseId.Home, BottomChromeState(scope, HouseId.Search).origin)

            // When Home is hidden and Search is hidden, right falls back to last visible (Library),
            // so origin sanitizes to Favorites.
            val reduced = listOf(HouseId.Favorites, HouseId.Library)
            assertEquals(HouseId.Library, compactRightHouse(reduced))
            state.sanitizeOrigin(reduced)
            assertEquals(HouseId.Favorites, state.origin)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun touchSlopRejectsTapsAndLocksHorizontalGesturesForTheirLifetime() {
        val vertical = BottomChromeScrollIntent(touchSlop = 8f)
        assertNull(vertical.dragBy(Offset(1f, -7f)))
        assertEquals(true, vertical.dragBy(Offset(0f, -2f)))
        assertNull(
            "Continuing upward must not repeatedly restart the spring",
            vertical.dragBy(Offset(0f, -40f))
        )

        val horizontal = BottomChromeScrollIntent(touchSlop = 8f)
        assertNull(horizontal.dragBy(Offset(9f, 2f)))
        assertNull(
            "A horizontal gesture cannot become a chrome drag later",
            horizontal.dragBy(Offset(0f, -100f))
        )
    }

    @Test
    fun aHeldVerticalGestureReversesPastSlopMeasuredFromItsLatestExtreme() {
        val intent = BottomChromeScrollIntent(touchSlop = 8f)
        assertTrue(requireNotNull(intent.dragBy(Offset(0f, -9f))))
        assertNull(intent.dragBy(Offset(0f, -12f)))
        assertNull(intent.dragBy(Offset(0f, 5f)))
        assertNull(intent.dragBy(Offset(0f, -2f)))
        assertFalse(
            "Small jitter must not erase the accumulated reverse travel",
            requireNotNull(intent.dragBy(Offset(0f, 6f)))
        )
        assertNull(intent.dragBy(Offset(0f, 20f)))
        assertTrue(requireNotNull(intent.dragBy(Offset(0f, -9f))))
    }

    @Test
    fun pageScrollTrackerIgnoresNestedScrollZeroOuterDeltaAndFling() {
        val tracker = BottomChromePageScrollTracker(touchSlop = 8f)
        // Nested list consumes scroll while outer page stays still -> deltaY == 0f.
        assertNull(tracker.onPageScrolled(0f, NestedScrollSource.UserInput, enabled = true))
        assertNull(tracker.onPageScrolled(0f, NestedScrollSource.UserInput, enabled = true))
        // Even if nested list hits its edge during fling and transfers residual SideEffect delta,
        // without prior UserInput scroll on the outer page it must not collapse the bottom bar.
        assertNull(tracker.onPageScrolled(-40f, NestedScrollSource.SideEffect, enabled = true))
        tracker.onGestureFinished()
    }

    @Test
    fun pageScrollTrackerRespondsToOuterPageScrollReversalAndFastFlick() {
        val tracker = BottomChromePageScrollTracker(touchSlop = 8f)
        // Outer page scrolls down past touchSlop -> collapses.
        assertNull(tracker.onPageScrolled(-5f, NestedScrollSource.UserInput, enabled = true))
        assertEquals(true, tracker.onPageScrolled(-5f, NestedScrollSource.UserInput, enabled = true))
        // Reversing direction mid-gesture expands.
        assertEquals(false, tracker.onPageScrolled(10f, NestedScrollSource.UserInput, enabled = true))
        tracker.onGestureFinished()

        // Fast flick: short UserInput scroll below touchSlop followed by SideEffect fling.
        assertNull(tracker.onPageScrolled(-4f, NestedScrollSource.UserInput, enabled = true))
        assertEquals(true, tracker.onPageScrolled(-20f, NestedScrollSource.SideEffect, enabled = true))

        // Catching the active fling with a new UserInput drag resets the gesture cleanly.
        assertNull(tracker.onPageScrolled(5f, NestedScrollSource.UserInput, enabled = true))
        assertEquals(false, tracker.onPageScrolled(5f, NestedScrollSource.UserInput, enabled = true))
        tracker.onGestureFinished()
    }

    @Test
    fun pageScrollTrackerResetsWhenDisabledMidGesture() {
        val tracker = BottomChromePageScrollTracker(touchSlop = 8f)
        assertNull(tracker.onPageScrolled(-6f, NestedScrollSource.UserInput, enabled = true))
        assertNull(tracker.onPageScrolled(-6f, NestedScrollSource.UserInput, enabled = false))
        // Re-enabling starts fresh, so a small 4px nudge does not inherit the old 6px travel.
        assertNull(tracker.onPageScrolled(-4f, NestedScrollSource.UserInput, enabled = true))
        assertEquals(true, tracker.onPageScrolled(-5f, NestedScrollSource.UserInput, enabled = true))
    }

    @Test
    fun computeLazyScrollDeltaDistinguishesUnchangedAnchorFromRealScroll() {
        // Outer page did not move (nested list scrolled) -> exact 0f.
        assertEquals(
            0f,
            computeLazyScrollDelta(
                beforeFirstKey = "a",
                beforeFirstOffset = -10,
                beforeLastKey = "c",
                beforeLastOffset = 190,
                beforeFirstIndex = 0,
                beforeFirstScrollOffset = 10,
                afterFirstIndex = 0,
                afterFirstScrollOffset = 10,
                afterFirstMatchOffset = -10,
                afterLastMatchOffset = 190,
                consumedY = -45f,
                reverseLayout = false,
            ),
            0f,
        )

        // Normal scroll down by 24px -> negative deltaY.
        assertEquals(
            -24f,
            computeLazyScrollDelta(
                beforeFirstKey = "a",
                beforeFirstOffset = -10,
                beforeLastKey = "c",
                beforeLastOffset = 190,
                beforeFirstIndex = 0,
                beforeFirstScrollOffset = 10,
                afterFirstIndex = 0,
                afterFirstScrollOffset = 34,
                afterFirstMatchOffset = -34,
                afterLastMatchOffset = 166,
                consumedY = -24f,
                reverseLayout = false,
            ),
            0f,
        )

        // First item scrolled off viewport; last item anchor still gives exact displacement.
        assertEquals(
            -120f,
            computeLazyScrollDelta(
                beforeFirstKey = "a",
                beforeFirstOffset = -10,
                beforeLastKey = "c",
                beforeLastOffset = 190,
                beforeFirstIndex = 0,
                beforeFirstScrollOffset = 10,
                afterFirstIndex = 1,
                afterFirstScrollOffset = 30,
                afterFirstMatchOffset = null,
                afterLastMatchOffset = 70,
                consumedY = -120f,
                reverseLayout = false,
            ),
            0f,
        )

        // Extreme single-frame jump where neither anchor remains visible falls back to index sign.
        assertEquals(
            -600f,
            computeLazyScrollDelta(
                beforeFirstKey = "a",
                beforeFirstOffset = 0,
                beforeLastKey = "c",
                beforeLastOffset = 200,
                beforeFirstIndex = 0,
                beforeFirstScrollOffset = 0,
                afterFirstIndex = 10,
                afterFirstScrollOffset = 0,
                afterFirstMatchOffset = null,
                afterLastMatchOffset = null,
                consumedY = -600f,
                reverseLayout = false,
            ),
            0f,
        )

        // Reverse layout flips sign cleanly.
        assertEquals(
            -15f,
            computeLazyScrollDelta(
                beforeFirstKey = "a",
                beforeFirstOffset = 10,
                beforeLastKey = "c",
                beforeLastOffset = 210,
                beforeFirstIndex = 0,
                beforeFirstScrollOffset = 10,
                afterFirstIndex = 0,
                afterFirstScrollOffset = 25,
                afterFirstMatchOffset = 25,
                afterLastMatchOffset = 225,
                consumedY = -15f,
                reverseLayout = true,
            ),
            0f,
        )
    }

    @Test
    fun settleToTargetIfBusySnapsMidFlightCollapseWithoutResumingAfterRelease() = runBlocking {
        class SteppingFrameClock : MonotonicFrameClock {
            private var currentNanos = 0L
            private var waiter: CompletableDeferred<Long>? = null

            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                val gate = CompletableDeferred<Long>()
                waiter = gate
                val nanos = gate.await()
                return onFrame(nanos)
            }

            suspend fun stepMs(deltaMs: Long) {
                repeat(20) {
                    val gate = waiter
                    if (gate != null) {
                        waiter = null
                        currentNanos += deltaMs * 1_000_000L
                        gate.complete(currentNanos)
                        yield()
                        return
                    }
                    yield()
                }
            }
        }

        val clock = SteppingFrameClock()
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined + clock)
        try {
            val state = BottomChromeState(scope, HouseId.Home)
            val events = mutableListOf<Pair<String, Boolean>>()
            state.onDiagnostic = { phase, collapsed -> events += phase to collapsed }

            // Not busy -> settleToTargetIfBusy does nothing.
            assertFalse(state.settleToTargetIfBusy())

            // Start scroll collapse and step partway through the spring (0 < progress < 1).
            state.setCollapsedFromScroll(true)
            clock.stepMs(0L)
            clock.stepMs(64L)
            assertTrue("Expected mid-flight progress, got ${state.progress}", state.progress > 0f && state.progress < 1f)

            // Queue a conflicting scroll intent during cooldown, then open the player (busy = true).
            state.setCollapsedFromScroll(false)
            state.setPlayerBusy(true)
            val frozenProgress = state.progress

            // Once full player covers screen, settle silently to the committed target (1f).
            assertTrue(state.settleToTargetIfBusy())
            assertEquals(1f, state.progress, 0f)
            assertTrue("Frozen progress should have advanced to 1f", frozenProgress < 1f)
            assertTrue(events.any { it.first == "settled_while_busy" && it.second })

            // Calling again when already settled returns false.
            assertFalse(state.settleToTargetIfBusy())

            // Releasing busy after closing player must not launch another spring or replay stale scroll intent.
            state.setPlayerBusy(false)
            yield()
            assertEquals(1f, state.progress, 0f)
            assertFalse(state.describe().contains("chromeMotion=true"))
        } finally {
            scope.cancel()
        }
    }
}
