package yos.music.player.code.utils.player

import org.junit.Assert.assertEquals
import org.junit.Test

class EqualizerPrefetchPolicyTest {
    @Test
    fun staleSilentPcmIsDiscardedEvenWhileTheGestureIsMoving() {
        for (stable in listOf(false, true)) {
            assertEquals(
                EqualizerPrefetchAction.DISCARD,
                equalizerPrefetchAction(3L, 4L, stable, audible = false),
            )
        }
    }

    @Test
    fun aDiscardedDeckWaitsForTheGestureThenCanBePreparedAgain() {
        assertEquals(EqualizerPrefetchAction.WAIT, equalizerPrefetchAction(null, 4L, false, false))
        assertEquals(EqualizerPrefetchAction.PREPARE, equalizerPrefetchAction(null, 4L, true, false))
        assertEquals(EqualizerPrefetchAction.KEEP, equalizerPrefetchAction(4L, 4L, true, false))
    }

    @Test
    fun effectiveRevisionAvoidsRebuildingForUnchangedSound() {
        assertEquals(EqualizerPrefetchAction.KEEP, equalizerPrefetchAction(4L, 4L, false, false))
    }

    @Test
    fun audibleMixesAndRecoveryAreNeverDiscardedForAnEqualizerChange() {
        for (stable in listOf(false, true)) {
            assertEquals(
                EqualizerPrefetchAction.KEEP,
                equalizerPrefetchAction(3L, 4L, stable, audible = true),
            )
        }
    }
}
