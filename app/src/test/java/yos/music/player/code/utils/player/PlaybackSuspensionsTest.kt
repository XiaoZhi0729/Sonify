package yos.music.player.code.utils.player

import org.junit.Assert.*
import org.junit.Test

class PlaybackSuspensionsTest {
    @Test fun usbExitDoesNotCancelSleepRestriction() {
        val holds = PlaybackSuspensions()
        holds.add("usb_exclusive")
        holds.add("sleep_finish_current")
        holds.remove("usb_exclusive")
        assertTrue(holds.suspended)
        holds.remove("sleep_finish_current")
        assertFalse(holds.suspended)
    }

    @Test fun cancellingSleepDoesNotReenableCrossfadeDuringUsbPlayback() {
        val holds = PlaybackSuspensions()
        holds.add("usb_exclusive")
        holds.add("sleep_finish_current")
        holds.remove("sleep_finish_current")
        assertTrue(holds.suspended)
        assertFalse(holds.remove("sleep_watch_cleared"))
        assertTrue(holds.suspended)
    }

    @Test fun duplicateHoldIsIdempotentAndUnknownReleaseDoesNothing() {
        val holds = PlaybackSuspensions()
        assertTrue(holds.add("usb_exclusive"))
        assertFalse(holds.add("usb_exclusive"))
        assertFalse(holds.remove("sleep_finish_current"))
        assertTrue(holds.suspended)
        assertTrue(holds.remove("usb_exclusive"))
        assertFalse(holds.suspended)
    }
}
