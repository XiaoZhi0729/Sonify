package yos.music.player.ui.widgets.basic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.BackdropLuminance
import io.github.neoruaa.glasmio.glass.render.rememberBackdropLuminance
import io.github.neoruaa.glasmio.glass.render.sampleBackdropLuminance
import yos.music.player.code.utils.others.GlassDiagnostics
import kotlin.math.abs

/**
 * 大面积玻璃表面的自适应内容色，统一转发至 Glasmio 原生 [io.github.neoruaa.glasmio.core.LocalGlassContentColor]。
 *
 * 使用无 backing field 的 getter 而非顶层 `val = ...`，避免在默认 JDK 17 下执行纯公式单测
 * （`AdaptiveBackdropLuminanceFormulaTest`）时由文件 `<clinit>` 触发 Java 21 Glasmio 类加载。
 * `null` 表示所在表面未启用自适应，消费方必须回退主题色。
 */
val LocalGlassContentColor: ProvidableCompositionLocal<Color?>
    get() = io.github.neoruaa.glasmio.core.LocalGlassContentColor

/**
 * 平均亮度 0..1 → [-1,1] 保号平方（平方让中段更迟钝、两端更陡）。
 * l>0 = 玻璃背后偏亮，l<0 = 偏暗；亮侧封顶 [BrightLuminanceCap] 避免纯白页压平对比度。
 */
internal const val BrightLuminanceCap = 0.6f

internal fun backdropSignedLuminance(luminance: Float): Float {
    val signed = luminance * 2f - 1f
    return (signed * abs(signed)).coerceIn(-1f, BrightLuminanceCap)
}

/** 亮背景提亮更多、暗背景也稍提亮。 */
internal fun adaptiveBrightness(l: Float): Float = if (l > 0f) 0.1f + 0.4f * l else 0.1f + 0.3f * l

/** 背景越亮对比度越低（白纱感），暗背景保持原对比。 */
internal fun adaptiveContrast(l: Float): Float = if (l > 0f) 1f - l else 1f

/**
 * 模糊半径调制：亮背景磨砂更强（×2 封顶），暗背景更通透（×0.25 下限）。
 */
fun adaptiveBlurPx(basePx: Float, l: Float): Float =
    if (l > 0f) basePx * (1f + l) else basePx * (1f + 0.75f * l)

/**
 * 表面纱不透明度：亮背景维持磨砂面（0.5），暗背景趋向透明（0.10）。
 * luminance 传原始 0..1 采样亮度。
 */
internal fun adaptiveSurfaceVeilAlpha(luminance: Float): Float =
    0.10f + 0.40f * luminance.coerceIn(0f, 1f)

/**
 * 基于 Glasmio 原生 [BackdropLuminance]（30Hz 限频 + 离主线程 16×16 硬件回读）的自适应亮度包装器。
 *
 * 调用方将 [backdropLuminance] 直接传给 Glasmio `drawBackdrop(..., luminanceState = ...)` /
 * `navigationGlassBackground(..., luminanceState = ...)`，或挂接 [sampleLuminance] 即可自动采样，
 * 无需手工维护离屏 `GraphicsLayer` 与 250ms 轮询协程。
 */
@Stable
class AdaptiveBackdropLuminance internal constructor(
    val backdropLuminance: BackdropLuminance,
    private val tag: String,
    initialLuminance: Float
) {
    internal val sampledLuminance = mutableFloatStateOf(initialLuminance)
    internal val displayedLuminance = mutableFloatStateOf(initialLuminance)

    private var luminanceState: () -> Float = { initialLuminance }
    private var contentColorState: () -> Color =
        { if (initialLuminance > 0.5f) Color.Black else Color.White }
    private var displayFrozenState: () -> Boolean = { false }

    internal fun bind(
        luminance: State<Float>,
        contentColor: State<Color>,
        displayFrozen: () -> Boolean
    ) {
        luminanceState = luminance::value
        contentColorState = contentColor::value
        displayFrozenState = displayFrozen
    }

    internal fun onRawSample(luminance: Float) {
        val clamped = luminance.coerceIn(0f, 1f)
        sampledLuminance.floatValue = clamped
        if (!displayFrozenState()) {
            displayedLuminance.floatValue = clamped
        }
        GlassDiagnostics.state(
            "display_state:$tag",
            "sampled=${"%.3f".format(sampledLuminance.floatValue)} displayed=${"%.3f".format(displayedLuminance.floatValue)} frozen=${displayFrozenState()}"
        )
    }

    /** 原始平滑亮度（0..1），供需要亮度本身的调用方使用。 */
    fun luminance(): Float = luminanceState()

    /** 保号平方映射，变化只触发重绘不触发重组。 */
    fun l(): Float = backdropSignedLuminance(luminanceState())

    /** 自适应内容色：亮背景黑字、暗背景白字，tween(1000) 平滑。 */
    fun contentColor(): Color = contentColorState()

    /** 对指定 Glasmio [backdrop] 挂接无材质纯亮度探针。 */
    fun Modifier.sampleLuminance(
        backdrop: GlasmioBackdrop,
        sampleBounds: (() -> Rect)? = null,
    ): Modifier = sampleBackdropLuminance(
        backdrop = backdrop,
        luminanceState = backdropLuminance,
        sampleBounds = sampleBounds,
    )
}

/**
 * 创建由 Glasmio [BackdropLuminance] 驱动的自适应亮度状态。
 * `enabled = false` 返回 null，调用方保持静态材质分支。
 *
 * [initialLuminance] 用主题底色先验（浅色 1f / 深色 0f），避免首帧从中间值闪变。
 */
@Composable
fun rememberAdaptiveBackdropLuminance(
    enabled: Boolean,
    tag: String,
    initialLuminance: Float,
    freezeDisplay: Boolean = false
): AdaptiveBackdropLuminance? {
    GlassDiagnostics.state(
        "luminance_gate:$tag",
        "enabled=$enabled glasmioNative=true"
    )
    if (!enabled) return null
    val rawLuminance = rememberBackdropLuminance()
    val luminance = remember(tag, rawLuminance) {
        GlassDiagnostics.event("luminance_instance", "tag=$tag initial=$initialLuminance")
        AdaptiveBackdropLuminance(rawLuminance, tag, initialLuminance)
    }
    val freezeState = rememberUpdatedState(freezeDisplay)
    val frozenReader = remember(luminance) { { freezeState.value } }

    val latestSample = rawLuminance.value
    LaunchedEffect(luminance, latestSample) {
        if (latestSample != null) {
            luminance.onRawSample(latestSample)
        }
    }
    LaunchedEffect(luminance, freezeDisplay) {
        if (!freezeDisplay) {
            val sampled = luminance.sampledLuminance.floatValue
            if (luminance.displayedLuminance.floatValue != sampled) {
                GlassDiagnostics.event(
                    "luminance_unfreeze",
                    "tag=$tag sampled=${"%.3f".format(sampled)}"
                )
                luminance.displayedLuminance.floatValue = sampled
            }
        }
    }
    val animatedLuminance = animateFloatAsState(
        targetValue = luminance.displayedLuminance.floatValue,
        animationSpec = tween(1000),
        label = "${tag}Luminance"
    )
    val adaptiveContentColor = animateColorAsState(
        targetValue = if (luminance.displayedLuminance.floatValue > 0.5f) Color.Black else Color.White,
        animationSpec = tween(1000),
        label = "${tag}ContentColor"
    )
    luminance.bind(animatedLuminance, adaptiveContentColor, frozenReader)
    return luminance
}
