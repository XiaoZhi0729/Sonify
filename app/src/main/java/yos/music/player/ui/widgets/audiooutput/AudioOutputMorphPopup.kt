package yos.music.player.ui.widgets.audiooutput

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import yos.music.player.ui.navigation.cirro.CirroCornerRadii
import yos.music.player.ui.navigation.cirro.CirroCornerSpec
import yos.music.player.ui.navigation.cirro.CirroSprings
import yos.music.player.ui.navigation.cirro.cirroCornerMaskClipInLayer
import yos.music.player.ui.navigation.cirro.rememberCirroDeviceCornerSpec
import kotlin.math.roundToInt

internal object AudioBottomPopupDefaults {
    val Padding = 8.dp
    val AttachmentSpacing = 12.dp
    val MinCornerRadius = 24.dp
}

internal class AudioBottomPopupAttachment(
    val spacing: Dp = AudioBottomPopupDefaults.AttachmentSpacing,
    val content: @Composable (dismiss: () -> Unit) -> Unit,
)

internal class AudioBottomPopupCaller(
    val boundsInHost: Rect,
    val corners: CirroCornerSpec,
    val layer: GraphicsLayer,
)

internal class AudioBottomPopupRequest(
    val owner: Any,
    val originInHost: Offset,
    val hostSize: IntSize,
    val padding: Dp,
    val corners: State<CirroCornerSpec>,
    val containerColor: ColorProducer,
    val caller: AudioBottomPopupCaller,
    val callerPositionInHost: State<Offset>,
    val maxWidth: State<Dp>,
    val attachment: State<AudioBottomPopupAttachment?>,
    val content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var presented by mutableStateOf(false)
}

@Stable
class AudioOutputPopupHostState {
    internal var coordinates: LayoutCoordinates? by mutableStateOf(null)
    internal var request: AudioBottomPopupRequest? by mutableStateOf(null)
        private set
    var expanded: Boolean by mutableStateOf(false)
        private set

    internal fun show(request: AudioBottomPopupRequest) {
        this.request = request
        expanded = true
    }

    fun dismiss(owner: Any) {
        if (request?.owner === owner) expanded = false
    }

    fun dismiss() {
        expanded = false
    }

    internal fun finishDismiss(request: AudioBottomPopupRequest) {
        if (this.request === request && !expanded) this.request = null
    }
}

val LocalAudioOutputPopupHost = compositionLocalOf<AudioOutputPopupHostState?> { null }
internal val LocalAudioOutputAnimating = compositionLocalOf { false }

@Composable
fun rememberAudioOutputPopupHostState(): AudioOutputPopupHostState =
    remember { AudioOutputPopupHostState() }

/**
 * 1:1 Cirro concentric device corner spec:
 * subtracts [padding] from the physical device screen corners and clamps to [minRadius].
 */
@Composable
internal fun rememberConcentricDeviceCornerSpec(
    padding: Dp = AudioBottomPopupDefaults.Padding,
    minRadius: Dp = AudioBottomPopupDefaults.MinCornerRadius,
): CirroCornerSpec {
    val spec = rememberCirroDeviceCornerSpec()
    return remember(spec, padding, minRadius) {
        val minimum = minRadius.coerceAtLeast(0.dp)
        fun concentric(deviceRadius: Dp): Dp =
            if (deviceRadius <= 0.dp) minimum else (deviceRadius - padding).coerceAtLeast(minimum)
        CirroCornerSpec(
            topStart = concentric(spec.topStart),
            topEnd = concentric(spec.topEnd),
            bottomEnd = concentric(spec.bottomEnd),
            bottomStart = concentric(spec.bottomStart),
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 1:1 Cirro caller trigger:
 * Records the button icon into [callerLayer] only when visible (zero per-frame overhead during morph),
 * hides the in-place button while the popup is presented, and lets the popup morph directly from/to it.
 */
@Composable
internal fun AudioBottomPopupTrigger(
    containerColor: ColorProducer,
    menuContent: @Composable (dismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    padding: Dp = AudioBottomPopupDefaults.Padding,
    corners: CirroCornerSpec = rememberConcentricDeviceCornerSpec(padding = padding),
    callerCorners: CirroCornerSpec = remember { CirroCornerSpec(14.dp) },
    enabled: Boolean = true,
    maxWidth: Dp = Dp.Infinity,
    callerContentKey: Any? = null,
    attachment: AudioBottomPopupAttachment? = null,
    content: @Composable (openMenu: () -> Unit) -> Unit,
) {
    val host = LocalAudioOutputPopupHost.current
    val owner = remember { Any() }
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val callerPosition = remember { mutableStateOf(Offset.Zero) }
    val callerLayer = rememberGraphicsLayer()
    val latestMenu = rememberUpdatedState(menuContent)
    val latestCorners = rememberUpdatedState(corners)
    val latestMaxWidth = rememberUpdatedState(maxWidth)
    val latestAttachment = rememberUpdatedState(attachment)
    val recordEpoch = remember { mutableIntStateOf(0) }
    // 用非快照普通对象缓存上次录制尺寸/代数，避免 drawWithContent 内写 Snapshot State 触发向后写入与冗余重绘。
    val recordCache = remember {
        object {
            var size: Size = Size.Unspecified
            var epoch: Int = -1
        }
    }
    LaunchedEffect(callerContentKey) {
        recordEpoch.intValue++
        if (callerContentKey != null) {
            // AnimatedContent 图标切换约 220ms，稳定后补录一次确保弹层起手抓取清晰静止图标。
            delay(360L)
            recordEpoch.intValue++
        }
    }

    val openMenu = remember(host, owner, padding, enabled, callerCorners, callerLayer, containerColor) {
        {
            val callerCoordinates = coordinates.value?.takeIf { it.isAttached }
            val hostCoordinates = host?.coordinates?.takeIf { it.isAttached }
            val callerBounds = if (callerCoordinates != null && hostCoordinates != null) {
                hostCoordinates.localBoundingBoxOf(callerCoordinates, clipBounds = false)
            } else null
            if (enabled && host != null && callerBounds != null) {
                callerPosition.value = callerBounds.center
                host.show(
                    AudioBottomPopupRequest(
                        owner = owner,
                        originInHost = callerBounds.center,
                        hostSize = hostCoordinates!!.size,
                        padding = padding,
                        corners = latestCorners,
                        containerColor = containerColor,
                        caller = AudioBottomPopupCaller(
                            boundsInHost = callerBounds,
                            corners = callerCorners,
                            layer = callerLayer,
                        ),
                        callerPositionInHost = callerPosition,
                        maxWidth = latestMaxWidth,
                        attachment = latestAttachment,
                        content = { dismiss -> latestMenu.value(dismiss) },
                    ),
                )
            }
        }
    }

    DisposableEffect(host, owner) {
        onDispose { host?.dismiss(owner) }
    }
    LaunchedEffect(enabled) {
        if (!enabled) host?.dismiss(owner)
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { callerCoordinates ->
                coordinates.value = callerCoordinates
                if (host?.request?.owner === owner) {
                    host.coordinates?.takeIf { it.isAttached }?.let {
                        callerPosition.value =
                            it.localBoundingBoxOf(callerCoordinates, clipBounds = false).center
                    }
                }
            }
            .drawWithContent {
                val isActive = host?.request?.owner === owner
                if (!isActive) {
                    val currentEpoch = recordEpoch.intValue
                    val needRecord = callerLayer.size == IntSize.Zero ||
                        recordCache.size != size ||
                        recordCache.epoch != currentEpoch
                    if (needRecord) {
                        callerLayer.blendMode = BlendMode.SrcOver
                        callerLayer.alpha = 1f
                        callerLayer.scaleX = 1f
                        callerLayer.scaleY = 1f
                        callerLayer.pivotOffset = Offset.Unspecified
                        callerLayer.record { this@drawWithContent.drawContent() }
                        recordCache.size = size
                        recordCache.epoch = currentEpoch
                        drawLayer(callerLayer)
                    } else {
                        drawContent()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content(openMenu)
    }
}

/**
 * Isolated host container: NEVER reads [state.expanded] or [state.request] in the same
 * RecomposeScope as [content], so opening/closing the popup causes ZERO recomposition of NowPlaying.
 */
@Composable
internal fun AudioOutputPopupHost(
    state: AudioOutputPopupHostState,
    modifier: Modifier = Modifier,
    scrimColor: Color = Color.Black.copy(alpha = 0.2f),
    onExpandedChanged: (Boolean) -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    CompositionLocalProvider(LocalAudioOutputPopupHost provides state) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { state.coordinates = it },
        ) {
            content()
            AudioOutputPopupOverlaySlot(
                state = state,
                scrimColor = scrimColor,
                onExpandedChanged = onExpandedChanged,
            )
        }
    }
}

@Composable
private fun AudioOutputPopupOverlaySlot(
    state: AudioOutputPopupHostState,
    scrimColor: Color,
    onExpandedChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val window = remember(context) { context.findActivity()?.window }
    val view = LocalView.current
    val menuExpanded = state.expanded
    val currentOnExpandedChanged by rememberUpdatedState(onExpandedChanged)
    var hadExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(menuExpanded) {
        currentOnExpandedChanged(menuExpanded)
    }
    DisposableEffect(Unit) {
        onDispose { currentOnExpandedChanged(false) }
    }

    // Defer hiding the nav bar slightly so frame 0 of the spring launches immediately without
    // colliding with HyperOS's WindowInsets relayout pass.
    LaunchedEffect(window, view, menuExpanded) {
        if (window == null) return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        val navigationBars = WindowInsetsCompat.Type.navigationBars()
        if (menuExpanded) {
            hadExpanded = true
            delay(16)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(navigationBars)
        } else if (hadExpanded) {
            controller.show(navigationBars)
        }
    }
    DisposableEffect(window, view) {
        onDispose {
            if (window != null && hadExpanded) {
                WindowCompat.getInsetsController(window, view)
                    .show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    val request = state.request
    if (request != null) {
        key(request) {
            AudioBottomPopupLayer(
                host = state,
                request = request,
                expanded = state.expanded,
                scrimColor = scrimColor,
                containerColor = request.containerColor,
                onDismiss = { state.dismiss(request.owner) },
                onClosed = { state.finishDismiss(request) },
            )
        }
    }
}

@Composable
private fun AudioBottomPopupLayer(
    host: AudioOutputPopupHostState,
    request: AudioBottomPopupRequest,
    expanded: Boolean,
    scrimColor: Color,
    containerColor: ColorProducer,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
) {
    val translationProgress = remember { Animatable(0f) }
    val scaleProgress = remember { Animatable(0f) }
    val opacity = remember { Animatable(0f) }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    // Pre-compute pixel-exact initial viewport & square panel geometry synchronously from hostSize
    // including statusBars inset so Frame 0 matches post-layout coordinates with 0px jump!
    val padPx = with(density) { request.padding.toPx() }
    val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val maxWidthPx = with(density) { request.maxWidth.value.toPx() }
    val initialViewportWidth = (request.hostSize.width - padPx * 2f).roundToInt().coerceAtLeast(1)
    val initialViewportHeight =
        (request.hostSize.height - padPx * 2f - statusTopPx).roundToInt().coerceAtLeast(1)
    val initialPanelSide = minOf(initialViewportWidth.toFloat(), maxWidthPx).roundToInt().coerceAtLeast(1)

    var viewportSize by remember { mutableStateOf(IntSize(initialViewportWidth, initialViewportHeight)) }
    var viewportPosition by remember { mutableStateOf(Offset(padPx, padPx + statusTopPx)) }
    var menuSize by remember { mutableStateOf(IntSize(initialPanelSide, initialPanelSide)) }

    val caller = request.caller
    val targetCorners = request.corners.value
    val maxCornerPx = remember(targetCorners, density) {
        with(density) {
            maxOf(
                targetCorners.topStart,
                targetCorners.topEnd,
                targetCorners.bottomEnd,
                targetCorners.bottomStart,
            ).toPx().coerceAtLeast(1f)
        }
    }

    // Always anchor both open and close to the exact original icon coordinate captured at tap time
    // (before navigation bar hiding shifts NowPlaying's bottom padding), preventing any return jump.
    val anchorOrigin = request.originInHost

    // Start immediately on frame 0 without waiting for a second composition pass!
    LaunchedEffect(expanded) {
        request.presented = true
        coroutineScope {
            launch {
                translationProgress.animateTo(
                    targetValue = if (expanded) 1f else 0f,
                    animationSpec = CirroSprings.smooth(
                        durationMillis = if (expanded) 300 else 450,
                        extraBounce = if (expanded) 0.1 else 0.15,
                        visibilityThreshold = 0.0001f,
                    ),
                )
            }
            launch {
                scaleProgress.animateTo(
                    targetValue = if (expanded) 1f else 0f,
                    animationSpec = CirroSprings.smooth(
                        durationMillis = if (expanded) 400 else 250,
                        extraBounce = 0.0,
                        visibilityThreshold = 0.0001f,
                    ),
                )
            }
            launch {
                opacity.animateTo(
                    targetValue = if (expanded) 1f else 0f,
                    animationSpec = if (expanded) {
                        CirroSprings.smooth(durationMillis = 200, visibilityThreshold = 0.0001f)
                    } else {
                        tween(durationMillis = 200)
                    },
                )
            }
        }
        if (!expanded) onClosed()
    }

    BackHandler(enabled = host.expanded, onBack = onDismiss)

    val attachment = request.attachment.value
    val isAnimating = translationProgress.isRunning || scaleProgress.isRunning || opacity.isRunning

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim (0.2f black matching Cirro)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = opacity.value.coerceIn(0f, 1f) }
                .background(scrimColor)
                .then(
                    if (host.expanded) {
                        Modifier
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                                    down.consume()
                                    var isTap = true
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.changes.any {
                                                it.id != down.id ||
                                                    (it.position - down.position).getDistance() > viewConfiguration.touchSlop
                                            }
                                        ) {
                                            isTap = false
                                        }
                                        event.changes.forEach { it.consume() }
                                    } while (event.changes.any { it.pressed })
                                    if (isTap) onDismiss()
                                }
                            }
                            .semantics {
                                contentDescription = "关闭菜单"
                                onClick {
                                    onDismiss()
                                    true
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(request.padding)
                .consumeWindowInsets(PaddingValues(request.padding))
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { viewportSize = it }
                    .onGloballyPositioned { viewport ->
                        host.coordinates?.takeIf { it.isAttached }?.let {
                            viewportPosition = it.localPositionOf(viewport, Offset.Zero)
                        }
                    },
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = request.maxWidth.value)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val menuCenter = viewportPosition + Offset(
                                viewportSize.width / 2f,
                                viewportSize.height - menuSize.height / 2f,
                            )
                            val delta = (anchorOrigin - menuCenter) * (1f - translationProgress.value)
                            translationX = delta.x
                            translationY = delta.y
                        }
                        .then(
                            if (host.expanded) {
                                Modifier.pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(
                                            requireUnconsumed = false,
                                            pass = PointerEventPass.Main,
                                        )
                                        do {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            event.changes.forEach { change ->
                                                if (!change.isConsumed && change.positionChanged()) {
                                                    change.consume()
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .semantics {
                            paneTitle = "音频输出"
                            isTraversalGroup = true
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(
                        attachment?.spacing ?: AudioBottomPopupDefaults.AttachmentSpacing,
                    ),
                ) {
                    if (attachment != null) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                val panelW = menuSize.width.toFloat().coerceAtLeast(1f)
                                val panelH = menuSize.height.toFloat().coerceAtLeast(1f)
                                val s = audioPopupContentScale(
                                    caller = caller.boundsInHost.size,
                                    panel = Size(panelW, panelH),
                                    progress = scaleProgress.value,
                                )
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                scaleX = s
                                scaleY = s
                                alpha = opacity.value.coerceIn(0f, 1f)
                            },
                        ) {
                            attachment.content(onDismiss)
                        }
                    }

                    // Wrapper holding both the morphing panel AND the BlendMode.Plus caller icon
                    // (caller icon MUST sit outside the panel's Offscreen layer so BlendMode.Plus
                    // blends directly against NowPlaying's fluid cover backdrop, matching the
                    // static Row's `.overlayEffect().alpha(0.4f)` pixel-for-pixel!).
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { menuSize = it },
                    ) {
                        // 1. Panel offscreen layer with 120fps GPU corner-mask reveal
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .cirroCornerMaskClipInLayer(
                                    bounds = { panelSz ->
                                        audioPopupRevealBounds(
                                            callerSize = caller.boundsInHost.size,
                                            menuSize = panelSz,
                                            progress = scaleProgress.value,
                                        )
                                    },
                                    corners = { rectSz ->
                                        val start = caller.corners.resolve(
                                            caller.boundsInHost.size,
                                            layoutDirection,
                                            density,
                                        )
                                        val end = targetCorners.resolve(
                                            rectSz,
                                            layoutDirection,
                                            density,
                                        )
                                        val f = scaleProgress.value.coerceIn(0f, 1f)
                                        CirroCornerRadii(
                                            topLeft = lerp(start.topLeft, end.topLeft, f),
                                            topRight = lerp(start.topRight, end.topRight, f),
                                            bottomRight = lerp(start.bottomRight, end.bottomRight, f),
                                            bottomLeft = lerp(start.bottomLeft, end.bottomLeft, f),
                                        )
                                    },
                                    maximumRadiusPx = maxCornerPx,
                                )
                                .drawBehind {
                                    val contentAlpha = opacity.value.coerceIn(0f, 1f)
                                    if (contentAlpha > 0.001f) {
                                        drawRect(containerColor().copy(alpha = contentAlpha))
                                    }
                                }
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                    onClick = {},
                                ),
                        ) {
                            CompositionLocalProvider(LocalAudioOutputAnimating provides isAnimating) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val s = audioPopupContentScale(
                                                caller = caller.boundsInHost.size,
                                                panel = size,
                                                progress = scaleProgress.value,
                                            )
                                            transformOrigin = TransformOrigin.Center
                                            scaleX = s
                                            scaleY = s
                                            alpha = opacity.value.coerceIn(0f, 1f)
                                        },
                                ) {
                                    request.content(onDismiss)
                                }
                            }
                        }

                        // 2. Moving caller icon blended directly against backdrop (BlendMode.Plus @ 0.4f)
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .drawBehind {
                                    val contentAlpha = opacity.value.coerceIn(0f, 1f)
                                    if (contentAlpha < 0.999f && caller.layer.size != IntSize.Zero) {
                                        val bounds = audioPopupRevealBounds(
                                            callerSize = caller.boundsInHost.size,
                                            menuSize = size,
                                            progress = scaleProgress.value,
                                        )
                                        val callerScale = minOf(
                                            bounds.width / caller.boundsInHost.width.coerceAtLeast(1f),
                                            bounds.height / caller.boundsInHost.height.coerceAtLeast(1f),
                                        )
                                        caller.layer.blendMode = BlendMode.Plus
                                        caller.layer.pivotOffset = Offset(
                                            caller.layer.size.width / 2f,
                                            caller.layer.size.height / 2f,
                                        )
                                        caller.layer.scaleX = callerScale
                                        caller.layer.scaleY = callerScale
                                        caller.layer.alpha = 0.4f * (1f - contentAlpha)
                                        translate(
                                            (size.width - caller.boundsInHost.width) / 2f,
                                            (size.height - caller.boundsInHost.height) / 2f,
                                        ) {
                                            drawLayer(caller.layer)
                                        }
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

private fun audioPopupContentScale(
    caller: Size,
    panel: Size,
    progress: Float,
): Float {
    if (panel.width <= 0f || panel.height <= 0f) return 0f
    val bounds = audioPopupRevealBounds(caller, panel, progress)
    return minOf(bounds.width / panel.width, bounds.height / panel.height)
}

private fun audioPopupRevealBounds(callerSize: Size, menuSize: Size, progress: Float): Rect {
    val fraction = progress.coerceIn(0f, 1f)
    val width = lerp(callerSize.width, menuSize.width, fraction)
    val height = lerp(callerSize.height, menuSize.height, fraction)
    return Rect(
        (menuSize.width - width) / 2f,
        (menuSize.height - height) / 2f,
        (menuSize.width + width) / 2f,
        (menuSize.height + height) / 2f,
    )
}
