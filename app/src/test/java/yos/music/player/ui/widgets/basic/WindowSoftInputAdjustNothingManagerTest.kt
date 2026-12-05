package yos.music.player.ui.widgets.basic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WindowSoftInputAdjustNothingManagerTest {

    private class FakeHostWindow(var softInputMode: Int?)

    private val adjustNothingMode = 48 // SOFT_INPUT_ADJUST_NOTHING | SOFT_INPUT_STATE_UNCHANGED (0x30)
    private val initialAdjustResize = 16 // SOFT_INPUT_ADJUST_RESIZE (0x10)
    private val initialAdjustPan = 32 // SOFT_INPUT_ADJUST_PAN (0x20)

    private fun newCoordinator() = SoftInputAdjustNothingCoordinator<FakeHostWindow>(
        readMode = { it.softInputMode },
        writeMode = { host, mode -> host.softInputMode = mode },
        targetMode = adjustNothingMode,
    )

    @Test
    fun `out-of-order release preserves adjustNothing for surviving owner and restores on last release`() {
        val coordinator = newCoordinator()
        val window = FakeHostWindow(initialAdjustResize)

        val leaseA = coordinator.acquire(window)
        assertEquals(adjustNothingMode, window.softInputMode)

        val leaseB = coordinator.acquire(window)
        assertEquals(adjustNothingMode, window.softInputMode)

        // Early disposal of A must NOT restore original mode while B is still active
        leaseA.release()
        assertEquals(adjustNothingMode, window.softInputMode)

        // Releasing B drops refCount 1 -> 0 and restores original mode saved on 0 -> 1
        leaseB.release()
        assertEquals(initialAdjustResize, window.softInputMode)
    }

    @Test
    fun `idempotent double release does not decrement refCount twice`() {
        val coordinator = newCoordinator()
        val window = FakeHostWindow(initialAdjustPan)

        val leaseA = coordinator.acquire(window)
        val leaseB = coordinator.acquire(window)

        leaseA.release()
        leaseA.release()
        assertEquals(adjustNothingMode, window.softInputMode)

        leaseB.release()
        assertEquals(initialAdjustPan, window.softInputMode)
    }

    @Test
    fun `reacquire after full release captures updated window softInputMode and isolates windows`() {
        val coordinator = newCoordinator()
        val windowA = FakeHostWindow(0)
        val windowB = FakeHostWindow(initialAdjustPan)

        val leaseA1 = coordinator.acquire(windowA)
        val leaseB1 = coordinator.acquire(windowB)
        assertEquals(adjustNothingMode, windowA.softInputMode)
        assertEquals(adjustNothingMode, windowB.softInputMode)

        leaseA1.release()
        assertEquals(0, windowA.softInputMode)
        assertEquals(adjustNothingMode, windowB.softInputMode)

        // External screen changes windowA to adjustResize before next overlay acquires
        windowA.softInputMode = initialAdjustResize
        val leaseA2 = coordinator.acquire(windowA)
        assertEquals(adjustNothingMode, windowA.softInputMode)

        leaseA2.release()
        assertEquals(initialAdjustResize, windowA.softInputMode)

        leaseB1.release()
        assertEquals(initialAdjustPan, windowB.softInputMode)
    }

    @Test
    fun `null initial softInputMode does not crash on release`() {
        val coordinator = newCoordinator()
        val window = FakeHostWindow(null)

        val lease = coordinator.acquire(window)
        assertEquals(adjustNothingMode, window.softInputMode)

        // Original was null, so releasing clears entry cleanly and leaves mode untouched
        lease.release()
        assertEquals(adjustNothingMode, window.softInputMode)

        window.softInputMode = null
        assertNull(window.softInputMode)
    }
}
