package yos.music.player.data.libraries

import com.funny.data_saver.core.DataSaverInterface
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import yos.music.player.code.equalizer.EqualizerConfiguration

@OptIn(ExperimentalCoroutinesApi::class)
class EqualizerSettingsTest {
    @Test fun `live edits publish immediately but save one complete latest snapshot`() = runTest {
        val storage = Storage()
        val published = mutableListOf<EqualizerConfiguration>()
        val settings = EqualizerSettings(storage, backgroundScope) { published += it }
        settings.preload()
        settings.setEnabled(true)
        val initialWrites = storage.writes
        repeat(10) { settings.setBand(2, it.toFloat()) }
        assertEquals(9f, published.last().gainsDb[2])
        assertEquals(initialWrites, storage.writes)
        runCurrent()
        advanceTimeBy(250)
        runCurrent()
        assertEquals(initialWrites + 1, storage.writes)
        val restored = EqualizerStateCodec.decode(storage.value)
        assertTrue(restored.config.enabled)
        assertEquals("custom", restored.selectedPresetId)
        assertEquals(9f, restored.config.gainsDb[2])
    }

    @Test fun `flush survives leaving while a debounce is pending`() = runTest {
        val storage = Storage()
        val settings = EqualizerSettings(storage, backgroundScope) {}
        settings.setBand(4, 2.26f)
        settings.setPreamp(-3.14f)
        settings.flush()
        assertEquals(2.3f, EqualizerStateCodec.decode(storage.value).config.gainsDb[4])
        assertEquals(-3.1f, EqualizerStateCodec.decode(storage.value).config.preampDb)
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, storage.writes)
    }

    @Test fun `reset cancels pending writes and cannot resurrect deleted presets`() = runTest {
        val storage = Storage()
        val published = mutableListOf<EqualizerConfiguration>()
        val settings = EqualizerSettings(storage, backgroundScope) { published += it }
        settings.setEnabled(true)
        settings.setBand(0, 8f)
        assertTrue(settings.savePreset("My bass"))
        settings.setBand(1, 9f)
        runCurrent()
        storage.value = "" // Same ordering as the global settings clear.
        settings.resetAll()
        val writesAtReset = storage.writes
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(writesAtReset, storage.writes)
        assertEquals(EqualizerState(), EqualizerStateCodec.decode(storage.value))
        assertEquals(EqualizerConfiguration(), published.last())
    }

    @Test fun `built in selection is one publication and retains the last manual draft`() = runTest {
        val published = mutableListOf<EqualizerConfiguration>()
        val settings = EqualizerSettings(Storage(), backgroundScope) { published += it }
        settings.setBand(0, 3.5f)
        settings.setPreamp(-2f)
        settings.setEnabled(true)
        val before = published.size
        settings.selectPreset("bass_boost")
        assertEquals(before + 1, published.size)
        assertEquals(7f, published.last().gainsDb[0])
        assertEquals(-6f, published.last().preampDb)
        settings.selectPreset("custom")
        assertEquals(3.5f, settings.state.value.config.gainsDb[0])
        assertEquals(-2f, settings.state.value.config.preampDb)
        assertTrue(settings.state.value.config.enabled)
        settings.resetCurve()
        assertTrue(settings.state.value.config.isFlat)
        assertTrue(settings.state.value.config.enabled)
        settings.selectPreset("custom")
        assertTrue("reset also resets the manual draft", settings.state.value.config.isFlat)
    }

    @Test fun `editing a saved preset does not overwrite it and explicit overwrite keeps its id`() = runTest {
        val storage = Storage()
        val settings = EqualizerSettings(storage, backgroundScope) {}
        settings.setBand(3, 4f)
        assertTrue(settings.savePreset("  Focus  "))
        val original = settings.state.value.savedPresets.single()
        settings.setBand(3, 6f)
        assertEquals("custom", settings.state.value.selectedPresetId)
        assertEquals(original.id, settings.state.value.editingPresetId)
        assertEquals(4f, settings.state.value.savedPresets.single().gainsDb[3])
        assertTrue(settings.savePreset("Focus", original.id))
        assertEquals(original.id, settings.state.value.savedPresets.single().id)
        assertEquals(6f, settings.state.value.savedPresets.single().gainsDb[3])
        assertFalse(settings.savePreset("focus"))
        assertFalse(settings.savePreset(""))
        assertFalse(settings.savePreset("x".repeat(41)))
        assertFalse(settings.savePreset("Missing", "user_missing"))
        assertTrue(settings.renamePreset(original.id, "Voice"))
        val recreated = EqualizerSettings(storage, backgroundScope) {}
        recreated.preload()
        assertEquals("Voice", recreated.state.value.savedPresets.single().name)
        assertEquals(6f, recreated.state.value.config.gainsDb[3])
    }

    @Test fun `deleting an active preset preserves its sound and supports undo`() = runTest {
        val settings = EqualizerSettings(Storage(), backgroundScope) {}
        settings.setEnabled(true)
        settings.setBand(8, -4f)
        settings.savePreset("Treble cut")
        val preset = settings.state.value.savedPresets.single()
        val sound = settings.state.value.config
        settings.deletePreset(preset.id)
        assertEquals(sound, settings.state.value.config)
        assertEquals("custom", settings.state.value.selectedPresetId)
        assertTrue(settings.state.value.canUndoDelete)
        assertNull(settings.state.value.editingPresetId)
        settings.undoDelete()
        assertEquals(preset, settings.state.value.savedPresets.single())
        assertFalse(settings.state.value.canUndoDelete)
    }

    @Test fun `malformed active data falls back safely while valid saved presets survive`() {
        val good = SavedEqualizerPreset("user_one", "Safe", -2f, List(10) { 1f })
        val encoded = EqualizerStateCodec.encode(EqualizerState(savedPresets = listOf(good)))
        val root = com.google.gson.JsonParser.parseString(encoded).asJsonObject
        root.add("config", com.google.gson.JsonArray())
        root.getAsJsonArray("presets").add(com.google.gson.JsonObject())
        val restored = EqualizerStateCodec.decode(root.toString())
        assertEquals(EqualizerConfiguration(), restored.config)
        assertEquals(listOf(good), restored.savedPresets)
        root.add("config", com.google.gson.JsonParser.parseString(
            """{"enabled":true,"preamp":0,"gains":["NaN",0,0,0,0,0,0,0,0,0]}"""
        ))
        assertEquals(EqualizerConfiguration(), EqualizerStateCodec.decode(root.toString()).config)
    }

    @Test fun `loading unknown data and background flush do not rewrite storage`() = runTest {
        for (raw in listOf("", "not json", """{"version":99}""")) {
            val storage = Storage(raw)
            val settings = EqualizerSettings(storage, backgroundScope) {}
            settings.preload()
            settings.flush()
            assertEquals(EqualizerState(), settings.state.value)
            assertEquals(0, storage.writes)
            assertEquals(raw, storage.value)
        }
    }

    @Test fun `invalid live input cannot change the saved curve`() = runTest {
        val settings = EqualizerSettings(Storage(), backgroundScope) {}
        settings.setBand(-1, 5f)
        settings.setBand(10, 5f)
        settings.setBand(3, Float.NaN)
        settings.setPreamp(Float.POSITIVE_INFINITY)
        assertEquals(EqualizerConfiguration(), settings.state.value.config)
        settings.setBand(2, 999f)
        settings.setPreamp(-999f)
        assertEquals(12f, settings.state.value.config.gainsDb[2])
        assertEquals(-12f, settings.state.value.config.preampDb)
    }

    private class Storage(initial: String = "") : DataSaverInterface() {
        var value = initial
        var writes = 0
        override fun <T> saveData(key: String, data: T) { value = data as String; writes++ }
        @Suppress("UNCHECKED_CAST")
        override fun <T> readData(key: String, default: T): T = value as T
        override fun remove(key: String) { value = "" }
        override fun contains(key: String) = value.isNotEmpty()
    }
}
