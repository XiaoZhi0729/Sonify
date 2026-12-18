package yos.music.player.code.equalizer

import org.junit.Assert.*
import org.junit.Test

class EqualizerRuntimeTest {
    @Test fun `only audible changes invalidate a standby deck`() {
        EqualizerRuntime.publish(EqualizerConfiguration())
        val start = EqualizerRuntime.revision
        val edited = EqualizerConfiguration(gainsDb = List(10) { 4f })
        EqualizerRuntime.publish(edited)
        assertEquals(start, EqualizerRuntime.revision)
        EqualizerRuntime.publish(edited.copy(enabled = true))
        assertEquals(start + 1, EqualizerRuntime.revision)
        assertFalse(EqualizerRuntime.isStable())
        EqualizerRuntime.publish(edited.copy(enabled = true))
        assertEquals(start + 1, EqualizerRuntime.revision)
        EqualizerRuntime.publish(edited.copy(enabled = false))
        assertEquals(start + 2, EqualizerRuntime.revision)
        EqualizerRuntime.publish(EqualizerConfiguration(enabled = true))
        assertEquals(start + 2, EqualizerRuntime.revision)
        EqualizerRuntime.publish(EqualizerConfiguration())
    }

    @Test fun `published curves are detached from mutable caller lists`() {
        val gains = MutableList(10) { 1f }
        EqualizerRuntime.publish(EqualizerConfiguration(gainsDb = gains))
        gains[0] = 12f
        assertEquals(1f, EqualizerRuntime.snapshot().gainsDb[0])
        EqualizerRuntime.publish(EqualizerConfiguration())
    }
}
