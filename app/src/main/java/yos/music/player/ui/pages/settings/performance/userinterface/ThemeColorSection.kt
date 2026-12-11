package yos.music.player.ui.pages.settings.performance.userinterface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import yos.music.player.R
import yos.music.player.ui.theme.AccentColorSource
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.LocalMonetThemeStatus
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.mochi.MochiAccentSwatch
import yos.music.player.ui.widgets.mochi.MochiBlurText
import yos.music.player.ui.widgets.mochi.MochiColorPickerSheet
import yos.music.player.ui.widgets.mochi.MochiHapticProfile
import yos.music.player.ui.widgets.mochi.MochiHaptics
import yos.music.player.ui.widgets.mochi.MochiSegmentedControl
import yos.music.player.ui.widgets.mochi.MochiSheetDetent
import yos.music.player.ui.widgets.mochi.rememberMochiSheetState

@Composable
fun ThemeColorCard(
    selectedSpecProvider: () -> String,
    recentsProvider: () -> String,
    sourceProvider: () -> AccentColorSource = { AccentColorSource.Manual },
    onSelectSource: (AccentColorSource) -> Unit = {},
    onSelectPreset: (String) -> Unit,
    onSelectCustom: (Color) -> Unit,
) {
    val spec = selectedSpecProvider()
    val recentsRaw = recentsProvider()
    val rawSource = sourceProvider()
    val dark = isFlamingoInDarkMode()
    val availableSources = remember { AccentColorSource.availableSources() }
    val activeSource = if (rawSource in availableSources) rawSource else AccentColorSource.Manual
    val isManualMode = activeSource == AccentColorSource.Manual

    val activePreset = AppAccentColors.findPreset(spec)
    val customColor = AppAccentColors.parseCustomColor(spec)
    val manualResolvedColor = AppAccentColors.resolve(spec, dark)
    val monetStatus = LocalMonetThemeStatus.current
    val displayedColor = monetStatus?.livePrimary ?: manualResolvedColor
    val isCoverFallback = activeSource == AccentColorSource.Cover && (monetStatus?.isUsingFallback == true)
    val recents = remember(recentsRaw) { AppAccentColors.parseRecents(recentsRaw) }

    val view = LocalView.current
    val haptics = remember(view) { MochiHaptics(view, MochiHapticProfile.IosLike) }
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.72f,
    )
    var draft by remember { mutableStateOf(customColor ?: manualResolvedColor) }
    var dirty by remember { mutableStateOf(false) }

    val manualLabel = activePreset?.let { stringResource(it.nameRes) }
        ?: stringResource(R.string.settings_performance_ui_accent_color_custom)
    val label = when (activeSource) {
        AccentColorSource.Manual -> manualLabel
        AccentColorSource.Wallpaper -> stringResource(R.string.settings_performance_ui_accent_source_wallpaper)
        AccentColorSource.Cover -> if (isCoverFallback) {
            stringResource(R.string.settings_performance_ui_accent_source_cover_fallback)
        } else {
            stringResource(R.string.settings_performance_ui_accent_source_cover)
        }
    }
    val hexText = AppAccentColors.formatHex(displayedColor)
    val customLabel = stringResource(R.string.settings_performance_ui_accent_color_custom)
    val pickerTitle = stringResource(R.string.settings_performance_ui_accent_color_picker_title)
    val sourceLabels = availableSources.map { source ->
        when (source) {
            AccentColorSource.Manual -> stringResource(R.string.settings_performance_ui_accent_source_manual)
            AccentColorSource.Wallpaper -> stringResource(R.string.settings_performance_ui_accent_source_wallpaper)
            AccentColorSource.Cover -> stringResource(R.string.settings_performance_ui_accent_source_cover)
        }
    }
    val selectedSourceIndex = availableSources.indexOf(activeSource).coerceAtLeast(0)

    Column(Modifier.fillMaxWidth()) {
        MochiSegmentedControl(
            selectedIndex = selectedSourceIndex,
            onSelect = { idx ->
                availableSources.getOrNull(idx)?.let { chosen ->
                    if (chosen != activeSource) {
                        onSelectSource(chosen)
                    }
                }
            },
            items = sourceLabels,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.5.dp, end = 18.5.dp, top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(
                        width = 0.5.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                        shape = CircleShape,
                    ),
            )
            Spacer(Modifier.width(8.dp))
            MochiBlurText(
                text = label,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = hexText,
                style = TextStyle(
                    fontSize = 13.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
        }

        val totalCount = AppAccentColors.Presets.size + 1
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 16.dp),
        ) {
            val layout = resolveThemeColorGridLayout(
                availableWidth = maxWidth,
                totalCount = totalCount,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(layout.verticalGap),
            ) {
                (0 until totalCount).chunked(layout.columns).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = when {
                            layout.columns <= 1 -> Arrangement.Start
                            row.size == layout.columns -> Arrangement.SpaceBetween
                            else -> Arrangement.spacedBy(layout.horizontalGap)
                        },
                    ) {
                        row.forEach { i ->
                            if (i < AppAccentColors.Presets.size) {
                                val preset = AppAccentColors.Presets[i]
                                val swatchColor = if (dark) preset.dark else preset.light
                                val selected = isManualMode && activePreset?.id == preset.id
                                MochiAccentSwatch(
                                    color = swatchColor,
                                    selected = selected,
                                    onClick = {
                                        if (!selected) {
                                            haptics.tick()
                                            if (!isManualMode) {
                                                onSelectSource(AccentColorSource.Manual)
                                            }
                                            onSelectPreset(preset.id)
                                        }
                                    },
                                    contentDescription = stringResource(preset.nameRes),
                                    modifier = Modifier.size(layout.swatchSize),
                                )
                            } else {
                                MochiAccentSwatch(
                                    color = customColor,
                                    selected = isManualMode && customColor != null,
                                    onClick = {
                                        draft = customColor ?: displayedColor
                                        dirty = false
                                        sheetState.show()
                                    },
                                    contentDescription = customLabel,
                                    modifier = Modifier.size(layout.swatchSize),
                                    rainbow = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    MochiColorPickerSheet(
        state = sheetState,
        color = draft,
        onColorChange = { picked ->
            draft = picked.copy(alpha = 1f)
            dirty = true
        },
        title = pickerTitle,
        supportsAlpha = false,
        recents = recents,
        onDismiss = {
            if (dirty) {
                haptics.tick()
                if (!isManualMode) {
                    onSelectSource(AccentColorSource.Manual)
                }
                onSelectCustom(draft)
                dirty = false
            }
        },
    )
}

internal data class ThemeColorGridLayout(
    val columns: Int,
    val swatchSize: Dp,
    val horizontalGap: Dp,
    val verticalGap: Dp,
)

/**
 * 计算主题色块的自适应行列、色块尺寸与间距：
 * - 从左到右铺满可用宽度，避免宽屏下两侧留出大块空白；
 * - 宽度足够单行容纳时（允许色块在 [minSingleRowSwatchSize]..[maxSwatchSize] 间自适应）优先单行展示；
 * - 宽屏下先适度放大色块直径（上限 [maxSwatchSize]），再将剩余空间均分为色块间距，避免小色块之间出现过大空隙；
 * - 无法单行容纳时按最少行数均分列数，保持各行长度均衡。
 */
internal fun resolveThemeColorGridLayout(
    availableWidth: Dp,
    totalCount: Int,
    baseSwatchSize: Dp = 44.dp,
    minSingleRowSwatchSize: Dp = 38.dp,
    maxSwatchSize: Dp = 60.dp,
    minGap: Dp = 6.dp,
): ThemeColorGridLayout {
    if (totalCount <= 0) {
        return ThemeColorGridLayout(
            columns = 1,
            swatchSize = baseSwatchSize,
            horizontalGap = 0.dp,
            verticalGap = 10.dp,
        )
    }
    val singleRowRequired = minSingleRowSwatchSize * totalCount + minGap * (totalCount - 1)
    val columns = if (availableWidth >= singleRowRequired) {
        totalCount
    } else {
        val maxFit = ((availableWidth + minGap) / (baseSwatchSize + minGap))
            .toInt()
            .coerceIn(1, totalCount)
        val rows = (totalCount + maxFit - 1) / maxFit
        (totalCount + rows - 1) / rows
    }
    val swatchSize = if (columns <= 1) {
        min(baseSwatchSize, availableWidth).coerceAtLeast(minSingleRowSwatchSize.coerceAtMost(availableWidth))
    } else {
        val maxFitSwatch = ((availableWidth - minGap * (columns - 1)) / columns).coerceAtLeast(1.dp)
        // 当间隔即将超过色块直径的一半时适度放大色块，让宽屏排布饱满且不至于留白过大
        val desiredSwatch = availableWidth / (columns + (columns - 1) * 0.5f)
        val grown = max(baseSwatchSize, desiredSwatch).coerceAtMost(maxSwatchSize)
        val minAllowed = min(minSingleRowSwatchSize, maxFitSwatch)
        min(grown, maxFitSwatch).coerceAtLeast(minAllowed)
    }
    val horizontalGap = if (columns > 1) {
        ((availableWidth - swatchSize * columns) / (columns - 1)).coerceAtLeast(0.dp)
    } else {
        0.dp
    }
    val verticalGap = min(horizontalGap, 14.dp).coerceAtLeast(10.dp)
    return ThemeColorGridLayout(
        columns = columns,
        swatchSize = swatchSize,
        horizontalGap = horizontalGap,
        verticalGap = verticalGap,
    )
}
