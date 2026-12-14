package yos.music.player.ui.widgets.basic

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.progressiveBackdropBlur
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope as GlasmioBackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop as GlasmioLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop as glasmioDrawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur as glasmioBlur
import kotlin.math.pow

/**
 * 顶栏真·渐进模糊（1:1 对齐 Glasmio 0.1.6 官方 `ProgressiveBackdropBlur` 双趟可分离高斯算法）：
 *
 * - API 33+：使用 Glasmio / AndroidX 官方双趟水平+垂直可分离高斯逐像素渐进模糊
 *   （`maxRadius = 10dp`、`0.5x` 采样、`startYFraction = 0.42f → endYFraction = 1.0f`），
 *   彻底消除单趟抖动噪点（“若隐若现”）；同时在组件级缓存已编译的水平/垂直 `RuntimeShader` 实例，
 *   尺寸变化（如平板侧栏展开/收起）仅更新 5 个 uniform 绝不重解析 AGSL 字符串，消除 UI 线程 24~51ms 尖峰；
 * - 顶部再叠加与页面背景同色的缓存垂直渐变，确保状态栏与小标题清晰可读；
 * - API 31–32（无 AGSL）：6dp Glasmio 均匀模糊 + 垂直底色渐变 + 底部 DstIn 柔和淡出。
 */
private val MaxBlurRadius = 10.dp
private val BlurTail = 34.dp
private val FadeLength = 42.dp

private const val TINT_MAX_ALPHA = 0.8f
private const val DEFAULT_TINT_FADE_START_FRACTION = 0f
private const val DEFAULT_TINT_CURVE_EXPONENT = 2f

private enum class SeparableBlurKernel(val limit: Int) {
    Short(16), Medium(32), Large(64), ExtraLarge(128), Full(150);

    val horizontalSource: String by lazy { buildSeparablePassShader(isVertical = false, limit = limit) }
    val verticalSource: String by lazy { buildSeparablePassShader(isVertical = true, limit = limit) }
}

private fun buildSeparablePassShader(isVertical: Boolean, limit: Int): String {
    val pairedOffset =
        if (isVertical) "vec2(0.0, i + weightH / weight)"
        else "vec2(i + weightH / weight, 0.0)"
    val oddOffset = if (isVertical) "vec2(0.0, r)" else "vec2(r, 0.0)"
    val axis = if (isVertical) "y" else "x"
    return """
        uniform shader content;
        uniform float blurRadius;
        uniform float extent;
        uniform float startIntensity;
        uniform float endIntensity;
        uniform float2 startPoint;
        uniform float2 endPoint;

        bool inBounds(vec2 p) {
            return p.$axis >= 0.0 && p.$axis < extent;
        }

        vec4 blur(vec2 coord, float radius) {
            float r = floor(radius);
            if (r < 1.0) { return content.eval(coord); }

            float sigma = max(radius / 2.0, 1.0);
            float weightSum = 1.0;
            vec4 result = content.eval(coord);
            float inverseSigmaSquared = 1.0 / (sigma * sigma);
            float weightRatio = exp(-0.5 * inverseSigmaSquared);
            float weightRatioStep = exp(-inverseSigmaSquared);
            float currentWeight = 1.0;

            for (float i = 1.0; i < $limit.0; i += 2.0) {
                if (i >= r) { break; }

                currentWeight *= weightRatio;
                weightRatio *= weightRatioStep;
                float weightL = currentWeight;
                currentWeight *= weightRatio;
                weightRatio *= weightRatioStep;
                float weightH = currentWeight;
                float weight = weightL + weightH;
                vec2 offset = $pairedOffset;

                vec2 newCoord1 = coord - offset;
                if (inBounds(newCoord1)) {
                    weightSum += weight;
                    result += weight * content.eval(newCoord1);
                }

                vec2 newCoord2 = coord + offset;
                if (inBounds(newCoord2)) {
                    weightSum += weight;
                    result += weight * content.eval(newCoord2);
                }
            }

            if (r < 150.0 && mod(r, 2.0) == 1.0) {
                float oddWeight = currentWeight * weightRatio;
                vec2 tailOffset = $oddOffset;
                vec2 oddCoord1 = coord - tailOffset;
                if (inBounds(oddCoord1)) {
                    weightSum += oddWeight;
                    result += oddWeight * content.eval(oddCoord1);
                }
                vec2 oddCoord2 = coord + tailOffset;
                if (inBounds(oddCoord2)) {
                    weightSum += oddWeight;
                    result += oddWeight * content.eval(oddCoord2);
                }
            }

            return result / weightSum;
        }

        half4 main(float2 coord) {
            float2 pa = coord - startPoint;
            float2 ba = endPoint - startPoint;
            float fraction = clamp(dot(pa, ba) / max(dot(ba, ba), 0.0001), 0.0, 1.0);
            float intensity = mix(startIntensity, endIntensity, fraction);
            return half4(blur(coord, blurRadius * intensity));
        }
    """.trimIndent()
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class CachedSeparableProgressiveBlur {
    private var cachedKernel: SeparableBlurKernel? = null
    private var horizontalShader: RuntimeShader? = null
    private var verticalShader: RuntimeShader? = null

    fun createRenderEffect(width: Float, height: Float, maxRadius: Float): androidx.compose.ui.graphics.RenderEffect? {
        if (maxRadius <= 0f || width <= 0f || height <= 0f) return null
        val resolvedRadius = maxRadius.coerceAtMost(150f)
        val kernel = SeparableBlurKernel.entries.firstOrNull { resolvedRadius + 1f <= it.limit }
            ?: SeparableBlurKernel.Full
        if (cachedKernel != kernel || horizontalShader == null || verticalShader == null) {
            cachedKernel = kernel
            horizontalShader = RuntimeShader(kernel.horizontalSource)
            verticalShader = RuntimeShader(kernel.verticalSource)
        }
        val startY = height * 0.42f
        val hShader = requireNotNull(horizontalShader).apply {
            setFloatUniform("blurRadius", resolvedRadius)
            setFloatUniform("extent", width)
            setFloatUniform("startIntensity", 1f)
            setFloatUniform("endIntensity", 0f)
            setFloatUniform("startPoint", 0f, startY)
            setFloatUniform("endPoint", 0f, height)
        }
        val vShader = requireNotNull(verticalShader).apply {
            setFloatUniform("blurRadius", resolvedRadius)
            setFloatUniform("extent", height)
            setFloatUniform("startIntensity", 1f)
            setFloatUniform("endIntensity", 0f)
            setFloatUniform("startPoint", 0f, startY)
            setFloatUniform("endPoint", 0f, height)
        }
        val hEffect = AndroidRenderEffect.createRuntimeShaderEffect(hShader, "content")
        val vEffect = AndroidRenderEffect.createRuntimeShaderEffect(vShader, "content")
        return AndroidRenderEffect.createChainEffect(vEffect, hEffect).asComposeRenderEffect()
    }
}

internal fun evaluateTitleBarTintAlpha(
    t: Float,
    tintMaxAlpha: Float,
    tintFadeStartFraction: Float = DEFAULT_TINT_FADE_START_FRACTION,
    tintCurveExponent: Float = DEFAULT_TINT_CURVE_EXPONENT
): Float {
    if (tintMaxAlpha <= 0f) return 0f
    val clampedT = t.coerceIn(0f, 1f)
    val clampedStart = tintFadeStartFraction.coerceIn(0f, 0.99f)
    val clampedExp = tintCurveExponent.coerceAtLeast(0.01f)
    val tintT = ((clampedT - clampedStart) / (1f - clampedStart)).coerceIn(0f, 1f)
    val smooth = tintT * tintT * (3f - 2f * tintT)
    val tintU = (1f - smooth).coerceIn(0f, 1f)
    if (tintU <= 0.0001f) return 0f
    return (tintMaxAlpha * tintU.toDouble().pow(clampedExp.toDouble()).toFloat()).coerceIn(0f, 1f)
}

private fun buildTitleBarTintBrush(
    tintColor: Color,
    tintMaxAlpha: Float,
    tintFadeStartFraction: Float,
    tintCurveExponent: Float,
): Brush? {
    if (tintMaxAlpha <= 0.001f || tintColor.alpha <= 0.001f) return null
    return Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.00f, tintMaxAlpha, tintFadeStartFraction, tintCurveExponent)),
            0.25f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.25f, tintMaxAlpha, tintFadeStartFraction, tintCurveExponent)),
            0.45f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.45f, tintMaxAlpha, tintFadeStartFraction, tintCurveExponent)),
            0.65f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.65f, tintMaxAlpha, tintFadeStartFraction, tintCurveExponent)),
            0.82f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.82f, tintMaxAlpha, tintFadeStartFraction, tintCurveExponent)),
            1.00f to tintColor.copy(alpha = 0.0f),
        )
    )
}

@Composable
fun titleBarProgressiveBlur(
    backdrop: GlasmioBackdrop,
    tintColor: Color,
    exportedBackdrop: GlasmioLayerBackdrop? = null,
    tintMaxAlpha: Float = TINT_MAX_ALPHA,
    tintFadeStartFraction: Float = DEFAULT_TINT_FADE_START_FRACTION,
    tintCurveExponent: Float = DEFAULT_TINT_CURVE_EXPONENT,
): Modifier = titleBarProgressiveBlurImpl(
    backdrop = backdrop,
    tintColor = tintColor,
    exportedBackdrop = exportedBackdrop,
    tintMaxAlpha = tintMaxAlpha,
    tintFadeStartFraction = tintFadeStartFraction,
    tintCurveExponent = tintCurveExponent,
)

@Composable
private fun titleBarProgressiveBlurImpl(
    backdrop: GlasmioBackdrop,
    tintColor: Color,
    exportedBackdrop: GlasmioLayerBackdrop?,
    tintMaxAlpha: Float,
    tintFadeStartFraction: Float,
    tintCurveExponent: Float,
): Modifier {
    val isApi33Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val isApi31To32 = !isApi33Plus
    val safeTintMax = tintMaxAlpha.coerceIn(0f, 1f)
    val safeTintStart = tintFadeStartFraction.coerceIn(0f, 0.99f)
    val safeTintExp = tintCurveExponent.coerceAtLeast(0.01f)

    val tintBrush = remember(tintColor, safeTintMax, safeTintStart, safeTintExp) {
        buildTitleBarTintBrush(tintColor, safeTintMax, safeTintStart, safeTintExp)
    }

    val topBandSource = LocalTitleTopBandSource.current
    if (isApi33Plus && exportedBackdrop == null && topBandSource != null) {
        val blurLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
        val cachedBlur = remember { CachedSeparableProgressiveBlur() }
        val blurState = remember {
            object {
                var lastBufSize = androidx.compose.ui.unit.IntSize.Zero
                var lastRasterSize = androidx.compose.ui.unit.IntSize.Zero
                var lastSource: io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop? = null
                var lastMaxRadius = Float.NaN
                var lastTintColor = Color.Unspecified
            }
        }
        return Modifier
            .layout { measurable, constraints ->
                val tail = BlurTail.roundToPx()
                if (!constraints.hasBoundedHeight || tail <= 0) {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                } else {
                    val barHeight = constraints.maxHeight
                    val placeable = measurable.measure(
                        constraints.copy(maxHeight = barHeight + tail)
                    )
                    layout(placeable.width, barHeight) { placeable.place(0, 0) }
                }
            }
            .drawBehind {
                val rev = topBandSource.revision.intValue
                val rasterSize = topBandSource.raster.size
                if (rev <= 0 || rasterSize.width <= 0 || rasterSize.height <= 0) {
                    return@drawBehind
                }
                val s = topBandSource.renderScale
                val bufW = kotlin.math.ceil(size.width * s).toInt().coerceAtLeast(1)
                val bufH = kotlin.math.ceil(size.height * s).toInt().coerceAtLeast(1)
                val bufSize = androidx.compose.ui.unit.IntSize(bufW, bufH)
                val maxRadiusPx = MaxBlurRadius.toPx() * s
                val effectDirty = blurState.lastBufSize != bufSize ||
                    blurState.lastMaxRadius != maxRadiusPx
                if (effectDirty) {
                    blurLayer.renderEffect = cachedBlur.createRenderEffect(
                        width = bufW.toFloat(),
                        height = bufH.toFloat(),
                        maxRadius = maxRadiusPx,
                    )
                    blurState.lastMaxRadius = maxRadiusPx
                }
                if (blurState.lastBufSize != bufSize ||
                    blurState.lastRasterSize != rasterSize ||
                    blurState.lastSource !== topBandSource.recordedSource ||
                    blurState.lastTintColor != tintColor ||
                    blurLayer.size != bufSize
                ) {
                    blurLayer.clip = true
                    blurLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                    blurLayer.record(bufSize) {
                        if (rasterSize.width < bufW || rasterSize.height < bufH) {
                            drawRect(tintColor)
                        }
                        drawLayer(topBandSource.raster)
                    }
                    blurState.lastBufSize = bufSize
                    blurState.lastRasterSize = rasterSize
                    blurState.lastSource = topBandSource.recordedSource
                    blurState.lastTintColor = tintColor
                }
                withTransform({
                    scale(1f / s, 1f / s, androidx.compose.ui.geometry.Offset.Zero)
                }) {
                    drawLayer(blurLayer)
                }
                if (tintBrush != null) {
                    drawRect(brush = tintBrush)
                }
            }
    }

    val effects: GlasmioBackdropEffectScope.() -> Unit = remember(isApi33Plus) {
        {
            if (isApi33Plus) {
                progressiveBackdropBlur(
                    maxRadius = MaxBlurRadius.toPx(),
                    startYFraction = 0.42f,
                    endYFraction = 1f,
                    startIntensity = 1f,
                    endIntensity = 0f,
                )
            } else {
                glasmioBlur(6.dp.toPx())
            }
        }
    }

    val onDrawSurface: (DrawScope.() -> Unit)? = remember(tintBrush) {
        tintBrush?.let { brush -> { drawRect(brush = brush) } }
    }

    val onDrawFront: (DrawScope.() -> Unit)? = remember(isApi31To32) {
        if (isApi31To32) {
            {
                val fadeStartFraction = ((size.height - FadeLength.toPx()) / size.height.coerceAtLeast(1f))
                    .coerceIn(0f, 1f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black,
                        fadeStartFraction to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        } else {
            null
        }
    }

    val rectShapeProvider = remember { { RectangleShape } }
    return Modifier
        .layout { measurable, constraints ->
            val tail = BlurTail.roundToPx()
            if (!constraints.hasBoundedHeight || tail <= 0) {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            } else {
                val barHeight = constraints.maxHeight
                val placeable = measurable.measure(
                    constraints.copy(maxHeight = barHeight + tail)
                )
                layout(placeable.width, barHeight) { placeable.place(0, 0) }
            }
        }
        .then(
            if (isApi31To32) {
                Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            } else {
                Modifier
            }
        )
        .glasmioDrawPlainBackdrop(
            backdrop = backdrop,
            shape = rectShapeProvider,
            effects = effects,
            exportedBackdrop = exportedBackdrop,
            samplingScale = ProgressiveBlurSamplingScale,
            onDrawSurface = onDrawSurface,
            onDrawFront = onDrawFront,
        )
}

private val ProgressiveBlurSamplingScale: (Size, androidx.compose.ui.unit.Density) -> Float =
    { _, _ -> 0.5f }
