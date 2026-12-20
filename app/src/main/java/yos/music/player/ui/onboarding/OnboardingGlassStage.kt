package yos.music.player.ui.onboarding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.widgets.liquid.GlassBlurSliderControl
import yos.music.player.ui.widgets.liquid.GlassPreviewCard
import yos.music.player.ui.widgets.liquid.activeGlassTuningValue
import yos.music.player.ui.widgets.liquid.defaultGlassControlValue
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import yos.music.player.ui.widgets.liquid.glassDiffusion
import yos.music.player.ui.widgets.liquid.setActiveGlassTuningValue

/**
 * 屏 4 · 玻璃效果调节。
 *
 * 与设置页共享同一套 Glasmio 预览与参数口径：
 * - 上方实时预览卡（按真实 `BarBlurEffect` 呈现 Glasmio `GlassSurface` 液态玻璃 vs 混色模糊）
 * - 平滑滑动的分段控件（液态玻璃 / 混色模糊）
 * - 一张圆角卡片收拢「扩散度/模糊强度 + 滑块 + 分隔线 + 重置」，两种材质各自保存独立强度
 */
@Composable
internal fun GlassSettingsScreen(colors: OnboardingColors) {
    val context = LocalContext.current
    val liquid = SettingsLibrary.BarBlurEffect
    val liquidDiffusion = glassDiffusion
    val frostedScale = frostedBlurScale.coerceIn(0f, 2f)
    val currentValue = activeGlassTuningValue(liquid)
    val defaultValue = defaultGlassControlValue(liquid)

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Ob.Gutter)
    ) {
        Spacer(Modifier.height(Ob.ScreenTopGap))

        ScreenTitle(
            title = stringResource(id = R.string.onboarding_glass_title),
            desc = stringResource(id = R.string.onboarding_glass_desc),
            colors = colors,
        )

        Spacer(Modifier.height(Ob.TitleToContentGap))

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            GlassPreviewCard(
                scale = currentValue,
                liquid = liquid,
                liquidScale = liquidDiffusion,
                frostedScale = frostedScale,
            )

            Spacer(Modifier.height(Ob.StageToControlGap))

            OnboardingTextSegmented(
                options = listOf(
                    stringResource(id = R.string.settings_performance_ui_glass_material_liquid),
                    stringResource(id = R.string.settings_performance_ui_glass_material_frosted),
                ),
                selected = if (liquid) 0 else 1,
                colors = colors,
                onSelect = { index ->
                    SettingsLibrary.BarBlurEffect = (index == 0)
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(Ob.CardGap))

            ControlCard(colors = colors) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = Ob.S4)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                id = if (liquid) R.string.settings_performance_ui_glass_diffusion
                                else R.string.settings_performance_ui_glass_blur_strength,
                            ),
                            color = colors.ink,
                            fontSize = Ob.RowSize,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${(currentValue * 100f).roundToInt()}%",
                            color = colors.brand,
                            fontSize = Ob.RowSize,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    GlassBlurSliderControl(
                        value = { activeGlassTuningValue(SettingsLibrary.BarBlurEffect) },
                        onValueChange = { setActiveGlassTuningValue(SettingsLibrary.BarBlurEffect, it) },
                        glassOn = liquid,
                        mochiColors = yos.music.player.ui.widgets.mochi.MochiSliderDefaults.colors(
                            activeTrack = colors.brand,
                            inactiveTrack = colors.track,
                        ),
                    )
                }

                Hairline(colors = colors)

                val atDefault = abs(currentValue - defaultValue) < 0.005f
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !atDefault,
                        ) {
                            Vibrator.click(context)
                            setActiveGlassTuningValue(liquid, defaultValue)
                        }
                        .padding(vertical = Ob.S12),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            id = if (liquid) R.string.settings_performance_ui_glass_diffusion_reset
                            else R.string.settings_performance_ui_glass_blur_reset,
                        ),
                        color = if (atDefault) colors.ink3 else colors.brand,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(Ob.FootnoteGap))

            StageFootnote(
                text = stringResource(id = R.string.onboarding_glass_footnote),
                colors = colors,
            )

            Spacer(Modifier.height(Ob.ScreenBottomGap))
        }
    }
}
