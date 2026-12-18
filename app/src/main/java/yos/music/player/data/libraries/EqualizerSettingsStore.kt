package yos.music.player.data.libraries

import com.funny.data_saver.core.DataSaverInterface
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.UUID
import kotlin.math.round
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import yos.music.player.code.equalizer.EqualizerConfiguration
import yos.music.player.code.equalizer.EqualizerPreset
import yos.music.player.code.equalizer.EqualizerRuntime
import yos.music.player.data.SettingsSaver

data class SavedEqualizerPreset(
    val id: String,
    val name: String,
    val preampDb: Float,
    val gainsDb: List<Float>,
)

data class EqualizerState(
    val config: EqualizerConfiguration = EqualizerConfiguration(),
    val selectedPresetId: String = "flat",
    val draft: EqualizerConfiguration = EqualizerConfiguration(),
    val savedPresets: List<SavedEqualizerPreset> = emptyList(),
    val editingPresetId: String? = null,
    val canUndoDelete: Boolean = false,
)

/** All mutations and the small MMKV commits are serialized on the application main thread. */
internal class EqualizerSettings(
    private val saver: DataSaverInterface,
    private val scope: CoroutineScope,
    private val publish: (EqualizerConfiguration) -> Unit,
) {
    private val mutableState = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = mutableState.asStateFlow()
    private var loaded = false
    private var dirty = false
    private var pendingSave: Job? = null
    private var deleted: Pair<Int, SavedEqualizerPreset>? = null

    fun preload() {
        if (loaded) return
        loaded = true
        mutableState.value = EqualizerStateCodec.decode(saver.readData(KEY, ""))
        publish(state.value.config)
    }

    private fun update(next: EqualizerState, immediate: Boolean = false) {
        mutableState.value = next
        dirty = true
        publish(next.config)
        pendingSave?.cancel()
        pendingSave = null
        if (immediate) flush() else pendingSave = scope.launch {
            delay(250)
            pendingSave = null
            saver.saveData(KEY, EqualizerStateCodec.encode(state.value))
            dirty = false
        }
    }

    fun flush() {
        if (!loaded || !dirty) return
        pendingSave?.cancel()
        pendingSave = null
        saver.saveData(KEY, EqualizerStateCodec.encode(state.value))
        dirty = false
    }

    fun setEnabled(enabled: Boolean) {
        preload()
        update(state.value.copy(config = state.value.config.copy(enabled = enabled)), true)
    }

    private fun edit(configuration: EqualizerConfiguration) {
        val before = state.value
        val next = configuration.sanitized()
        val origin = before.editingPresetId
            ?: before.selectedPresetId.takeIf { id -> before.savedPresets.any { it.id == id } }
        update(before.copy(config = next, draft = next, selectedPresetId = "custom", editingPresetId = origin))
    }

    fun setBand(index: Int, value: Float) {
        preload()
        if (index !in 0..9 || !value.isFinite()) return
        edit(state.value.config.copy(gainsDb = state.value.config.gainsDb.toMutableList().apply {
            this[index] = tenth(value.coerceIn(-12f, 12f))
        }))
    }

    fun setPreamp(value: Float) {
        preload()
        if (value.isFinite()) edit(state.value.config.copy(preampDb = tenth(value.coerceIn(-12f, 6f))))
    }

    fun selectPreset(id: String) {
        preload()
        val before = state.value
        val curve = if (id == "custom") before.draft else {
            EqualizerPreset.entries.firstOrNull { it.id == id }?.let {
                EqualizerConfiguration(preampDb = it.preampDb, gainsDb = it.gainsDb)
            } ?: before.savedPresets.firstOrNull { it.id == id }?.let {
                EqualizerConfiguration(preampDb = it.preampDb, gainsDb = it.gainsDb)
            }
        } ?: return
        update(before.copy(
            config = curve.copy(enabled = before.config.enabled), selectedPresetId = id,
            editingPresetId = id.takeIf { target -> before.savedPresets.any { it.id == target } },
        ), true)
    }

    fun resetCurve() {
        preload()
        val before = state.value
        val curve = EqualizerConfiguration(enabled = before.config.enabled)
        update(before.copy(
            config = curve,
            draft = curve,
            selectedPresetId = "flat",
            editingPresetId = null,
        ), true)
    }

    fun savePreset(name: String, overwriteId: String? = null): Boolean {
        preload()
        val before = state.value
        val cleanName = name.trim()
        if (!validName(cleanName, overwriteId)) return false
        if (overwriteId != null && before.savedPresets.none { it.id == overwriteId }) return false
        val preset = SavedEqualizerPreset(
            overwriteId ?: "user_${UUID.randomUUID()}", cleanName,
            before.config.preampDb, before.config.gainsDb.toList(),
        )
        val list = if (overwriteId == null) before.savedPresets + preset
            else before.savedPresets.map { if (it.id == overwriteId) preset else it }
        update(before.copy(savedPresets = list, selectedPresetId = preset.id, editingPresetId = preset.id), true)
        return true
    }

    fun renamePreset(id: String, name: String): Boolean {
        preload()
        val cleanName = name.trim()
        if (!validName(cleanName, id) || state.value.savedPresets.none { it.id == id }) return false
        update(state.value.copy(savedPresets = state.value.savedPresets.map {
            if (it.id == id) it.copy(name = cleanName) else it
        }), true)
        return true
    }

    private fun validName(name: String, exceptId: String?) = name.length in 1..40 &&
        state.value.savedPresets.none { it.id != exceptId && it.name.equals(name, ignoreCase = true) }

    fun deletePreset(id: String) {
        preload()
        val before = state.value
        val index = before.savedPresets.indexOfFirst { it.id == id }
        if (index < 0) return
        deleted = index to before.savedPresets[index]
        val active = before.selectedPresetId == id
        update(before.copy(
            savedPresets = before.savedPresets.filterNot { it.id == id },
            selectedPresetId = if (active) "custom" else before.selectedPresetId,
            draft = if (active) before.config else before.draft,
            editingPresetId = before.editingPresetId?.takeUnless { it == id },
            canUndoDelete = true,
        ), true)
    }

    fun undoDelete() {
        preload()
        val (index, original) = deleted ?: return
        deleted = null
        val before = state.value
        var restored = original
        var suffix = 2
        while (before.savedPresets.any { it.name.equals(restored.name, ignoreCase = true) }) {
            restored = original.copy(name = original.name.take(32) + " (${suffix++})")
        }
        val list = before.savedPresets.toMutableList().apply { add(index.coerceAtMost(size), restored) }
        update(before.copy(savedPresets = list, canUndoDelete = false), true)
    }

    fun resetAll() {
        loaded = true
        deleted = null
        update(EqualizerState(), true)
    }

    companion object {
        const val KEY = "settings_audio_equalizer_v1"
        private fun tenth(value: Float) = round(value * 10f) / 10f
    }
}

/** One versioned snapshot, with explicit parsing so malformed values never reach a filter. */
internal object EqualizerStateCodec {
    fun encode(state: EqualizerState): String = JsonObject().apply {
        addProperty("version", 1)
        add("config", curve(state.config))
        add("draft", curve(state.draft))
        addProperty("selected", state.selectedPresetId)
        state.editingPresetId?.let { addProperty("editing", it) }
        add("presets", JsonArray().apply {
            state.savedPresets.forEach { preset ->
                add(curve(EqualizerConfiguration(preampDb = preset.preampDb, gainsDb = preset.gainsDb)).apply {
                    addProperty("id", preset.id)
                    addProperty("name", preset.name)
                })
            }
        })
    }.toString()

    private fun curve(config: EqualizerConfiguration) = JsonObject().apply {
        addProperty("enabled", config.enabled)
        addProperty("preamp", config.preampDb)
        add("gains", JsonArray().apply { config.gainsDb.forEach { add(it) } })
    }

    private fun readCurve(json: JsonObject): EqualizerConfiguration? = runCatching {
        val gains = json.getAsJsonArray("gains").map { it.asFloat }
        val preamp = json.get("preamp").asFloat
        if (gains.size != 10 || !preamp.isFinite() || gains.any { !it.isFinite() }) return null
        EqualizerConfiguration(json.get("enabled")?.asBoolean ?: false, preamp, gains).sanitized()
    }.getOrNull()

    fun decode(raw: String): EqualizerState = runCatching {
        if (raw.isBlank()) return EqualizerState()
        val root = JsonParser.parseString(raw).asJsonObject
        if (root.get("version")?.asInt != 1) return EqualizerState()
        val config = root.get("config")?.takeIf { it.isJsonObject }?.asJsonObject?.let(::readCurve)
            ?: EqualizerConfiguration()
        val draft = root.get("draft")?.takeIf { it.isJsonObject }?.asJsonObject?.let(::readCurve)
            ?: EqualizerConfiguration()
        val ids = mutableSetOf<String>()
        val names = mutableListOf<String>()
        val presets = root.get("presets")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { element -> runCatching {
            val item = element.asJsonObject
            val id = item.get("id").asString
            val name = item.get("name").asString.trim()
            val values = readCurve(item) ?: return@runCatching null
            if (!id.startsWith("user_") || name.length !in 1..40 ||
                id in ids || names.any { it.equals(name, ignoreCase = true) }) return@runCatching null
            ids += id
            names += name
            SavedEqualizerPreset(id, name, values.preampDb, values.gainsDb)
        }.getOrNull() } ?: emptyList()
        val selected = text(root, "selected")?.takeIf { id ->
            EqualizerPreset.entries.any { it.id == id } || presets.any { it.id == id }
        } ?: "custom"
        EqualizerState(config, selected, draft, presets,
            text(root, "editing")?.takeIf { id -> presets.any { it.id == id } })
    }.getOrDefault(EqualizerState())

    private fun text(root: JsonObject, key: String): String? = runCatching { root.get(key)?.asString }.getOrNull()
}

object EqualizerSettingsStore {
    private val settings by lazy {
        EqualizerSettings(SettingsSaver, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), EqualizerRuntime::publish)
    }
    val state: StateFlow<EqualizerState> get() = settings.state
    fun preload() = settings.preload()
    fun setEnabled(enabled: Boolean) = settings.setEnabled(enabled)
    fun setBand(index: Int, value: Float) = settings.setBand(index, value)
    fun setPreamp(value: Float) = settings.setPreamp(value)
    fun selectPreset(id: String) = settings.selectPreset(id)
    fun resetCurve() = settings.resetCurve()
    fun savePreset(name: String, overwriteId: String? = null) = settings.savePreset(name, overwriteId)
    fun renamePreset(id: String, name: String) = settings.renamePreset(id, name)
    fun deletePreset(id: String) = settings.deletePreset(id)
    fun undoDelete() = settings.undoDelete()
    fun flush() = settings.flush()
    fun resetAll() = settings.resetAll()
}
