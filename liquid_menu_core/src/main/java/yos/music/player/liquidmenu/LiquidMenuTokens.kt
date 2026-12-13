/*
 * Adapted from Glasmio (https://github.com/NEORUAA/Glasmio), Apache-2.0 License.
 */
package yos.music.player.liquidmenu

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
fun supportsLiquidGlassShaders(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

const val DefaultGlassDiffusion: Float = 0.5f

fun normalizeGlassDiffusion(value: Float): Float =
    value.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: DefaultGlassDiffusion

@Immutable
data class GlassAppearance(
    val liquidGlassEnabled: Boolean = true,
    val reduceTransparency: Boolean = false,
    val adaptiveColorScheme: Boolean = false,
    val glassDiffusion: Float = DefaultGlassDiffusion,
) {
    val usesRefraction: Boolean
        get() = liquidGlassEnabled && !reduceTransparency && supportsLiquidGlassShaders()

    val usesBackdrop: Boolean
        get() = !reduceTransparency

    val resolvedGlassDiffusion: Float
        get() = normalizeGlassDiffusion(glassDiffusion)
}

val LocalGlassAppearance = staticCompositionLocalOf { GlassAppearance() }

@Immutable
data class GlassColors(
    val isDark: Boolean,
    val accent: Color,
    val content: Color,
    val secondaryContent: Color,
    val container: Color,
    val prominentContainer: Color,
    val subtleStroke: Color,
    val groupedBackground: Color,
    val elevatedBackground: Color,
    val separator: Color,
    val tertiaryContent: Color,
    val destructive: Color,
)

fun defaultGlassColors(
    isDark: Boolean,
    accent: Color = if (isDark) Color(0xFF0091FF) else Color(0xFF0088FF),
): GlassColors = if (isDark) {
    GlassColors(
        isDark = true,
        accent = accent,
        content = Color.White,
        secondaryContent = Color.White.copy(alpha = 0.65f),
        container = Color(0xFF1C1C1E),
        prominentContainer = accent.copy(alpha = 0.85f),
        subtleStroke = Color.White.copy(alpha = 0.22f),
        groupedBackground = Color.Black,
        elevatedBackground = Color(0xFF1C1C1E),
        separator = Color(0xFF38383A),
        tertiaryContent = Color(0x4DEBEBF5),
        destructive = Color(0xFFFF453A),
    )
} else {
    GlassColors(
        isDark = false,
        accent = accent,
        content = Color.Black,
        secondaryContent = Color.Black.copy(alpha = 0.62f),
        container = Color.White,
        prominentContainer = accent.copy(alpha = 0.82f),
        subtleStroke = Color.White.copy(alpha = 0.55f),
        groupedBackground = Color(0xFFF2F2F7),
        elevatedBackground = Color.White,
        separator = Color(0xFFE6E6E6),
        tertiaryContent = Color(0x4D3C3C43),
        destructive = Color(0xFFFF383C),
    )
}

val LocalGlassColors = compositionLocalOf { defaultGlassColors(isDark = false) }
val LocalGlassContentColor = compositionLocalOf { Color.Black }
val LocalGlassAdaptiveLuminanceRange = compositionLocalOf<ClosedFloatingPointRange<Float>?> { null }

/** The original foreground stays GPU-resident while the menu deforms its source envelope. */
data class ToolbarMenuPortal(
    val layer: GraphicsLayer,
    val sourceBounds: Rect,
    private val sourceBoundsProvider: (() -> Rect)? = null,
) {
    internal var renderedSource: (() -> MenuSourceSurface?)? = null

    val currentSourceBounds: Rect
        get() = sourceBoundsProvider?.invoke()?.takeUnless { it.isEmpty } ?: sourceBounds
}

internal data class MenuSourceSurface(
    val layer: GraphicsLayer,
    val bounds: Rect,
    val includesForeground: Boolean,
)

data class GlassPressHighlight(
    val progress: Float = 0f,
    val position: Offset = Offset(0.5f, 0.5f),
    val glowProgress: Float = progress,
    val dissipationProgress: Float = 0f,
)

const val GlassBoxShadowAlpha = 0.3f
const val LightNavigationContainerAlphaScale = 0.5f

internal fun adaptiveGlassContentColors(
    colors: GlassColors,
    materialDark: Boolean,
    enabled: Boolean,
    darkFraction: Float = if (materialDark) 1f else 0f,
): GlassColors {
    if (!enabled) return colors
    val environment = defaultGlassColors(colors.isDark, colors.accent)
    val opposite = defaultGlassColors(!colors.isDark, colors.accent)
    val light = defaultGlassColors(false, colors.accent)
    val dark = defaultGlassColors(true, colors.accent)
    val fraction = (darkFraction.takeIf { it.isFinite() } ?: if (materialDark) 1f else 0f).coerceIn(0f, 1f)
    val resolved = when (fraction) {
        0f -> light
        1f -> dark
        else -> light.copy(
            content = lerpColor(light.content, dark.content, fraction),
            secondaryContent = lerpColor(light.secondaryContent, dark.secondaryContent, fraction),
            tertiaryContent = lerpColor(light.tertiaryContent, dark.tertiaryContent, fraction),
        )
    }
    return colors.copy(
        content = if (colors.content == environment.content || colors.content == opposite.content)
            resolved.content else colors.content,
        secondaryContent = if (colors.secondaryContent == environment.secondaryContent || colors.secondaryContent == opposite.secondaryContent)
            resolved.secondaryContent else colors.secondaryContent,
        tertiaryContent = if (colors.tertiaryContent == environment.tertiaryContent || colors.tertiaryContent == opposite.tertiaryContent)
            resolved.tertiaryContent else colors.tertiaryContent,
    )
}

fun GraphicsLayerScope.applyGlassDragScale(
    pressProgress: Float,
    offset: Offset,
    nativeButtonLift: Boolean = false,
    allowPressOvershoot: Boolean = false,
) {
    val progress = if (allowPressOvershoot) pressProgress else pressProgress.coerceIn(0f, 1f)
    val controlHeight = size.height.coerceAtLeast(1f)
    val lift = 4.dp.toPx() / controlHeight
    val scale = lerp(1f, 1f + lift, progress)
    val maxOffset = size.minDimension.coerceAtLeast(1f)
    translationX = maxOffset * tanh(0.05f * offset.x / maxOffset)
    translationY = maxOffset * tanh(0.05f * offset.y / maxOffset)
    val maxDragScale = 4.dp.toPx() / controlHeight
    val angle = atan2(offset.y, offset.x)
    scaleX = scale
    scaleY = scale
    scaleX += maxDragScale * abs(cos(angle) * offset.x / size.maxDimension.coerceAtLeast(1f)) *
        (size.width / controlHeight).fastCoerceAtMost(1f)
    scaleY += maxDragScale * abs(sin(angle) * offset.y / size.maxDimension.coerceAtLeast(1f)) *
        (controlHeight / size.width.coerceAtLeast(1f)).fastCoerceAtMost(1f)
}

/** Adapter used to evaluate a shared GraphicsLayerScope block outside a real graphics layer. */
class GraphicsLayerBlockScope : GraphicsLayerScope {
    private var densityValue: Density = Density(1f)

    override val density: Float get() = densityValue.density
    override val fontScale: Float get() = densityValue.fontScale

    override var scaleX: Float = 1f
    override var scaleY: Float = 1f
    override var alpha: Float = 1f
    override var translationX: Float = 0f
    override var translationY: Float = 0f
    override var shadowElevation: Float = 0f
    override var rotationX: Float = 0f
    override var rotationY: Float = 0f
    override var rotationZ: Float = 0f
    override var cameraDistance: Float = 8f
    override var transformOrigin: TransformOrigin = TransformOrigin.Center
    override var shape: Shape = RectangleShape
    override var clip: Boolean = false
    override var size: Size = Size.Zero

    fun reset(drawScope: Density, size: Size) {
        densityValue = drawScope
        this.size = size
        scaleX = 1f
        scaleY = 1f
        alpha = 1f
        translationX = 0f
        translationY = 0f
        shadowElevation = 0f
        rotationX = 0f
        rotationY = 0f
        rotationZ = 0f
        cameraDistance = 8f
        transformOrigin = TransformOrigin.Center
        shape = RectangleShape
        clip = false
    }
}

fun DrawScope.drawLightNavigationBackdrop(alpha: Float = 1f) {
    drawRect(Color(0xFFF8F8F8).copy(alpha = 0.25f), alpha = alpha, blendMode = BlendMode.Luminosity)
    drawRect(Color(0xFF444444).copy(alpha = 0.15f), alpha = alpha, blendMode = BlendMode.Plus)
}

fun DrawScope.drawNavigationGlassMaterial(
    containerColor: Color,
    isDark: Boolean,
    containerAlphaMultiplier: Float = 1.25f,
    material: NavigationGlassMaterial? = null,
    materialTint: Color? = null,
    alpha: Float = 1f,
) {
    val opacity = alpha.coerceIn(0f, 1f)
    if (opacity <= 0f) return
    if (material != null) {
        material.fills(isDark).forEach { fill ->
            drawRect(fill.color, alpha = opacity, blendMode = fill.blendMode)
        }
        materialTint?.let { tint ->
            drawRect(tint.copy(alpha = (tint.alpha * containerAlphaMultiplier).coerceIn(0f, 1f)), alpha = opacity)
        }
        return
    }
    if (isDark) {
        drawRect(Color(0xFF999999).copy(alpha = 0.17f), alpha = opacity, blendMode = BlendMode.Luminosity)
    } else {
        drawLightNavigationBackdrop(opacity)
    }
    drawRect(
        containerColor.copy(
            alpha = containerColor.alpha * containerAlphaMultiplier.coerceAtLeast(0f) *
                if (isDark) 0.6f else LightNavigationContainerAlphaScale,
        ),
        alpha = opacity,
    )
}
