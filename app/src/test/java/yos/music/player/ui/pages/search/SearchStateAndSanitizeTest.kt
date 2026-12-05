package yos.music.player.ui.pages.search

import android.content.res.Configuration
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.objects.SearchDisplayMode
import yos.music.player.data.objects.SearchObject
import yos.music.player.data.repositories.KugouMvItem
import yos.music.player.ui.widgets.basic.sanitizeSearchFieldValue
import yos.music.player.ui.widgets.basic.sanitizeSearchInput

class SearchStateAndSanitizeTest {

    @Test
    fun `setDisplayMode keeps searchActive in sync with non-browse states`() {
        SearchObject.setDisplayMode(SearchDisplayMode.BROWSE)
        assertEquals(SearchDisplayMode.BROWSE, SearchObject.displayMode.value)
        assertFalse(SearchObject.searchActive.value)

        SearchObject.setDisplayMode(SearchDisplayMode.INPUT)
        assertEquals(SearchDisplayMode.INPUT, SearchObject.displayMode.value)
        assertTrue(SearchObject.searchActive.value)

        SearchObject.setDisplayMode(SearchDisplayMode.RESULTS)
        assertEquals(SearchDisplayMode.RESULTS, SearchObject.displayMode.value)
        assertTrue(SearchObject.searchActive.value)

        SearchObject.setDisplayMode(SearchDisplayMode.BROWSE)
        assertFalse(SearchObject.searchActive.value)
    }

    @Test
    fun `updateLastKnownImeHeightPx isolates portrait and landscape and ignores non-positive values`() {
        SearchObject.updateLastKnownImeHeightPx(Configuration.ORIENTATION_PORTRAIT, 920)
        SearchObject.updateLastKnownImeHeightPx(Configuration.ORIENTATION_LANDSCAPE, 540)
        SearchObject.updateLastKnownImeHeightPx(Configuration.ORIENTATION_PORTRAIT, 0)
        SearchObject.updateLastKnownImeHeightPx(Configuration.ORIENTATION_LANDSCAPE, -120)

        assertEquals(920, SearchObject.getLastKnownImeHeightPx(Configuration.ORIENTATION_PORTRAIT))
        assertEquals(540, SearchObject.getLastKnownImeHeightPx(Configuration.ORIENTATION_LANDSCAPE))
    }

    @Test
    fun `resetForNewSearch clears cached results and pagination cursors`() {
        SearchObject.songNextPage.intValue = 4
        SearchObject.songEndReached.value = true
        SearchObject.albumNextPage.intValue = 3
        SearchObject.albumEndReached.value = true
        SearchObject.playlistNextPage.intValue = 5
        SearchObject.playlistEndReached.value = true
        SearchObject.lyricNextPage.intValue = 3
        SearchObject.lyricEndReached.value = true
        SearchObject.mvNextPage.intValue = 6
        SearchObject.mvEndReached.value = true
        SearchObject.suggestions.value = listOf("abc")
        SearchObject.switchType(SearchObject.TYPE_MV)

        SearchObject.resetForNewSearch()

        assertEquals(2, SearchObject.songNextPage.intValue)
        assertFalse(SearchObject.songEndReached.value)
        assertEquals(2, SearchObject.albumNextPage.intValue)
        assertFalse(SearchObject.albumEndReached.value)
        assertEquals(2, SearchObject.playlistNextPage.intValue)
        assertFalse(SearchObject.playlistEndReached.value)
        assertEquals(2, SearchObject.lyricNextPage.intValue)
        assertFalse(SearchObject.lyricEndReached.value)
        assertEquals(2, SearchObject.mvNextPage.intValue)
        assertFalse(SearchObject.mvEndReached.value)
        assertTrue(SearchObject.suggestions.value.isEmpty())
        assertEquals(SearchObject.TYPE_SONG, SearchObject.currentType.value)
    }

    @Test
    fun `hasCachedResultsForFallback recognizes non-song tabs and empty search state`() {
        SearchObject.resetForNewSearch()
        SearchObject.status.value = "idle"
        assertFalse(SearchObject.hasCachedResultsForFallback())

        SearchObject.mvResults.value = listOf(
            KugouMvItem(
                mvId = 1L,
                mvHash = "mv1",
                title = "Test MV",
                artist = "Artist",
                durationSec = 180,
                coverUrl = null
            )
        )
        assertTrue(SearchObject.hasCachedResultsForFallback())

        SearchObject.resetForNewSearch()
        SearchObject.status.value = "empty"
        assertTrue(SearchObject.hasCachedResultsForFallback())

        SearchObject.status.value = "idle"
    }

    @Test
    fun `sanitizeSearchInput strips CR and LF newlines into spaces`() {
        assertEquals("周杰伦", sanitizeSearchInput("周杰伦"))
        assertEquals("hello world", sanitizeSearchInput("hello\nworld"))
        assertEquals("line1 line2 line3", sanitizeSearchInput("line1\r\nline2\rline3"))
    }

    @Test
    fun `sanitizeSearchFieldValue clamps selection and composition when CRLF shrinks text`() {
        val raw = "hello\r\nworld" // length = 12
        val withTailComposition = TextFieldValue(
            text = raw,
            selection = TextRange(raw.length),
            composition = TextRange(7, raw.length)
        )
        val cleaned = sanitizeSearchFieldValue(withTailComposition)
        assertEquals("hello world", cleaned.text) // length = 11
        assertEquals(TextRange(11), cleaned.selection)
        assertEquals(TextRange(7, 11), cleaned.composition)

        // Composition completely beyond sanitized end collapses to null instead of out-of-bounds range
        val outOfBoundsTail = TextFieldValue(
            text = "abc\r\n", // length = 5 -> "abc " length = 4
            selection = TextRange(5),
            composition = TextRange(4, 5)
        )
        val cleanedTail = sanitizeSearchFieldValue(outOfBoundsTail)
        assertEquals("abc ", cleanedTail.text)
        assertEquals(TextRange(4), cleanedTail.selection)
        assertNull(cleanedTail.composition)

        // Unchanged text preserves original TextFieldValue including composition
        val unchanged = TextFieldValue(
            text = "周杰伦",
            selection = TextRange(1, 3),
            composition = TextRange(0, 3)
        )
        assertEquals(unchanged, sanitizeSearchFieldValue(unchanged))
    }
}
