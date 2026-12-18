package yos.music.player.code.usb

import java.util.ArrayDeque
import java.util.concurrent.Executor
import org.junit.Assert.assertEquals
import org.junit.Test

class LatestValueDispatcherTest {
    @Test
    fun queuedUpdatesAreCoalescedToTheLatestValue() {
        val queue = ArrayDeque<Runnable>()
        val received = mutableListOf<Int>()
        val dispatcher = LatestValueDispatcher(Executor(queue::addLast), received::add)

        dispatcher.submit(1)
        dispatcher.submit(2)
        dispatcher.submit(3)

        assertEquals(1, queue.size)
        queue.removeFirst().run()
        assertEquals(listOf(3), received)
    }

    @Test
    fun clearDiscardsAnUpdateBeforeItIsConsumed() {
        val queue = ArrayDeque<Runnable>()
        val received = mutableListOf<Int>()
        val dispatcher = LatestValueDispatcher(Executor(queue::addLast), received::add)

        dispatcher.submit(1)
        dispatcher.clear()
        queue.removeFirst().run()

        assertEquals(emptyList<Int>(), received)
    }
}
