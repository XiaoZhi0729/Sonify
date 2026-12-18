package yos.music.player.ui.pages.settings.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EqualizerSettingsInputTest {
    private val bandRange = -12f..12f
    private val preampRange = -12f..6f

    @Test
    fun parsesSignedDecimalValuesAcrossLocales() {
        assertEquals(-6.5f, parseEqualizerGain("−6.5", bandRange)!!, 0f)
        assertEquals(3.25f, parseEqualizerGain("+3,25", bandRange)!!, 0f)
        assertEquals(0f, parseEqualizerGain(" 0 ", bandRange)!!, 0f)
    }

    @Test
    fun rejectsNonFiniteAndOutOfRangeValues() {
        listOf("NaN", "Infinity", "-Infinity", "12.1", "-12.1", "", "1,2,3").forEach {
            assertNull("$it should be invalid", parseEqualizerGain(it, bandRange))
        }
        assertNull(parseEqualizerGain("6.1", preampRange))
        assertEquals(6f, parseEqualizerGain("6", preampRange)!!, 0f)
    }
}
