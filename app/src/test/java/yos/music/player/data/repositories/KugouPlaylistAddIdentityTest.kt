package yos.music.player.data.repositories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KugouPlaylistAddIdentityTest {

    @Test
    fun `titlesLikelySameTrack rejects mismatched UGC collision title`() {
        assertFalse(
            titlesLikelySameTrack(
                expected = "On Wires",
                candidate = "Heroyam Slava (feat. Ricky Boy)",
            )
        )
    }

    @Test
    fun `titlesLikelySameTrack accepts matching track with punctuation or parenthetical suffix`() {
        assertTrue(titlesLikelySameTrack("On Wires", "On Wires"))
        assertTrue(titlesLikelySameTrack("On Wires", "On Wires (Explicit)"))
        assertTrue(titlesLikelySameTrack("On Wires (Bonus Track)", "On Wires"))
    }

    @Test
    fun `artistsLikelySameTrack distinguishes different artists`() {
        assertTrue(artistsLikelySameTrack("Carly Rae Jepsen", "Carly Rae Jepsen"))
        assertFalse(artistsLikelySameTrack("Carly Rae Jepsen", "YAÄTZIN、Ricky Boy"))
    }

    @Test
    fun `sanitizePlaylistTrackTitle strips protocol delimiters`() {
        assertEquals("A B C", sanitizePlaylistTrackTitle("A|B,C"))
    }
}
