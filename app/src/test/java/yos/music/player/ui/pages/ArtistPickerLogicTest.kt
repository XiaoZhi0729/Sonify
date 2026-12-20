package yos.music.player.ui.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.ui.widgets.basic.resolveArtistChoices
import yos.music.player.ui.widgets.basic.resolveArtistPopoverDarkPolarity

class ArtistPickerLogicTest {

    @Test
    fun singleArtistReturnsSingletonList() {
        assertEquals(listOf("周杰伦"), resolveArtistChoices("周杰伦"))
        assertEquals(listOf("Taylor Swift"), resolveArtistChoices("  Taylor Swift  "))
    }

    @Test
    fun multipleArtistsSplitAcrossSupportedDelimiters() {
        assertEquals(listOf("周杰伦", "方文山"), resolveArtistChoices("周杰伦、方文山"))
        assertEquals(listOf("A", "B", "C"), resolveArtistChoices("A / B / C"))
        assertEquals(listOf("A", "B"), resolveArtistChoices("A & B"))
        assertEquals(listOf("A", "B"), resolveArtistChoices("A; B"))
        assertEquals(listOf("A", "B"), resolveArtistChoices("A；B"))
        assertEquals(listOf("A", "B"), resolveArtistChoices("A, B"))
    }

    @Test
    fun deduplicatesCaseInsensitivelyAndPreservesOrder() {
        assertEquals(
            listOf("Taylor Swift", "Ed Sheeran"),
            resolveArtistChoices("Taylor Swift、taylor swift、Ed Sheeran、ED SHEERAN")
        )
    }

    @Test
    fun ignoresNullBlankEmptySegmentsAndPlaceholder() {
        assertEquals(emptyList<String>(), resolveArtistChoices(null))
        assertEquals(emptyList<String>(), resolveArtistChoices(""))
        assertEquals(emptyList<String>(), resolveArtistChoices("   "))
        assertEquals(emptyList<String>(), resolveArtistChoices(defaultArtistsName))
        assertEquals(
            listOf("周杰伦", "蔡依林"),
            resolveArtistChoices("周杰伦、 、$defaultArtistsName、蔡依林")
        )
    }

    @Test
    fun resolvesDarkPolarityFromPrecomputedLuminance() {
        assertTrue(resolveArtistPopoverDarkPolarity(null))
        assertTrue(resolveArtistPopoverDarkPolarity(0.15f))
        assertTrue(resolveArtistPopoverDarkPolarity(0.50f))
        assertFalse(resolveArtistPopoverDarkPolarity(0.52f))
        assertFalse(resolveArtistPopoverDarkPolarity(0.75f))
    }
}
