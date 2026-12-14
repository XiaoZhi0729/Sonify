package yos.music.player.ui.widgets.liquid

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.normalizeGlassDiffusion
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import kotlin.math.roundToInt
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.mochi.MochiSlider
import yos.music.player.ui.widgets.mochi.MochiSliderColors
import yos.music.player.ui.widgets.mochi.MochiSliderDefaults

/**
 * ══ 玻璃调试面板（**唯一实现**，已迁移至 Glasmio）══════════════════════════════
 *
 * 设置 › 外观 › 玻璃效果调节，与引导页第 4 屏，共用这一个组件。
 *
 * - **背景采样隔离**：通过 [GlasmioBackdropHost]（`sampledContentClipped = true`）将横幅图
 *   与悬浮示例玻璃控件严格隔离在 `sampledContent` / `overlayContent` 两个兄弟层，
 *   彻底杜绝 RenderNode 自引用递归。
 * - **材质口径（D5）**：
 *   - 液态玻璃：使用 Glasmio 原生 [GlassSurface]（`NavigationGlassMaterial.RegularSmall`），
 *     实时覆盖 `LocalGlassAppearance.glassDiffusion`（`0f..1f`，`0.5f` = 默认）。
 *   - 混色模糊：使用 Glasmio `drawBackdrop` + `blur(14dp * frostedScale)` + 磨砂面色与细描边。
 */

/** 预览卡圆角 */
private val PreviewCorner = 20.dp

private val demoCapsuleShape = Capsule()

/**
 * 玻璃调试面板。
 *
 * @param scale 当前材质调节值：液态玻璃为扩散度 `0f..1f`（默认 `0.5f`），混色模糊为模糊倍率 `0f..2f`（默认 `1.0f`）
 * @param onScaleChange 拖动/点击时回调；直接写入对应设置项
 * @param liquid true = 液态玻璃（`BarBlurEffect` 开），false = 混色模糊（磨砂）
 * @param onLiquidChange 材质切换
 * @param showPreview 是否显示上方 banner 预览卡
 * @param showMaterialChooser 是否显示材质二选一（设置页有自己的 SelectItem，传 false）
 * @param showReset 是否显示重置按钮
 * @param liquidScale 液态玻璃扩散度（`0f..1f`）
 * @param frostedScale 混色模糊倍率（`0f..2f`）
 */
@Composable
fun GlassTuningPanel(
    modifier: Modifier = Modifier,
    scale: Float,
    onScaleChange: (Float) -> Unit,
    liquid: Boolean,
    onLiquidChange: (Boolean) -> Unit,
    showPreview: Boolean = true,
    showMaterialChooser: Boolean = true,
    showReset: Boolean = true,
    liquidScale: Float = scale,
    frostedScale: Float = scale,
) {
    val currentScaleState = rememberUpdatedState(scale)
    val currentOnScaleChange = rememberUpdatedState(onScaleChange)

    Column(modifier.fillMaxWidth()) {
        if (showPreview) {
            GlassPreviewCard(
                scale = scale,
                liquid = liquid,
                liquidScale = liquidScale,
                frostedScale = frostedScale,
            )
            Spacer(Modifier.height(16.dp))
        }

        if (showMaterialChooser) {
            MaterialChooser(
                liquid = liquid,
                onLiquidChange = onLiquidChange,
            )
            Spacer(Modifier.height(16.dp))
        }

        GlassBlurSliderItem(
            value = { currentScaleState.value },
            onValueChange = { currentOnScaleChange.value(it) },
            glassOn = liquid,
            showReset = showReset,
        )
    }
}

/**
 * 材质二选一：液态玻璃 / 混色模糊。
 */
@Composable
private fun MaterialChooser(
    liquid: Boolean,
    onLiquidChange: (Boolean) -> Unit,
) {
    val isLight = !isFlamingoInDarkMode()
    val trackColor = if (isLight) Color(0xFF787878).copy(alpha = 0.12f)
    else Color(0xFF787880).copy(alpha = 0.24f)
    val thumbColor = if (isLight) Color.White else Color(0xFF3A3A3C)
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(Capsule())
            .background(trackColor)
            .padding(3.dp),
    ) {
        val options = listOf(
            stringResource(id = R.string.settings_performance_ui_glass_material_liquid),
            stringResource(id = R.string.settings_performance_ui_glass_material_frosted),
        )
        options.forEachIndexed { index, label ->
            val selected = (index == 0) == liquid
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onLiquidChange(index == 0) },
                    )
                    .clip(Capsule())
                    .background(if (selected) thumbColor else Color.Transparent)
                    .semantics { this.selected = selected },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) {
                        if (isLight) Color(0xFF131316) else Color(0xFFF6F6F7)
                    } else {
                        if (isLight) Color(0xFF6C6C74) else Color(0xFFA2A2AA)
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 预览卡：横幅图铺满，按 [liquid] 呈现 Glasmio 原生液态玻璃（[GlassSurface] + 实时
 * `glassDiffusion`）或混色模糊（高斯模糊 + 着底色）。
 */
@Composable
fun GlassPreviewCard(
    scale: Float,
    modifier: Modifier = Modifier,
    liquid: Boolean = SettingsLibrary.BarBlurEffect,
    liquidScale: Float = scale,
    frostedScale: Float = scale,
) {
    val isDark = isFlamingoInDarkMode()
    // 横幅浅色偏亮、深色偏暗：玻璃面与前景色跟着主题走，否则白字白面在浅色横幅上糊成一片
    val contentColor = if (isDark) Color.White else Color(0xFF1B1B1D)
    val previewDiffusion = normalizeGlassDiffusion(liquidScale)
    val frostedScaleState = rememberUpdatedState(frostedScale.coerceIn(0f, 2f))
    val isDarkState = rememberUpdatedState(isDark)

    GlasmioBackdropHost(
        sampledContentClipped = true,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2.6f)
            .clip(RoundedCornerShape(PreviewCorner)),
        sampledContent = {
            Image(
                painter = painterResource(
                    id = if (isDark) R.drawable.sonify_banner_dark
                    else R.drawable.sonify_banner_light
                ),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        },
        overlayContent = { previewBackdrop ->
            // 不用 Crossfade 包裹 drawBackdrop（Crossfade 的 alpha 离屏层会干扰 Backdrop 采样）；
            // 直接用 key(liquid) 为两种材质建独立固定结构的子树。
            key(liquid) {
                if (liquid) {
                    val baseAppearance = LocalGlassAppearance.current
                    val previewAppearance = remember(baseAppearance, previewDiffusion) {
                        baseAppearance.copy(
                            liquidGlassEnabled = true,
                            reduceTransparency = false,
                            glassDiffusion = previewDiffusion,
                        )
                    }
                    CompositionLocalProvider(LocalGlassAppearance provides previewAppearance) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DemoLiquidGlassButton(
                                backdrop = previewBackdrop,
                                contentColor = contentColor,
                            )
                            DemoLiquidGlassCapsule(
                                backdrop = previewBackdrop,
                                contentColor = contentColor,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DemoFrostedButton(
                            backdrop = previewBackdrop,
                            scaleState = frostedScaleState,
                            isDarkState = isDarkState,
                            contentColor = contentColor,
                        )
                        DemoFrostedCapsule(
                            backdrop = previewBackdrop,
                            scaleState = frostedScaleState,
                            isDarkState = isDarkState,
                            contentColor = contentColor,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun DemoLiquidGlassButton(
    backdrop: Backdrop,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.size(42.dp),
        backdrop = backdrop,
        shape = CircleShape,
        material = NavigationGlassMaterial.RegularSmall,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_cube_dotted),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun DemoLiquidGlassCapsule(
    backdrop: Backdrop,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.height(44.dp),
        backdrop = backdrop,
        shape = demoCapsuleShape,
        material = NavigationGlassMaterial.RegularSmall,
    ) {
        Text(
            text = stringResource(id = R.string.app_name),
            color = contentColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
    }
}

private fun Modifier.demoFrostedBackdrop(
    backdrop: Backdrop,
    shape: Shape,
    scaleState: State<Float>,
    isDarkState: State<Boolean>,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        val radiusPx = (TitleBarFrostedBlurDp.value * scaleState.value).dp.toPx()
        if (radiusPx > 0.01f) {
            blur(radiusPx)
        }
    },
    highlight = { null },
    shadow = { null },
    onDrawSurface = {
        drawRect(frostedTopBarSurfaceColor(isLightTheme = !isDarkState.value))
    },
)

@Composable
private fun DemoFrostedButton(
    backdrop: Backdrop,
    scaleState: State<Float>,
    isDarkState: State<Boolean>,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    val frostedBorderColor = frostedTopBarBorderColor(isLightTheme = !isDarkState.value)
    Box(
        modifier
            .size(42.dp)
            .demoFrostedBackdrop(
                backdrop = backdrop,
                shape = CircleShape,
                scaleState = scaleState,
                isDarkState = isDarkState,
            )
            .border(TitleBarFrostedBorderWidth, frostedBorderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_cube_dotted),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun DemoFrostedCapsule(
    backdrop: Backdrop,
    scaleState: State<Float>,
    isDarkState: State<Boolean>,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    val frostedBorderColor = frostedTopBarBorderColor(isLightTheme = !isDarkState.value)
    Box(
        modifier
            .height(44.dp)
            .demoFrostedBackdrop(
                backdrop = backdrop,
                shape = demoCapsuleShape,
                scaleState = scaleState,
                isDarkState = isDarkState,
            )
            .border(TitleBarFrostedBorderWidth, frostedBorderColor, demoCapsuleShape)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(id = R.string.app_name),
            color = contentColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * 材质调节滑块：
 * - 液态玻璃：Glasmio `glassDiffusion` 扩散度（0%–100%，默认 50%），使用 [LiquidSlider]（底层 `GlasmioSlider`）
 * - 混色模糊：模糊强度倍率（0%–200%，默认 100%），使用 [MochiSlider]
 */
@Composable
private fun GlassBlurSliderItem(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    glassOn: Boolean,
    showReset: Boolean,
) {
    val valueRange = activeGlassControlRange(glassOn)
    val current = value().coerceIn(valueRange)

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    id = if (glassOn) R.string.settings_performance_ui_glass_diffusion
                    else R.string.settings_performance_ui_glass_blur_strength,
                ),
                fontSize = 16.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(current * 100f).roundToInt()}%",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        GlassBlurSliderControl(
            value = value,
            onValueChange = onValueChange,
            glassOn = glassOn,
            valueRange = valueRange,
        )

        if (showReset) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    id = if (glassOn) R.string.settings_performance_ui_glass_diffusion_reset
                    else R.string.settings_performance_ui_glass_blur_reset,
                ),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(Capsule())
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onValueChange(defaultGlassControlValue(glassOn)) }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
            )
        }
    }
}

@Composable
@androidx.compose.runtime.NonRestartableComposable
fun GlassBlurSliderControl(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    glassOn: Boolean,
    valueRange: ClosedFloatingPointRange<Float> = activeGlassControlRange(glassOn),
    mochiColors: MochiSliderColors = MochiSliderDefaults.colors(),
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (glassOn) {
            val cardColor = MaterialTheme.colorScheme.onSecondary
            val sliderBackdrop = rememberCanvasBackdrop(cardColor)
            LiquidSlider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                backdrop = sliderBackdrop,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            MochiSlider(
                value = value().coerceIn(valueRange),
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = mochiColors,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
