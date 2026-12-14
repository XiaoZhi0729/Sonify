package yos.music.player.ui.widgets.basic

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope as GlasmioBackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop as GlasmioLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop as glasmioDrawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur as glasmioBlur
import io.github.neoruaa.glasmio.glass.render.effects.runtimeShaderEffect
import kotlin.math.pow

/**
 * 顶栏真·渐进模糊（AGSL 版，基于 Glasmio `drawPlainBackdrop` + `runtimeShaderEffect`）。
 *
 * 模糊**半径本身**随 Y 连续变化，顶部最大 14dp、向下收到 0，是真正逐像素的渐进散焦。
 *
 * 管线（API 33+）：AGSL 黄金角抖动多重采样近似高斯散焦，直接运行在 Glasmio 离屏缓冲上，
 * 缓冲由 backdrop 的 `padding` 向外扩一圈，使模糊能采样到节点框外的真实内容，边缘不发虚。
 *
 * API 31–32（有 RenderEffect、无 AGSL）：6dp Glasmio 均匀模糊 + 垂直底色渐变 + 底部 DstIn 柔和淡出。
 */
private val MaxBlurRadius = 14.dp

/**
 * 模糊层向顶栏**下方**多画的高度：布局高度不变，只把采样/绘制延伸出去。
 * 渐进衰减与淡出尾巴因此能延伸到顶栏下方，观感上是一条更长的过渡，
 * 而不是在顶栏底边处戛然而止。
 */
private val BlurTail = 24.dp

/**
 * 淡出总长度（相对模糊层底部向上量）。它必须 ≤ 模糊层高度，
 * 且**恰好在层底降到 0**，否则层底边界处会留下一条硬边。
 */
private val FadeLength = 42.dp

/**
 * 页面底色渐变在**顶栏最顶端**的不透明度（底端恒为 0，按模糊能量 u² 平滑递增到这里）。
 * 1.0 = 顶栏最顶端就是页面本色（状态栏区完全不透出内容）；当前取 0.8，使状态栏区
 * 仍能透出一层渐进模糊的内容，顶部不会是一块死板的纯色。越往下越透、
 * 渐渐露出渐进模糊的内容；颜色取自页面背景（[titleBarProgressiveBlur] 的 tint），
 * 因此整条渐变与页面背景同色系，不会出现"顶栏比页面更白/更灰"的色差。
 * 曲线取 u²（随模糊能量而非半径）的原因见着色器内注释：保证涂层不先于模糊出现。
 */
private const val TINT_MAX_ALPHA = 0.8f
private const val DEFAULT_TINT_FADE_START_FRACTION = 0f
private const val DEFAULT_TINT_CURVE_EXPONENT = 2f

/**
 * 计算顶栏渐进模糊在归一化纵坐标 [t] (`0` 顶边 → `1` 模糊尾底边) 处的页面底色叠加权重，
 * 与 AGSL 着色器 [PROGRESSIVE_BLUR_SHADER] 的 `tintMax * pow(1 - smoothstep(tintFadeStart, 1, t), tintCurveExp)`
 * 逐项一致，同时用于 API < 33 回退渐变色标生成与单元测试。
 */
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

/**
 * 顶栏渐进模糊的修饰符。
 *
 * 布局高度保持调用处给的原值（不撑高顶栏），但采样/绘制会向下方多延伸 [BlurTail]，
 * 所以淡出尾巴落在顶栏下方而不是被裁掉。
 *
 * @param backdrop 顶栏采样源（见 [rememberTitleBackdrop]）
 * @param tintColor 渐变用页面底色；必须与页面实际背景一致（见 [LocalTitlePageColor]），
 * 否则顶栏渐变会与页面出现色差
 * @param exportedBackdrop 非空时把本层**绘制后的结果**（模糊 + 底色 + 淡出，不含节点内容）
 * 同时录进这个层。顶栏上的玻璃圆钮用它做采样源：圆钮背后的真实像素是这层材质，
 * 而不是 [backdrop] 里的原始内容；只采样原始内容会让钮内画面比周围更清晰、且缺顶栏底色。
 * 录制块与节点的绘制同帧、按节点局部坐标对齐，故与圆钮采样位置天然一致。
 * @param tintMaxAlpha 顶部底色最大不透明度（默认 [TINT_MAX_ALPHA] = 0.8f）。
 * @param tintFadeStartFraction 底色开始衰减的归一化纵坐标（默认 0f；较高吸顶头如搜索结果页可适当延后）。
 * @param tintCurveExponent 底色衰减曲线幂次（默认 2f，即 `u²`；较小幂次可让中下段保留更柔和的底色衬托）。
 */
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

    val effects: GlasmioBackdropEffectScope.() -> Unit =
        remember(tintColor, safeTintMax, safeTintStart, safeTintExp) {
            {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val maxRadiusPx = MaxBlurRadius.roundToPx().toFloat()
                    // Glasmio BackdropEffectScope 的 size 与 density 已按 samplingScale 缩放，
                    // 缓冲向外扩一圈，边缘采样可摸到框外真实内容。
                    padding = maxRadiusPx
                    val pad = padding
                    val contentW = size.width
                    val contentH = size.height
                    val bufferW = contentW + 2f * pad
                    val bufferH = contentH + 2f * pad
                    // 淡出终点固定在层底（否则层底出现硬边），起点由 FadeLength 决定
                    val fadeStart = (size.height - FadeLength.toPx()).coerceAtLeast(0f)

                    runtimeShaderEffect(
                        key = "ProgressiveBlur",
                        shaderString = PROGRESSIVE_BLUR_SHADER,
                        uniformShaderName = "content",
                    ) {
                        setFloatUniform("contentOrigin", pad, pad)
                        setFloatUniform("contentSize", contentW, contentH)
                        setFloatUniform("bufferSize", bufferW, bufferH)
                        setFloatUniform("maxRadius", maxRadiusPx)
                        setFloatUniform("fadeStart", fadeStart)
                        setColorUniform("tint", tintColor)
                        setFloatUniform("tintMax", safeTintMax)
                        setFloatUniform("tintFadeStart", safeTintStart)
                        setFloatUniform("tintCurveExp", safeTintExp)
                    }
                } else {
                    // API 31–32：无 AGSL，使用 6dp 均匀模糊，配合表面底色渐变与底部柔和淡出
                    glasmioBlur(6.dp.toPx())
                }
            }
        }

    val onDrawSurface: (DrawScope.() -> Unit)? = remember(
        tintColor,
        isApi33Plus,
        safeTintMax,
        safeTintStart,
        safeTintExp
    ) {
        if (isApi33Plus) {
            null
        } else {
            val isCustomTintCurve = safeTintMax != TINT_MAX_ALPHA ||
                safeTintStart != DEFAULT_TINT_FADE_START_FRACTION ||
                safeTintExp != DEFAULT_TINT_CURVE_EXPONENT
            val brush = if (isCustomTintCurve) {
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.00f, safeTintMax, safeTintStart, safeTintExp)),
                        0.35f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.35f, safeTintMax, safeTintStart, safeTintExp)),
                        0.55f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.55f, safeTintMax, safeTintStart, safeTintExp)),
                        0.72f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.72f, safeTintMax, safeTintStart, safeTintExp)),
                        0.88f to tintColor.copy(alpha = evaluateTitleBarTintAlpha(0.88f, safeTintMax, safeTintStart, safeTintExp)),
                        1.00f to tintColor.copy(alpha = 0.0f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    0.0f to tintColor.copy(alpha = 0.85f),
                    0.55f to tintColor.copy(alpha = 0.50f),
                    1.0f to tintColor.copy(alpha = 0.0f)
                )
            }
            {
                drawRect(brush = brush)
            }
        }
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
    val topBandSource = LocalTitleTopBandSource.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && exportedBackdrop == null && topBandSource != null) {
        // 零冗余 0.5x 直通管线（API 33+）：直接复用页面已光栅化的 0.5x topBandSource.raster，
        // 在单张 0.5x blurLayer 上运行 12-tap AGSL 渐进散焦并用硬件双线性上采样直绘主帧缓冲，
        // 省去 DrawBackdropNode 额外的 1436×166 复制层与全分辨率 2800×259 / 1280×406 离屏层（-1 层 & -75% 片元）。
        val blurLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
        val blurState = remember {
            object {
                var lastBufSize = androidx.compose.ui.unit.IntSize.Zero
                var lastRasterSize = androidx.compose.ui.unit.IntSize.Zero
                var lastSource: io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop? = null
                var lastTintColor = Color.Unspecified
                var lastMaxRadius = Float.NaN
                var lastFadeStart = Float.NaN
                var lastTintMax = Float.NaN
                var lastTintStart = Float.NaN
                var lastTintExp = Float.NaN
                var shader: android.graphics.RuntimeShader? = null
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
                val fadeStartPx = (size.height - FadeLength.toPx()).coerceAtLeast(0f) * s
                val effectDirty = blurState.shader == null ||
                    blurState.lastBufSize != bufSize ||
                    blurState.lastRasterSize != rasterSize ||
                    blurState.lastTintColor != tintColor ||
                    blurState.lastMaxRadius != maxRadiusPx ||
                    blurState.lastFadeStart != fadeStartPx ||
                    blurState.lastTintMax != safeTintMax ||
                    blurState.lastTintStart != safeTintStart ||
                    blurState.lastTintExp != safeTintExp
                if (effectDirty) {
                    val shader = blurState.shader
                        ?: android.graphics.RuntimeShader(PROGRESSIVE_BLUR_SHADER).also { blurState.shader = it }
                    shader.setFloatUniform("contentOrigin", 0f, 0f)
                    shader.setFloatUniform("contentSize", bufW.toFloat(), bufH.toFloat())
                    shader.setFloatUniform("bufferSize", rasterSize.width.toFloat(), rasterSize.height.toFloat())
                    shader.setFloatUniform("maxRadius", maxRadiusPx)
                    shader.setFloatUniform("fadeStart", fadeStartPx)
                    shader.setColorUniform(
                        "tint",
                        android.graphics.Color.valueOf(
                            tintColor.red,
                            tintColor.green,
                            tintColor.blue,
                            tintColor.alpha,
                        ),
                    )
                    shader.setFloatUniform("tintMax", safeTintMax)
                    shader.setFloatUniform("tintFadeStart", safeTintStart)
                    shader.setFloatUniform("tintCurveExp", safeTintExp)
                    blurLayer.renderEffect = android.graphics.RenderEffect
                        .createRuntimeShaderEffect(shader, "content")
                        .asComposeRenderEffect()
                    blurState.lastRasterSize = rasterSize
                    blurState.lastTintColor = tintColor
                    blurState.lastMaxRadius = maxRadiusPx
                    blurState.lastFadeStart = fadeStartPx
                    blurState.lastTintMax = safeTintMax
                    blurState.lastTintStart = safeTintStart
                    blurState.lastTintExp = safeTintExp
                }
                if (blurState.lastBufSize != bufSize ||
                    blurState.lastSource !== topBandSource.recordedSource ||
                    blurLayer.size != bufSize
                ) {
                    blurLayer.clip = true
                    blurLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                    blurLayer.record(bufSize) {
                        drawLayer(topBandSource.raster)
                    }
                    blurState.lastBufSize = bufSize
                    blurState.lastSource = topBandSource.recordedSource
                }
                withTransform({
                    scale(1f / s, 1f / s, androidx.compose.ui.geometry.Offset.Zero)
                }) {
                    drawLayer(blurLayer)
                }
            }
    }
    return Modifier
        // 只放大测量/绘制，不改上报高度：顶栏布局仍是原高度，
        // 多出来的 [BlurTail] 作为出界的淡出尾巴压在下方内容上。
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
        // API 31–32 的 DstIn 淡出必须跑在独立离屏缓冲里，前置独立 graphicsLayer 避免禁用层复用缓存。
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
            // 1:1 对齐 Glasmio ProgressiveBackdropBlur 的 0.5x 半分辨率离屏采样：
            // 14dp 渐进散焦+渐变在 0.5x 下与原生像素观感完全一致，同时将 20-tap AGSL 像素吞吐降至 1/4。
            samplingScale = ProgressiveBlurSamplingScale,
            onDrawSurface = onDrawSurface,
            onDrawFront = onDrawFront,
        )
}

private val ProgressiveBlurSamplingScale: (androidx.compose.ui.geometry.Size, androidx.compose.ui.unit.Density) -> Float =
    { _, _ -> 0.5f }

// 两端导数为 0 的 S 曲线，收尾比 smoothstep 更绵
private const val SOFTER_STEP = """
float softerstep(float a, float b, float x) {
    float s = clamp((x - a) / max(b - a, 0.0001), 0.0, 1.0);
    return s * s * s * (s * (s * 6.0 - 15.0) + 10.0);
}
"""

private const val PROGRESSIVE_BLUR_SHADER = """
uniform shader content;
uniform float2 contentOrigin;
uniform float2 contentSize;
uniform float2 bufferSize;
uniform float maxRadius;
uniform float fadeStart;
layout(color) uniform half4 tint;
uniform float tintMax;
uniform float tintFadeStart;
uniform float tintCurveExp;

$SOFTER_STEP

float ign(float2 p) {
    return fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715))));
}

half4 progressiveBlur(float2 coord, float radius) {
    if (radius < 0.5) {
        return content.eval(coord);
    }
    float ang = ign(coord) * 6.2831853;
    float ca = cos(ang);
    float sa = sin(ang);
    float2 u = float2(ca, sa) * radius;
    float2 v = float2(-sa, ca) * radius;
    float2 maxCoord = max(bufferSize - 1.0, float2(0.0));
    half4 sum = half4(0.0);
    float wsum = 0.0;
    half4 c;
    // 12-tap 黄金角 Vogel 采样核配合 IGN 像素旋转抖动与 0.5x 半分辨率缓冲，
    // 在顶栏 14dp 渐进散焦 + 顶部底色叠加下与 20-tap 肉眼无差，降低 40% 片元采样开销。
    c = content.eval(coord);
    if (c.a > 0.02) { sum += c * 0.1280; wsum += 0.1280; }
    c = content.eval(clamp(coord + u * -0.2286 + v * 0.2094, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.1165; wsum += 0.1165; }
    c = content.eval(clamp(coord + u * 0.0369 + v * -0.4202, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.1060; wsum += 0.1060; }
    c = content.eval(clamp(coord + u * 0.3118 + v * 0.4067, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0965; wsum += 0.0965; }
    c = content.eval(clamp(coord + u * -0.5813 + v * -0.1028, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0878; wsum += 0.0878; }
    c = content.eval(clamp(coord + u * 0.5563 + v * -0.3539, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0799; wsum += 0.0799; }
    c = content.eval(clamp(coord + u * -0.1886 + v * 0.7016, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0727; wsum += 0.0727; }
    c = content.eval(clamp(coord + u * -0.3638 + v * -0.7005, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0662; wsum += 0.0662; }
    c = content.eval(clamp(coord + u * 0.7995 + v * 0.2920, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0602; wsum += 0.0602; }
    c = content.eval(clamp(coord + u * -0.8404 + v * 0.3469, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0548; wsum += 0.0548; }
    c = content.eval(clamp(coord + u * 0.4092 + v * -0.8746, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0499; wsum += 0.0499; }
    c = content.eval(clamp(coord + u * 0.3055 + v * 0.9740, float2(0.0), maxCoord));
    if (c.a > 0.02) { sum += c * 0.0454; wsum += 0.0454; }
    if (wsum < 0.0001) {
        return content.eval(coord);
    }
    return sum / wsum;
}

half4 main(float2 coord) {
    // padding 边距不上屏：直接直通
    float2 local = coord - contentOrigin;
    if (local.x < 0.0 || local.y < 0.0 ||
        local.x >= contentSize.x || local.y >= contentSize.y) {
        return content.eval(coord);
    }
    float t = clamp(local.y / max(contentSize.y, 1.0), 0.0, 1.0);
    float u = 1.0 - smoothstep(0.0, 1.0, t);
    float radius = maxRadius * u;
    half4 color = progressiveBlur(coord, radius);
    // 淡出用像素定位（而非层高的比例），这样顶栏高度变化时，
    // 尾巴与顶栏底边的相对关系保持不变
    float edge = softerstep(fadeStart, contentSize.y, local.y);
    float rawPresence = clamp(color.a, 0.0, 1.0);
    if (tintMax > 0.0) {
        // 页面底色渐变：层底透明 → 层顶 tintMax。
        // 支持通过 tintFadeStart / tintCurveExp 调整高吸顶头（如搜索结果页）的底色保持区间与衰减速率；
        // 默认值 (0.0, 2.0) 退化为 u*u，与标准顶栏行为一致。
        // 在尾段 edge 淡出前混合底色，再统一乘 (1.0 - edge)，避免尾段出现双重衰减硬缝。
        float tintT = clamp((t - tintFadeStart) / max(1.0 - tintFadeStart, 0.0001), 0.0, 1.0);
        float tintU = 1.0 - smoothstep(0.0, 1.0, tintT);
        float tintCurve = tintU > 0.0001 ? pow(tintU, max(tintCurveExp, 0.01)) : 0.0;
        color = mix(color, tint * rawPresence, tintMax * tintCurve * rawPresence);
    }
    color *= (1.0 - edge);
    return color;
}
"""
