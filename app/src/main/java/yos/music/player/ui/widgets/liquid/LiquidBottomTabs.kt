package yos.music.player.ui.widgets.liquid

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import androidx.compose.material3.MaterialTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.LocalGlassContentColor
import yos.music.player.ui.widgets.liquid.DampedDragAnimation
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import yos.music.player.code.utils.others.GlassProbe
import yos.music.player.code.utils.others.GlassDiagnostics
import com.kyant.shapes.Capsule
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * 容器 backdrop 采样的消融包装（开关位 navContainerSample）。
 *
 * 必须是文件级稳定单例，而不是写在内联位置的 lambda：库里 `onDrawBackdrop` 的默认值是单例
 * `DefaultOnDrawBackdrop = { it() }`，而 `DrawBackdropElement.equals` 会逐个比较这些回调。内联
 * 新建的 lambda 与单例不是同一引用，底栏每次重组都会被判"参数变了"，继而走 `update()` →
 * `invalidateDrawCache()`——于是默认路径比改动前多了一层缓存作废。探针不能自己变成变量。
 */
private val NavContainerOnDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = {
    if (GlassProbe.current.navContainerSample) it()
}

/**
 * 判定底栏是否需要运行第二套选中放大镜管线（`containerSurfaceBackdrop` 导出 + 隐形生产者行 `tabsBackdrop` + `tabIndicator` 透镜）。
 *
 * 静止/页面滚动时（无按压、无拖动、无缩放、无切 Tab 弹簧、无阻尼位移），底栏容器本身已完整保留实时
 * iOS 27 双层液态玻璃，选中态只需在主行上叠加 10% 胶囊底板并直绘强调色图标文字即可，视觉 1:1 无损，
 * 同时彻底省掉每帧重复执行第二趟玻璃管线与 4 份隐藏图标文字绘制。
 */
internal fun shouldActivateBottomTabGlassIndicator(
    solidCapsule: Boolean,
    containerGlassEnabled: Boolean,
    hiddenProducerEnabled: Boolean,
    tabGlassEnabled: Boolean,
    isPressed: Boolean,
    pressProgress: Float,
    velocity: Float,
    scaleX: Float,
    scaleY: Float,
    animatedValue: Float,
    currentIndex: Int,
    selectedIndex: Int,
    panelOffset: Float,
): Boolean {
    if (solidCapsule) return false
    if (!containerGlassEnabled || !hiddenProducerEnabled || !tabGlassEnabled) return true
    return isPressed ||
        pressProgress > 0.001f ||
        abs(velocity) > 0.001f ||
        abs(scaleX - 1f) > 0.001f ||
        abs(scaleY - 1f) > 0.001f ||
        abs(animatedValue - currentIndex.toFloat()) > 0.001f ||
        abs(animatedValue - selectedIndex.toFloat()) > 0.001f ||
        abs(panelOffset) > 0.01f
}

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    onTabReselected: () -> Unit = {},
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    enableInteractiveHighlight: Boolean = true,
    /** 无玻璃材质的磨砂胶囊：容器只画"投影 + blur(12dp) 磨砂面"，不挂折射/透镜；白高光与内阴影延伸由共用覆盖层补齐（与迷你条关玻璃材质一致）。 */
    solidCapsule: Boolean = false,
    /** 底栏容器玻璃开关（消融位 navcontainer）。退化为普通底色，几何不变。 */
    containerGlassEnabled: Boolean = true,
    /** .alpha(0f) 隐形生产者行开关（消融位 navhidden）。 */
    hiddenProducerEnabled: Boolean = true,
    /** Tab 胶囊玻璃开关（消融位 navtab）。 */
    tabGlassEnabled: Boolean = true,
    /**
     * 容器玻璃面的提取色 tint（可空 = 不着色）。画在 surface 色之上、描边高光之下，
     * 绘制期读取：页面转场逐帧只失效重绘，不重组。透明时等于没画。
     */
    containerTintProvider: (() -> Color)? = null,
    /** 退场动画期冻结背景玻璃采样，直接复用已缓存折射纹理，避免 120Hz 逐帧重跑模糊/透镜。 */
    freezeSample: (() -> Boolean)? = null,
    content: @Composable RowScope.() -> Unit
) {
    // 主题判定必须走应用内主题（isFlamingoInDarkMode），不能读 isSystemInDarkTheme：
    // 应用内选深色而系统是浅色时，底栏会走浅色分支画出白纱（灰条），
    // 与迷你播放器（withNight，同源判定）出现黑灰两张皮。
    val isLightTheme = !isFlamingoInDarkMode()
    val isDark = !isLightTheme
    val accentColor = MaterialTheme.colorScheme.primary
    // 与迷你播放器玻璃面对齐（iOS 27 中性面纱，API 33+ 由 AGSL adaptiveGlassTint 合成，低版本回落 onDrawSurface）
    val containerColor = Ios27GlassMaterial.defaultTint(isDark)
    // 关玻璃磨砂胶囊表面：与迷你播放器关玻璃分支完全同材质（MainActivity hazeSurfaceAlpha：
    // 浅色 0.85 / 深色 0.55）。此前沿用玻璃面的 0.5，磨砂态会比迷你条更透（用户报告）。
    val solidCapsuleColor =
        if (isLightTheme) Color.White.copy(0.85f)
        else Color(0xFF1C1C1E).copy(0.55f)

    GlassDiagnostics.state(
        "bottom_tabs_gate",
        "solid=$solidCapsule container=$containerGlassEnabled tab=$tabGlassEnabled hidden=$hiddenProducerEnabled " +
                "navContainer=${GlassProbe.current.navContainerGlass} navSample=${GlassProbe.current.navContainerSample} " +
                "navTab=${GlassProbe.current.navTabGlass} barBlur=${yos.music.player.data.libraries.SettingsLibrary.BarBlurEffect}"
    )
    // 采样记录挂进探针门禁内的稳定单回调：重组间引用不变
    // （文件级单例 NavContainerOnDrawBackdrop 的教训同样适用于这里的 remember lambda）。
    val containerOnDrawBackdrop = NavContainerOnDrawBackdrop
    val latestContainerTintProvider = rememberUpdatedState(containerTintProvider)

    // 容器本体仅画固定表面色（API 33+ 正常路径已由 adaptiveGlassTint 在 shader 内完成，此处仅作低版本/消融兜底）；
    // 动态提取色 tint 独立挂在下方轻量子 RenderNode 上（位于 drawBackdrop 之后、描边高光与图标之前），
    // 避免详情页卡片转场时 tintColorProvider 每帧变化触发三层联级重录。
    val containerSurfaceDraw: DrawScope.() -> Unit = remember(containerColor) {
        { drawRect(containerColor) }
    }

    // 磨砂胶囊的 surface：迷你条关玻璃同款表面色，tint 同样走下方独立轻量覆盖层。
    val solidCapsuleSurfaceDraw: DrawScope.() -> Unit = remember(solidCapsuleColor) {
        { drawRect(solidCapsuleColor) }
    }

    val containerTintOverlay = remember {
        Modifier
            .graphicsLayer {}
            .drawWithCache {
                val outline = Capsule().createOutline(size, layoutDirection, this)
                onDrawBehind {
                    latestContainerTintProvider.value?.invoke()?.let { tint ->
                        if (tint.alpha > 0.005f) {
                            drawOutline(outline = outline, color = tint)
                        }
                    }
                }
            }
    }

    // 浅色与深色统一采用 iOS 27 立体双层描边覆盖层（内缩 plusLighter 倒角 + 外圈 plusDarker 暗环）。
    // 前置独立轻量子 RenderNode，与前方的 containerTintOverlay 彻底隔离：详情页卡片转场时
    // tint 每帧变化不会牵连 ios27GlassEdge 重刷 1192×191 离屏 bevelLayer。
    val containerHighlightOverlay = remember {
        Modifier
            .graphicsLayer {}
            .ios27GlassEdge(
                shape = { Capsule() },
                enabled = { GlassProbe.current.navContainerHighlight },
                drawSurfaceShading = true,
            )
    }

    val tabsBackdrop = rememberLayerBackdrop()
    val containerSurfaceBackdrop = rememberLayerBackdrop()
    val combinedTabBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val safeTabsCount = tabsCount.coerceAtLeast(1)
        val maxTabIndex = (safeTabsCount - 1).coerceAtLeast(0)
        val density = LocalDensity.current
        GlassDiagnostics.state(
            "bottom_tabs_layout",
            "width=${constraints.maxWidth} height=${constraints.maxHeight} tabs=$safeTabsCount " +
                    "tabsBackdrop=${System.identityHashCode(tabsBackdrop)}"
        )
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / safeTabsCount
        }

        val latestMaxWidth = rememberUpdatedState(constraints.maxWidth.coerceAtLeast(1))
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / latestMaxWidth.value).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val latestSelectedTabIndex = rememberUpdatedState(selectedTabIndex)
        val latestOnTabSelected = rememberUpdatedState(onTabSelected)
        val latestOnTabReselected = rememberUpdatedState(onTabReselected)
        var currentIndex by remember {
            mutableIntStateOf(selectedTabIndex().fastCoerceIn(0, maxTabIndex))
        }
        // split 布局会在首次测量后把底栏从全宽缩到 30%；onDrag 必须捕获当前 tabWidth，
        // 否则手势仍按首次全宽的 Tab 尺寸换算，玻璃胶囊看起来会被强力阻尼拖住。
        val dampedDragAnimation = remember(animationScope, tabWidth, isLtr, safeTabsCount) {
            var dragOffsetX = 0f
            var offsetJob: Job? = null
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = latestSelectedTabIndex.value().toFloat().fastCoerceIn(0f, maxTabIndex.toFloat()),
                valueRange = 0f..maxTabIndex.toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 65f / 50f,
                onDragStarted = {
                    dragOffsetX = offsetAnimation.value
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, maxTabIndex)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    dragOffsetX = 0f
                    offsetJob?.cancel()
                    offsetJob = animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, maxTabIndex.toFloat())
                    )
                    dragOffsetX += dragAmount.x
                    val nextOffset = dragOffsetX
                    offsetJob?.cancel()
                    offsetJob = animationScope.launch {
                        offsetAnimation.snapTo(nextOffset)
                    }
                }
            )
        }
        val isPressingTabsState = remember(dampedDragAnimation) {
            derivedStateOf { dampedDragAnimation.pressProgress > 0.001f }
        }
        val isPressingTabs by isPressingTabsState
        val canUseSettledGlassFastPath =
            !solidCapsule && containerGlassEnabled && hiddenProducerEnabled && tabGlassEnabled
        val isTabIndicatorActiveState = remember(
            dampedDragAnimation,
            maxTabIndex,
            solidCapsule,
            containerGlassEnabled,
            hiddenProducerEnabled,
            tabGlassEnabled,
        ) {
            derivedStateOf {
                shouldActivateBottomTabGlassIndicator(
                    solidCapsule = solidCapsule,
                    containerGlassEnabled = containerGlassEnabled,
                    hiddenProducerEnabled = hiddenProducerEnabled,
                    tabGlassEnabled = tabGlassEnabled,
                    isPressed = dampedDragAnimation.isPressed,
                    pressProgress = dampedDragAnimation.pressProgress,
                    velocity = dampedDragAnimation.velocity,
                    scaleX = dampedDragAnimation.scaleX,
                    scaleY = dampedDragAnimation.scaleY,
                    animatedValue = dampedDragAnimation.value,
                    currentIndex = currentIndex,
                    selectedIndex = latestSelectedTabIndex.value().fastCoerceIn(0, maxTabIndex),
                    panelOffset = panelOffset,
                )
            }
        }
        val exportContainerSurfaceEnabled: () -> Boolean = remember(
            isTabIndicatorActiveState,
            isPressingTabsState,
        ) {
            { isTabIndicatorActiveState.value && !isPressingTabsState.value }
        }
        val directAccentProvider: () -> Boolean = remember(
            canUseSettledGlassFastPath,
            isTabIndicatorActiveState,
        ) {
            { canUseSettledGlassFastPath && !isTabIndicatorActiveState.value }
        }
        val tabsBackdropFresh = remember {
            object {
                var recordedWhileActive = false
            }
        }
        val hiddenProducerDrawGate = remember(isTabIndicatorActiveState, tabsBackdropFresh) {
            Modifier.drawWithContent {
                if (isTabIndicatorActiveState.value) {
                    drawContent()
                } else {
                    tabsBackdropFresh.recordedWhileActive = false
                }
            }
        }
        val tabIndicatorDrawGate = remember(isTabIndicatorActiveState) {
            Modifier.drawWithContent {
                if (isTabIndicatorActiveState.value) {
                    drawContent()
                }
            }
        }
        val tabsBackdropEnabled: () -> Boolean = remember(
            isTabIndicatorActiveState,
            freezeSample,
            tabsBackdrop,
            tabsBackdropFresh,
        ) {
            {
                if (!isTabIndicatorActiveState.value) {
                    false
                } else if (!tabsBackdropFresh.recordedWhileActive || tabsBackdrop.contentVersion == 0) {
                    tabsBackdropFresh.recordedWhileActive = true
                    true
                } else {
                    freezeSample?.invoke() != true
                }
            }
        }
        val isTabIndicatorTransforming by remember(dampedDragAnimation) {
            derivedStateOf {
                dampedDragAnimation.pressProgress > 0.001f ||
                    abs(dampedDragAnimation.velocity) > 0.001f ||
                    abs(dampedDragAnimation.scaleX - 1f) > 0.001f ||
                    abs(dampedDragAnimation.scaleY - 1f) > 0.001f
            }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { latestSelectedTabIndex.value() }
                .collectLatest { index ->
                    if (index in 0..maxTabIndex) {
                        currentIndex = index
                    }
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    val clamped = index.fastCoerceIn(0, maxTabIndex)
                    dampedDragAnimation.animateToValue(clamped.toFloat())
                    latestOnTabSelected.value(clamped)
                }
        }

        val interactiveHighlight = remember(animationScope, tabWidth, isLtr, safeTabsCount, dampedDragAnimation) {
            InteractiveHighlight(
                animationScope = animationScope,
                onTap = { latestOnTabReselected.value() },
                position = { size, offset ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        // Tab 图标/文字用主题内容色（底栏已放弃自适应亮度适配）。
        // 玻璃模糊强度倍率：乘在玻璃容器分支 + tabsBackdrop 生产者行（Tab 指示器采样源）
        // 两处同源的 4dp 上；磨砂分支的 12dp 是"无玻璃材质"回退，不乘。
        val glassScale = glassBlurScale
        val frostedScale = frostedBlurScale
        val containerCapsuleShape: () -> com.kyant.shapes.RoundedRectangularShape = remember { { Capsule() } }
        val containerHighlight: () -> Highlight? = remember { { null } }
        val solidEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(frostedScale) {
            { blur(12.dp.toPx() * frostedScale) }
        }
        val solidShadow: () -> Shadow? = remember { { Shadow.Default } }
        val noInnerShadow: () -> InnerShadow? = remember { { null } }
        val glassEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(glassScale, isDark) {
            {
                // 整条效果链一个开关：量它挂在 1190x208 层上到底贵不贵。
                if (GlassProbe.current.navContainerEffects) {
                    ios27LiquidGlassEffects(
                        isDark = isDark,
                        blurScale = glassScale,
                        refractionHeightPx = 16f.dp.toPx(),
                        refractionAmountPx = 32f.dp.toPx(),
                    )
                }
            }
        }
        val glassShadow: () -> Shadow? = remember {
            { if (GlassProbe.current.navContainerShadow) Shadow.Default else null }
        }
        val glassLayerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)? = remember(dampedDragAnimation) {
            if (!GlassProbe.current.navContainerLayer) null else {
                {
                    val progress = dampedDragAnimation.pressProgress
                    val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
        val containerFallbackDraw: DrawScope.() -> Unit = remember(containerColor) {
            {
                drawRect(containerColor)
                latestContainerTintProvider.value?.invoke()?.let { tint ->
                    if (tint.alpha > 0.005f) drawRect(tint)
                }
            }
        }
        val panelTranslationLayer: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = remember(density) {
            { translationX = panelOffset }
        }
        val latestIsPressingTabs = rememberUpdatedState(isPressingTabs)
        val latestContainerGlassEnabled = rememberUpdatedState(containerGlassEnabled)
        val hiddenProducerEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
            remember(dampedDragAnimation, glassScale, isDark) {
                {
                    if (latestIsPressingTabs.value || !latestContainerGlassEnabled.value) {
                        val progress = dampedDragAnimation.pressProgress
                        ios27LiquidGlassEffects(
                            isDark = isDark,
                            blurScale = glassScale,
                            refractionHeightPx = 16f.dp.toPx() * progress,
                            refractionAmountPx = 32f.dp.toPx() * progress,
                        )
                    }
                }
            }
        val pressDynamicHighlight: () -> Highlight? = remember(dampedDragAnimation) {
            {
                val progress = dampedDragAnimation.pressProgress
                if (progress <= 0.001f) null else Highlight.Default.copy(alpha = progress)
            }
        }
        val hiddenProducerSurfaceDraw: DrawScope.() -> Unit =
            remember(containerColor, dampedDragAnimation, isLightTheme) {
                {
                    if (latestIsPressingTabs.value || !latestContainerGlassEnabled.value) {
                        drawRect(containerColor)
                    }
                    // 选中指示器底板与封面提取色统一画在 hiddenProducer 的图标文字之下，
                    // 避免 tabIndicator 在最顶层盖住高亮图标文字导致压暗发灰。
                    val progress = dampedDragAnimation.pressProgress
                    drawRect(
                        if (isLightTheme) Color.Black.copy(0.1f)
                        else Color.White.copy(0.1f),
                        alpha = 1f - progress
                    )
                    drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    latestContainerTintProvider.value?.invoke()?.let { tint ->
                        if (tint.alpha > 0.005f) drawRect(tint)
                    }
                }
            }
        val tabIndicatorEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
            remember(dampedDragAnimation) {
                {
                    val progress = dampedDragAnimation.pressProgress
                    lens(
                        10f.dp.toPx() * progress,
                        14f.dp.toPx() * progress,
                        chromaticAberration = true
                    )
                }
            }
        val tabIndicatorShadow: () -> Shadow? = remember(dampedDragAnimation) {
            {
                val progress = dampedDragAnimation.pressProgress
                if (progress <= 0.001f) null else Shadow(alpha = progress)
            }
        }
        val tabIndicatorInnerShadow: () -> InnerShadow? = remember(dampedDragAnimation) {
            {
                val progress = dampedDragAnimation.pressProgress
                if (progress <= 0.001f) null else InnerShadow(
                    radius = 8f.dp * progress,
                    alpha = progress
                )
            }
        }
        val tabIndicatorLayerBlock: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit =
            remember(dampedDragAnimation) {
                {
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                }
            }
        val solidIndicatorBehind = remember(dampedDragAnimation, isLightTheme, isLtr, tabWidth) {
            Modifier.drawBehind {
                val inset = 4f.dp.toPx()
                val pillHeight = (size.height - inset * 2f).coerceAtLeast(0f)
                val pillWidth = tabWidth.coerceAtLeast(0f)
                val maxX = (size.width - inset * 2f - pillWidth).coerceAtLeast(0f)
                val raw = if (isLtr) dampedDragAnimation.value * pillWidth
                else (size.width - inset * 2f) - (dampedDragAnimation.value + 1f) * pillWidth
                val x = inset + raw.coerceIn(0f, maxX)
                val corner = androidx.compose.ui.geometry.CornerRadius(pillHeight / 2f, pillHeight / 2f)
                val pillTopLeft = Offset(x, inset)
                val pillSize = androidx.compose.ui.geometry.Size(pillWidth, pillHeight)
                drawRoundRect(
                    color = if (isLightTheme) Color.Black.copy(0.1f) else Color.White.copy(0.1f),
                    topLeft = pillTopLeft,
                    size = pillSize,
                    cornerRadius = corner,
                )
                latestContainerTintProvider.value?.invoke()?.let { tint ->
                    if (tint.alpha > 0.005f) {
                        drawRoundRect(
                            color = tint,
                            topLeft = pillTopLeft,
                            size = pillSize,
                            cornerRadius = corner,
                        )
                    }
                }
            }
        }

        val settledGlassIndicatorBehind = remember(
            dampedDragAnimation,
            isLightTheme,
            isLtr,
            tabWidth,
            canUseSettledGlassFastPath,
            isTabIndicatorActiveState,
        ) {
            Modifier
                .graphicsLayer {}
                .drawBehind {
                    if (!canUseSettledGlassFastPath || isTabIndicatorActiveState.value) return@drawBehind
                    val inset = 4f.dp.toPx()
                    val pillHeight = (size.height - inset * 2f).coerceAtLeast(0f)
                    val pillWidth = tabWidth.coerceAtLeast(0f)
                    val maxX = (size.width - inset * 2f - pillWidth).coerceAtLeast(0f)
                    val raw = if (isLtr) dampedDragAnimation.value * pillWidth
                    else (size.width - inset * 2f) - (dampedDragAnimation.value + 1f) * pillWidth
                    val x = inset + raw.coerceIn(0f, maxX)
                    val corner = androidx.compose.ui.geometry.CornerRadius(pillHeight / 2f, pillHeight / 2f)
                    drawRoundRect(
                        color = if (isLightTheme) Color.Black.copy(0.1f) else Color.White.copy(0.1f),
                        topLeft = Offset(x, inset),
                        size = androidx.compose.ui.geometry.Size(pillWidth, pillHeight),
                        cornerRadius = corner,
                    )
                }
        }

        CompositionLocalProvider(
            LocalGlassContentColor provides null,
            LocalLiquidBottomTabDirectAccent provides directAccentProvider,
        ) {
            // 磨砂/玻璃两分支都是 backdrop 库同类型的 DrawBackdropElement 且同槽位，
            // 运行时翻转开关会被 Compose 原地 update（不重建节点录制管线），模糊层从此
            // 不出图、只剩半透明 surface 色；key 换值强制整行节点销毁重建，双向立即恢复。
            key(solidCapsule) {
                Row(
                    Modifier
                        .graphicsLayer(panelTranslationLayer)
                        .then(
                            if (solidCapsule) {
                                // 无玻璃材质：磨砂胶囊（Haze 式）——只做背景模糊，不做折射/透镜/
                                // 色散；阴影与"液态玻璃"分支一致用 Shadow.Default。半透明纯色面叠在
                                // 模糊层上即为磨砂效果。表面色/透明度、黑边环绕高光与白高光+内阴影
                                // 延伸（共用覆盖层）全部对齐迷你播放器关玻璃分支，另按用户要求补上
                                // 玻璃态才有的黑色描边。
                                Modifier.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = containerCapsuleShape,
                                    // 采样层已降为 1/2，模糊由库经 drawImage 作用其上。半径取 12dp。
                                    // 磨砂分支使用独立的 frostedBlurScale（与液态玻璃的 glassBlurScale 互不干扰）。
                                    effects = solidEffects,
                                    // 黑边环绕高光：与玻璃分支/迷你条玻璃面同配方
                                    // （ClassYaba LiquidButton blackSideHighlight）。
                                    highlight = containerHighlight,
                                    shadow = solidShadow,
                                    innerShadow = noInnerShadow,
                                    onDrawSurface = solidCapsuleSurfaceDraw,
                                    freezeSample = freezeSample
                                )
                                    .then(containerTintOverlay)
                                    .then(containerHighlightOverlay)
                                    .then(solidIndicatorBehind)
                            }
                            // 底栏容器玻璃：navcontainer 时整块不挂，退回 containerColor。
                            else if (!containerGlassEnabled) {
                                Modifier.drawBehind(containerFallbackDraw)
                            } else {
                                Modifier.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = containerCapsuleShape,
                                    // 玻璃材质与迷你播放器收起态逐项对齐（MainActivity PlayerShell）：
                                    // 自适应 colorControls + blur 4dp + lens(16,32) + Shadow.Default。
                                    // 黑边环绕高光（数值与 ClassYaba LiquidButton blackSideHighlight 一致）：
                                    // WrapHighlightStyle 整圈连续、左右最深、上下保留 baseline=0.4；
                                    // 白色提亮高光由下方 emptyBackdrop 覆盖层单独叠加。
                                    effects = glassEffects,
                                    highlight = containerHighlight,
                                    shadow = glassShadow,
                                    // 静止时 pressProgress==0 传 null，允许 DrawBackdropNode 命中缓存跳过重录。
                                    layerBlock = if (isPressingTabs) glassLayerBlock else null,
                                    // 采样 + 记录（静止滚动时 exportEnabled=false 跳过离屏导出，仅在切换/按压需要采样时启用）。
                                    exportedBackdrop = containerSurfaceBackdrop,
                                    exportEnabled = exportContainerSurfaceEnabled,
                                    onDrawBackdrop = containerOnDrawBackdrop,
                                    onDrawSurface = containerSurfaceDraw,
                                    freezeSample = freezeSample
                                )
                                // 静止时在容器实时玻璃上直接叠加 10% 选中胶囊底板（置于 tint 之前，与激活态叠色顺序 1:1 对齐，
                                // 独立子 RenderNode 隔离绘制失效，不牵动 drawBackdrop 与 ios27GlassEdge）
                                .then(settledGlassIndicatorBehind)
                                // 动态提取色 tint 与白色提亮高光覆盖层（子 RenderNode，不牵动 drawBackdrop 重录）
                                .then(containerTintOverlay)
                                .then(containerHighlightOverlay)
                            }
                        )
                        .clip(Capsule())
                        .then(if (enableInteractiveHighlight) interactiveHighlight.modifier else Modifier)
                        .height(58f.dp)
                        .fillMaxWidth()
                        .padding(4f.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .then(hiddenProducerDrawGate)
                    .then(
                        if (hiddenProducerEnabled && !solidCapsule) {
                            Modifier.layerBackdrop(
                                backdrop = tabsBackdrop,
                                enabled = tabsBackdropEnabled
                            )
                        } else Modifier
                    )
                    .graphicsLayer(panelTranslationLayer)
                    .then(
                        if (hiddenProducerEnabled && !solidCapsule) Modifier.drawBackdrop(
                            backdrop = if (!isPressingTabs && containerGlassEnabled) containerSurfaceBackdrop else backdrop,
                            shape = containerCapsuleShape,
                            effects = hiddenProducerEffects,
                            highlight = pressDynamicHighlight,
                            onDrawBackdrop = containerOnDrawBackdrop,
                            onDrawSurface = hiddenProducerSurfaceDraw,
                            freezeSample = freezeSample
                        ) else Modifier
                    )
                    .clip(Capsule())
                    .then(if (enableInteractiveHighlight) interactiveHighlight.modifier else Modifier)
                    .height(50f.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4f.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    val raw = if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                    else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    // 弹簧过冲（value 短暂越出 [0, tabsCount-1]）时把胶囊钳在玻璃面板内，不越出屏幕
                    translationX =
                        raw.coerceIn(
                            0f,
                            maxOf(0f, constraints.maxWidth - size.width - 4f.dp.toPx())
                        )
                    // 按压/拖动速度的缩放锚点：端点 Tab 固定朝屏幕内侧生长，
                    // 避免玻璃胶囊放大后越出玻璃面板乃至屏幕边缘
                    transformOrigin = TransformOrigin(
                        (dampedDragAnimation.value / maxTabIndex.coerceAtLeast(1))
                            .fastCoerceIn(0f, 1f),
                        0.5f
                    )
                }
                .then(if (enableInteractiveHighlight) interactiveHighlight.gestureModifier else Modifier)
                .then(dampedDragAnimation.modifier)
                .then(tabIndicatorDrawGate)
                .then(
                    // 无玻璃材质：选中胶囊底板已移至底层 Row 图标文字之下（solidIndicatorBehind），
                    // 顶层 Box 仅保留手势拖拽，不再覆盖压暗图标文字。
                    if (solidCapsule) {
                        Modifier
                    }
                    // Tab 胶囊玻璃：即使 pressProgress==0，highlight/shadow 的 width 仍 >0，
                    // 库内依旧每帧 record 离屏层，所以 navtab 要连它一起摘掉。
                    // 底板与提取色已画在 hiddenProducer 的图标文字之下，此处 onDrawSurface 置空，
                    // 保证选中态图标文字始终浮在指示器最上方、不被压暗。
                    else if (!tabGlassEnabled) Modifier else Modifier.drawBackdrop(
                        backdrop = if (isPressingTabs || !containerGlassEnabled) combinedTabBackdrop else tabsBackdrop,
                        shape = containerCapsuleShape,
                        effects = tabIndicatorEffects,
                        highlight = pressDynamicHighlight,
                        shadow = tabIndicatorShadow,
                        innerShadow = tabIndicatorInnerShadow,
                        layerBlock = if (isTabIndicatorTransforming) tabIndicatorLayerBlock else null,
                        onDrawSurface = null,
                        freezeSample = freezeSample
                    )
                )
                .height(50f.dp)
                .fillMaxWidth(1f / safeTabsCount)
        )
    }
}

/** A compact chrome action shares the full navigation container's material recipe. */
@Composable
fun LiquidCompactNavigationButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    solidCapsule: Boolean = false,
    containerGlassEnabled: Boolean = true,
    containerTintProvider: (() -> Color)? = null,
    freezeSample: (() -> Boolean)? = null,
    content: @Composable () -> Unit
) {
    val isLightTheme = !isFlamingoInDarkMode()
    val interactionSource = remember { MutableInteractionSource() }
    val hapticFeedback = LocalHapticFeedback.current
    val animationScope = rememberCoroutineScope()
    val latestOnClick = rememberUpdatedState(onClick)
    val latestEnabled = rememberUpdatedState(enabled)
    val performClick = {
        if (latestEnabled.value) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
            latestOnClick.value()
        }
    }
    val interactiveHighlight = remember(animationScope, isLightTheme) {
        InteractiveHighlight(
            animationScope = animationScope,
            onTap = performClick,
            isDarkMode = !isLightTheme,
        )
    }
    val surface = rememberCompactNavigationContainerSurface(
        backdrop = backdrop,
        solidCapsule = solidCapsule,
        containerGlassEnabled = containerGlassEnabled,
        containerTintProvider = containerTintProvider,
        freezeSample = freezeSample,
    )
    key(solidCapsule) {
        Box(
            modifier
                // Mirror LiquidTopBarButton motion: circle grows by +6dp and follows 5% of finger drag.
                .graphicsLayer {
                    val progress = interactiveHighlight.pressProgress
                    val scale = 1f + 6.dp.toPx() / size.height.coerceAtLeast(1f) * progress
                    scaleX = scale
                    scaleY = scale
                    val offset = interactiveHighlight.offset
                    val dragGain = size.minDimension * 0.05f / size.maxDimension.coerceAtLeast(1f)
                    translationX = dragGain * offset.x
                    translationY = dragGain * offset.y
                }
                .then(if (!containerGlassEnabled && !solidCapsule) Modifier.clip(Capsule()) else Modifier)
                .then(surface)
                .clip(Capsule())
                .drawBehind {
                    drawCircle(Color.Black.copy(alpha = 0.03f * interactiveHighlight.pressProgress))
                }
                .then(interactiveHighlight.modifier)
                .then(
                    // Disabled clickable nodes still consume down before checking enabled in
                    // Compose. Remove the input node while the full tabs own the gesture.
                    if (enabled) Modifier
                        .semantics {
                            onClick { performClick(); true }
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            // Pointer taps belong only to onTap; clickable keeps native Role.Button without double firing.
                            onClick = {},
                        )
                        .then(interactiveHighlight.gestureModifier)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

/** Shared compact circular chrome material matching Sonify's full navigation bar recipe. */
@Composable
private fun rememberCompactNavigationContainerSurface(
    backdrop: Backdrop,
    solidCapsule: Boolean,
    containerGlassEnabled: Boolean,
    containerTintProvider: (() -> Color)?,
    freezeSample: (() -> Boolean)?,
): Modifier {
    val isLightTheme = !isFlamingoInDarkMode()
    val isDark = !isLightTheme
    val containerColor = Ios27GlassMaterial.defaultTint(isDark)
    val solidCapsuleColor =
        if (isLightTheme) Color.White.copy(0.85f)
        else Color(0xFF1C1C1E).copy(0.55f)
    val latestContainerTintProvider = rememberUpdatedState(containerTintProvider)
    val containerSurfaceDraw: DrawScope.() -> Unit = remember(containerColor) {
        { drawRect(containerColor) }
    }
    val solidCapsuleSurfaceDraw: DrawScope.() -> Unit = remember(solidCapsuleColor) {
        { drawRect(solidCapsuleColor) }
    }
    val containerTintOverlay = remember {
        Modifier
            .graphicsLayer {}
            .drawWithCache {
                val outline = Capsule().createOutline(size, layoutDirection, this)
                onDrawBehind {
                    latestContainerTintProvider.value?.invoke()?.let { tint ->
                        if (tint.alpha > 0.005f) {
                            drawOutline(outline = outline, color = tint)
                        }
                    }
                }
            }
    }
    val containerHighlightOverlay = remember {
        Modifier
            .graphicsLayer {}
            .ios27GlassEdge(
                shape = { Capsule() },
                enabled = { GlassProbe.current.navContainerHighlight },
                drawSurfaceShading = true,
            )
    }
    val glassScale = glassBlurScale
    val frostedScale = frostedBlurScale
    val containerCapsuleShape: () -> com.kyant.shapes.RoundedRectangularShape = remember { { Capsule() } }
    val containerHighlight: () -> Highlight? = remember { { null } }
    val solidEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(frostedScale) {
        { blur(12.dp.toPx() * frostedScale) }
    }
    val solidShadow: () -> Shadow? = remember { { Shadow.Default } }
    val noInnerShadow: () -> InnerShadow? = remember { { null } }
    val glassEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(glassScale, isDark) {
        {
            if (GlassProbe.current.navContainerEffects) {
                // 43dp circle matches LiquidTopBarButton lens (8dp/24dp) so refraction never overwhelms the disc.
                ios27LiquidGlassEffects(
                    isDark = isDark,
                    blurScale = glassScale,
                    refractionHeightPx = 8f.dp.toPx(),
                    refractionAmountPx = 24f.dp.toPx(),
                )
            }
        }
    }
    val glassShadow: () -> Shadow? = remember {
        { if (GlassProbe.current.navContainerShadow) Shadow.Default else null }
    }
    val containerFallbackDraw: DrawScope.() -> Unit = remember(containerColor) {
        {
            drawRect(containerColor)
            latestContainerTintProvider.value?.invoke()?.let { tint ->
                if (tint.alpha > 0.005f) drawRect(tint)
            }
        }
    }

    return when {
        solidCapsule -> Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = containerCapsuleShape,
                effects = solidEffects,
                highlight = containerHighlight,
                shadow = solidShadow,
                innerShadow = noInnerShadow,
                onDrawSurface = solidCapsuleSurfaceDraw,
                freezeSample = freezeSample,
            )
            .then(containerTintOverlay)
            .then(containerHighlightOverlay)
        !containerGlassEnabled -> Modifier.drawBehind(containerFallbackDraw)
        else -> Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = containerCapsuleShape,
                effects = glassEffects,
                highlight = containerHighlight,
                shadow = glassShadow,
                onDrawBackdrop = NavContainerOnDrawBackdrop,
                onDrawSurface = containerSurfaceDraw,
                freezeSample = freezeSample,
            )
            .then(containerTintOverlay)
            .then(containerHighlightOverlay)
    }
}
