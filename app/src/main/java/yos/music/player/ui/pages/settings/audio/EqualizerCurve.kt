package yos.music.player.ui.pages.settings.audio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.equalizer.EqualizerBands
import yos.music.player.code.equalizer.EqualizerConfiguration
import yos.music.player.code.equalizer.EqualizerResponse
import yos.music.player.code.equalizer.EqualizerRuntime
import yos.music.player.data.libraries.EqualizerSettingsStore
import yos.music.player.ui.pages.settings.Divider
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.liquid.YosSlider
import yos.music.player.ui.widgets.mochi.mochiPressDeform

private val CurveHeight = 232.dp
private val CurveLeftPadding = 38.dp
private val CurveRightPadding = 14.dp
private val CurveVerticalPadding = 14.dp
private val FrequencyLabelHeight = 42.dp

private val FluidSettleSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

private val SnappyPressSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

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
    val isDark = isFlamingoInDarkMode()
    val scope = rememberCoroutineScope()

    val displayGains = remember {
        List(EqualizerBands.frequenciesHz.size) { index ->
            Animatable(gains.getOrElse(index) { 0f })
        }
    }
    var activeDragBand by remember { mutableIntStateOf(-1) }
    val halo = remember { Animatable(0f) }
    val zeroFlash = remember { Animatable(0f) }

    LaunchedEffect(gains) {
        displayGains.forEachIndexed { index, animatable ->
            if (index == activeDragBand) return@forEachIndexed
            val target = gains.getOrElse(index) { 0f }
            if (abs(animatable.targetValue - target) > 0.001f || abs(animatable.value - target) > 0.001f) {
                launch {
                    animatable.animateTo(target, FluidSettleSpring)
                }
            }
        }
    }

    LaunchedEffect(safeSelected) {
        halo.snapTo(0f)
        halo.animateTo(1f, FluidSettleSpring)
    }

    val enabledProgress by animateFloatAsState(
        targetValue = if (config.enabled) 1f else 0f,
        animationSpec = FluidSettleSpring,
        label = "eq-enabled-progress",
    )
    val dragProgress by animateFloatAsState(
        targetValue = if (activeDragBand >= 0) 1f else 0f,
        animationSpec = SnappyPressSpring,
        label = "eq-drag-progress",
    )

    val foreground = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    val cardColor = MaterialTheme.colorScheme.onSecondary
    val previewAccent = foreground.copy(alpha = if (isDark) 0.50f else 0.44f)
    val activeAccent = lerp(previewAccent, primary, enabledProgress)

    val labelColor = foreground.copy(alpha = 0.46f)
    val textMeasurer = rememberTextMeasurer()
    val locale = LocalConfiguration.current.locales[0]
    val yLabelStyle = remember(labelColor) {
        TextStyle(
            color = labelColor,
            fontSize = 10.sp,
            fontFeatureSettings = "tnum",
        )
    }
    val yLabels = remember(textMeasurer, yLabelStyle) {
        listOf("+12", "+6", "0", "−6", "−12").map { textMeasurer.measure(it, yLabelStyle) }
    }
    val pillTextStyle = remember(foreground) {
        TextStyle(
            color = foreground,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
    }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }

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
            Modifier
                .fillMaxWidth()
                .padding(start = 18.5.dp, end = 18.5.dp, top = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.equalizer_curve_section),
                modifier = Modifier.weight(1f),
                color = foreground,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CurveStatusPill(
                enabled = config.enabled,
                enabledProgress = enabledProgress,
                primary = primary,
                foreground = foreground,
                isDark = isDark,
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
                        activeDragBand = band
                        down.consume()
                        val startY = down.position.y
                        val pixelsPerDb = plotHeight /
                            (EqualizerCurveGeometry.MAX_DISPLAY_DB - EqualizerCurveGeometry.MIN_DISPLAY_DB)
                        val bandFrequency = EqualizerBands.frequenciesHz[band]
                        var previous = startGain
                        scope.launch { displayGains[band].snapTo(startGain) }

                        try {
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
                                    if (crossedZero) {
                                        scope.launch {
                                            zeroFlash.snapTo(1f)
                                            zeroFlash.animateTo(0f, tween(durationMillis = 280))
                                        }
                                    }
                                    if (bandFrequency < currentSampleRate * 0.49 && (crossedZero || reachedEdge)) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                    }
                                    previous = next
                                    scope.launch { displayGains[band].snapTo(next) }
                                    currentOnGainChange(band, next)
                                }
                                change.consume()
                            }
                        } finally {
                            activeDragBand = -1
                            currentOnGainFinished()
                        }
                    }
                },
        ) {
            val plotLeft = CurveLeftPadding.toPx()
            val plotRight = size.width - CurveRightPadding.toPx()
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
            val plotTop = CurveVerticalPadding.toPx()
            val plotHeight = (size.height - 2f * plotTop).coerceAtLeast(1f)
            val zeroY = plotTop + EqualizerCurveGeometry.gainToYFraction(0f) * plotHeight
            val gridColor = foreground.copy(alpha = if (isDark) 0.085f else 0.075f)
            val flash = zeroFlash.value
            val strongGrid = lerp(
                foreground.copy(alpha = if (isDark) 0.24f else 0.20f),
                activeAccent.copy(alpha = 0.72f),
                flash,
            )

            val renderedGains = FloatArray(displayGains.size) { index -> displayGains[index].value }
            val renderedConfig = EqualizerConfiguration(
                enabled = true,
                preampDb = 0f,
                gainsDb = renderedGains.toList(),
            )
            val curve = EqualizerResponse.bandResponseCurve(renderedConfig, sampleRate, sampleCount = 128)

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
                    strokeWidth = (if (db == 0f) (1f + 0.75f * flash).dp else 0.75.dp).toPx(),
                    cap = StrokeCap.Round,
                )
                val layout = yLabels[index]
                val top = (y - layout.size.height / 2f).coerceIn(0f, size.height - layout.size.height)
                val left = (plotLeft - 7.dp.toPx() - layout.size.width).coerceAtLeast(2.dp.toPx())
                drawText(layout, topLeft = Offset(left, top))
            }

            for (index in EqualizerBands.frequenciesHz.indices) {
                val x = xOfFraction(EqualizerCurveGeometry.bandFraction(index))
                drawLine(
                    color = gridColor.copy(alpha = if (isDark) 0.045f else 0.04f),
                    start = Offset(x, plotTop),
                    end = Offset(x, plotTop + plotHeight),
                    strokeWidth = 0.75.dp.toPx(),
                )
            }

            val availableFraction = EqualizerCurveGeometry.frequencyFraction(maxAvailableHz)
            if (availableFraction < 1f) {
                val shadeLeft = xOfFraction(availableFraction)
                drawRect(
                    color = foreground.copy(alpha = if (isDark) 0.045f else 0.032f),
                    topLeft = Offset(shadeLeft, plotTop),
                    size = Size((plotRight - shadeLeft).coerceAtLeast(0f), plotHeight),
                )
                drawLine(
                    color = foreground.copy(alpha = if (isDark) 0.16f else 0.12f),
                    start = Offset(shadeLeft, plotTop),
                    end = Offset(shadeLeft, plotTop + plotHeight),
                    strokeWidth = 0.9.dp.toPx(),
                    pathEffect = dashEffect,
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
                    val peakAlpha = 0.12f + 0.10f * enabledProgress
                    // 双向 0 dB 对称渐变：提升与衰减两侧均清晰可读
                    clipRect(left = plotLeft, top = plotTop, right = plotRight, bottom = zeroY) {
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(activeAccent.copy(alpha = peakAlpha), activeAccent.copy(alpha = 0.01f)),
                                startY = plotTop,
                                endY = zeroY,
                            ),
                        )
                    }
                    clipRect(left = plotLeft, top = zeroY, right = plotRight, bottom = plotTop + plotHeight) {
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(activeAccent.copy(alpha = 0.01f), activeAccent.copy(alpha = peakAlpha)),
                                startY = zeroY,
                                endY = plotTop + plotHeight,
                            ),
                        )
                    }
                    drawPath(
                        path = curvePath,
                        color = activeAccent.copy(alpha = 0.08f + 0.08f * enabledProgress),
                        style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = curvePath,
                        color = activeAccent,
                        style = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            val haloValue = halo.value
            val dragK = dragProgress
            fun drawNode(index: Int, selected: Boolean) {
                val gain = renderedGains[index]
                val x = xOfFraction(EqualizerCurveGeometry.bandFraction(index))
                val y = yOfGainDb(gain)
                val available = EqualizerBands.frequenciesHz[index] < maxAvailableHz
                val nodeAccent = if (available) activeAccent else activeAccent.copy(alpha = 0.36f)
                val activeBoost = if (selected) dragK else 0f

                if (selected) {
                    drawLine(
                        color = nodeAccent.copy(alpha = 0.24f + 0.24f * activeBoost),
                        start = Offset(x, zeroY),
                        end = Offset(x, y),
                        strokeWidth = (1f + 0.5f * activeBoost).dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = activeAccent.copy(
                            alpha = (if (available) (0.12f + 0.08f * activeBoost) else 0.06f) * haloValue,
                        ),
                        radius = (16f + 6f * activeBoost).dp.toPx(),
                        center = Offset(x, y),
                    )
                }
                val outerRadius = (if (selected) 8f + 1.5f * activeBoost else 6.2f).dp.toPx()
                drawCircle(color = activeAccent.copy(alpha = 0.10f), radius = outerRadius + 1.dp.toPx(), center = Offset(x, y))
                drawCircle(color = cardColor, radius = outerRadius, center = Offset(x, y))
                drawCircle(
                    color = nodeAccent,
                    radius = outerRadius,
                    center = Offset(x, y),
                    style = Stroke(width = (if (selected) 2.25f + 0.35f * activeBoost else 1.9f).dp.toPx()),
                )
                drawCircle(
                    color = nodeAccent.copy(alpha = if (selected) 1f else 0.45f),
                    radius = (if (selected) 3.25f + 0.5f * activeBoost else 2f).dp.toPx(),
                    center = Offset(x, y),
                )
            }

            EqualizerBands.frequenciesHz.indices.forEach { index ->
                if (index != safeSelected) drawNode(index, selected = false)
            }
            drawNode(safeSelected, selected = true)

            // 拖动时绘制实时悬浮数值胶囊，避免手指遮挡读数
            if (dragK > 0.02f) {
                val dragGain = renderedGains[safeSelected]
                val nodeX = xOfFraction(EqualizerCurveGeometry.bandFraction(safeSelected))
                val nodeY = yOfGainDb(dragGain)
                val freqText = formatFrequency(EqualizerBands.frequenciesHz[safeSelected])
                val gainText = formatDbString(locale, dragGain)
                val pillText = "$freqText  $gainText"
                val textLayout = textMeasurer.measure(pillText, pillTextStyle)
                val padH = 9.dp.toPx()
                val padV = 4.5.dp.toPx()
                val pillW = textLayout.size.width + padH * 2f
                val pillH = textLayout.size.height + padV * 2f
                val gap = 22.dp.toPx()
                val preferredTop = nodeY - gap - pillH
                val pillTop = if (preferredTop >= plotTop - 4.dp.toPx()) {
                    preferredTop
                } else {
                    (nodeY + gap).coerceAtMost(size.height - pillH - 2.dp.toPx())
                }
                val pillLeft = (nodeX - pillW / 2f).coerceIn(plotLeft, (plotRight - pillW).coerceAtLeast(plotLeft))
                val radius = CornerRadius(pillH / 2f, pillH / 2f)

                drawRoundRect(
                    color = Color.Black.copy(alpha = (if (isDark) 0.28f else 0.09f) * dragK),
                    topLeft = Offset(pillLeft, pillTop + 2.dp.toPx()),
                    size = Size(pillW, pillH),
                    cornerRadius = radius,
                )
                drawRoundRect(
                    color = cardColor.copy(alpha = 0.96f * dragK),
                    topLeft = Offset(pillLeft, pillTop),
                    size = Size(pillW, pillH),
                    cornerRadius = radius,
                )
                drawRoundRect(
                    color = activeAccent.copy(alpha = 0.28f * dragK),
                    topLeft = Offset(pillLeft, pillTop),
                    size = Size(pillW, pillH),
                    cornerRadius = radius,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawText(
                    textLayoutResult = textLayout,
                    color = foreground.copy(alpha = dragK),
                    topLeft = Offset(pillLeft + padH, pillTop + padV),
                )
            }
        }

        FrequencyBandSelector(
            selectedBand = safeSelected,
            gains = gains,
            maxAvailableHz = maxAvailableHz,
            accentColor = activeAccent,
            enabledProgress = enabledProgress,
            isDark = isDark,
            onSelect = onSelectBand,
        )

        Divider()

        SelectedBandEditor(
            selectedBand = safeSelected,
            gain = selectedGain,
            bandAvailable = EqualizerBands.frequenciesHz[safeSelected] < maxAvailableHz,
            accentColor = activeAccent,
            enabledProgress = enabledProgress,
            isDark = isDark,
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
private fun CurveStatusPill(
    enabled: Boolean,
    enabledProgress: Float,
    primary: Color,
    foreground: Color,
    isDark: Boolean,
) {
    val pillBg = lerp(
        foreground.copy(alpha = if (isDark) 0.085f else 0.055f),
        primary.copy(alpha = if (isDark) 0.18f else 0.11f),
        enabledProgress,
    )
    val contentColor = lerp(
        MaterialTheme.colorScheme.outline,
        primary,
        enabledProgress,
    )
    val dotColor = lerp(
        foreground.copy(alpha = 0.34f),
        primary,
        enabledProgress,
    )

    Row(
        modifier = Modifier
            .clip(ContinuousRoundedRectangle(999.dp))
            .background(pillBg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(dotColor, CircleShape),
        )
        AnimatedContent(
            targetState = enabled,
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            },
            label = "eq-status-label",
        ) { isEnabled ->
            Text(
                text = stringResource(
                    if (isEnabled) R.string.equalizer_curve_active else R.string.equalizer_curve_preview,
                ),
                color = contentColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FrequencyBandSelector(
    selectedBand: Int,
    gains: List<Float>,
    maxAvailableHz: Double,
    accentColor: Color,
    enabledProgress: Float,
    isDark: Boolean,
    onSelect: (Int) -> Unit,
) {
    val foreground = MaterialTheme.colorScheme.onBackground
    val pillFraction by animateFloatAsState(
        targetValue = EqualizerCurveGeometry.bandFraction(selectedBand),
        animationSpec = FluidSettleSpring,
        label = "eq-band-pill",
    )
    val pillBg = lerp(
        foreground.copy(alpha = if (isDark) 0.10f else 0.065f),
        accentColor.copy(alpha = if (isDark) 0.18f else 0.11f),
        enabledProgress,
    )

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(FrequencyLabelHeight)
            .padding(bottom = 2.dp),
    ) {
        val plotWidth = (maxWidth - CurveLeftPadding - CurveRightPadding).coerceAtLeast(1.dp)
        val cellWidth = plotWidth / EqualizerBands.frequenciesHz.size
        val pillWidth = (cellWidth + 4.dp).coerceAtLeast(28.dp)
        val pillCenter = CurveLeftPadding + plotWidth * pillFraction

        Box(
            modifier = Modifier
                .offset(x = pillCenter - pillWidth / 2)
                .align(Alignment.CenterStart)
                .width(pillWidth)
                .height(26.dp)
                .background(pillBg, ContinuousRoundedRectangle(13.dp)),
        )

        EqualizerBands.frequenciesHz.forEachIndexed { index, frequency ->
            val fullLabel = formatFrequency(frequency)
            val selectLabel = stringResource(R.string.equalizer_select_band, fullLabel)
            val center = CurveLeftPadding + plotWidth * EqualizerCurveGeometry.bandFraction(index)
            val selected = index == selectedBand
            val unavailable = frequency >= maxAvailableHz
            val modified = abs(gains.getOrElse(index) { 0f }) >= 0.05f
            val targetTextColor = when {
                selected -> accentColor
                unavailable -> MaterialTheme.colorScheme.outline.copy(alpha = 0.50f)
                else -> foreground.copy(alpha = 0.62f)
            }
            val textColor by animateColorAsState(
                targetValue = targetTextColor,
                animationSpec = tween(160),
                label = "eq-band-color-$index",
            )

            Box(
                modifier = Modifier
                    .offset(x = center - cellWidth / 2)
                    .width(cellWidth)
                    .fillMaxHeight()
                    .mochiPressDeform()
                    .testTag("equalizer-band-chip-$index")
                    .semantics { contentDescription = selectLabel }
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatCompactFrequency(frequency),
                    color = textColor,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                if (modified) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 2.dp)
                            .size(3.dp)
                            .background(
                                color = if (selected) accentColor else accentColor.copy(alpha = 0.55f),
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedBandEditor(
    selectedBand: Int,
    gain: Float,
    bandAvailable: Boolean,
    accentColor: Color,
    enabledProgress: Float,
    isDark: Boolean,
    onEditExactGain: () -> Unit,
) {
    val foreground = MaterialTheme.colorScheme.onBackground
    val frequency = EqualizerBands.frequenciesHz[selectedBand]
    val frequencyLabel = formatFrequency(frequency)
    val valueLabel = formatDb(gain)
    val editLabel = stringResource(R.string.equalizer_edit_gain, frequencyLabel, valueLabel)
    val zeroLabel = stringResource(R.string.equalizer_zero_band)
    val neutralPillBg = foreground.copy(alpha = if (isDark) 0.11f else 0.07f)
    val valuePillBg = lerp(
        neutralPillBg,
        accentColor.copy(alpha = if (isDark) 0.18f else 0.11f),
        enabledProgress,
    )

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.5.dp).padding(top = 10.dp, bottom = 2.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                frequencyLabel,
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedVisibility(
                visible = abs(gain) >= 0.05f,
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
                            EqualizerSettingsStore.setBand(selectedBand, 0f)
                            EqualizerSettingsStore.flush()
                        }
                        .semantics { contentDescription = zeroLabel }
                        .testTag("equalizer-zero-$selectedBand")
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
                modifier = Modifier
                    .defaultMinSize(minWidth = 76.dp, minHeight = 36.dp)
                    .mochiPressDeform()
                    .clip(ContinuousRoundedRectangle(999.dp))
                    .background(valuePillBg)
                    .clickable(role = Role.Button, onClick = onEditExactGain)
                    .semantics { contentDescription = editLabel }
                    .testTag("equalizer-value-$selectedBand")
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    valueLabel,
                    color = accentColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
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
                .padding(top = 6.dp)
                .semantics { contentDescription = editLabel }
                .testTag("equalizer-slider-band-$selectedBand"),
        )
        AnimatedVisibility(
            visible = !bandAvailable,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(140)) + shrinkVertically(),
        ) {
            Text(
                stringResource(R.string.equalizer_band_unavailable),
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

private fun formatDbString(locale: Locale, value: Float): String = String.format(
    locale,
    "%+.1f dB",
    if (abs(value) < 0.05f) 0f else value,
)

internal fun formatCompactFrequency(hz: Double): String = if (hz >= 1_000) {
    val khz = hz / 1_000
    if (khz == khz.toInt().toDouble()) "${khz.toInt()}k" else String.format(Locale.getDefault(), "%.1fk", khz)
} else hz.toInt().toString()
