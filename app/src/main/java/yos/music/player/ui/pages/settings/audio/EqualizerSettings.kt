package yos.music.player.ui.pages.settings.audio

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.kyant.capsule.ContinuousRoundedRectangle
import java.util.Locale
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.equalizer.EqualizerBands
import yos.music.player.code.equalizer.EqualizerConfiguration
import yos.music.player.code.equalizer.EqualizerPreset
import yos.music.player.code.equalizer.EqualizerResponse
import yos.music.player.code.equalizer.EqualizerRuntime
import yos.music.player.data.libraries.EqualizerSettingsStore
import yos.music.player.data.libraries.EqualizerState
import yos.music.player.data.libraries.SavedEqualizerPreset
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.LabelItem
import yos.music.player.ui.pages.settings.ListFooter
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.pages.settings.SwitchItem
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.ui.widgets.basic.SonifyDialogTextField
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.liquid.YosSlider
import yos.music.player.ui.widgets.mochi.MochiButton
import yos.music.player.ui.widgets.mochi.MochiButtonDefaults
import yos.music.player.ui.widgets.mochi.MochiButtonStyle
import yos.music.player.ui.widgets.mochi.mochiPressDeform

/** Read fast-changing values in the chart and individual controls, outside the page's list scope. */
@Composable
fun EqualizerSettings(navController: NavController) {
    EqualizerSettingsContent(onBack = { navController.popBackStackSafely() })
}

@Composable
internal fun EqualizerSettingsContent(onBack: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) EqualizerSettingsStore.flush()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            EqualizerSettingsStore.flush()
        }
    }
    var showPresets by remember { mutableStateOf(false) }
    var gainEdit by remember { mutableStateOf<GainEdit?>(null) }
    var nameEdit by remember { mutableStateOf<PresetNameEdit?>(null) }
    var manageId by remember { mutableStateOf<String?>(null) }

    SettingBackground {
        Title(
            title = stringResource(R.string.equalizer_title),
            onBack = onBack,
            titleHorizontalPadding = 34.5.dp,
            rightBarIcon = {
                TitleBarIcon(
                    icon = Icons.Rounded.RestartAlt,
                    contentDescription = stringResource(R.string.equalizer_reset_curve),
                    onBack = EqualizerSettingsStore::resetCurve,
                )
            },
        ) {
            item("equalizer-enabled") { EqualizerEnabledSection() }
            item("equalizer-response") {
                GroupSpacer()
                ListHeader(stringResource(R.string.equalizer_response))
                EqualizerResponseCard()
            }
            item("equalizer-presets") {
                GroupSpacer()
                ListHeader(stringResource(R.string.equalizer_preset))
                EqualizerPresetSection(
                    onChoose = { showPresets = true },
                    onSave = { nameEdit = PresetNameEdit() },
                    onManage = { manageId = it },
                )
            }
            item("equalizer-preamp") {
                GroupSpacer()
                ListHeader(stringResource(R.string.equalizer_preamp))
                EqualizerCard { EqualizerGainRow(index = null, onEdit = { gainEdit = it }) }
                ListFooter(stringResource(R.string.equalizer_preamp_hint))
            }
            item("equalizer-bands-header") {
                GroupSpacer()
                ListHeader(stringResource(R.string.equalizer_bands))
            }
            items(10, key = { "equalizer-band-$it" }) { index ->
                val corner = 20.dp
                EqualizerCard(
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = if (index < 9) 3.5.dp else 0.dp),
                    shape = ContinuousRoundedRectangle(
                        topStart = if (index == 0) corner else 5.dp,
                        topEnd = if (index == 0) corner else 5.dp,
                        bottomStart = if (index == 9) corner else 5.dp,
                        bottomEnd = if (index == 9) corner else 5.dp,
                    ),
                ) { EqualizerGainRow(index = index, onEdit = { gainEdit = it }) }
            }
            item("equalizer-footer") {
                ListFooter(stringResource(R.string.equalizer_edit_hint))
                GroupSpacer()
            }
        }

        if (showPresets) EqualizerPresetPicker { showPresets = false }
        gainEdit?.let { edit -> EqualizerGainDialog(edit) { gainEdit = null } }
        nameEdit?.let { edit -> EqualizerNameDialog(edit) { nameEdit = null } }
        manageId?.let { id ->
            EqualizerManageDialog(
                id = id,
                onDismiss = { manageId = null },
                onRename = { preset -> manageId = null; nameEdit = PresetNameEdit(preset.id, preset.name) },
            )
        }
    }
}

@Composable
private fun EqualizerCard(
    modifier: Modifier = Modifier.padding(horizontal = 16.dp),
    shape: ContinuousRoundedRectangle = ContinuousRoundedRectangle(20.dp),
    content: @Composable () -> Unit,
) = RoundColumn(modifier = modifier.fillMaxWidth(), shape = shape, content = content)

@Composable
private fun EqualizerEnabledSection() {
    val enabled by equalizerValue("enabled") { it.config.enabled }
    EqualizerCard {
        SwitchItem(
            title = stringResource(R.string.equalizer_enabled),
            desc = stringResource(if (enabled) R.string.equalizer_enabled_hint else R.string.equalizer_disabled_hint),
            checkedLambda = { enabled },
            onClick = { EqualizerSettingsStore.setEnabled(!enabled) },
        )
    }
}

private data class ResponsePlot(val compensation: Double, val values: List<Float>, val maximumHz: Double)

@Composable
private fun EqualizerResponseCard() {
    val config by equalizerValue("response") { it.config }
    val sampleRate by EqualizerRuntime.sampleRate.collectAsState()
    val plot by produceState<ResponsePlot?>(null, config, sampleRate) {
        value = withContext(Dispatchers.Default) {
            val maximum = minOf(20_000.0, sampleRate * 0.49).coerceAtLeast(21.0)
            val compensation = EqualizerResponse.compensationDb(config, sampleRate)
            val values = (0..160).map { point ->
                val frequency = 20.0 * (maximum / 20.0).pow(point / 160.0)
                (EqualizerResponse.responseDb(config, sampleRate, frequency, includeCompensation = false) - compensation).toFloat()
            }
            ResponsePlot(compensation, values, maximum)
        }
    }
    val foreground = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    val grid = foreground.copy(alpha = 0.10f)
    val description = stringResource(R.string.equalizer_response_description)
    EqualizerCard {
        Column(Modifier.padding(horizontal = 18.5.dp, vertical = 16.dp)) {
            Text(
                stringResource(if (config.enabled) R.string.equalizer_response_active else R.string.equalizer_response_preview),
                color = primary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            )
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.height(142.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("+12", fontSize = 10.sp, color = foreground.copy(alpha = 0.45f))
                    Spacer(Modifier.weight(1f))
                    Text("0", fontSize = 10.sp, color = foreground.copy(alpha = 0.45f))
                    Spacer(Modifier.weight(2f))
                    Text("−24", fontSize = 10.sp, color = foreground.copy(alpha = 0.45f))
                }
                Canvas(Modifier.weight(1f).height(142.dp).semantics { contentDescription = description }) {
                    listOf(0f, 1f / 3f, 2f / 3f, 1f).forEach { y ->
                        drawLine(grid, Offset(0f, size.height * y), Offset(size.width, size.height * y), 1.dp.toPx())
                    }
                    for (column in 0..4) {
                        val x = size.width * column / 4f
                        drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    }
                    plot?.values?.let { values ->
                        val path = Path()
                        values.forEachIndexed { index, db ->
                            val x = size.width * index / values.lastIndex
                            val y = size.height * (12f - db.coerceIn(-24f, 12f)) / 36f
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, primary, style = Stroke(width = 2.5.dp.toPx()))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("20 Hz", "1 kHz", formatFrequency(plot?.maximumHz ?: 20_000.0)).forEach {
                    Text(it, fontSize = 10.sp, color = foreground.copy(alpha = 0.45f))
                }
            }
            Text(
                stringResource(R.string.equalizer_auto_headroom, formatDb(-(plot?.compensation ?: 0.0).toFloat())),
                modifier = Modifier.padding(top = 14.dp), fontSize = 13.sp, color = foreground.copy(alpha = 0.65f),
            )
            Text(
                stringResource(R.string.equalizer_effective_preamp, formatDb(config.preampDb - (plot?.compensation ?: 0.0).toFloat())),
                modifier = Modifier.padding(top = 3.dp), fontSize = 13.sp, color = foreground.copy(alpha = 0.65f),
            )
        }
    }
}

private data class PresetSummary(
    val selectedId: String,
    val saved: List<SavedEqualizerPreset>,
    val editingId: String?,
    val canUndo: Boolean,
)

@Composable
private fun EqualizerPresetSection(onChoose: () -> Unit, onSave: () -> Unit, onManage: (String) -> Unit) {
    val summary by equalizerValue("preset-summary") {
        PresetSummary(it.selectedPresetId, it.savedPresets, it.editingPresetId, it.canUndoDelete)
    }
    val managed = summary.saved.firstOrNull { it.id == (summary.editingId ?: summary.selectedId) }
    EqualizerCard {
        LabelItem(
            title = selectedPresetLabel(summary.selectedId, summary.saved),
            desc = stringResource(R.string.equalizer_choose_preset),
            showArrow = false,
            onClick = onChoose,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EqualizerButton(stringResource(R.string.equalizer_save_preset), Modifier.weight(1f), primary = true, onClick = onSave)
            if (managed != null) EqualizerButton(stringResource(R.string.equalizer_manage_preset), Modifier.weight(1f), onClick = { onManage(managed.id) })
        }
        if (summary.canUndo) {
            Divider()
            LabelItem(
                title = stringResource(R.string.equalizer_preset_deleted),
                trailingValue = { stringResource(R.string.equalizer_undo) },
                showArrow = false,
                onClick = EqualizerSettingsStore::undoDelete,
            )
        }
    }
}

private data class GainEdit(val index: Int?, val value: Float)
private data class PresetNameEdit(val renameId: String? = null, val initialName: String = "")

@Composable
private fun EqualizerGainRow(index: Int?, onEdit: (GainEdit) -> Unit) {
    val value by equalizerValue("gain-$index") { if (index == null) it.config.preampDb else it.config.gainsDb[index] }
    val sampleRate by EqualizerRuntime.sampleRate.collectAsState()
    val title = if (index == null) stringResource(R.string.equalizer_preamp) else formatFrequency(EqualizerBands.frequenciesHz[index])
    val valueLabel = formatDb(value)
    val editLabel = stringResource(R.string.equalizer_edit_gain, title, valueLabel)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp, vertical = 9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Box(
                Modifier.defaultMinSize(minHeight = 44.dp).mochiPressDeform().clickable(role = Role.Button) { onEdit(GainEdit(index, value)) }
                    .semantics { contentDescription = editLabel }.testTag("equalizer-value-${index ?: "preamp"}").padding(start = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(valueLabel, color = MaterialTheme.colorScheme.primary, fontSize = 15.sp) }
        }
        YosSlider(
            value = { value },
            onValueChange = { if (index == null) EqualizerSettingsStore.setPreamp(it) else EqualizerSettingsStore.setBand(index, it) },
            valueRange = if (index == null) -12f..6f else -12f..12f,
            origin = 0f,
            onValueChangeFinished = EqualizerSettingsStore::flush,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = title }.testTag("equalizer-slider-${index ?: "preamp"}"),
        )
        if (index != null && EqualizerBands.frequenciesHz[index] >= sampleRate * 0.49) {
            Text(stringResource(R.string.equalizer_band_unavailable), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun EqualizerGainDialog(edit: GainEdit, onDismiss: () -> Unit) {
    var text by remember(edit) { mutableStateOf(String.format(Locale.getDefault(), "%.1f", edit.value)) }
    val range = if (edit.index == null) -12f..6f else -12f..12f
    val parsed = parseEqualizerGain(text, range)
    val title = if (edit.index == null) stringResource(R.string.equalizer_preamp) else formatFrequency(EqualizerBands.frequenciesHz[edit.index])
    fun apply(value: Float) {
        if (edit.index == null) EqualizerSettingsStore.setPreamp(value) else EqualizerSettingsStore.setBand(edit.index, value)
        EqualizerSettingsStore.flush()
        onDismiss()
    }
    SonifyDialog(
        title = title,
        onDismissRequest = onDismiss,
        positiveContent = stringResource(R.string.equalizer_apply),
        onPositive = { parsed?.let(::apply) },
        positiveEnabled = parsed != null,
        closeOnPositive = false,
        negativeContent = stringResource(R.string.common_cancel),
        onNegative = onDismiss,
        tertiaryContent = stringResource(R.string.equalizer_zero),
        onTertiary = { apply(0f) },
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SonifyDialogTextField(
                    text,
                    { text = it },
                    stringResource(R.string.equalizer_gain_placeholder),
                    Modifier.fillMaxWidth().testTag("equalizer-gain-input"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text(stringResource(R.string.equalizer_gain_range, formatDb(range.start), formatDb(range.endInclusive)), fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
                if (parsed == null) Text(stringResource(R.string.equalizer_invalid_gain), fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

internal fun parseEqualizerGain(text: String, range: ClosedFloatingPointRange<Float>): Float? =
    text.trim().replace('−', '-').replace('，', ',').replace(',', '.').toFloatOrNull()
        ?.takeIf { it.isFinite() && it in range }

@Composable
private fun EqualizerPresetPicker(onDismiss: () -> Unit) {
    val summary by equalizerValue("preset-picker") { it.selectedPresetId to it.savedPresets }
    SonifyDialog(
        title = stringResource(R.string.equalizer_choose_preset),
        onDismissRequest = onDismiss,
        positiveContent = stringResource(R.string.equalizer_done),
        onPositive = onDismiss,
        wide = true,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        content = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                PresetGroupLabel(stringResource(R.string.equalizer_builtin_presets))
                EqualizerPreset.entries.filter { it != EqualizerPreset.Custom }.forEach { preset ->
                    EqualizerPresetRow(stringResource(presetLabel(preset.id)), summary.first == preset.id) {
                        EqualizerSettingsStore.selectPreset(preset.id)
                        onDismiss()
                    }
                }
                PresetGroupLabel(stringResource(R.string.equalizer_your_presets))
                EqualizerPresetRow(stringResource(R.string.equalizer_custom), summary.first == "custom") {
                    EqualizerSettingsStore.selectPreset("custom")
                    onDismiss()
                }
                summary.second.forEach { preset ->
                    EqualizerPresetRow(preset.name, summary.first == preset.id) {
                        EqualizerSettingsStore.selectPreset(preset.id)
                        onDismiss()
                    }
                }
            }
        },
    )
}

@Composable
private fun PresetGroupLabel(text: String) {
    Text(text, color = MaterialTheme.colorScheme.outline, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 5.dp, start = 10.dp))
}

@Composable
private fun EqualizerPresetRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().mochiPressDeform().clickable(role = Role.RadioButton, onClick = onClick)
            .background(if (selected) primary.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent, ContinuousRoundedRectangle(12.dp))
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = 16.sp, color = if (selected) primary else MaterialTheme.colorScheme.onBackground)
        if (selected) Icon(Icons.Rounded.Check, stringResource(R.string.equalizer_selected), tint = primary)
    }
}

@Composable
private fun EqualizerNameDialog(edit: PresetNameEdit, onDismiss: () -> Unit) {
    var name by remember(edit) { mutableStateOf(edit.initialName) }
    var failed by remember(edit) { mutableStateOf(false) }
    val saved by equalizerValue("name-dialog") { it.savedPresets }
    val trimmed = name.trim()
    val duplicate = saved.any { it.id != edit.renameId && it.name.equals(trimmed, ignoreCase = true) }
    val valid = trimmed.isNotEmpty() && trimmed.length <= 40 && !duplicate
    SonifyDialog(
        title = stringResource(if (edit.renameId == null) R.string.equalizer_save_preset else R.string.equalizer_rename_preset),
        onDismissRequest = onDismiss,
        positiveContent = stringResource(R.string.equalizer_save),
        onPositive = {
            val success = if (edit.renameId == null) EqualizerSettingsStore.savePreset(trimmed) else EqualizerSettingsStore.renamePreset(edit.renameId, trimmed)
            if (success) onDismiss() else failed = true
        },
        positiveEnabled = valid,
        closeOnPositive = false,
        negativeContent = stringResource(R.string.common_cancel),
        onNegative = onDismiss,
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SonifyDialogTextField(name, { name = it; failed = false }, stringResource(R.string.equalizer_preset_name), Modifier.fillMaxWidth().testTag("equalizer-preset-name"))
                Text(
                    stringResource(when {
                        duplicate -> R.string.equalizer_duplicate_name
                        failed -> R.string.equalizer_save_failed
                        else -> R.string.equalizer_name_hint
                    }),
                    fontSize = 13.sp, color = if (duplicate || failed || trimmed.length > 40) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                )
            }
        },
    )
}

@Composable
private fun EqualizerManageDialog(id: String, onDismiss: () -> Unit, onRename: (SavedEqualizerPreset) -> Unit) {
    val preset by equalizerValue("manage-$id") { state -> state.savedPresets.firstOrNull { it.id == id } }
    val item = preset ?: return
    var overwrite by remember(id) { mutableStateOf(false) }
    if (overwrite) {
        SonifyDialog(
            title = stringResource(R.string.equalizer_overwrite_preset),
            message = stringResource(R.string.equalizer_overwrite_message, item.name),
            onDismissRequest = { overwrite = false },
            positiveContent = stringResource(R.string.equalizer_overwrite),
            onPositive = { if (EqualizerSettingsStore.savePreset(item.name, item.id)) onDismiss() },
            negativeContent = stringResource(R.string.common_cancel),
            onNegative = { overwrite = false },
            dismissOnBackPress = true,
        )
    } else {
        SonifyDialog(
            title = item.name,
            onDismissRequest = onDismiss,
            positiveContent = stringResource(R.string.equalizer_done),
            onPositive = onDismiss,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EqualizerButton(stringResource(R.string.equalizer_overwrite_preset), Modifier.fillMaxWidth(), onClick = { overwrite = true })
                    EqualizerButton(stringResource(R.string.equalizer_rename_preset), Modifier.fillMaxWidth(), onClick = { onRename(item) })
                    EqualizerButton(stringResource(R.string.equalizer_delete_preset), Modifier.fillMaxWidth(), destructive = true, onClick = { EqualizerSettingsStore.deletePreset(item.id); onDismiss() })
                }
            },
        )
    }
}

@Composable
private fun EqualizerButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, destructive: Boolean = false, onClick: () -> Unit) {
    val foreground = MaterialTheme.colorScheme.onBackground
    val accent = MaterialTheme.colorScheme.primary
    val isDark = isFlamingoInDarkMode()
    val colors = if (primary) MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(container = accent, content = AppAccentColors.onPrimaryFor(accent))
    else MochiButtonDefaults.colors(MochiButtonStyle.Tonal).copy(
        container = foreground.copy(alpha = if (isDark) 0.11f else 0.08f),
        content = if (destructive) MaterialTheme.colorScheme.error else foreground,
    )
    MochiButton(onClick = onClick, modifier = modifier, colors = colors, minHeight = 44.dp) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun selectedPresetLabel(id: String, saved: List<SavedEqualizerPreset>): String =
    saved.firstOrNull { it.id == id }?.name ?: stringResource(presetLabel(id))

@StringRes
private fun presetLabel(id: String): Int = when (id) {
    "flat" -> R.string.equalizer_flat
    "acoustic" -> R.string.equalizer_acoustic
    "bass_boost" -> R.string.equalizer_bass_boost
    "classical" -> R.string.equalizer_classical
    "dance" -> R.string.equalizer_dance
    "electronic" -> R.string.equalizer_electronic
    "hip_hop" -> R.string.equalizer_hip_hop
    "jazz" -> R.string.equalizer_jazz
    "pop" -> R.string.equalizer_pop
    "rock" -> R.string.equalizer_rock
    "spoken_word" -> R.string.equalizer_spoken_word
    "treble_boost" -> R.string.equalizer_treble_boost
    "vocal" -> R.string.equalizer_vocal
    else -> R.string.equalizer_custom
}

@Composable
private fun formatDb(value: Float): String = String.format(LocalConfiguration.current.locales[0], "%+.1f dB", if (kotlin.math.abs(value) < 0.05f) 0f else value)

private fun formatFrequency(hz: Double): String = if (hz >= 1_000) {
    val khz = hz / 1_000
    if (khz == khz.toInt().toDouble()) "${khz.toInt()} kHz" else String.format(Locale.getDefault(), "%.1f kHz", khz)
} else "${hz.toInt()} Hz"

@Composable
private fun <T> equalizerValue(key: String, select: (EqualizerState) -> T): State<T> {
    val flow = remember(key) { EqualizerSettingsStore.state.map(select).distinctUntilChanged() }
    return flow.collectAsState(initial = select(EqualizerSettingsStore.state.value))
}
