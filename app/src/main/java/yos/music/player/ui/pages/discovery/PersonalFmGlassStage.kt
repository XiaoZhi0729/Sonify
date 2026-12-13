package yos.music.player.ui.pages.discovery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop

/**
 * 板块私有玻璃舞台（Glasmio 0.1.6 原生管线）。
 *
 * ## 结构（自下而上）
 * 1. **采样源**：整块板块矩形，`layerBackdrop` 录制。里面是**底色 + 提取色色渍 + Pager 封面**。
 * 2. **材质**：采样源的**兄弟**节点，左上内缩后按 [FmGlassWidth] / [FmGlassHeight] 定尺寸。
 * 3. **内容**：文字与播放钮，画在材质之上。
 *
 * ## ★★底色层必须挂（最容易漏的一层）
 * 玻璃采的是「这一块背后有什么像素」。**没有底色层的采样源 = 一块透明底**，
 * 封面没盖到的地方采出来就是全透明，叠上表面纱后就是一块发虚的白雾。
 *
 * 但底色**只进录制层、不进屏幕**：板块是无界的（用户红线：不要卡片）。
 * 做法就是把底色画在 `rememberLayerBackdrop(onDraw = ...)` 的 **onDraw** 里——
 * Glasmio 检测到自定义 `onDraw` 后 `recordsContent` 为 false，
 * 上屏直走 `drawContent()`，于是底色只参与采样、不会变成一张卡片底。
 *
 * ## ★关掉「液态玻璃效果」≠ 关掉模糊
 * 液态态直走 Glasmio 原生 `navigationGlassBackground(RegularSmall)`（跟随 `LocalGlassAppearance.glassDiffusion`）；
 * 磨砂态退化为 Glasmio `drawBackdrop`（仅模糊 + 磨砂表面色）。
 *
 * ## 三条红线
 * - **材质绝不能被录进采样源**：`RenderNode` 自引用会导致崩溃或黑屏。
 * - **绝不用页面级 `navBackdrop`**：本板块在 `LazyColumn` 里滚动，整页采样既错位又自引用。
 * - **`key(glassOn)` 保留**：切换液态/磨砂渲染节点时确保干净重建。
 *
 * ## 尺寸只有一个来源
 * 玻璃的宽高在这里由 [FmGlassWidth] / [FmGlassHeight] **唯一定义**，
 * [glassModifier] 只允许放测试/语义类 modifier，**不得包含尺寸或纵向 padding**。
 */
@Composable
internal fun PersonalFmGlassStage(
    backdrop: LayerBackdrop,
    glassOn: Boolean,
    shape: Shape,
    frostedEffects: BackdropEffectScope.() -> Unit,
    frostedSurface: DrawScope.() -> Unit,
    modifier: Modifier = Modifier,
    backdropModifier: Modifier = Modifier,
    glassModifier: Modifier = Modifier,
    backdropContent: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val shapeProvider = remember(shape) { { shape } }
    val glassColors = LocalGlassColors.current
    val glassAppearance = LocalGlassAppearance.current
    val resolvedAppearance = remember(glassAppearance, glassOn) {
        if (glassOn && !glassAppearance.liquidGlassEnabled) {
            glassAppearance.copy(liquidGlassEnabled = true)
        } else {
            glassAppearance
        }
    }
    val innerShadows = rememberNavigationInnerShadows(enabled = glassOn)

    Box(modifier) {
        // ---- 1. 采样源 ----
        // 底色层由调用方注入到 `rememberLayerBackdrop(onDraw = ...)` 里（只进录制层、不上屏）。
        Box(
            Modifier
                .fillMaxSize()
                .then(backdropModifier)
                .layerBackdrop(backdrop),
            content = backdropContent
        )

        // ---- 2. 材质 ----
        // 水平缩进只给 FmRailStart，垂直缩进只给 top；尺寸由 size() 唯一定义。
        key(glassOn) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = FmRailStart, top = FmGlassInsetY)
                    .size(width = FmGlassWidth, height = FmGlassHeight)
                    .then(glassModifier)
                    .then(
                        if (glassOn) {
                            Modifier.navigationGlassBackground(
                                backdrop = backdrop,
                                shape = shapeProvider,
                                containerColor = glassColors.container,
                                navigationMaterial = true,
                                innerShadows = innerShadows,
                                isDark = glassColors.isDark,
                                appearance = resolvedAppearance,
                                shadowAlpha = 0f,
                                material = NavigationGlassMaterial.RegularSmall,
                            )
                        } else {
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = shapeProvider,
                                effects = frostedEffects,
                                highlight = { null },
                                shadow = { null },
                                onDrawSurface = frostedSurface,
                            )
                        }
                    ),
                content = content
            )
        }
    }
}
