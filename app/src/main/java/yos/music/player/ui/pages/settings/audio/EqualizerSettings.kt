package yos.music.player.ui.pages.settings.audio

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import kotlin.math.abs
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
    val isFlat by equalizerValue("is-flat") { it.config.isFlat }
    var showPresets by remember { mutableStateOf(false) }
    var gainEdit by remember { mutableStateOf<GainEdit?>(null) }
    var nameEdit by remember { mutableStateOf<PresetNameEdit?>(null) }
    var manageId by remember { mutableStateOf<String?>(null) }
    var selectedBand by rememberSaveable { mutableIntStateOf(5) }

    SettingBackground {
        Title(
            title = stringResource(R.string.equalizer_title),
            onBack = onBack,
            titleHorizontalPadding = 34.5.dp,
            rightBarIcon = if (!isFlat) {
                {
                    TitleBarIcon(
                        icon = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.equalizer_reset_curve),
                        onBack = EqualizerSettingsStore::resetCurve,
                    )
                }
            } else {
                null
            },
        ) {
            item("equalizer-enabled") { EqualizerEnabledSection() }
            item("equalizer-curve") {
                GroupSpacer()
                EqualizerCard {
                    EqualizerCurveCard(
                        selectedBand = selectedBand,
                        onSelectBand = { selectedBand = it },
                        onEditExactGain = { index, value -> gainEdit = GainEdit(index, value) },
                    )
                }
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
            item("equalizer-output") {
                GroupSpacer()
                ListHeader(stringResource(R.string.equalizer_output_section))
                EqualizerCard { EqualizerOutputCard(onEdit = { gainEdit = it }) }
                ListFooter(stringResource(R.string.equalizer_preamp_hint))
            }
            item("equalizer-footer") { GroupSpacer() }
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
            onClick = {
                EqualizerSettingsStore.setEnabled(!EqualizerSettingsStore.state.value.config.enabled)
            },
        )
    }
}

@Composable
private fun EqualizerOutputCard(onEdit: (GainEdit) -> Unit) {
    val config by equalizerValue("output-card") { it.config }
    val sampleRate by EqualizerRuntime.sampleRate.collectAsState()
    val compensation by produceState(initialValue = 0.0, config, sampleRate) {
        value = withContext(Dispatchers.Default) {
            EqualizerResponse.compensationDb(config, sampleRate)
        }
    }
    val compensationActive = config.enabled && compensation > 0.05
    Column(Modifier.fillMaxWidth()) {
        EqualizerPreampRow(onEdit)
        Divider()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.5.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutputReadout(
                label = stringResource(R.string.equalizer_auto_headroom),
                value = formatDb(-compensation.toFloat()),
                emphasized = false,
            )
            OutputReadout(
                label = stringResource(R.string.equalizer_effective_preamp),
                value = formatDb(config.preampDb - compensation.toFloat()),
                emphasized = compensationActive,
            )
        }
    }
}

@Composable
private fun OutputReadout(label: String, value: String, emphasized: Boolean) {
    val foreground = MaterialTheme.colorScheme.onBackground
    val valueColor by animateColorAsState(
        targetValue = if (emphasized) MaterialTheme.colorScheme.primary else foreground.copy(alpha = 0.80f),
        animationSpec = tween(220),
        label = "eq-output-readout-color",
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            fontSize = 13.sp,
            color = foreground.copy(alpha = 0.65f),
        )
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
            color = valueColor,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun EqualizerPreampRow(onEdit: (GainEdit) -> Unit) {
    val value by equalizerValue("preamp") { it.config.preampDb }
    val enabled by equalizerValue("preamp-enabled") { it.config.enabled }
    val isDark = isFlamingoInDarkMode()
    val foreground = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    val title = stringResource(R.string.equalizer_preamp)
    val zeroLabel = stringResource(R.string.equalizer_zero_band)
    val valueLabel = formatDb(value)
    val editLabel = stringResource(R.string.equalizer_edit_gain, title, valueLabel)
    val neutralPillBg = foreground.copy(alpha = if (isDark) 0.11f else 0.07f)
    val valuePillBg by animateColorAsState(
        targetValue = if (enabled) primary.copy(alpha = if (isDark) 0.18f else 0.11f) else neutralPillBg,
        animationSpec = tween(220),
        label = "eq-preamp-pill-bg",
    )
    val valueColor by animateColorAsState(
        targetValue = if (enabled) primary else foreground.copy(alpha = if (isDark) 0.56f else 0.48f),
        animationSpec = tween(220),
        label = "eq-preamp-pill-color",
    )

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp).padding(top = 12.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                title,
                Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedVisibility(
                visible = abs(value) >= 0.05f,
                enter = fadeIn(tween(180)) + expandHorizontally(expandFrom = Alignment.End),
                exit = fadeOut(tween(140)) + shrinkHorizontally(shrinkTowards = Alignment.End),
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 36.dp)
                        .mochiPressDeform()
                        .clip(ContinuousRoundedRectangle(999.dp))
                        .background(neutralPillBg)
                        .clickable(role = Role.Button) {
                            EqualizerSettingsStore.setPreamp(0f)
                            EqualizerSettingsStore.flush()
                        }
                        .semantics { contentDescription = zeroLabel }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        zeroLabel,
                        color = foreground.copy(alpha = 0.85f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            Box(
                Modifier
                    .defaultMinSize(minWidth = 76.dp, minHeight = 36.dp)
                    .mochiPressDeform()
                    .clip(ContinuousRoundedRectangle(999.dp))
                    .background(valuePillBg)
                    .clickable(role = Role.Button) { onEdit(GainEdit(null, value)) }
                    .semantics { contentDescription = editLabel }
                    .testTag("equalizer-value-preamp")
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    valueLabel,
                    color = valueColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
            }
        }
        YosSlider(
            value = { value },
            onValueChange = EqualizerSettingsStore::setPreamp,
            valueRange = -12f..6f,
            origin = 0f,
            onValueChangeFinished = EqualizerSettingsStore::flush,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .semantics { contentDescription = title }
                .testTag("equalizer-slider-preamp"),
        )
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
    val primary = MaterialTheme.colorScheme.primary
    val foreground = MaterialTheme.colorScheme.onBackground

    EqualizerCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .mochiPressDeform()
                .clickable(role = Role.Button, onClick = onChoose)
                .padding(horizontal = 18.5.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = selectedPresetLabel(summary.selectedId, summary.saved),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.equalizer_choose_preset),
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.UnfoldMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.5.dp)
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            EqualizerButton(
                stringResource(R.string.equalizer_save_preset),
                Modifier.weight(1f),
                primary = true,
                onClick = onSave,
            )
            if (managed != null) {
                EqualizerButton(
                    stringResource(R.string.equalizer_manage_preset),
                    Modifier.weight(1f),
                    onClick = { onManage(managed.id) },
                )
            }
        }
        AnimatedVisibility(
            visible = summary.canUndo,
            enter = fadeIn(tween(200)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically(),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Divider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .mochiPressDeform()
                        .clickable(role = Role.Button, onClick = EqualizerSettingsStore::undoDelete)
                        .padding(horizontal = 18.5.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.equalizer_preset_deleted),
                        modifier = Modifier.weight(1f),
                        fontSize = 15.sp,
                        color = foreground,
                    )
                    Text(
                        text = stringResource(R.string.equalizer_undo),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = primary,
                    )
                }
            }
        }
    }
}

private data class GainEdit(val index: Int?, val value: Float)
private data class PresetNameEdit(val renameId: String? = null, val initialName: String = "")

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

private data class PresetPickerState(
    val selectedId: String,
    val saved: List<SavedEqualizerPreset>,
    val draftGains: List<Float>,
)

@Composable
private fun EqualizerPresetPicker(onDismiss: () -> Unit) {
    val summary by equalizerValue("preset-picker") {
        PresetPickerState(it.selectedPresetId, it.savedPresets, it.draft.gainsDb)
    }
    val sampleRate by EqualizerRuntime.sampleRate.collectAsState()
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
                    EqualizerPresetRow(
                        label = stringResource(presetLabel(preset.id)),
                        selected = summary.selectedId == preset.id,
                        gainsDb = preset.gainsDb,
                        sampleRate = sampleRate,
                    ) {
                        EqualizerSettingsStore.selectPreset(preset.id)
                        onDismiss()
                    }
                }
                PresetGroupLabel(stringResource(R.string.equalizer_your_presets))
                EqualizerPresetRow(
                    label = stringResource(R.string.equalizer_custom),
                    selected = summary.selectedId == "custom",
                    gainsDb = summary.draftGains,
                    sampleRate = sampleRate,
                ) {
                    EqualizerSettingsStore.selectPreset("custom")
                    onDismiss()
                }
                summary.saved.forEach { preset ->
                    EqualizerPresetRow(
                        label = preset.name,
                        selected = summary.selectedId == preset.id,
                        gainsDb = preset.gainsDb,
                        sampleRate = sampleRate,
                    ) {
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
private fun EqualizerPresetRow(
    label: String,
    selected: Boolean,
    gainsDb: List<Float>,
    sampleRate: Int,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val foreground = MaterialTheme.colorScheme.onBackground
    val rowBg by animateColorAsState(
        targetValue = if (selected) primary.copy(alpha = 0.09f) else Color.Transparent,
        animationSpec = tween(160),
        label = "eq-preset-row-bg",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) primary else foreground,
        animationSpec = tween(160),
        label = "eq-preset-row-label",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .mochiPressDeform()
            .clip(ContinuousRoundedRectangle(12.dp))
            .background(rowBg)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            label,
            Modifier.weight(1f),
            fontSize = 15.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        PresetSparkline(
            gainsDb = gainsDb,
            sampleRate = sampleRate,
            accent = if (selected) primary else foreground.copy(alpha = 0.42f),
        )
        Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(120)),
            ) {
                Icon(
                    Icons.Rounded.Check,
                    stringResource(R.string.equalizer_selected),
                    tint = primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PresetSparkline(
    gainsDb: List<Float>,
    sampleRate: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val curve = remember(gainsDb, sampleRate) {
        EqualizerResponse.bandResponseCurve(
            config = EqualizerConfiguration(enabled = true, preampDb = 0f, gainsDb = gainsDb),
            sampleRate = sampleRate,
            sampleCount = 32,
        )
    }
    val baselineColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)
    Canvas(modifier = modifier.width(38.dp).height(18.dp)) {
        val midY = size.height / 2f
        drawLine(
            color = baselineColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 0.75.dp.toPx(),
            cap = StrokeCap.Round,
        )
        if (curve.isEmpty()) return@Canvas
        val path = Path()
        curve.forEachIndexed { index, db ->
            val x = size.width * index / curve.lastIndex
            val y = EqualizerCurveGeometry.gainToYFraction(db, minDb = -14f, maxDb = 14f) * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = accent,
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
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
internal fun formatDb(value: Float): String = String.format(
    LocalConfiguration.current.locales[0],
    "%+.1f dB",
    if (abs(value) < 0.05f) 0f else value,
)

internal fun formatFrequency(hz: Double): String = if (hz >= 1_000) {
    val khz = hz / 1_000
    if (khz == khz.toInt().toDouble()) "${khz.toInt()} kHz" else String.format(Locale.getDefault(), "%.1f kHz", khz)
} else "${hz.toInt()} Hz"

@Composable
internal fun <T> equalizerValue(key: String, select: (EqualizerState) -> T): State<T> {
    val flow = remember(key) { EqualizerSettingsStore.state.map(select).distinctUntilChanged() }
    return flow.collectAsState(initial = select(EqualizerSettingsStore.state.value))
}
