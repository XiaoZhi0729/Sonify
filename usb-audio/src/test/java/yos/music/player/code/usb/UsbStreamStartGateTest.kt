package yos.music.player.code.usb

import org.junit.Assert.assertEquals
import org.junit.Test

class UsbStreamStartGateTest {
    @Test
    fun kernelHandoffRunsBeforeTheFirstStreamAndOnlyOnceAcrossRestarts() {
        val events = mutableListOf<String>()
        val gate = UsbStreamStartGate { events += "handoff" }

        gate.start { events += "start" }
        gate.start { events += "restart" }

        assertEquals(listOf("handoff", "start", "restart"), events)
    }

    @Test
    fun failedHandoffDoesNotStartTheStreamAndCanBeRetried() {
        val events = mutableListOf<String>()
        var firstAttempt = true
        val gate = UsbStreamStartGate {
            events += "handoff"
            if (firstAttempt) {
                firstAttempt = false
                error("handoff failed")
            }
        }

        runCatching { gate.start { events += "start" } }
        gate.start { events += "start" }

        assertEquals(listOf("handoff", "handoff", "start"), events)
    }
}
