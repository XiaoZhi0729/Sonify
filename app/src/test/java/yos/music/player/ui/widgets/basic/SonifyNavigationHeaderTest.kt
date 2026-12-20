package yos.music.player.ui.widgets.basic

import androidx.compose.runtime.mutableFloatStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import androidx.compose.ui.unit.dp

class SonifyNavigationHeaderTest {
    @Test
    fun topPaddingTracksThePageTransitionProgress() {
        assertEquals(8.dp, interpolateHeaderTopPadding(4.dp, 12.dp, .5f))
        assertEquals(4.dp, interpolateHeaderTopPadding(4.dp, 12.dp, -1f))
        assertEquals(12.dp, interpolateHeaderTopPadding(4.dp, 12.dp, 2f))
    }

    @Test
    fun oldRegistrationCannotRemoveReopenedSlot() {
        val host = SonifyHeaderHostState()
        val nav = Any()
        val old = SonifyHeaderOwner(nav, "slot", "old-entry")
        val rebound = old.copy(entryId = "reopened-entry")
        val oldToken = Any()
        val currentToken = Any()
        val current = SonifyHeaderSpec()
        host.register(old, oldToken, SonifyHeaderSpec())
        host.register(rebound, currentToken, current)
        host.publishFrame(nav, SonifyHeaderFrame(old, rebound, mutableFloatStateOf(1f)))

        host.unregister(old, oldToken)

        assertSame(current, host.resolve(listOf(nav))!!.to)
        host.unregister(rebound, currentToken)
        assertNull(host.resolve(listOf(nav)))
    }

    @Test
    fun unregisteredSharedEmptyDoesNotMaskSelectedHouse() {
        val host = SonifyHeaderHostState()
        val shared = Any()
        val selected = Any()
        val sharedOwner = SonifyHeaderOwner(shared, "shared_empty", "empty")
        val selectedOwner = SonifyHeaderOwner(selected, "library", "songs")
        host.publishFrame(shared, SonifyHeaderFrame(sharedOwner, sharedOwner, mutableFloatStateOf(1f)))
        host.publishFrame(selected, SonifyHeaderFrame(selectedOwner, selectedOwner, mutableFloatStateOf(1f)))
        val spec = SonifyHeaderSpec()
        host.register(selectedOwner, Any(), spec)

        assertSame(spec, host.resolve(listOf(shared, selected))!!.to)
    }

    @Test
    fun explicitlyEmptyTopPageSuppressesUnderlyingHouse() {
        val host = SonifyHeaderHostState()
        val shared = Any()
        val selected = Any()
        val top = SonifyHeaderOwner(shared, "recognition", "top")
        val underneath = SonifyHeaderOwner(selected, "library", "songs")
        host.publishFrame(shared, SonifyHeaderFrame(top, top, mutableFloatStateOf(1f)))
        host.publishFrame(selected, SonifyHeaderFrame(underneath, underneath, mutableFloatStateOf(1f)))
        val empty = SonifyHeaderSpec()
        host.register(top, Any(), empty)
        host.register(underneath, Any(), SonifyHeaderSpec())

        assertSame(empty, host.resolve(listOf(shared, selected))!!.to)
    }

    @Test
    fun destinationFirstCompositionRetainsSourceRegistration() {
        val host = SonifyHeaderHostState()
        val nav = Any()
        val from = SonifyHeaderOwner(nav, "parent", "parent")
        val to = SonifyHeaderOwner(nav, "child", "child")
        val source = SonifyHeaderSpec()
        host.register(from, Any(), source)
        host.publishFrame(nav, SonifyHeaderFrame(from, to, mutableFloatStateOf(.1f)))

        assertSame(source, host.resolve(listOf(nav))!!.from)
        assertSame(source, host.resolve(listOf(nav))!!.to)
    }

    @Test
    fun hiddenHostsCannotSupplyAnActiveFrame() {
        val host = SonifyHeaderHostState()
        val hidden = Any()
        val visible = Any()
        val owner = SonifyHeaderOwner(hidden, "settings", "settings")
        host.register(owner, Any(), SonifyHeaderSpec())
        host.publishFrame(hidden, SonifyHeaderFrame(owner, owner, mutableFloatStateOf(1f)))

        assertNull(host.resolve(listOf(visible)))
        assertNotNull(host.resolve(listOf(hidden)))
    }

    @Test
    fun unmountedRetainedSlotKeepsVisualSpecForPredictiveBack() {
        val host = SonifyHeaderHostState()
        val nav = Any()
        val parent = SonifyHeaderOwner(nav, "parent", "parent-entry")
        val child = SonifyHeaderOwner(nav, "child", "child-entry")
        val parentSpec = SonifyHeaderSpec()
        val token = Any()
        host.retainSlots(nav, setOf("parent", "child"))
        host.register(parent, token, parentSpec)
        host.register(child, Any(), SonifyHeaderSpec())
        host.unregister(parent, token)
        host.publishFrame(nav, SonifyHeaderFrame(child, parent, mutableFloatStateOf(.4f), true) { true })

        val resolved = host.resolve(listOf(nav))!!

        assertSame(parentSpec, resolved.to)
        assertTrue(resolved.toRetained)
        assertFalse(resolved.fromRetained)
    }

    @Test
    fun releasedSlotCannotRetainOldVisualOrCallback() {
        val host = SonifyHeaderHostState()
        val nav = Any()
        val owner = SonifyHeaderOwner(nav, "gone", "gone-entry")
        val token = Any()
        host.retainSlots(nav, setOf("gone"))
        host.register(owner, token, SonifyHeaderSpec())
        host.publishFrame(nav, SonifyHeaderFrame(owner, owner, mutableFloatStateOf(1f)))
        host.unregister(owner, token)
        assertNotNull(host.resolve(listOf(nav)))

        host.releaseSlot(nav, "gone")

        assertNull(host.resolve(listOf(nav)))
    }

    @Test
    fun cachedSlotBecomesLiveOnlyAfterItsNewRegistration() {
        val host = SonifyHeaderHostState()
        val nav = Any()
        val old = SonifyHeaderOwner(nav, "slot", "old-entry")
        val rebound = old.copy(entryId = "new-entry")
        val oldToken = Any()
        host.retainSlots(nav, setOf("slot"))
        host.register(old, oldToken, SonifyHeaderSpec())
        host.unregister(old, oldToken)
        host.publishFrame(nav, SonifyHeaderFrame(old, rebound, mutableFloatStateOf(1f)))
        assertTrue(host.resolve(listOf(nav))!!.toRetained)
        val current = SonifyHeaderSpec()
        host.register(rebound, Any(), current)
        host.unregister(old, oldToken)

        assertSame(current, host.resolve(listOf(nav))!!.to)
        assertFalse(host.resolve(listOf(nav))!!.toRetained)
    }

    @Test
    fun disposedNavigationHostDropsRetiredVisuals() {
        val host = SonifyHeaderHostState()
        val nav = Any()
        val owner = SonifyHeaderOwner(nav, "slot", "entry")
        val token = Any()
        host.retainSlots(nav, setOf("slot"))
        host.register(owner, token, SonifyHeaderSpec())
        host.unregister(owner, token)
        host.publishFrame(nav, SonifyHeaderFrame(owner, owner, mutableFloatStateOf(1f)))

        host.removeFrame(nav)
        host.publishFrame(nav, SonifyHeaderFrame(owner, owner, mutableFloatStateOf(1f)))

        assertNull(host.resolve(listOf(nav)))
    }

    @Test
    fun springRetargetKeepsPresentationAndVelocity() {
        val track = HeaderMotionTrack(0f)
        track.target = 1f
        repeat(8) { track.advance(1f / 120f) }
        val position = track.value
        val velocity = track.velocity

        track.target = 0f

        assertEquals(position, track.value, 0f)
        assertEquals(velocity, track.velocity, 0f)
        track.advance(1f / 120f)
        assertTrue(track.value > position)
        repeat(240) { track.advance(1f / 120f) }
        assertEquals(0f, track.value, .001f)
        assertTrue(track.settled)
    }

    @Test
    fun springIsIndependentOfFrameSubdivision() {
        val fine = HeaderMotionTrack(0f)
        val coarse = HeaderMotionTrack(0f)
        fine.target = 1f
        coarse.target = 1f

        repeat(12) { fine.advance(1f / 120f) }
        repeat(6) { coarse.advance(1f / 60f) }

        assertEquals(fine.value, coarse.value, .00001f)
        assertEquals(fine.velocity, coarse.velocity, .0001f)
    }

    @Test
    fun springsMatchGlasmio016Constants() {
        assertEquals(.416f, HeaderMotionSprings.geometry.duration, 0f)
        assertEquals(.25f, HeaderMotionSprings.geometry.bounce, 0f)
        assertEquals(.75f, HeaderMotionSprings.geometry.damping, 1e-6f)
        assertEquals(.2f, HeaderMotionSprings.interactive.duration, 0f)
        assertEquals(1f, HeaderMotionSprings.interactive.damping, 1e-6f)
        assertEquals(.292f, HeaderMotionSprings.up.duration, 0f)
        assertEquals(.5f, HeaderMotionSprings.up.damping, 1e-6f)
        assertEquals(.416f, HeaderMotionSprings.downHeight.duration, 0f)
        assertEquals(.584f, HeaderMotionSprings.downHeight.damping, 1e-6f)
        assertEquals(.416f, HeaderMotionSprings.downWidth.duration, 0f)
        assertEquals(.5f, HeaderMotionSprings.downWidth.damping, 1e-6f)
        assertEquals(.25f, HeaderMotionSprings.kick.duration, 0f)
        assertEquals(1f, HeaderMotionSprings.kick.damping, 1e-6f)
        assertEquals(.5f, HeaderMotionSprings.returning.duration, 0f)
        assertEquals(.834f, HeaderMotionSprings.returning.damping, 1e-6f)
    }

    @Test
    fun appearScaleMatchesGlasmioCounterMotionAndReduceMotion() {
        assertEquals(1.2f, headerGroupAppearScale(0f, reduceMotion = false), 1e-6f)
        assertEquals(1.1f, headerGroupAppearScale(.5f, reduceMotion = false), 1e-6f)
        assertEquals(1.0f, headerGroupAppearScale(1f, reduceMotion = false), 1e-6f)
        assertEquals(1.0f, headerGroupAppearScale(0f, reduceMotion = true), 1e-6f)
    }

    @Test
    fun headerPulseExpandsAndSettlesAcrossMidFlightRetrigger() {
        val pulse = HeaderMotionPulse()
        assertEquals(1f, pulse.scale(132f, 48f, horizontal = true), 1e-4f)
        assertTrue(pulse.settled)

        pulse.trigger()
        assertFalse(pulse.settled)
        var peakX = 1f
        repeat(20) {
            pulse.advance(1f / 120f, reduced = false)
            peakX = maxOf(peakX, pulse.scale(132f, 48f, horizontal = true))
        }
        assertTrue("Pulse should expand beyond 1.0x: peak=$peakX", peakX > 1.04f)

        // Mid-flight retrigger should keep running cleanly and settle back to 1.0x.
        pulse.trigger()
        repeat(300) { pulse.advance(1f / 120f, reduced = false) }
        assertTrue(pulse.settled)
        assertEquals(1f, pulse.scale(132f, 48f, horizontal = true), .002f)
        assertEquals(1f, pulse.scale(132f, 48f, horizontal = false), .002f)
    }

    @Test
    fun transitionHistorySynthesizesFromToAcrossTabSwitch() {
        val history = SonifyHeaderTransitionHistory()
        val homeNav = Any()
        val libNav = Any()
        val homeOwner = SonifyHeaderOwner(homeNav, "home", "home-1")
        val libOwner = SonifyHeaderOwner(libNav, "lib", "lib-1")
        val homeSpec = SonifyHeaderSpec(topPadding = 5.dp)
        val libSpec = SonifyHeaderSpec(topPadding = 6.dp)
        val p = mutableFloatStateOf(1f)

        val homeResolved = ResolvedSonifyHeader(SonifyHeaderFrame(homeOwner, homeOwner, p), homeSpec, homeSpec)
        val first = history.peekEndpoints(homeResolved)
        history.commit(homeResolved)
        assertSame(homeSpec, first.first)
        assertSame(homeSpec, first.second)

        val libResolved = ResolvedSonifyHeader(SonifyHeaderFrame(libOwner, libOwner, p), libSpec, libSpec)
        val switched = history.peekEndpoints(libResolved)
        history.commit(libResolved)
        assertSame(homeSpec, switched.first)
        assertSame(libSpec, switched.second)

        // Subsequent idle recomposition on Library keeps synthetic source until owner changes again.
        val steady = history.peekEndpoints(libResolved)
        assertSame(homeSpec, steady.first)
        assertSame(libSpec, steady.second)
    }
}
