package yos.music.player.data.libraries

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import com.funny.data_saver.core.DataSaverInterface
import com.mocharealm.accompanist.lyrics.ui.motion.LyricsMotionStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMotionSettingsTest {
    @Test
    fun missingAndUnknownValuesUseLyricsXWithoutRewritingStorage() {
        for (stored in listOf(null, "", "unknown", "KASUMI", "1")) {
            val storage = Storage()
            if (stored != null) storage.values[KEY] = stored

            assertEquals(LyricsMotionStyle.LYRICS_X, LyricsMotionSettings(storage).style)
            assertTrue("Reading must not rewrite a future version's choice", storage.writes.isEmpty())
        }
    }

    @Test
    fun bothStylesPersistImmediatelyUsingStableValuesAndSurviveRecreation() {
        val storage = Storage()
        var settings = LyricsMotionSettings(storage)

        for ((style, stored) in listOf(
            LyricsMotionStyle.KASUMI to "kasumi",
            LyricsMotionStyle.LYRICS_X to "lyrics_x",
            LyricsMotionStyle.KASUMI to "kasumi",
        )) {
            settings.style = style
            assertEquals(stored, storage.values[KEY])
            assertEquals(KEY, storage.writes.last())
            settings = LyricsMotionSettings(storage)
            assertEquals(style, settings.style)
        }
        assertEquals(setOf(KEY), storage.values.keys)
    }

    @Test
    fun resetRestoresAndPersistsLyricsX() {
        val storage = Storage(mutableMapOf(KEY to "kasumi"))
        val settings = LyricsMotionSettings(storage)

        settings.reset()

        assertEquals(LyricsMotionStyle.LYRICS_X, settings.style)
        assertEquals("lyrics_x", storage.values[KEY])
        assertEquals(LyricsMotionStyle.LYRICS_X, LyricsMotionSettings(storage).style)
    }

    @Test
    fun selectingAStyleInvalidatesPlayerAndSettingsConsumers() {
        val settings = LyricsMotionSettings(Storage())
        val invalidated = mutableSetOf<String>()
        val observer = SnapshotStateObserver { it() }
        observer.start()
        try {
            observer.observeReads("player", { invalidated += it }) { settings.style }
            observer.observeReads("settings", { invalidated += it }) { settings.style }

            settings.style = LyricsMotionStyle.KASUMI
            Snapshot.sendApplyNotifications()

            assertEquals(setOf("player", "settings"), invalidated)
        } finally {
            observer.stop()
            observer.clear()
        }
    }

    private class Storage(
        val values: MutableMap<String, String> = mutableMapOf(),
    ) : DataSaverInterface() {
        val writes = mutableListOf<String>()
        override fun <T> saveData(key: String, data: T) {
            values[key] = data as String
            writes += key
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T> readData(key: String, default: T): T = (values[key] ?: default) as T

        override fun remove(key: String) {
            values.remove(key)
        }

        override fun contains(key: String): Boolean = values.containsKey(key)
    }

    private companion object {
        const val KEY = "settings_lyrics_motion_style"
    }
}
