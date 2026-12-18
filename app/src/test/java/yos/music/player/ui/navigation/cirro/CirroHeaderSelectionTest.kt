package yos.music.player.ui.navigation.cirro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CirroHeaderSelectionTest {
    private fun slot(
        id: String,
        parent: String? = null,
        moving: Boolean = false,
        returning: Boolean = false,
    ) = CirroHeaderSlot(id, parent, moving, returning)

    @Test
    fun pushUsesLiveTopAndItsParent() {
        val selected = selectCirroHeaderTransition(
            listOf(slot("root"), slot("detail", "root", moving = true)), "detail",
        )
        assertEquals(CirroHeaderSelection("root", "detail", "detail", false), selected)
    }

    @Test
    fun popRetainsOutgoingHeaderAfterBackStackHasAlreadyChanged() {
        val selected = selectCirroHeaderTransition(
            listOf(slot("root"), slot("detail", "root", moving = true, returning = true)), "root",
        )
        assertEquals(CirroHeaderSelection("detail", "root", "detail", true), selected)
    }

    @Test
    fun popToTargetsLiveTopInsteadOfRemovedIntermediateParent() {
        val selected = selectCirroHeaderTransition(
            listOf(
                slot("root"),
                slot("album", "root", moving = true, returning = true),
                slot("artist", "album", moving = true, returning = true),
            ), "root",
        )
        assertEquals(CirroHeaderSelection("artist", "root", "artist", true), selected)
    }

    @Test
    fun popToStillEnteringParentUsesTopRetainedExit() {
        val selected = selectCirroHeaderTransition(
            listOf(
                slot("root"),
                slot("album", "root", moving = true),
                slot("artist", "album", moving = true, returning = true),
            ), "album",
        )
        assertEquals(CirroHeaderSelection("artist", "album", "artist", true), selected)
    }

    @Test
    fun newPushTakesOwnershipFromOlderReturningSibling() {
        val selected = selectCirroHeaderTransition(
            listOf(
                slot("root"),
                slot("old", "root", moving = true, returning = true),
                slot("new", "root", moving = true),
            ), "new",
        )
        assertEquals(CirroHeaderSelection("root", "new", "new", false), selected)
    }

    @Test
    fun stableReopenedSlotDoesNotUseOldExitingSibling() {
        val selected = selectCirroHeaderTransition(
            listOf(
                slot("root"),
                slot("other", "root", moving = true, returning = true),
                slot("reopened", "root", moving = true),
            ), "reopened",
        )
        assertEquals(CirroHeaderSelection("root", "reopened", "reopened", false), selected)
    }

    @Test
    fun idleUsesSameEndpointAndEmptyHostHasNoFrame() {
        assertEquals(
            CirroHeaderSelection("root", "root", null, false),
            selectCirroHeaderTransition(listOf(slot("root")), "root"),
        )
        assertNull(selectCirroHeaderTransition(emptyList(), null))
    }

    @Test
    fun headerProgressFollowsCommittedPageReturn() {
        assertEquals(.35f, cirroHeaderTransitionProgress(.65f, returning = true, callerSideExitProgress = null), .0001f)
        assertEquals(.85f, cirroHeaderTransitionProgress(.2f, returning = true, callerSideExitProgress = .85f), .0001f)
    }

    @Test
    fun headerProgressFollowsPageAndCardTransitionsAndClamps() {
        assertEquals(.5f, cirroHeaderTransitionProgress(.5f, returning = false, callerSideExitProgress = null), .0001f)
        assertEquals(.25f, cirroHeaderTransitionProgress(.8f, returning = true, callerSideExitProgress = .25f), .0001f)
        assertEquals(1f, cirroHeaderTransitionProgress(1.2f, returning = false, callerSideExitProgress = null), .0001f)
    }
}
