package yos.music.player.ui.widgets.liquid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.widgets.mochi.MochiHapticProfile
import yos.music.player.ui.widgets.mochi.MochiSwitch
import kotlin.math.abs

/**
 * 保留供单测使用的闲置门禁判定。
 */
internal fun isLiquidControlGlassActive(
    isPressed: Boolean,
    pressProgress: Float,
): Boolean = isPressed || pressProgress > 0.001f

private val GlasmioSwitchBaseWidth = 63.dp
private val GlasmioSwitchBaseHeight = 28.dp

/**
 * 液态玻璃开关（内核已迁移至 Glasmio [GlasmioSwitch]，内置 `NativeControlLensStyle.SwitchThumb`）。
 */
@Composable
fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    switchHeight: Dp = GlasmioSwitchBaseHeight,
    checkedState: (() -> Boolean)? = null,
    glasmioBackdrop: GlasmioBackdrop? = null,
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val fallbackCardColor = MaterialTheme.colorScheme.onSecondary
    val resolvedBackdrop: GlasmioBackdrop = glasmioBackdrop ?: rememberCanvasBackdrop(fallbackCardColor)

    val interactive = onCheckedChange != null
    val currentChecked = checkedState?.invoke() ?: checked
    val currentCheckedLatest by rememberUpdatedState(currentChecked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val currentCheckedState by rememberUpdatedState(checkedState)
    var reconcileEpoch by remember { mutableIntStateOf(0) }
    var pendingExpectation by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }

    val handleCheckedChange: (Boolean) -> Unit = remember {
        { next ->
            currentOnCheckedChange?.invoke(next)
            if (currentCheckedState != null) {
                val nextId = (pendingExpectation?.first ?: 0) + 1
                pendingExpectation = nextId to next
            }
        }
    }

    LaunchedEffect(pendingExpectation) {
        val (_, expected) = pendingExpectation ?: return@LaunchedEffect
        // 允许 Flow / collectAsState 与 Compose 重组在 2 帧内完成新状态回推，
        // 避免误判“状态未变”而重建 GlasmioSwitch 掐断原生弹簧与透镜动画。
        repeat(2) { withFrameNanos { } }
        val actual = currentCheckedState?.invoke() ?: currentCheckedLatest
        if (actual != expected) {
            reconcileEpoch++
        }
        pendingExpectation = null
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
    glasmioBackdrop: GlasmioBackdrop? = null,
    hapticProfile: MochiHapticProfile = MochiHapticProfile.IosLike,
) {
    if (SettingsLibrary.BarBlurEffect) {
        LiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            switchHeight = switchHeight,
            checkedState = checkedState,
            glasmioBackdrop = glasmioBackdrop,
        )
    } else {
        val currentChecked = checkedState?.invoke() ?: checked
        MochiSwitch(
            checked = currentChecked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            switchHeight = switchHeight,
            hapticProfile = hapticProfile,
        )
    }
}
