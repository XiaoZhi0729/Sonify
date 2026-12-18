/*
 * Adapted from Cresto's GlasenseDialog and glasense-ui, Apache-2.0.
 * Modified for Sonify: overlay host, content slots, async actions, Glasmio 0.1.6.
 * License and attribution: assets/licenses/cresto-NOTICE.txt.
 */
package yos.music.player.ui.widgets.basic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.glass.GlassBoxShadowAlpha
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.applyGlassDragScale
import io.github.neoruaa.glasmio.glass.glassBackdropSource
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.navigationGlassBoxShadow
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.rememberSettledBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.ProvideGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.liquid.frostedBlurScale

private class DialogOverlayHost {
    val entries = mutableStateMapOf<Any, @Composable () -> Unit>()
}

private val LocalDialogOverlayHost = staticCompositionLocalOf<DialogOverlayHost?> { null }
private val LocalSonifyDialogBackdrop = staticCompositionLocalOf<GlasmioBackdrop?> { null }

@Composable
fun hasSonifyDialog(): Boolean = LocalDialogOverlayHost.current?.entries?.isNotEmpty() == true

@Composable
fun SonifyDialogHost(content: @Composable () -> Unit) {
    val host = remember { DialogOverlayHost() }
    val background = rememberUpdatedState(MaterialTheme.colorScheme.background)
    val record: androidx.compose.ui.graphics.drawscope.ContentDrawScope.() -> Unit = remember {
        { drawRect(background.value); drawContent() }
    }
    val backdrop = rememberLayerBackdrop(onDraw = record)
    val modalOpen = host.entries.isNotEmpty()
    val focusManager = LocalFocusManager.current
    val modalFocus = remember { FocusRequester() }
    LaunchedEffect(modalOpen) {
        if (modalOpen) {
            focusManager.clearFocus(force = true)
            modalFocus.requestFocus()
        }
    }
    CompositionLocalProvider(LocalDialogOverlayHost provides host) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().then(
                    if (modalOpen) {
                        Modifier
                            .glassBackdropSource(backdrop)
                            .trackBackdropPosition(backdrop)
                            .clearAndSetSemantics {}
                    } else {
                        Modifier
                    }
                ).focusProperties {
                    onEnter = { if (modalOpen) cancelFocusChange() }
                }.focusGroup()
            ) { content() }
            if (modalOpen) {
                Box(
                    Modifier.fillMaxSize().focusRequester(modalFocus).focusProperties {
                        onExit = { cancelFocusChange() }
                    }.focusGroup().focusable()
                ) {
                    GlasmioBackdropProvider(backdrop) {
                        CompositionLocalProvider(LocalSonifyDialogBackdrop provides backdrop) {
                            val (id, overlay) = host.entries.toList().last()
                            key(id) { overlay() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@NonSkippableComposable
fun SonifyDialog(
    title: String,
    onDismissRequest: () -> Unit,
    content: (@Composable () -> Unit)? = null,
    message: String? = null,
    icon: (@Composable () -> Unit)? = null,
    positiveContent: String,
    onPositive: () -> Unit,
    negativeContent: String? = null,
    onNegative: (() -> Unit)? = null,
    positiveEnabled: Boolean = true,
    negativeEnabled: Boolean = true,
    dismissEnabled: Boolean = true,
    destructive: Boolean = false,
    closeOnPositive: Boolean = true,
    wide: Boolean = false,
    cornerRadius: Dp? = null,
    dismissOnBackPress: Boolean = false,
    dismissOnClickOutside: Boolean = false,
    tertiaryContent: String? = null,
    onTertiary: (() -> Unit)? = null
) {
    val host = LocalDialogOverlayHost.current
    val callerContext = currentCompositionLocalContext
    val overlay: @Composable () -> Unit = {
        val modalBackdrop = LocalSonifyDialogBackdrop.current
        CompositionLocalProvider(callerContext) {
            if (modalBackdrop != null) {
                CompositionLocalProvider(
                    LocalSonifyDialogBackdrop provides modalBackdrop,
                    LocalGlassBackdrop provides modalBackdrop,
                    LocalBlurBackdrop provides modalBackdrop,
                ) {
                    DialogPanel(
                        title, onDismissRequest, content, message, icon, positiveContent, onPositive,
                        negativeContent, onNegative, positiveEnabled, negativeEnabled, dismissEnabled,
                        destructive, closeOnPositive, wide, cornerRadius, dismissOnBackPress,
                        dismissOnClickOutside, tertiaryContent, onTertiary
                    )
                }
            } else {
                DialogPanel(
                    title, onDismissRequest, content, message, icon, positiveContent, onPositive,
                    negativeContent, onNegative, positiveEnabled, negativeEnabled, dismissEnabled,
                    destructive, closeOnPositive, wide, cornerRadius, dismissOnBackPress,
                    dismissOnClickOutside, tertiaryContent, onTertiary
                )
            }
        }
    }
    if (host == null) {
        overlay()
    } else {
        val id = remember { Any() }
        val latestOverlay = rememberUpdatedState(overlay)
        DisposableEffect(host, id) {
            host.entries[id] = { latestOverlay.value() }
            onDispose { host.entries.remove(id) }
        }
    }
}

@Composable
private fun DialogPanel(
    title: String,
    onDismissRequest: () -> Unit,
    content: (@Composable () -> Unit)?,
    message: String?,
    icon: (@Composable () -> Unit)?,
    positiveContent: String,
    onPositive: () -> Unit,
    negativeContent: String?,
    onNegative: (() -> Unit)?,
    positiveEnabled: Boolean,
    negativeEnabled: Boolean,
    dismissEnabled: Boolean,
    destructive: Boolean,
    closeOnPositive: Boolean,
    wide: Boolean,
    cornerRadius: Dp?,
    dismissOnBackPress: Boolean,
    dismissOnClickOutside: Boolean,
    tertiaryContent: String?,
    onTertiary: (() -> Unit)?
) {
    val backdrop = LocalSonifyDialogBackdrop.current
    val dark = isFlamingoInDarkMode()
    val liquidGlass = SettingsLibrary.BarBlurEffect
    val materialContext = rememberGlassMaterialContext(inheritLuminance = false)
    val glassColors = materialContext.colors
    val glassAppearance = LocalGlassAppearance.current
    val innerShadows = rememberNavigationInnerShadows(enabled = liquidGlass && backdrop != null)
    val sourceView = LocalView.current
    val isMonetTint = yos.music.player.ui.theme.LocalMonetThemeStatus.current?.isSurfaceTintEnabled == true
    val style = CrestoDialogStyle(
        liquid = liquidGlass,
        dark = dark,
        primaryColor = MaterialTheme.colorScheme.primary,
        onPrimaryColor = MaterialTheme.colorScheme.onPrimary,
        surfaceColor = if (isMonetTint) MaterialTheme.colorScheme.surfaceContainerLow else if (dark) Color(0xFF1B1C1D) else Color.White,
        contentColor = MaterialTheme.colorScheme.onSurface,
    )
    val surface = style.surfaceColor
    val foreground = style.contentColor
    // Glasmio AlertSurface 同款 34dp 连续圆角；调用方仍可用 cornerRadius 覆盖。
    val shape: Shape = remember(cornerRadius) {
        cornerRadius?.let { RoundedRectangle(it) } ?: ContinuousRoundedRectangle(34.dp)
    }
    val scale = remember { Animatable(1.15f) }
    val alpha = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var presentationSettled by remember { mutableStateOf(false) }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestPositive by rememberUpdatedState(onPositive)
    val latestNegative by rememberUpdatedState(onNegative ?: onDismissRequest)
    val latestTertiary by rememberUpdatedState(onTertiary ?: onDismissRequest)

    // 1:1 对齐 Glasmio `IosAlerts.kt`：原生 InteractiveHighlight + applyGlassDragScale + rememberSettledBackdrop。
    val panelHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
    val panelPressProgressState = remember(panelHighlight) {
        derivedStateOf { panelHighlight.pressProgress }
    }
    val isLiquidBackdropActive = backdrop != null && liquidGlass
    val samplingBackdrop = if (isLiquidBackdropActive && glassAppearance.usesBackdrop) {
        val isSettled = remember(panelHighlight) {
            {
                !closing && presentationSettled && !panelHighlight.isPressed &&
                    panelHighlight.pressProgress == 0f && panelHighlight.offset == Offset.Zero
            }
        }
        rememberSettledBackdrop(backdrop, sourceView, isSettled)
    } else if (isLiquidBackdropActive) {
        emptyBackdrop()
    } else {
        backdrop
    }

    val panelDragLayerBlock: GraphicsLayerScope.() -> Unit = {
        applyGlassDragScale(
            pressProgress = panelHighlight.pressProgress,
            offset = panelHighlight.offset,
        )
    }

    LaunchedEffect(closing) {
        if (closing) {
            presentationSettled = false
            return@LaunchedEffect
        }
        presentationSettled = false
        coroutineScope {
            launch {
                scale.animateTo(
                    1f,
                    spring(
                        dampingRatio = 1f,
                        stiffness = ((2 * kotlin.math.PI / 0.35).let { it * it }).toFloat(),
                        visibilityThreshold = 0.0001f,
                    )
                )
            }
            launch { alpha.animateTo(1f, tween(300)) }
        }
        presentationSettled = true
    }
    fun finish(action: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            alpha.animateTo(0f, tween(200))
            action()
        }
    }
    BackHandler {
        if (dismissEnabled && dismissOnBackPress) finish { latestDismiss() }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }
                .background(Color.Black.copy(alpha = if (dark) 0.2f else 0.08f))
                .clickable(remember { MutableInteractionSource() }, indication = null) {
                    if (dismissEnabled && dismissOnClickOutside) finish { latestDismiss() }
                }
        )
        // 入场缩放与淡入淡出挂在视口级容器上（与 GlasmioAlertDialog 同款做法），
        // 避免面板尺寸离屏层裁掉 navigationGlassDropShadow 的外投影。
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .imePadding()
                .safeDrawingPadding()
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                },
            contentAlignment = Alignment.Center
        ) {
            val width = (maxWidth - if (wide) 32.dp else 96.dp).coerceAtLeast(0.dp)
            val panelBackgroundModifier = when {
                isLiquidBackdropActive -> {
                    Modifier.navigationGlassBackground(
                        backdrop = samplingBackdrop ?: emptyBackdrop(),
                        shape = { shape },
                        containerColor = glassColors.container,
                        navigationMaterial = true,
                        innerShadows = innerShadows,
                        isDark = glassColors.isDark,
                        materialContext = materialContext,
                        blurRadius = NavigationGlassMaterial.RegularMedium.frostRadius,
                        appearance = glassAppearance,
                        material = NavigationGlassMaterial.RegularMedium,
                        pressProgressState = panelPressProgressState,
                        layerBlock = panelDragLayerBlock,
                    )
                }
                backdrop != null -> {
                    Modifier
                        .graphicsLayer(panelDragLayerBlock)
                        .crestoDialogShadow(shape, dark) { alpha.value }
                        .navigationGlassBoxShadow(
                            shape = { shape },
                            alpha = GlassBoxShadowAlpha,
                            layerBlock = null,
                        )
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                val frostedScale = frostedBlurScale.coerceIn(0f, 2f)
                                val radius = (if (dark) 8.dp else 16.dp).toPx() * frostedScale
                                padding = radius * 2
                                if (radius > 0.01f) blur(radius, TileMode.Mirror)
                            },
                            highlight = { null },
                            shadow = { null },
                            innerShadow = { null },
                            layerBlock = null,
                            onDrawSurface = {
                                val frostedScale = frostedBlurScale.coerceIn(0f, 2f)
                                val lowBlurCompensation = 1f - frostedScale.coerceIn(0f, 1f)
                                val a = if (dark) 0.64f else 0.72f
                                if (!dark) {
                                    val baseWhiteAlpha = 0.35f + 0.57f * lowBlurCompensation
                                    drawRect(Color.White.copy(alpha = baseWhiteAlpha))
                                    drawRect(
                                        Color.White.copy(alpha = 0.70f * a * (1f - lowBlurCompensation * 0.5f)),
                                        blendMode = BlendMode.Lighten,
                                    )
                                    drawRect(
                                        Color(0x1ABFBFBF).copy(alpha = 0.10f * a),
                                        blendMode = BlendMode.Darken,
                                    )
                                } else {
                                    if (lowBlurCompensation > 0f) {
                                        drawRect(Color(0xFF1B1C1D).copy(alpha = 0.88f * lowBlurCompensation))
                                    }
                                    drawRect(
                                        Color(0xB31A1A1A).copy(alpha = 0.70f * a),
                                        blendMode = BlendMode.Luminosity,
                                    )
                                    drawRect(
                                        Color(0xE61A1A1A).copy(alpha = 0.90f * a),
                                        blendMode = BlendMode.Luminosity,
                                    )
                                    drawRect(
                                        Color(0xFF1A1A1A).copy(alpha = a),
                                        blendMode = BlendMode.Lighten,
                                    )
                                }
                            },
                        )
                        .crestoHighlight(shape)
                }
                else -> {
                    Modifier
                        .graphicsLayer(panelDragLayerBlock)
                        .crestoDialogShadow(shape, dark) { alpha.value }
                        .clip(shape)
                        .background(surface)
                        .then(if (!liquidGlass) Modifier.crestoHighlight(shape) else Modifier)
                }
            }

            Column(
                Modifier.widthIn(max = if (wide) 560.dp else Dp.Infinity).width(width)
                    .heightIn(max = maxHeight * 0.92f)
                    .then(panelBackgroundModifier)
                    .then(panelHighlight.modifier)
                    .then(panelHighlight.gestureModifier)
                    .semantics { paneTitle = title; isTraversalGroup = true }
                    // 吃掉点击穿透（原实现红线，勿删）。
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ProvideGlassMaterialContext(materialContext) {
                    CompositionLocalProvider(LocalContentColor provides foreground) {
                        Column(
                            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(Modifier.height(8.dp))
                            icon?.invoke()
                            if (icon != null) Spacer(Modifier.height(8.dp))
                            Text(
                                title, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                            )
                            message?.let {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    it, fontSize = 16.sp, lineHeight = 20.sp, color = foreground.copy(0.5f),
                                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                                )
                            }
                            content?.let {
                                Spacer(Modifier.height(16.dp))
                                it()
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            DialogAction(
                                positiveContent, positiveEnabled, true, destructive, style,
                            ) {
                                if (closeOnPositive) finish { latestPositive() } else if (!closing) latestPositive()
                            }
                            negativeContent?.let {
                                DialogAction(
                                    it, negativeEnabled, false, false, style,
                                ) { finish { latestNegative() } }
                            }
                            tertiaryContent?.let {
                                DialogAction(
                                    it, dismissEnabled, false, false, style,
                                ) { finish { latestTertiary() } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogAction(
    text: String,
    enabled: Boolean,
    primary: Boolean,
    destructive: Boolean,
    style: CrestoDialogStyle,
    onClick: () -> Unit
) {
    val (background, foreground) = style.buttonColors(primary, destructive, enabled)
    val shape: Shape = if (style.liquid) Capsule() else RoundedRectangle(12.dp)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clip(shape).background(background)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = CrestoDimIndication(style.contentColor),
                role = Role.Button,
                onClick = onClick
            )
            // 液态玻璃模式对齐 GlasmioAlertButton 胶囊纯色按钮，不再叠加旧手工亮边。
            .then(if (primary && !style.liquid) Modifier.crestoHighlight(shape) else Modifier)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = foreground, fontSize = 16.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun SonifyDialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val foreground = LocalContentColor.current
    val primaryColor = CrestoDialogStyle(false, false).primaryColor
    val liquidGlass = SettingsLibrary.BarBlurEffect
    BasicTextField(
        value = value, onValueChange = onValueChange, singleLine = true, enabled = enabled,
        keyboardOptions = keyboardOptions,
        textStyle = TextStyle(color = foreground, fontSize = 16.sp, lineHeight = 20.sp),
        cursorBrush = SolidColor(primaryColor),
        modifier = modifier.clip(RoundedRectangle(if (liquidGlass) 16.dp else 12.dp)).background(foreground.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, color = foreground.copy(alpha = 0.45f), fontSize = 16.sp)
                inner()
            }
        }
    )
}
