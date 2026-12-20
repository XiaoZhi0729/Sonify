package yos.music.player.ui.theme

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GatedHapticFeedbackTest {

    private class RecordingHapticFeedback : HapticFeedback {
        val calls = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            calls.add(hapticFeedbackType)
        }
    }

    @Test
    fun forwardsEventsWhenEnabled() {
        val delegate = RecordingHapticFeedback()
        val gated = GatedHapticFeedback(delegate = delegate, isEnabled = { true })

        gated.performHapticFeedback(HapticFeedbackType.Confirm)
        gated.performHapticFeedback(HapticFeedbackType.LongPress)

        assertEquals(
            listOf(HapticFeedbackType.Confirm, HapticFeedbackType.LongPress),
            delegate.calls,
        )
    }

    @Test
    fun suppressesEventsWhenDisabled() {
        val delegate = RecordingHapticFeedback()
        val gated = GatedHapticFeedback(delegate = delegate, isEnabled = { false })

        gated.performHapticFeedback(HapticFeedbackType.Confirm)
        gated.performHapticFeedback(HapticFeedbackType.TextHandleMove)

        assertTrue(delegate.calls.isEmpty())
    }

    @Test
    fun reflectsDynamicStateToggleWithoutRecreation() {
        val delegate = RecordingHapticFeedback()
        var enabled = true
        val gated = GatedHapticFeedback(delegate = delegate, isEnabled = { enabled })

        gated.performHapticFeedback(HapticFeedbackType.Confirm)
        enabled = false
        gated.performHapticFeedback(HapticFeedbackType.LongPress)
        enabled = true
        gated.performHapticFeedback(HapticFeedbackType.ContextClick)

        assertEquals(
            listOf(HapticFeedbackType.Confirm, HapticFeedbackType.ContextClick),
            delegate.calls,
        )
    }
}
