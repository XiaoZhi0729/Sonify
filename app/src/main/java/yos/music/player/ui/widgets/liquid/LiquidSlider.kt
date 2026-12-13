package yos.music.player.ui.widgets.liquid

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.kyant.backdrop.Backdrop as LegacyBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioSlider
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.widgets.mochi.MochiSlider

/**
 * 液态玻璃滑动条（内核已迁移至 Glasmio [GlasmioSlider]，内置 `NativeControlLensStyle.SliderThumb`）。
 *
 * - 重组作用域隔离：Glasmio 原生 [GlasmioSlider] 接收值参数 `value: Float`，本包装层保留
 *   函数式 `value: () -> Float` 对外契约，并将状态读取收口到极简叶子 Composable [GlasmioSliderValueLeaf]
 *   中，拖动滑块时不会触发外层页面、卡片或 backdrop 创建作用域重组。
 * - 测试锚点：统一附加 `testTag("liquid_slider")`，保持 UI 测试与模式切换校验稳定。
 */
@Composable
fun LiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    backdrop: GlasmioBackdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    GlasmioSliderValueLeaf(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        backdrop = backdrop,
        onValueChangeFinished = onValueChangeFinished,
        modifier = modifier.testTag("liquid_slider"),
    )
}

/**
 * 过渡期重载：兼容仍传入旧 [com.kyant.backdrop.Backdrop] 的调用方，内部通过 [rememberGlasmioBackdrop]
 * 零拷贝桥接至 Glasmio（Phase 6 删除旧 Backdrop 时一并移除）。
 */
@Composable
fun LiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    backdrop: LegacyBackdrop,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") visibilityThreshold: Float = 0.001f,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val glasmioBackdrop = rememberGlasmioBackdrop(backdrop)
    LiquidSlider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        backdrop = glasmioBackdrop,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
    )
}

@Composable
private fun GlasmioSliderValueLeaf(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    backdrop: GlasmioBackdrop,
    onValueChangeFinished: (() -> Unit)?,
    modifier: Modifier,
) {
    val raw = value()
    val safeValue = (if (raw.isFinite()) raw else valueRange.start).coerceIn(valueRange)
    GlasmioSlider(
        value = safeValue,
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = valueRange,
        enabled = enabled,
        backdrop = backdrop,
        onValueChangeFinished = onValueChangeFinished,
    )
}

@Composable
private fun MochiSliderValueLeaf(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    origin: Float?,
    onValueChangeFinished: (() -> Unit)?,
    modifier: Modifier,
) {
    MochiSlider(
        value = value(),
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = valueRange,
        steps = steps,
        origin = origin,
        onValueChangeFinished = onValueChangeFinished,
    )
}

/**
 * 统一滑块入口（与 [YosSwitch] 同一切换规则）：
 * 开启液态玻璃（[SettingsLibrary.BarBlurEffect] == true）时使用 [LiquidSlider]
 * （底层为 Glasmio [GlasmioSlider]），否则使用 mochi-compose 的 [MochiSlider]。
 *
 * backdrop 拓扑：默认以当前行卡片底色（`MaterialTheme.colorScheme.onSecondary`）的
 * `rememberCanvasBackdrop(color)` 兜底，触发 Glasmio 位置无关静态缓存，严禁采样页面级
 * `LayerBackdrop` 以避免 RenderNode 自引用。
 */
@Composable
fun YosSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    contentBackdrop: LegacyBackdrop? = null,
    glasmioBackdrop: GlasmioBackdrop? = null,
    steps: Int = 0,
    origin: Float? = null,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    if (SettingsLibrary.BarBlurEffect) {
        val fallbackCardColor = MaterialTheme.colorScheme.onSecondary
        val resolvedBackdrop: GlasmioBackdrop = when {
            glasmioBackdrop != null -> glasmioBackdrop
            contentBackdrop != null -> rememberGlasmioBackdrop(contentBackdrop)
            else -> rememberCanvasBackdrop(fallbackCardColor)
        }
        LiquidSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            backdrop = resolvedBackdrop,
            modifier = modifier,
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished,
        )
    } else {
        MochiSliderValueLeaf(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            origin = origin,
            onValueChangeFinished = onValueChangeFinished,
            modifier = modifier,
        )
    }
}
