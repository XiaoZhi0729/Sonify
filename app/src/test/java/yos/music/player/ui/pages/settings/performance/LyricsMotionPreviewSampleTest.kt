package yos.music.player.ui.pages.settings.performance

import androidx.compose.ui.unit.Density
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.ui.widgets.computeLyricFocusBlurPx

class LyricsMotionPreviewSampleTest {
    @Test
    fun originalSampleHasEightTimedLinesWithinTwentyFourSeconds() {
        assertEquals(24_000, LyricsMotionPreviewDurationMs)
        val lines = lyricsMotionPreviewSyncedLyrics.lines.map { it as KaraokeLine.MainKaraokeLine }
        assertEquals(8, lines.size)
        assertTrue(lines.zipWithNext().all { (left, right) -> left.end <= right.start })
        assertTrue(lines.all { line ->
            line.start >= 0 && line.end <= LyricsMotionPreviewDurationMs && line.start < line.end &&
                line.syllables.all { it.start >= line.start && it.end <= line.end && it.start < it.end }
        })
        assertTrue("Leave a visible final animation tail", lines.last().end <= LyricsMotionPreviewDurationMs - 1_000)
    }

    @Test
    fun sampleExercisesWordTimingSustainsWrappingCaptionsAndVisibleInterlude() {
        val lines = lyricsMotionPreviewSyncedLyrics.lines.map { it as KaraokeLine.MainKaraokeLine }
        assertTrue(lines.all { it.syllables.size > 1 })
        assertTrue(lines.any { line -> line.syllables.any { it.end - it.start >= 1_200 } })
        val wrapped = lines.single { it.start == 4_000 }
        assertEquals(
            listOf("沿着雨后路面", "把心愿唱给云朵"),
            wrapped.syllables.joinToString("") { it.content }.split('\n'),
        )
        assertTrue(
            "The two rows retain word timing across the explicit break",
            wrapped.syllables.zipWithNext().all { (left, right) -> left.end == right.start },
        )
        assertEquals(4_000, wrapped.syllables.first().start)
        assertEquals(6_500, wrapped.syllables.last().end)
        assertTrue(lines.any { !it.translation.isNullOrBlank() })
        assertTrue(lines.any { !it.phonetic.isNullOrBlank() })
        assertTrue(
            "Interlude dots appear for gaps over 5 seconds",
            lines.zipWithNext().any { (left, right) -> right.start - left.end > 5_000 },
        )
    }

    @Test
    fun flamingoFocusBlurMatchesDensityScaledFormulaForPhoneAndTabletLandscape() {
        val density3x = Density(density = 3f)
        val (phoneDelta, phoneMax) = computeLyricFocusBlurPx(density3x, isTabletLandscape = false)
        assertEquals(7.5f, phoneDelta, 0.01f)
        assertEquals(27.0f, phoneMax, 0.01f)

        val (tabletDelta, tabletMax) = computeLyricFocusBlurPx(density3x, isTabletLandscape = true)
        assertEquals(11.25f, tabletDelta, 0.01f)
        assertEquals(40.5f, tabletMax, 0.01f)
    }
}
