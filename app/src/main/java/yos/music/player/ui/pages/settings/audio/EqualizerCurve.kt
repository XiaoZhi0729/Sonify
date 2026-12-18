package yos.music.player.ui.pages.settings.audio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import yos.music.player.R
import yos.music.player.code.equalizer.EqualizerBands
import yos.music.player.code.equalizer.EqualizerResponse
import yos.music.player.code.equalizer.EqualizerRuntime
import yos.music.player.data.libraries.EqualizerSettingsStore
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.widgets.liquid.YosSlider
import yos.music.player.ui.widgets.mochi.mochiPressDeform

private val CurveHeight = 228.dp
private val CurveLeftPadding = 38.dp
private val CurveRightPadding = 14.dp
private val CurveVerticalPadding = 12.dp
private val FrequencyLabelHeight = 40.dp

@Composable
internal fun EqualizerCurveCard(
    selectedBand: Int,
    onSelectBand: (Int) -> Unit,
    onEditExactGain: (Int, Float) -> Unit,
) {
    val config by equalizerValue("curve-card") { it.config }
    val sampleRate by EqualizerRuntime.sampleRate.collectAsState()
    val gains = config.gainsDb
    val safeSelected = selectedBand.coerceIn(0, EqualizerBands.frequenciesHz.lastIndex)
    val selectedGain = gains.getOrElse(safeSelected) { 0f }
    val curve = remember(gains, sampleRate) {
        EqualizerResponse.bandResponseCurve(config, sampleRate, sampleCount = 128)
    }
    val halo = remember { Animatable(0f) }
    LaunchedEffect(safeSelected) {
        halo.snapTo(0f)
        halo.animateTo(1f, tween(durationMillis = 120))
    }

    val foreground = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    val cardColor = MaterialTheme.colorScheme.onSecondary
    val labelColor = foreground.copy(alpha = 0.46f)
    val textMeasurer = rememberTextMeasurer()
    val yLabelStyle = TextStyle(
        color = labelColor,
        fontSize = 10.sp,
        fontFeatureSettings = "tnum",
    )
    val yLabels = remember(textMeasurer, labelColor) {
        listOf("+12", "+6", "0", "−6", "−12").map { textMeasurer.measure(it, yLabelStyle) }
    }
    val maxAvailableHz = if (sampleRate > 0) sampleRate * 0.49 else EqualizerCurveGeometry.MAX_FREQUENCY_HZ
    val curveDescription = stringResource(R.string.equalizer_curve_description)

    val currentGains by rememberUpdatedState(gains)
    val currentOnSelect by rememberUpdatedState(onSelectBand)
    val currentOnGainChange by rememberUpdatedState<(Int, Float) -> Unit> { index, value ->
        EqualizerSettingsStore.setBand(index, value)
    }
    val currentOnGainFinished by rememberUpdatedState<() -> Unit> { EqualizerSettingsStore.flush() }
    val currentSampleRate by rememberUpdatedState(sampleRate)
    val haptic = LocalHapticFeedback.current
    val hitRadiusPx = with(LocalDensity.current) { EqualizerCurveGeometry.HIT_RADIUS_DP.dp.toPx() }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.5.dp, end = 18.5.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.equalizer_curve_section),
                modifier = Modifier.weight(1f),
                color = primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                stringResource(if (config.enabled) R.string.equalizer_curve_active else R.string.equalizer_curve_preview),
                color = if (config.enabled) primary else MaterialTheme.colorScheme.outline,
                fontSize = 13.sp,
            )
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(CurveHeight)
                .testTag("equalizer-curve")
                .semantics { contentDescription = curveDescription }
                .pointerInput(hitRadiusPx) {
                    val leftPad = CurveLeftPadding.toPx()
                    val rightPad = CurveRightPadding.toPx()
                    val verticalPad = CurveVerticalPadding.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val plotHeight = (size.height - 2f * verticalPad).coerceAtLeast(1f)
                        val fraction = ((down.position.x - leftPad) / plotWidth).coerceIn(0f, 1f)
                        val band = EqualizerCurveGeometry.bandIndexAtFraction(fraction)
                        val latestGains = currentGains
                        val startGain = latestGains.getOrElse(band) { 0f }
                        val nodeY = verticalPad +
                            EqualizerCurveGeometry.gainToYFraction(startGain) * plotHeight

                        if (abs(down.position.y - nodeY) > hitRadiusPx) {
                            var cancelled = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) {
                                    cancelled = true
                                    break
                                }
                                if (!change.pressed) break
                            }
                            if (!cancelled) currentOnSelect(band)
                            return@awaitEachGesture
                        }

                        currentOnSelect(band)
                        down.consume()
                        val startY = down.position.y
                        val pixelsPerDb = plotHeight /
                            (EqualizerCurveGeometry.MAX_DISPLAY_DB - EqualizerCurveGeometry.MIN_DISPLAY_DB)
                        val bandFrequency = EqualizerBands.frequenciesHz[band]
                        var previous = startGain

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val next = EqualizerCurveGeometry.draggedGain(
                                startGainDb = startGain,
                                dragDistancePx = change.position.y - startY,
                                pixelsPerDb = pixelsPerDb,
                            )
                            if (next != previous) {
                                val crossedZero = (previous < 0f && next >= 0f) || (previous > 0f && next <= 0f)
                                val reachedEdge = abs(next) >= EqualizerCurveGeometry.MAX_GAIN_DB &&
                                    abs(previous) < EqualizerCurveGeometry.MAX_GAIN_DB
                                if (bandFrequency < currentSampleRate * 0.49 && (crossedZero || reachedEdge)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                }
                                previous = next
                                currentOnGainChange(band, next)
                            }
                            change.consume()
                        }
                        currentOnGainFinished()
                    }
                },
        ) {
            val plotLeft = CurveLeftPadding.toPx()
            val plotRight = size.width - CurveRightPadding.toPx()
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
            val plotTop = CurveVerticalPadding.toPx()
            val plotHeight = (size.height - 2f * plotTop).coerceAtLeast(1f)
            val zeroY = plotTop + EqualizerCurveGeometry.gainToYFraction(0f) * plotHeight
            val gridColor = foreground.copy(alpha = 0.08f)
            val strongGrid = foreground.copy(alpha = 0.22f)

            fun xOfFraction(fraction: Float): Float = plotLeft + fraction * plotWidth
            fun yOfGainDb(db: Float): Float =
                plotTop + EqualizerCurveGeometry.gainToYFraction(db) * plotHeight

            val horizontalLevels = listOf(12f, 6f, 0f, -6f, -12f)
            horizontalLevels.forEachIndexed { index, db ->
                val y = yOfGainDb(db)
                drawLine(
                    color = if (db == 0f) strongGrid else gridColor,
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = (if (db == 0f) 1.dp else 0.75.dp).toPx(),
                )
                val layout = yLabels[index]
                val top = (y - layout.size.height / 2f).coerceIn(0f, size.height - layout.size.height)
                drawText(layout, topLeft = Offset(2.dp.toPx(), top))
            }

            for (index in EqualizerBands.frequenciesHz.indices) {
                val x = xOfFraction(EqualizerCurveGeometry.bandFraction(index))
                drawLine(
                    color = gridColor.copy(alpha = 0.045f),
                    start = Offset(x, plotTop),
                    end = Offset(x, plotTop + plotHeight),
                    strokeWidth = 0.75.dp.toPx(),
                )
            }

            val availableFraction = EqualizerCurveGeometry.frequencyFraction(maxAvailableHz)
            if (availableFraction < 1f) {
                val shadeLeft = xOfFraction(availableFraction)
                drawRect(
                    color = foreground.copy(alpha = 0.035f),
                    topLeft = Offset(shadeLeft, plotTop),
                    size = Size((plotRight - shadeLeft).coerceAtLeast(0f), plotHeight),
                )
            }

            clipRect(left = plotLeft, top = plotTop, right = plotRight, bottom = plotTop + plotHeight) {
                if (curve.isNotEmpty()) {
                    val curvePath = Path()
                    curve.forEachIndexed { index, db ->
                        val x = plotLeft + plotWidth * index / curve.lastIndex
                        val y = yOfGainDb(db)
                        if (index == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
                    }
                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(plotRight, zeroY)
                        lineTo(plotLeft, zeroY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(primary.copy(alpha = 0.16f), primary.copy(alpha = 0.02f)),
                            startY = plotTop,
                            endY = plotTop + plotHeight,
                        ),
                    )
                    drawPath(
                        path = curvePath,
                        color = primary.copy(alpha = 0.13f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = curvePath,
                        color = primary,
                        style = Stroke(width = 2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            val haloValue = halo.value
            fun drawNode(index: Int, selected: Boolean) {
                val gain = gains.getOrElse(index) { 0f }
                val x = xOfFraction(EqualizerCurveGeometry.bandFraction(index))
                val y = yOfGainDb(gain)
                val available = EqualizerBands.frequenciesHz[index] < maxAvailableHz
                val accent = if (available) primary else primary.copy(alpha = 0.38f)

                if (selected) {
                    drawLine(
                        color = accent.copy(alpha = 0.26f),
                        start = Offset(x, zeroY),
                        end = Offset(x, y),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = primary.copy(alpha = (if (available) 0.13f else 0.06f) * haloValue),
                        radius = 16.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
                drawCircle(color = primary.copy(alpha = 0.10f), radius = 7.dp.toPx(), center = Offset(x, y))
                drawCircle(color = cardColor, radius = if (selected) 8.dp.toPx() else 6.5.dp.toPx(), center = Offset(x, y))
                drawCircle(
                    color = accent,
                    radius = if (selected) 8.dp.toPx() else 6.5.dp.toPx(),
                    center = Offset(x, y),
                    style = Stroke(width = if (selected) 2.25.dp.toPx() else 2.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = if (selected) 1f else 0.45f),
                    radius = if (selected) 3.25.dp.toPx() else 2.dp.toPx(),
                    center = Offset(x, y),
                )
            }

            EqualizerBands.frequenciesHz.indices.forEach { index ->
                if (index != safeSelected) drawNode(index, selected = false)
            }
            drawNode(safeSelected, selected = true)
        }

        FrequencyBandSelector(
            selectedBand = safeSelected,
            maxAvailableHz = maxAvailableHz,
            onSelect = onSelectBand,
        )

        Divider()

        SelectedBandEditor(
            selectedBand = safeSelected,
            gain = selectedGain,
            bandAvailable = EqualizerBands.frequenciesHz[safeSelected] < maxAvailableHz,
            onEditExactGain = { onEditExactGain(safeSelected, selectedGain) },
        )

        Text(
            stringResource(R.string.equalizer_curve_hint),
            modifier = Modifier.padding(start = 18.5.dp, end = 18.5.dp, bottom = 14.dp),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun FrequencyBandSelector(
    selectedBand: Int,
    maxAvailableHz: Double,
    onSelect: (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(FrequencyLabelHeight)) {
        val plotWidth = (maxWidth - CurveLeftPadding - CurveRightPadding).coerceAtLeast(1.dp)
        val cellWidth = plotWidth / EqualizerBands.frequenciesHz.size
        EqualizerBands.frequenciesHz.forEachIndexed { index, frequency ->
            val fullLabel = formatFrequency(frequency)
            val selectLabel = stringResource(R.string.equalizer_select_band, fullLabel)
            val center = CurveLeftPadding + plotWidth * EqualizerCurveGeometry.bandFraction(index)
            Box(
                modifier = Modifier
                    .offset(x = center - cellWidth / 2)
                    .width(cellWidth)
                    .fillMaxHeight()
                    .testTag("equalizer-band-chip-$index")
                    .semantics { contentDescription = selectLabel }
                    .selectable(
                        selected = index == selectedBand,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val selected = index == selectedBand
                val unavailable = frequency >= maxAvailableHz
                Text(
                    text = formatCompactFrequency(frequency),
                    color = when {
                        selected -> MaterialTheme.colorScheme.primary
                        unavailable -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.60f)
                    },
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SelectedBandEditor(
    selectedBand: Int,
    gain: Float,
    bandAvailable: Boolean,
    onEditExactGain: () -> Unit,
) {
    val frequency = EqualizerBands.frequenciesHz[selectedBand]
    val frequencyLabel = formatFrequency(frequency)
    val valueLabel = formatDb(gain)
    val editLabel = stringResource(R.string.equalizer_edit_gain, frequencyLabel, valueLabel)
    val zeroLabel = stringResource(R.string.equalizer_zero_band)
    val primary = MaterialTheme.colorScheme.primary

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp).padding(top = 8.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                frequencyLabel,
                modifier = Modifier.weight(1f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            if (abs(gain) >= 0.05f) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .mochiPressDeform()
                        .clickable(role = Role.Button) {
                            EqualizerSettingsStore.setBand(selectedBand, 0f)
                            EqualizerSettingsStore.flush()
                        }
                        .semantics { contentDescription = zeroLabel }
                        .testTag("equalizer-zero-$selectedBand")
                        .padding(start = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(zeroLabel, color = primary, fontSize = 13.sp)
                }
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .mochiPressDeform()
                    .clickable(role = Role.Button, onClick = onEditExactGain)
                    .semantics { contentDescription = editLabel }
                    .testTag("equalizer-value-$selectedBand")
                    .padding(start = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    valueLabel,
                    color = primary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
        YosSlider(
            value = { gain },
            onValueChange = { EqualizerSettingsStore.setBand(selectedBand, it) },
            valueRange = EqualizerCurveGeometry.MIN_GAIN_DB..EqualizerCurveGeometry.MAX_GAIN_DB,
            origin = 0f,
            onValueChangeFinished = EqualizerSettingsStore::flush,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = editLabel }
                .testTag("equalizer-slider-band-$selectedBand"),
        )
        if (!bandAvailable) {
            Text(
                stringResource(R.string.equalizer_band_unavailable),
                modifier = Modifier.padding(top = 4.dp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

internal fun formatCompactFrequency(hz: Double): String = if (hz >= 1_000) {
    val khz = hz / 1_000
    if (khz == khz.toInt().toDouble()) "${khz.toInt()}k" else String.format(Locale.getDefault(), "%.1fk", khz)
} else hz.toInt().toString()