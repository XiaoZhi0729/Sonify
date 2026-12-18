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
        val track = HeaderSpringTrack(0f)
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
        val fine = HeaderSpringTrack(0f)
        val coarse = HeaderSpringTrack(0f)
        fine.target = 1f
        coarse.target = 1f

        repeat(12) { fine.advance(1f / 120f) }
        repeat(6) { coarse.advance(1f / 60f) }

        assertEquals(fine.value, coarse.value, .00001f)
        assertEquals(fine.velocity, coarse.velocity, .0001f)
    }
}
