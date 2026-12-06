package yos.music.player.ui.widgets.lyricshare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSharePolicyTest {

    private fun line(
        text: String,
        start: Int = 0,
        end: Int = 1000,
        translation: String? = null,
    ): ShareableLyricLine = ShareableLyricLine(
        text = text,
        translation = translation,
        startMs = start,
        endMs = end,
    )

    @Test
    fun allowsNonContiguousSelectionWithinLimits() {
        val lines = listOf(
            line("You are somebody that I don't know"),
            line("But you're taking shots at me like it's Patron"),
            line("And I'm just like, Damn, it's 7:00 a.m."),
            line("Say it in the street, that's a knock-out"),
        )
        // Skip line 1 and select line 0 + line 2 directly
        val firstTap = resolveSelectionTapFromModels(lines, setOf(0), targetIndex = 2)
        assertEquals(LyricsShareTapResult.Updated(setOf(0, 2)), firstTap)

        // Deselect line 0 -> keeps line 2
        val deselect = resolveSelectionTapFromModels(lines, setOf(0, 2), targetIndex = 0)
        assertEquals(LyricsShareTapResult.Updated(setOf(2)), deselect)

        // Clicking the only remaining selected line keeps it selected (never empty)
        val keepLast = resolveSelectionTapFromModels(lines, setOf(2), targetIndex = 2)
        assertEquals(LyricsShareTapResult.Updated(setOf(2)), keepLast)
    }

    @Test
    fun triggersReplaceWhenCharacterLimitExceeded() {
        val lines = listOf(
            line("A".repeat(120)),
            line("B".repeat(100)),
            line("C".repeat(60)),
        )
        // 120 + 1 + 100 = 221 <= 240
        assertTrue(canSelectLineFromModels(lines, setOf(0), targetIndex = 1, charLimit = 240))
        val added = resolveSelectionTapFromModels(lines, setOf(0), targetIndex = 1, charLimit = 240)
        assertEquals(LyricsShareTapResult.Updated(setOf(0, 1)), added)

        // 221 + 1 + 60 = 282 > 240 -> dimmed & requires replace
        assertFalse(canSelectLineFromModels(lines, setOf(0, 1), targetIndex = 2, charLimit = 240))
        val over = resolveSelectionTapFromModels(lines, setOf(0, 1), targetIndex = 2, charLimit = 240)
        assertEquals(
            LyricsShareTapResult.RequiresReplace(targetIndex = 2, reason = LyricsShareLimitReason.CHAR_LIMIT),
            over,
        )
    }

    @Test
    fun triggersReplaceWhenLineLimitExceeded() {
        val lines = (0 until 12).map { line("Line $it") }
        val initial = (0 until LyricsShareLineLimit).toSet()
        assertFalse(canSelectLineFromModels(lines, initial, targetIndex = 10))
        val over = resolveSelectionTapFromModels(lines, initial, targetIndex = 10)
        assertEquals(
            LyricsShareTapResult.RequiresReplace(targetIndex = 10, reason = LyricsShareLimitReason.LINE_LIMIT),
            over,
        )
    }

    @Test
    fun longPressExtendsRangeUpToLimits() {
        val lines = (0 until 6).map { line("Short $it") }
        val extended = extendSelectionRangeFromModels(lines, setOf(1), targetIndex = 4)
        assertEquals(setOf(1, 2, 3, 4), extended)
    }

    @Test
    fun resolvesClosestNonBlankLineAtPosition() {
        val lines = listOf(
            line("   ", start = 0, end = 1000),
            line("First verse", start = 1000, end = 4000),
            line("Second verse", start = 5000, end = 8000),
        )

        assertEquals(1, lyricsShareLineIndexAtPosition(lines, positionMs = 2500))
        assertEquals(2, lyricsShareLineIndexAtPosition(lines, positionMs = 4800))
    }

    @Test
    fun buildsCleanPlainTextWithAttribution() {
        val lines = listOf(
            line("Hello world", translation = "你好世界"),
            line("Second line"),
        )
        val plain = buildSharePlainTextFromModels(lines, title = "Song", artist = "Artist", includeTranslation = true)
        assertEquals("Hello world\n你好世界\nSecond line\n\n——《Song》Artist", plain)
    }

    @Test
    fun computesExportDimensionsAndPreviewScale() {
        assertEquals(1080, lyricsShareExportWidth(false))
        assertEquals(2160, lyricsShareExportWidth(true))
        assertEquals(3f, lyricsShareExportDensity(false), 0.001f)
        assertEquals(6f, lyricsShareExportDensity(true), 0.001f)
        assertEquals(LyricsShareImageFormat.ULTRA_HDR_JPEG, lyricsShareImageFormat(true, sdkInt = 34))
        assertEquals(LyricsShareImageFormat.PNG, lyricsShareImageFormat(true, sdkInt = 33))
        assertEquals(
            0.5f,
            lyricsSharePreviewScale(availableWidth = 540, posterWidth = 1080, availableHeight = 1000, posterHeight = 1200),
            0.001f,
        )
    }
}
