package yos.music.player.liquidmenu

import androidx.annotation.RequiresApi
import yos.music.player.liquidmenu.render.isRuntimeShaderSupported
import yos.music.player.liquidmenu.*


import android.graphics.RenderEffect
import android.os.Build
import android.graphics.RuntimeShader
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorSpace
import android.graphics.Shader
import android.util.Half
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import yos.music.player.liquidmenu.render.Backdrop
import yos.music.player.liquidmenu.render.GlassMaterialContext
import yos.music.player.liquidmenu.render.ProvideGlassMaterialContext
import yos.music.player.liquidmenu.render.rememberGlassMaterialContext
import yos.music.player.liquidmenu.render.backdrops.layerBackdrop
import yos.music.player.liquidmenu.render.backdrops.LayerBackdrop
import yos.music.player.liquidmenu.render.backdrops.rememberLayerBackdrop
import yos.music.player.liquidmenu.InteractiveHighlight

/** Draw the moving contour at its physical dimensions, with one material and one portal. */
@Composable
fun LiquidMenuMorphSurface(
    motion: LiquidMenuMorphMotion,
    screenOrigin: Offset,
    backdrop: Backdrop,
    exportChildBackdrop: Boolean,
    sourcePortal: ToolbarMenuPortal?,
    shaderPrograms: LiquidMenuShaderPrograms?,
    menuScale: () -> Float,
    transformOrigin: TransformOrigin,
    highlight: InteractiveHighlight,
    sourceHasGlassBackground: Boolean = true,
    sourceMaterial: NavigationGlassMaterial? = null,
    sourceFrostRadius: Dp? = null,
    sourceMaterialPaint: (DrawScope.(Float) -> Unit)? = null,
    sourceUsesShadowLift: Boolean = true,
    sourceUsesInnerShadows: Boolean = true,
    sourceMaterialEffect: ((Float) -> RenderEffect)? = null,
    materialContext: GlassMaterialContext? = null,
    sourceNativeMaterial: GlassMaterialSource? = null,
    sourceBackdrop: Backdrop? = null,
    contentModifier: Modifier = Modifier,
    panelTransform: (GraphicsLayerScope.() -> Unit)? = null,
    menuScaleOrigin: TransformOrigin = transformOrigin,
    blurScale: Float = 1f,
    surfaceTintOverlay: Color? = null,
    contentPadding: PaddingValues = PaddingValues(10.dp),
    recedeDimAlpha: () -> Float = { 0f },
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(LayerBackdrop) -> Unit,
) {
    val localDensity = LocalDensity.current
    val context = materialContext ?: rememberGlassMaterialContext()
    val colors = context.colors
    val appearance = LocalGlassAppearance.current
    val standardSourceMaterial = remember(sourceHasGlassBackground, sourceMaterial, sourceMaterialPaint,
        sourceMaterialEffect, context.darkFraction, appearance.resolvedGlassDiffusion) {
        if (sourceHasGlassBackground && sourceMaterialPaint == null && sourceMaterialEffect == null)
            GlassMaterialSource(
                NavigationMaterialRecipe.resolve(
                    context.darkFraction, sourceMaterial, glassDiffusion = appearance.resolvedGlassDiffusion,
                ),
            ) else null
    }
    val source = rememberCrossWindowBackdrop(backdrop)
    val anchorBackdrop = sourceBackdrop?.let { rememberCrossWindowBackdrop(it) }
    val renderer = rememberGlassMorphRenderer(
        source, active = true, blurRadius = NavigationGlassMaterial.RegularMedium.frostRadius,
        programs = shaderPrograms, materialPreset = NavigationGlassMaterial.RegularMedium, isDark = context.isDark,
        darkFraction = context.darkFraction,
    )
    val sourceShadow = remember(sourceMaterial, context.isDark) {
        NavigationDropShadowRenderer(
            renderScale = 1f,
            shadowRadius = sourceMaterial?.shadowRadius ?: 15.dp,
            shadowOffsetY = sourceMaterial?.shadowOffsetY ?: 8.dp,
            shadowAlpha = sourceMaterial?.let {
                if (context.isDark) it.darkShadowAlpha else it.lightShadowAlpha
            } ?: 0.02f,
            useNativeProfile = true,
            nativeMaterial = sourceMaterial,
        )
    }
    DisposableEffect(sourceShadow) {
        onDispose { sourceShadow.release() }
    }
    val portal = remember(shaderPrograms) {
        if (isRuntimeShaderSupported()) shaderPrograms?.portal ?: RuntimeShader(LiquidMenuPortalShader) else null
    }
    DisposableEffect(portal) {
        onDispose {
            if (isRuntimeShaderSupported() && portal != null) bindLiquidMenuField(portal, null)
            LiquidMenuNativeField.release()
        }
    }
    val childBackdrop = rememberLayerBackdrop()
    val contourWorkspace = remember { LiquidMenuContourWorkspace() }
    val contourPath = remember { Path() }
    val samplingLayer = remember { GraphicsLayerBlockScope() }
    val fieldTexture = remember { LiquidMenuFieldTexture() }
    val foreground = rememberGraphicsLayer()
    val sourceContents = rememberGraphicsLayer()
    val materialOpacity = rememberGraphicsLayer()
    val sourceGroupPaint = remember { Paint() }
    val sourceBlendPaint = remember { Paint() }
    val drawCache = remember(motion) { LiquidMenuDrawCache() }
    val luminanceModifier = remember(source, context.luminanceState, motion, screenOrigin, sourceHasGlassBackground) {
        val luminance = context.luminanceState
        if (luminance != null) Modifier.sampleBackdropLuminance(
            backdrop = source, luminanceState = luminance,
            sampleBounds = {
                val frame = motion.frame
                val outgoing = frame.sourceLobe?.takeIf { sourceHasGlassBackground }
                val bounds = outgoing?.let {
                    Rect(minOf(frame.bounds.left, it.left), minOf(frame.bounds.top, it.top),
                        maxOf(frame.bounds.right, it.right), maxOf(frame.bounds.bottom, it.bottom))
                } ?: frame.bounds
                bounds.translate(-screenOrigin)
            },
        ) else Modifier
    }
    val menuLayerBlock: GraphicsLayerScope.() -> Unit = {
        this.transformOrigin = transformOrigin
        val scale = menuScale()
        if (panelTransform == null) {
            applyGlassDragScale(highlight.pressProgress, highlight.offset)
        } else {
            panelTransform()
        }
        translationX = scale * translationX +
            (1f - scale) * (menuScaleOrigin.pivotFractionX - this.transformOrigin.pivotFractionX) * size.width
        translationY = scale * translationY +
            (1f - scale) * (menuScaleOrigin.pivotFractionY - this.transformOrigin.pivotFractionY) * size.height
        scaleX *= scale
        scaleY *= scale
    }
    fun DrawScope.drawSourceForeground(frame: LiquidMenuMorphFrame) {
        val retainedPortal = sourcePortal ?: return
        if (frame.sourceOpacity <= 0f) return
        val target = frame.sourceLobe?.translate(-screenOrigin) ?: return
        val crop = retainedPortal.currentSourceBounds
        if (crop.width <= 0.5f || crop.height <= 0.5f) return
        if (drawCache.recordedSource !== retainedPortal || drawCache.recordedSourceBounds != crop) {
            sourceContents.clip = true
            sourceContents.record(IntSize(ceil(crop.width).toInt(), ceil(crop.height).toInt())) {
                withTransform({ translate(-crop.left, -crop.top) }) { drawLayer(retainedPortal.layer) }
            }
            drawCache.recordedSource = retainedPortal
            drawCache.recordedSourceBounds = crop
        }
        sourceContents.renderEffect = if (frame.sourceBlur > 0.01f) {
            createAnimatedBlurComposeRenderEffect(
                frame.sourceBlur,
                Shader.TileMode.CLAMP,
                androidx.compose.ui.geometry.Size(sourceContents.size.width.toFloat(), sourceContents.size.height.toFloat()),
            )
        } else null
        sourceContents.alpha = frame.sourceOpacity
        withTransform({
            translate(target.center.x, target.center.y)
            scale(target.width / crop.width * frame.sourceZoom, target.height / crop.height * frame.sourceZoom, Offset.Zero)
            translate(-crop.width / 2f, -crop.height / 2f)
        }) {
            drawLayer(sourceContents)
        }
    }
    fun DrawScope.drawRenderedSource(source: MenuSourceSurface, frame: LiquidMenuMorphFrame, target: Rect) {
        val crop = source.bounds
        withTransform({
            translate(target.left, target.top)
            scale(target.width / crop.width, target.height / crop.height, Offset.Zero)
            translate(-crop.left, -crop.top)
        }) { drawLayer(source.layer) }
        if (!source.includesForeground) drawSourceForeground(frame)
    }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // A fixed capture band avoids changing the sampled background as the contour moves.
    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates = it }
            .then(luminanceModifier)
            .drawWithContent {
                if (!motion.initialized) return@drawWithContent
                val frame = motion.frame
                val blend = motion.renderedSourceBlend
                val retained = if (blend > 0f) sourcePortal?.renderedSource?.invoke() else null
                val target = frame.sourceLobe?.translate(-screenOrigin)
                if (retained == null || target == null || target.isEmpty) {
                    drawContent()
                } else if (blend >= 1f) {
                    drawRenderedSource(retained, frame, target)
                } else {
                    val menu = frame.bounds.translate(-screenOrigin)
                    val band = Rect(minOf(target.left, menu.left), minOf(target.top, menu.top),
                        maxOf(target.right, menu.right), maxOf(target.bottom, menu.bottom)).inflate(56.dp.toPx())
                    val canvas = drawContext.canvas
                    fun drawPart(alpha: Float, mode: BlendMode, draw: () -> Unit) {
                        sourceBlendPaint.alpha = alpha
                        sourceBlendPaint.blendMode = mode
                        canvas.saveLayer(band, sourceBlendPaint)
                        try { draw() } finally { canvas.restore() }
                    }
                    // Mix the two premultiplied surfaces inside the contour's capture band.
                    // The popup stays visible and the exact source owns the entire last frame.
                    canvas.saveLayer(band, sourceGroupPaint)
                    try {
                        drawPart(1f - blend, BlendMode.SrcOver) { drawContent() }
                        drawPart(blend, BlendMode.Plus) { drawRenderedSource(retained, frame, target) }
                    } finally {
                        canvas.restore()
                    }
                }
            }
            .graphicsLayer(menuLayerBlock)
            .then(if (panelTransform == null) highlight.gestureModifier else Modifier)
            .then(if (exportChildBackdrop) Modifier.layerBackdrop(childBackdrop).trackBackdropPosition(childBackdrop) else Modifier)
            .drawWithContent {
                if (!motion.initialized) return@drawWithContent
                val host = coordinates ?: return@drawWithContent
                val frame = motion.frame
                // The handoff frame uses the button's lens. Fade the extra menu
                // displacement as the glass leaves or returns to the source.
                val transitionOptics = if (sourceHasGlassBackground) {
                    (frame.contentProgress / .1f).coerceIn(0f, 1f)
                } else 1f
                val lensHeight = frame.lensHeight * transitionOptics
                val lensAmount = frame.lensAmount * transitionOptics
                val portalBlur = frame.portalBlur * transitionOptics
                val atSource = sourceHasGlassBackground && frame.contentProgress == 0f &&
                    frame.sourceOpacity == 1f && frame.lensProgress == 0f && frame.portalBlur == 0f
                if (atSource && !drawCache.atSource) renderer.invalidateRecording()
                drawCache.atSource = atSource
                val sourceExtent = motion.sourceBounds.size.minDimension
                val knownSourceMaterial = sourceNativeMaterial ?: standardSourceMaterial?.takeIf { sourceExtent > 0f }
                    ?.forSize(sourceExtent / density)
                val clampedBlurScale = blurScale.coerceIn(0.2f, 2f)
                val targetFrost = NavigationGlassMaterial.RegularMedium.frostRadius * clampedBlurScale
                val sourceFrost = (sourceFrostRadius ?: sourceMaterial?.frostRadius ?: 5.dp) * clampedBlurScale
                val hasMenuRefraction = !sourceHasGlassBackground || lensHeight > 0.01f
                renderer.updateBlurRadius(
                    if (sourceHasGlassBackground) {
                        sourceFrost + (targetFrost - sourceFrost) * frame.contentProgress
                    } else targetFrost,
                )
                val incoming = frame.bounds.translate(-screenOrigin)
                if (incoming.isEmpty) return@drawWithContent
                // Only an actual glass source contributes a second material lobe.
                // Plain controls still return their pixels through the source portal below.
                val rawOutgoing = frame.sourceLobe?.takeIf { sourceHasGlassBackground }?.translate(-screenOrigin)
                val outgoing = rawOutgoing?.takeUnless {
                    isOutgoingBuried(it, incoming, frame.radiusX, frame.radiusY, frame.smoothing)
                }
                val minRadius = minOf(frame.radiusX, frame.radiusY)
                // Skip the dense Gaussian field grid when there is no secondary glass lobe, or
                // once a glass source orb is buried deep inside the menu and corner blur is subpixel.
                val effectiveSmoothing = when {
                    rawOutgoing == null -> 0f
                    outgoing == null && frame.smoothing * frame.smoothing <= minRadius -> 0f
                    else -> frame.smoothing
                }
                val worldContour = LiquidMenuContour(
                    incoming, Offset(frame.radiusX, frame.radiusY), outgoing,
                    Offset(frame.sourceRadiusX, frame.sourceRadiusY), effectiveSmoothing,
                )
                val bounds = worldContour.exteriorBounds()
                val shape = LiquidMenuContour(
                    incoming.translate(-bounds.topLeft), Offset(frame.radiusX, frame.radiusY),
                    outgoing?.translate(-bounds.topLeft), Offset(frame.sourceRadiusX, frame.sourceRadiusY), effectiveSmoothing,
                    contourWorkspace,
                )
                val path = contourPath.apply {
                    rewind()
                    addPath(shape.path(bounds.size))
                    translate(bounds.topLeft)
                }
                if (isRuntimeShaderSupported()) fieldTexture.update(shape.sampledField(), bounds.topLeft)
                // Evaluate the live block rather than the layer's possibly previous-frame
                // coordinate matrix. The measured screen origin belongs to the stable host.
                samplingLayer.reset(this, size)
                menuLayerBlock(samplingLayer)
                val sampleScale = Offset(samplingLayer.scaleX, samplingLayer.scaleY)
                val rootScreenOrigin = host.findRootCoordinates().localToScreen(Offset.Zero)
                val stableOrigin = screenOrigin - rootScreenOrigin
                val origin = stableOrigin + Offset(
                    size.width * samplingLayer.transformOrigin.pivotFractionX * (1f - sampleScale.x) + samplingLayer.translationX,
                    size.height * samplingLayer.transformOrigin.pivotFractionY * (1f - sampleScale.y) + samplingLayer.translationY,
                )
                val visualBounds = Rect(
                    origin.x + bounds.left * sampleScale.x, origin.y + bounds.top * sampleScale.y,
                    origin.x + bounds.right * sampleScale.x, origin.y + bounds.bottom * sampleScale.y,
                )
                // The native lens reaches 75 pt; dispersion can sample twice its
                // displacement. Reserve the complete optical range before the first frame.
                val sampleGuard = 56.dp.toPx()
                val opticalGuard = 2f * kotlin.math.abs(lensAmount) * maxOf(1f, sampleScale.x, sampleScale.y) + 50.dp.toPx()
                val required = visualBounds.inflate(opticalGuard)
                val previousCapture = drawCache.viewport
                val captureBounds = if (previousCapture == null) Rect(
                    minOf(origin.x, visualBounds.left) - sampleGuard,
                    minOf(origin.y, visualBounds.top) - sampleGuard,
                    maxOf(origin.x + size.width * sampleScale.x, visualBounds.right) + sampleGuard,
                    maxOf(origin.y + size.height * sampleScale.y, visualBounds.bottom) + sampleGuard,
                ) else if (required.left < previousCapture.left || required.top < previousCapture.top ||
                    required.right > previousCapture.right || required.bottom > previousCapture.bottom
                ) Rect(
                    minOf(required.left, previousCapture.left), minOf(required.top, previousCapture.top),
                    maxOf(required.right, previousCapture.right), maxOf(required.bottom, previousCapture.bottom),
                ) else previousCapture
                drawCache.viewport = captureBounds
                val sourceGeometry = knownSourceMaterial?.let {
                    navigationGlassGeometryProfile(it.minimumDimension.takeIf(Float::isFinite) ?: (sourceExtent / density), sourceMaterial)
                }
                val capture = if (appearance.usesBackdrop && sourceGeometry?.captureScale == 0.5f) {
                    val frost = sourceFrost.toPx() * sourceGeometry.captureScale
                    val clear = sourceMaterial == NavigationGlassMaterial.Clear
                    val maximumLod = nativeNavigationGlassLod(if (clear) frost else frost * (8f / 5f))
                    val outer = if (clear || !appearance.usesRefraction) 0f else
                        sourceGeometry.outerAmount * density * sourceGeometry.captureScale
                    alignNavigationGlassCapture(captureBounds, motion.sourceBounds.topLeft - rootScreenOrigin,
                        navigationGlassMipSupport(maximumLod) + outer, sourceGeometry.captureScale, maximumLod)
                } else captureBounds
                if (sourceHasGlassBackground && knownSourceMaterial == null && frame.contentProgress < 1f && outgoing != null) {
                    val sourceShape = LiquidMenuContour(Rect(Offset.Zero, outgoing.size),
                        Offset(frame.sourceRadiusX, frame.sourceRadiusY), null, Offset.Zero, 0f)
                    sourceShadow.draw(this, sourceShape, outgoing, alpha = 1f - frame.contentProgress, field = null, cutout = path)
                }
                fun DrawScope.drawMaterial(
                    outputAlpha: Float = 1f,
                    directDropShadowAlpha: Float? = null,
                ) {
                    val glowPosition = highlight.highlightPosition(size)
                    val retainedMaterialEffect = if (knownSourceMaterial == null && Build.VERSION.SDK_INT < 36 && sourceHasGlassBackground &&
                        sourceMaterialEffect != null && appearance.usesBackdrop && isRuntimeShaderSupported()) {
                        val sourceEffect = sourceMaterialEffect(1f - frame.contentProgress)
                        val targetEffect = renderer.materialEffect(context.isDark, frame.contentProgress)
                        RenderEffect.createChainEffect(targetEffect, sourceEffect)
                    } else null
                    renderer.draw(
                        scope = this,
                        coordinates = host,
                        viewport = capture,
                        origin = origin,
                        bounds = bounds,
                        radius = minOf(frame.radiusX, frame.radiusY),
                        cornerRadii = Offset(frame.radiusX, frame.radiusY),
                        lensBounds = incoming,
                        secondaryLensBounds = outgoing,
                        secondaryLensRadii = Offset(frame.sourceRadiusX, frame.sourceRadiusY),
                        lensSmoothing = effectiveSmoothing,
                        menuField = fieldTexture,
                        shape = shape,
                        outlinePath = path,
                        tint = colors.container,
                        highlightAlpha = 1f,
                        refractionHeight = if (hasMenuRefraction) lensHeight.toDp() else Dp.Unspecified,
                        refractionAmount = if (hasMenuRefraction) (-lensAmount).toDp() else Dp.Unspecified,
                        additionalOptics = true,
                        navigationMaterial = true,
                        shadowLiftProgress = if (sourceHasGlassBackground && !sourceUsesShadowLift) frame.contentProgress else 1f,
                        innerShadowProgress = if (sourceHasGlassBackground && !sourceUsesInnerShadows) frame.contentProgress else 1f,
                        sourceFilterMaterial = sourceMaterial,
                        sourceFilterProgress = frame.contentProgress.takeIf { sourceHasGlassBackground },
                        sourceNativeMaterial = knownSourceMaterial.takeIf { sourceHasGlassBackground },
                        pressHighlight = GlassPressHighlight(
                            highlight.pressProgress,
                            Offset((glowPosition.x - incoming.left) / incoming.width,
                                (glowPosition.y - incoming.top) / incoming.height),
                            highlight.glowProgress, highlight.dissipationProgress,
                        ),
                        pressHighlightBounds = incoming,
                        pressTint = highlight.materialTint,
                        pressClear = highlight.materialClear,
                        pressIsDark = context.isDark,
                        dropShadowAlpha = directDropShadowAlpha ?: if (sourceHasGlassBackground) frame.contentProgress
                            else if (frame.contentProgress < 1f) 0f else 1f,
                        materialEffect = retainedMaterialEffect,
                        materialPaint = if (retainedMaterialEffect != null) null else if (sourceHasGlassBackground) {
                            {
                                // Weight each original fill on the same sampled backing so
                                // non-SrcOver blend modes retain their native destination.
                                val sourceAlpha = 1f - frame.contentProgress
                                if (sourceAlpha > 0f) {
                                    if (sourceMaterialPaint != null) sourceMaterialPaint(sourceAlpha)
                                    else if (appearance.usesBackdrop) {
                                        renderer.paintMaterial(this, context.isDark, sourceMaterial, sourceAlpha)
                                    } else {
                                        drawRect(
                                            colors.container.copy(alpha = if (appearance.reduceTransparency) 1f
                                            else colors.container.alpha * 1.25f),
                                            alpha = sourceAlpha,
                                        )
                                    }
                                }
                                if (frame.contentProgress > 0f) {
                                    if (appearance.usesBackdrop) {
                                        renderer.paintMaterial(this, context.isDark, NavigationGlassMaterial.RegularMedium, frame.contentProgress)
                                    } else {
                                        drawRect(
                                            colors.container.copy(alpha = if (appearance.reduceTransparency) 1f
                                            else (colors.container.alpha * 1.25f).coerceIn(0f, 1f)),
                                            alpha = frame.contentProgress,
                                        )
                                    }
                                }
                            }
                        } else null,
                        isDark = context.isDark,
                        sampleScale = sampleScale,
                        outputAlpha = outputAlpha,
                        anchorBackdrop = anchorBackdrop,
                    )
                }
                if (!sourceHasGlassBackground && frame.contentProgress < 1f &&
                    highlight.glowProgress <= 0f &&
                    renderer.canCompleteDirectlyWithAlpha(
                        context.isDark, drawContext.canvas.nativeCanvas.isHardwareAccelerated,
                    )
                ) {
                    // Apply fade opacity directly inside the completion shader targeting the popup
                    // window so RenderThread never compiles the menu pipeline twice across alpha=1.
                    drawMaterial(outputAlpha = frame.contentProgress, directDropShadowAlpha = frame.contentProgress)
                } else if (!sourceHasGlassBackground && frame.contentProgress < 1f) {
                    // Fade the plain menu as one material group; opaque completion owns
                    // its final shadow without retaining an extra full-opacity layer.
                    renderer.drawDropShadow(this, shape, bounds, frame.contentProgress, cutout = path)
                    val preset = NavigationGlassMaterial.RegularMedium
                    val shadowPadding = ceil(preset.shadowRadius.toPx() * 1.5f) + 1.dp.toPx()
                    val shadowOffset = preset.shadowOffsetY.toPx()
                    val required = Rect(
                        bounds.left - shadowPadding,
                        bounds.top - shadowPadding + minOf(shadowOffset, 0f),
                        bounds.right + shadowPadding,
                        bounds.bottom + shadowPadding + maxOf(shadowOffset, 0f),
                    )
                    val previous = drawCache.materialCapture
                    val materialCapture = if (previous == null) required else Rect(
                        minOf(previous.left, required.left), minOf(previous.top, required.top),
                        maxOf(previous.right, required.right), maxOf(previous.bottom, required.bottom),
                    )
                    drawCache.materialCapture = materialCapture
                    val surfaceSize = size
                    materialOpacity.clip = true
                    materialOpacity.alpha = frame.contentProgress
                    materialOpacity.record(
                        density = localDensity,
                        layoutDirection = layoutDirection,
                        size = IntSize(ceil(materialCapture.width).toInt(), ceil(materialCapture.height).toInt()),
                    ) {
                        val previousSize = drawContext.size
                        drawContext.size = surfaceSize
                        try {
                            withTransform({ translate(-materialCapture.left, -materialCapture.top) }) {
                                drawMaterial()
                            }
                        } finally {
                            drawContext.size = previousSize
                        }
                    }
                    withTransform({ translate(materialCapture.left, materialCapture.top) }) {
                        drawLayer(materialOpacity)
                    }
                } else {
                    drawMaterial()
                }
                // Clip in physical surface space. Scaling a clipped full-size menu would
                // squeeze its corners and make the initial capsule rectangular.
                clipPath(path) {
                    if (surfaceTintOverlay != null && surfaceTintOverlay.alpha > 0.005f) {
                        val tintAlpha = if (sourceHasGlassBackground) 1f else frame.contentProgress
                        if (tintAlpha > 0.005f) {
                            drawRect(
                                color = surfaceTintOverlay,
                                topLeft = bounds.topLeft,
                                size = bounds.size,
                                alpha = tintAlpha,
                            )
                        }
                    }
                    if (!isRuntimeShaderSupported() || portal == null ||
                        (lensHeight <= 0.01f && portalBlur <= 0.01f)) {
                        this@drawWithContent.drawContent()
                    } else {
                        // AnimationKit filters the shared portal container: Gaussian first,
                        // then the same SDF displacement map used by the glass surface.
                        // The portal has one native displacement sample (75 pt max),
                        // plus the four-sigma support of its 4 pt global blur.
                        val initialGuard = 48.dp.toPx()
                        val initial = Rect(
                            minOf(0f, bounds.left) - initialGuard, minOf(0f, bounds.top) - initialGuard,
                            maxOf(size.width, bounds.right) + initialGuard, maxOf(size.height, bounds.bottom) + initialGuard,
                        )
                        val guard = kotlin.math.abs(lensAmount) + 4f * portalBlur + 1f
                        val needed = Rect(
                            minOf(0f, bounds.left) - guard, minOf(0f, bounds.top) - guard,
                            maxOf(size.width, bounds.right) + guard, maxOf(size.height, bounds.bottom) + guard,
                        )
                        val old = drawCache.foregroundCapture
                        val capture = if (old == null) initial else Rect(
                            minOf(old.left, needed.left), minOf(old.top, needed.top),
                            maxOf(old.right, needed.right), maxOf(old.bottom, needed.bottom),
                        )
                        drawCache.foregroundCapture = capture
                        // Bound RuntimeShader RenderEffects (portal blur + warp) to the padded
                        // capture rectangle so Skia never allocates full-window intermediates.
                        foreground.clip = true
                        foreground.record(IntSize(ceil(capture.width).toInt(), ceil(capture.height).toInt())) {
                            withTransform({ translate(-capture.left, -capture.top) }) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        portal.setFloatUniform("contentOrigin", capture.left, capture.top)
                        portal.setFloatUniform("drawingBounds", bounds.left - 1f, bounds.top - 1f, bounds.right + 1f, bounds.bottom + 1f)
                        portal.setFloatUniform("center", incoming.center.x, incoming.center.y)
                        portal.setFloatUniform("halfSize", incoming.width / 2f, incoming.height / 2f)
                        portal.setFloatUniform("cornerRadii", frame.radiusX, frame.radiusY)
                        portal.setFloatUniform("secondaryEnabled", if (outgoing != null) 1f else 0f)
                        val second = outgoing ?: incoming
                        portal.setFloatUniform("secondaryCenter", second.center.x, second.center.y)
                        portal.setFloatUniform("secondaryHalfSize", second.width / 2f, second.height / 2f)
                        portal.setFloatUniform("secondaryRadii", frame.sourceRadiusX, frame.sourceRadiusY)
                        portal.setFloatUniform("smoothing", effectiveSmoothing)
                        portal.setFloatUniform("height", lensHeight)
                        portal.setFloatUniform("amount", lensAmount)
                        bindLiquidMenuField(portal, fieldTexture)
                        val warp = RenderEffect.createRuntimeShaderEffect(portal, "content")
                        foreground.renderEffect = (if (portalBlur > 0.01f) {
                            val portalBlurEffect = createAnimatedBlurRenderEffect(portalBlur, Shader.TileMode.DECAL)
                            if (portalBlurEffect != null) RenderEffect.createChainEffect(warp, portalBlurEffect) else warp
                        } else warp).asComposeRenderEffect()
                        withTransform({ translate(capture.left, capture.top) }) { drawLayer(foreground) }
                    }
                    val dim = recedeDimAlpha().coerceIn(0f, 1f)
                    if (dim > 0.001f) {
                        drawRect(
                            color = Color.Black.copy(alpha = dim),
                            topLeft = bounds.topLeft,
                            size = bounds.size,
                        )
                    }
                }
                if (!sourceHasGlassBackground) drawSourceForeground(frame)
            }
            // Draw the press light with the moving surface. Plain source pixels
            // return outside its contour without acquiring a glass background.
            .then(highlight.modifier),
        propagateMinConstraints = true,
    ) {
        if (sourceHasGlassBackground && sourcePortal != null) {
            Box(Modifier.matchParentSize().drawWithContent {
                if (!motion.initialized) return@drawWithContent
                drawSourceForeground(motion.frame)
            })
        }
        Column(
            Modifier.graphicsLayer {
                if (!motion.initialized) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val frame = motion.frame
                val bounds = frame.bounds.translate(-screenOrigin)
                this.transformOrigin = TransformOrigin(0f, 0f)
                scaleX = bounds.width / size.width.coerceAtLeast(1f) * frame.contentZoom
                scaleY = bounds.height / size.height.coerceAtLeast(1f) * frame.contentZoom
                translationX = bounds.left + bounds.width * 0.5f * (1f - frame.contentZoom)
                translationY = bounds.top + bounds.height * 0.5f * (1f - frame.contentZoom)
                alpha = frame.contentProgress
                val blur = frame.contentBlur
                clip = blur > 0.01f
                renderEffect = if (blur > 0.01f) {
                    createAnimatedBlurComposeRenderEffect(blur, Shader.TileMode.CLAMP, size)
                } else null
            }.padding(contentPadding).then(contentModifier),
        ) {
            ProvideGlassMaterialContext(context) { content(childBackdrop) }
        }
    }
}

/** Returns true when [outgoing] lies far enough inside [incoming] that union blending cannot reach it. */
private fun isOutgoingBuried(
    outgoing: Rect,
    incoming: Rect,
    radiusX: Float,
    radiusY: Float,
    smoothing: Float,
): Boolean {
    if (outgoing.isEmpty || incoming.isEmpty) return false
    val field = RoundedMenuField(incoming, Offset(radiusX, radiusY))
    val centerDistance = field.distance(outgoing.center.x, outgoing.center.y)
    val halfDiagonal = kotlin.math.hypot(outgoing.width * 0.5f, outgoing.height * 0.5f)
    val safetyMargin = halfDiagonal * field.cornerAspect + maxOf(smoothing * 4f, 4f)
    return centerDistance <= -safetyMargin
}

/** Draw-local recordings must not invalidate composition when their capture bands grow. */
private class LiquidMenuDrawCache {
    var atSource = false
    var recordedSource: ToolbarMenuPortal? = null
    var recordedSourceBounds: Rect? = null
    var foregroundCapture: Rect? = null
    var viewport: Rect? = null
    var materialCapture: Rect? = null
}

/** Signed FP16 data avoids color conversion, premultiplication and RGBA8 distance quantization. */
class LiquidMenuFieldTexture {
    private var current: BitmapShader? = null
    private var generation = Long.MIN_VALUE
    private var sampled: LiquidMenuGaussianField? = null
    private var upload: ByteBuffer? = null
    var origin = Offset.Zero
        private set
    val step: Float get() = sampled?.step ?: 1f
    val width: Int get() = sampled?.width ?: 1
    val height: Int get() = sampled?.height ?: 1
    val input: BitmapShader? get() = if (sampled != null) current else null

    // RGBA_F16 storage requires the raw half-float bits, rather than numeric conversion.
    @android.annotation.SuppressLint("HalfFloat")
    fun update(value: LiquidMenuGaussianField?, offset: Offset) {
        val previous = sampled
        sampled = value
        if (value == null) {
            // Runtime shaders bind the empty field below. Their older native display
            // lists keep their own bitmap references until rendering has finished.
            current = null
            upload = null
            generation = Long.MIN_VALUE
            return
        }
        origin = value.origin + offset
        if (previous === value && generation == value.generation) return
        generation = value.generation
        // RenderEffect snapshots retain their child shader's pixels by reference. A field
        // nested in RuntimeShader is not covered by HWUI's direct BitmapShader pinning.
        // Publish each generation once, then leave it untouched until its last native
        // display-list reference is released. A frame-counted ring cannot bound RT latency.
        val bitmap = Bitmap.createBitmap(value.width, value.height, Bitmap.Config.RGBA_F16,
            false, ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB)).apply { setPremultiplied(false) }
        // copyPixelsFromBuffer copies synchronously; upload storage is not GPU-owned.
        if ((upload?.capacity() ?: 0) < bitmap.byteCount) {
            val capacity = maxOf(bitmap.byteCount.toLong(),
                (upload?.capacity() ?: 0).toLong() * 3 / 2, 4096L)
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            upload = null
            upload = ByteBuffer.allocateDirect(capacity).order(ByteOrder.nativeOrder())
        }
        val bytes = requireNotNull(upload)
        bytes.clear()
        val stride = bitmap.rowBytes
        if (!LiquidMenuNativeField.pack(value.rgba, value.width, value.height, stride, bytes)) {
            repeat(value.height) { row ->
                bytes.position(row * stride)
                val start = row * value.width * 4
                for (i in start until start + value.width * 4) bytes.putShort(Half.toHalf(value.rgba[i]))
            }
        }
        bytes.rewind()
        bitmap.copyPixelsFromBuffer(bytes)
        current = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            if (isRuntimeShaderSupported()) setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }
    }
}

private val EmptyLiquidMenuField by lazy {
    BitmapShader(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun bindLiquidMenuField(
    shader: RuntimeShader,
    field: LiquidMenuFieldTexture?,
    coordinateScale: Offset = Offset(1f, 1f),
    coordinateOffset: Offset = Offset.Zero,
) {
    val input = field?.input
    shader.setInputBuffer("smoothedField", input ?: EmptyLiquidMenuField)
    shader.setFloatUniform("smoothedFieldEnabled", if (input != null) 1f else 0f)
    val step = field?.step ?: 1f
    val origin = field?.origin ?: Offset.Zero
    shader.setFloatUniform("fieldCoordinateScale", 1f / (coordinateScale.x * step), 1f / (coordinateScale.y * step))
    shader.setFloatUniform("fieldCoordinateOffset",
        (-coordinateOffset.x / coordinateScale.x - origin.x) / step + 0.5f,
        (-coordinateOffset.y / coordinateScale.y - origin.y) / step + 0.5f,
    )
    val distanceScale = minOf(coordinateScale.x, coordinateScale.y)
    shader.setFloatUniform("fieldDistanceScale", distanceScale)
    shader.setFloatUniform("fieldGradientScale", distanceScale / coordinateScale.x, distanceScale / coordinateScale.y)
    shader.setFloatUniform("fieldExtent", field?.width?.toFloat() ?: 1f, field?.height?.toFloat() ?: 1f)
}

// QuartzCore sdf_glass_displacement followed by displacement_map_lpf.
const val LiquidMenuPortalShader = """
uniform shader content;
uniform float2 contentOrigin;
uniform float4 drawingBounds;
uniform float2 center;
uniform float2 halfSize;
uniform float2 cornerRadii;
uniform float secondaryEnabled;
uniform float2 secondaryCenter;
uniform float2 secondaryHalfSize;
uniform float2 secondaryRadii;
uniform float smoothing;
uniform float height;
uniform float amount;
$LiquidMorphFieldShader
half4 main(float2 coord) {
    float2 point = coord + contentOrigin;
    if (point.x < drawingBounds.x || point.y < drawingBounds.y ||
        point.x > drawingBounds.z || point.y > drawingBounds.w) return half4(0.0);
    float3 field = liquidFieldGradient(point);
    float inside = -field.x;
    float aa = max(abs(field.y) + abs(field.z), 0.0001);
    float coverage = inside < -5.0 ? 0.0 : clamp(inside / aa + 0.5, 0.0, 1.0);
    if (coverage < 0.0039215686) return half4(0.0);
    float t = clamp(inside / max(height, 0.0001), 0.0, 1.0);
    float profile = sqrt(max(1.0 - (1.0 - t) * (1.0 - t), 0.0));
    float innerAA = clamp((height - inside) / aa + 0.5, 0.0, 1.0);
    return content.eval(coord + amount * field.yz * (1.0 - profile) * innerAA) * half(coverage);
}
"""
