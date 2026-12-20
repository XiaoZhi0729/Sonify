package yos.music.player.code.utils.lrc

import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricCaptionToggleTest {

    @Test
    fun shortTapRemembersBothAndRestoresBoth() {
        val off = nextCaptionToggleState(
            showTranslation = true,
            showPhonetic = true,
            lastActiveMask = CAPTION_MASK_TRANSLATION,
        )
        assertFalse(off.showTranslation)
        assertFalse(off.showPhonetic)
        assertEquals(CAPTION_MASK_ALL, off.lastActiveMask)

        val restored = nextCaptionToggleState(
            showTranslation = off.showTranslation,
            showPhonetic = off.showPhonetic,
            lastActiveMask = off.lastActiveMask,
        )
        assertTrue(restored.showTranslation)
        assertTrue(restored.showPhonetic)
        assertEquals(CAPTION_MASK_ALL, restored.lastActiveMask)
    }

    @Test
    fun shortTapRemembersPhoneticOnlyAndRestoresPhoneticOnly() {
        val off = nextCaptionToggleState(
            showTranslation = false,
            showPhonetic = true,
            lastActiveMask = CAPTION_MASK_TRANSLATION,
        )
        assertFalse(off.showTranslation)
        assertFalse(off.showPhonetic)
        assertEquals(CAPTION_MASK_PHONETIC, off.lastActiveMask)

        val restored = nextCaptionToggleState(
            showTranslation = false,
            showPhonetic = false,
            lastActiveMask = off.lastActiveMask,
        )
        assertFalse(restored.showTranslation)
        assertTrue(restored.showPhonetic)
        assertEquals(CAPTION_MASK_PHONETIC, restored.lastActiveMask)
    }

    @Test
    fun shortTapWithZeroOrInvalidMaskDefaultsToTranslationOnly() {
        val restoredZero = nextCaptionToggleState(
            showTranslation = false,
            showPhonetic = false,
            lastActiveMask = 0,
        )
        assertTrue(restoredZero.showTranslation)
        assertFalse(restoredZero.showPhonetic)
        assertEquals(CAPTION_MASK_TRANSLATION, restoredZero.lastActiveMask)

        val restoredInvalid = nextCaptionToggleState(
            showTranslation = false,
            showPhonetic = false,
            lastActiveMask = 1 shl 5,
        )
        assertTrue(restoredInvalid.showTranslation)
        assertFalse(restoredInvalid.showPhonetic)
        assertEquals(CAPTION_MASK_TRANSLATION, restoredInvalid.lastActiveMask)
    }

    @Test
    fun resolveAvailabilityForEntriesHandlesBlankAndMixedTracks() {
        val romanOnly = listOf(
            LyricEntry(
                mainLyric = listOf(1000f to "夢"),
                translation = "   ",
                romanization = "yume",
            )
        )
        val a1 = resolveCaptionAvailability(romanOnly)
        assertFalse(a1.hasTranslation)
        assertTrue(a1.hasPhonetic)

        val transOnly = listOf(
            LyricEntry(
                mainLyric = listOf(1000f to "夢"),
                translation = "梦",
                romanization = "",
            )
        )
        val a2 = resolveCaptionAvailability(transOnly)
        assertTrue(a2.hasTranslation)
        assertFalse(a2.hasPhonetic)

        val both = romanOnly + transOnly
        val a3 = resolveCaptionAvailability(both)
        assertTrue(a3.hasTranslation)
        assertTrue(a3.hasPhonetic)

        val none = resolveCaptionAvailability(emptyList())
        assertFalse(none.hasTranslation)
        assertFalse(none.hasPhonetic)
    }

    @Test
    fun resolveAvailabilityPrefersRichSyncedLyricsOverEntries() {
        val entriesWithBoth = listOf(
            LyricEntry(
                mainLyric = listOf(1000f to "夢"),
                translation = "梦",
                romanization = "yume",
            )
        )
        val richOnlyPhonetic = SyncedLyrics(
            lines = listOf(
                KaraokeLine.MainKaraokeLine(
                    syllables = listOf(KaraokeSyllable("夢", 1000, 2000)),
                    translation = null,
                    phonetic = "yume",
                    alignment = KaraokeAlignment.Start,
                    start = 1000,
                    end = 2000,
                )
            )
        )
        val a1 = resolveCaptionAvailability(entriesWithBoth, richOnlyPhonetic)
        assertFalse(a1.hasTranslation)
        assertTrue(a1.hasPhonetic)

        val richSyncedLine = SyncedLyrics(
            lines = listOf(
                SyncedLine(
                    content = "Hello",
                    translation = "你好",
                    phonetic = null,
                    start = 1000,
                    end = 2000,
                )
            )
        )
        val a2 = resolveCaptionAvailability(emptyList(), richSyncedLine)
        assertTrue(a2.hasTranslation)
        assertFalse(a2.hasPhonetic)
    }
}
