package yos.music.player.ui.pages.discovery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import kotlin.math.ceil
import kotlin.math.min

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
    staticBackdropOnDraw: (ContentDrawScope.() -> Unit)? = null,
    staticCaptureActive: () -> Boolean = { false },
    staticCaptureKey: () -> Any? = { null },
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
    val staticMaterialContext = rememberGlassMaterialContext(
        sampleBackdrop = false,
        inheritLuminance = false,
    )

    // 静态相对偏移采样路径：
    // 玻璃与采样源在 PersonalFmGlassStage 内部的相对偏移 (FmRailStart, FmGlassInsetY) 恒定不变。
    // 使用 Glasmio 原生 rememberCanvasBackdrop（内置 PositionIndependentSource 签名）包裹私有 sampleLayer，
    // 主页 LazyColumn 纵向滚动与平板侧栏形变期间仅走一次 GPU 纹理复用，彻底消除原本每帧
    // LayerBackdropNode.onGloballyPositioned → notifySourceRecorded() 触发的 7 层玻璃 Mip 重建（+10.7ms/帧）。
    val sampleLayer = rememberGraphicsLayer()
    val sampleRevision = remember { mutableIntStateOf(0) }
    val captureTracker = remember {
        object {
            var hasCaptured = false
            var revision = 0
            var wasLive = false
            var lastSize = IntSize.Zero
            var lastKey: Any? = null
        }
    }
    val staticOnDrawState = rememberUpdatedState(staticBackdropOnDraw)
    val staticActiveState = rememberUpdatedState(staticCaptureActive)
    val staticKeyState = rememberUpdatedState(staticCaptureKey)
    val sidebarMorphing = yos.music.player.ui.widgets.basic.LocalSonifySidebarMorphing.current
    val staticBackdrop = rememberCanvasBackdrop {
        val rev = sampleRevision.intValue
        if (rev > 0 && sampleLayer.size.width > 0 && sampleLayer.size.height > 0) {
            val dx = if (layoutDirection == LayoutDirection.Ltr) {
                -FmRailStart.toPx()
            } else {
                -(sampleLayer.size.width.toFloat() - FmRailStart.toPx() - size.width)
            }
            val dy = -FmGlassInsetY.toPx()
            translate(dx, dy) { drawLayer(sampleLayer) }
        }
    }
    val effectiveBackdrop = if (staticBackdropOnDraw != null) staticBackdrop else backdrop

    Box(modifier) {
        // ---- 1. 采样源 ----
        // 底色层由调用方注入到 `staticBackdropOnDraw`（或回退到 `backdrop.onDraw`）里（只进录制层、不上屏）。
        Box(
            Modifier
                .fillMaxSize()
                .then(backdropModifier)
                .then(
                    if (staticBackdropOnDraw != null) {
                        Modifier.drawWithContent {
                            drawContent()
                            val drawBlock = staticOnDrawState.value ?: return@drawWithContent
                            val fullSize = size.toIntSize()
                            if (fullSize.width <= 0 || fullSize.height <= 0) return@drawWithContent
                            // LTR 仅录制左侧玻璃区 + 64dp 折射安全裕量，跳过右侧非玻璃区多张圆封面
                            val captureWidth = if (layoutDirection == LayoutDirection.Ltr) {
                                min(
                                    fullSize.width,
                                    ceil((FmRailStart + FmGlassWidth + 64.dp).toPx()).toInt().coerceAtLeast(1)
                                )
                            } else {
                                fullSize.width
                            }
                            val captureSize = IntSize(captureWidth, fullSize.height)
                            val keyNow = staticKeyState.value()
                            val live = staticActiveState.value()
                            val needsRecord = !captureTracker.hasCaptured ||
                                (!sidebarMorphing() && (
                                    captureTracker.lastSize != captureSize ||
                                        captureTracker.lastKey != keyNow ||
                                        live || captureTracker.wasLive
                                    ))
                            if (needsRecord) {
                                sampleLayer.clip = true
                                sampleLayer.compositingStrategy =
                                    androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                                sampleLayer.record(size = captureSize) {
                                    drawBlock(this@drawWithContent)
                                }
                                captureTracker.hasCaptured = true
                                captureTracker.lastSize = captureSize
                                captureTracker.lastKey = keyNow
                                captureTracker.wasLive = live
                                // 录制端不能订阅自己发布的刷新信号，只有材质端需要读取它。
                                sampleRevision.intValue = ++captureTracker.revision
                            }
                        }
                    } else {
                        Modifier.layerBackdrop(backdrop)
                    }
                ),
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
                                backdrop = effectiveBackdrop,
                                shape = shapeProvider,
                                containerColor = glassColors.container,
                                navigationMaterial = true,
                                innerShadows = innerShadows,
                                isDark = glassColors.isDark,
                                materialContext = staticMaterialContext,
                                appearance = resolvedAppearance,
                                shadowAlpha = 0f,
                                material = NavigationGlassMaterial.RegularSmall,
                            )
                        } else {
                            Modifier.drawBackdrop(
                                backdrop = effectiveBackdrop,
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
