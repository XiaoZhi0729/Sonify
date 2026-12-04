package yos.music.player.code.utils.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SinglePlayQueuePlanTest {

    @Test
    fun emptyQueue_preparesSingleSong() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = emptyList(),
            currentIndex = -1,
            targetMediaId = "kugou-online-a",
        )
        assertEquals(SinglePlayQueueAction.PrepareSingle, action)
    }

    @Test
    fun targetAlreadyPlayingAtCurrentIndex_seeksExisting() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = listOf("a", "b", "c"),
            currentIndex = 1,
            targetMediaId = "b",
        )
        assertEquals(SinglePlayQueueAction.SeekExisting(1), action)
    }

    @Test
    fun targetAlreadyEarlierInQueue_seeksExistingWithoutDuplicate() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = listOf("a", "b", "c", "d"),
            currentIndex = 3,
            targetMediaId = "a",
        )
        assertEquals(SinglePlayQueueAction.SeekExisting(0), action)
    }

    @Test
    fun targetAlreadyLaterInQueue_seeksExistingWithoutDuplicate() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = listOf("a", "b", "c", "d"),
            currentIndex = 0,
            targetMediaId = "c",
        )
        assertEquals(SinglePlayQueueAction.SeekExisting(2), action)
    }

    @Test
    fun targetNotInQueue_insertsImmediatelyAfterCurrentIndex() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = listOf("a", "b", "c"),
            currentIndex = 1,
            targetMediaId = "x",
        )
        assertEquals(SinglePlayQueueAction.InsertAndSeek(2), action)
    }

    @Test
    fun targetNotInQueue_whenPlayingLastSong_appendsAtTail() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = listOf("a", "b", "c"),
            currentIndex = 2,
            targetMediaId = "x",
        )
        assertEquals(SinglePlayQueueAction.InsertAndSeek(3), action)
    }

    @Test
    fun targetNotInQueue_whenCurrentIndexUnset_appendsAtTail() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = listOf("a", "b"),
            currentIndex = -1,
            targetMediaId = "x",
        )
        assertEquals(SinglePlayQueueAction.InsertAndSeek(2), action)
    }

    @Test
    fun nullTargetMediaId_insertsAfterCurrentIndex() {
        val action = resolveSinglePlayQueueAction(
            queueMediaIds = listOf("a", "b", "c"),
            currentIndex = 0,
            targetMediaId = null,
        )
        assertEquals(SinglePlayQueueAction.InsertAndSeek(1), action)
    }
}
