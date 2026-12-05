package yos.music.player.ui.pages.listentogether

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomSongPickerLayoutTest {

    @Test
    fun `owner picker retains usable results height and lifts confirm bar above IME on portrait`() {
        // 2400px screen, Large detent (top ~188px, chrome ~510px) => available ~1702px
        val standard = computeRoomSongPickerOwnerLayout(
            availableHeightPx = 1702,
            ownerBarHeightPx = 212,
            desiredClearancePx = 1050,
            minResultsHeightPx = 252,
        )
        assertEquals(1050, standard.appliedLiftPx)
        assertEquals(440, standard.resultsHeightPx)
        assertTrue(standard.resultsHeightPx >= 252)

        // Compact 2200px screen => available ~1534px
        val compact = computeRoomSongPickerOwnerLayout(
            availableHeightPx = 1534,
            ownerBarHeightPx = 212,
            desiredClearancePx = 1050,
            minResultsHeightPx = 252,
        )
        assertEquals(1050, compact.appliedLiftPx)
        assertEquals(272, compact.resultsHeightPx)
        assertTrue(compact.resultsHeightPx >= 252)
    }

    @Test
    fun `owner picker clamps IME lift in landscape so results list never collapses to zero`() {
        // Landscape 1080px screen, Large detent (top ~36px, chrome ~510px) => available ~534px
        val landscape = computeRoomSongPickerOwnerLayout(
            availableHeightPx = 534,
            ownerBarHeightPx = 212,
            desiredClearancePx = 540,
            minResultsHeightPx = 252,
        )
        assertEquals(70, landscape.appliedLiftPx)
        assertEquals(252, landscape.resultsHeightPx)
        assertTrue(landscape.resultsHeightPx >= 252)
    }
}
