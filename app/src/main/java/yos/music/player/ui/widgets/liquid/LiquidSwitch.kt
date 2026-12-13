package yos.music.player.ui.widgets.liquid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop as LegacyBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.widgets.mochi.MochiSwitch
import kotlin.math.abs

/**
 * 保留供单测与过渡期控件使用的闲置门禁判定（Phase 6 清理旧控件测试时评估移除）。
 */
internal fun isLiquidControlGlassActive(
    isPressed: Boolean,
    pressProgress: Float,
): Boolean = isPressed || pressProgress > 0.001f

private val GlasmioSwitchBaseWidth = 63.dp
private val GlasmioSwitchBaseHeight = 28.dp

/**
 * 液态玻璃开关（内核已迁移至 Glasmio [GlasmioSwitch]，内置 `NativeControlLensStyle.SwitchThumb`）。
 *
 * - backdrop 拓扑：设置行内开关位于页面录制子树内，严禁采页面级 `LayerBackdrop`（会自引用）；
 *   默认以当前行卡片底色（`MaterialTheme.colorScheme.onSecondary`）的 `rememberCanvasBackdrop(color)`
 *   兜底，触发 Glasmio 位置无关静态缓存。弹层内调用方（如播放页定时关闭）可通过
 *   [glasmioBackdrop] 或过渡期 [contentBackdrop] 传入安全采样源。
 * - 尺寸适配：`GlasmioSwitch` 固定 iOS 27 标准 `63×28dp` 光学几何；当调用方传入非 `28dp`
 *   高度（如 `25dp`/`24dp`）时外层占精确缩放槽位，内层通过 `graphicsLayer` 等比缩放，
 *   不破坏原生透镜比例。
 * - 受控回弹：若调用方传入 [checkedState] 且 `onCheckedChange` 未改变真实状态（展示型/禁用开关），
 *   通过轻量 `reconcileEpoch` 立即恢复视觉位置，保证绝不与真实状态脱钩。
 */
@Composable
fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    switchHeight: Dp = GlasmioSwitchBaseHeight,
    checkedState: (() -> Boolean)? = null,
    contentBackdrop: LegacyBackdrop? = null,
    glasmioBackdrop: GlasmioBackdrop? = null,
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val fallbackCardColor = MaterialTheme.colorScheme.onSecondary
    val resolvedBackdrop: GlasmioBackdrop = when {
        glasmioBackdrop != null -> glasmioBackdrop
        contentBackdrop != null -> rememberGlasmioBackdrop(contentBackdrop)
        else -> rememberCanvasBackdrop(fallbackCardColor)
    }

    val interactive = onCheckedChange != null
    val currentChecked = checkedState?.invoke() ?: checked
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val currentCheckedState by rememberUpdatedState(checkedState)
    var reconcileEpoch by remember { mutableIntStateOf(0) }

    val handleCheckedChange: (Boolean) -> Unit = remember {
        { next ->
            currentOnCheckedChange?.invoke(next)
            val actualAfter = currentCheckedState?.invoke()
            if (actualAfter != null && actualAfter != next) {
                reconcileEpoch++
            }
        }
    }

    val scale = (switchHeight / GlasmioSwitchBaseHeight).coerceAtLeast(0.5f)
    val needsScale = abs(scale - 1f) > 0.002f

    key(reconcileEpoch) {
        if (!needsScale) {
            GlasmioSwitch(
                checked = currentChecked,
                onCheckedChange = handleCheckedChange,
                modifier = modifier,
                enabled = interactive,
                backdrop = resolvedBackdrop,
                onTintColor = accentColor,
            )
        } else {
            Box(
                modifier = modifier.size(
                    width = GlasmioSwitchBaseWidth * scale,
                    height = switchHeight,
                ),
                contentAlignment = Alignment.Center,
            ) {
                GlasmioSwitch(
                    checked = currentChecked,
                    onCheckedChange = handleCheckedChange,
                    modifier = Modifier
                        .requiredSize(GlasmioSwitchBaseWidth, GlasmioSwitchBaseHeight)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    enabled = interactive,
                    backdrop = resolvedBackdrop,
                    onTintColor = accentColor,
                )
            }
        }
    }
}

/**
 * 应用统一开关入口：开启液态玻璃（[SettingsLibrary.BarBlurEffect]）时使用 [LiquidSwitch]
 * （底层为 Glasmio [GlasmioSwitch]），否则使用 [MochiSwitch]。
 */
@Composable
fun YosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    switchHeight: Dp = GlasmioSwitchBaseHeight,
    checkedState: (() -> Boolean)? = null,
    contentBackdrop: LegacyBackdrop? = null,
    glasmioBackdrop: GlasmioBackdrop? = null,
) {
    if (SettingsLibrary.BarBlurEffect) {
        LiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            switchHeight = switchHeight,
            checkedState = checkedState,
            contentBackdrop = contentBackdrop,
            glasmioBackdrop = glasmioBackdrop,
        )
    } else {
        val currentChecked = checkedState?.invoke() ?: checked
        MochiSwitch(
            checked = currentChecked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            switchHeight = switchHeight,
        )
    }
}
