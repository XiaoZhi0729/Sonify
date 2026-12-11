package yos.music.player.ui.widgets.effects.progressiveblur

import androidx.compose.runtime.Immutable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class ProgressiveOrientationMode {
    HORIZONTAL,
    VERTICAL,
    TOP_LEFT_2D,
}

enum class ProgressiveBlurMode {
    TRUE_PROGRESSIVE,
    ALPHA_MASKED_IOS,
}

enum class ProgressiveCurveType {
    SOFTERSTEP,
    SMOOTHSTEP,
}

enum class DemoBackgroundMode {
    OFF,
    DRIFT,
    MESH,
}

@Immutable
data class ResolvedMirrorSplits(
    val splitX: Float,
    val splitY: Float,
    val originY: Float = 0f,
)

@Immutable
data class ResolvedVerticalBlurEdges(
    val bottomStart: Float,
    val bottomEnd: Float,
    val topStart: Float,
    val topEnd: Float,
)

/**
 * Configuration for the progressive-blur dynamic cover background.
 *
 * [coverSize] locks the crisp cover tile to a 1:1 square relative to the screen's layout axis,
 * and [ProgressiveBlurMath.resolveMirrorSplits] derives `(splitX, splitY)` automatically from the
 * viewport dimensions so the cover never stretches into a non-square rectangle.
 */
@Immutable
data class ProgressiveBlurConfig(
    val orientationMode: ProgressiveOrientationMode = ProgressiveOrientationMode.HORIZONTAL,
    val blurMode: ProgressiveBlurMode = ProgressiveBlurMode.TRUE_PROGRESSIVE,
    val curveType: ProgressiveCurveType = ProgressiveCurveType.SOFTERSTEP,
    val coverSize: Float = 1.0f,
    val blurStart: Float = 0.29f,
    val blurEnd: Float = 0.67f,
    val blurStartY: Float = 0.48f,
    val blurEndY: Float = 0.76f,
    val maxBlurLevel: Float = 6.20f,
    val ambientBlend: Float = 0.68f,
    val curvePower: Float = 0.79f,
    val scrimMaxAlpha: Float = 0.26f,
    val scrimPower: Float = 1.41f,
    val blurSaturation: Float = 1.15f,
    val showDebugGuides: Boolean = false,
) {
    /** Returns a copy with values clamped into valid shader ranges and `blurEnd >= blurStart + 0.02f`. */
    fun sanitized(): ProgressiveBlurConfig {
        val safeCoverSize = if (orientationMode == ProgressiveOrientationMode.TOP_LEFT_2D) {
            coverSize.coerceIn(0.35f, 0.95f)
        } else {
            coverSize.coerceIn(0.65f, 1.25f)
        }
        val safeStart = blurStart.coerceIn(0.0f, 0.90f)
        val safeEnd = blurEnd.coerceIn((safeStart + 0.02f).coerceAtMost(1.0f), 1.0f)

        val safeStartY = blurStartY.coerceIn(0.0f, 0.90f)
        val safeEndY = blurEndY.coerceIn((safeStartY + 0.02f).coerceAtMost(1.0f), 1.0f)

        return copy(
            coverSize = safeCoverSize,
            blurStart = safeStart,
            blurEnd = safeEnd,
            blurStartY = safeStartY,
            blurEndY = safeEndY,
            maxBlurLevel = maxBlurLevel.coerceIn(0.0f, 7.0f),
            ambientBlend = ambientBlend.coerceIn(0.0f, 0.85f),
            curvePower = curvePower.coerceIn(0.4f, 3.0f),
            scrimMaxAlpha = scrimMaxAlpha.coerceIn(0.0f, 0.85f),
            scrimPower = scrimPower.coerceIn(0.5f, 3.0f),
            blurSaturation = blurSaturation.coerceIn(0.7f, 1.6f),
        )
    }

    companion object {
        fun defaultTabletLandscape(): ProgressiveBlurConfig = ProgressiveBlurConfig(
            orientationMode = ProgressiveOrientationMode.TOP_LEFT_2D,
            blurMode = ProgressiveBlurMode.TRUE_PROGRESSIVE,
            curveType = ProgressiveCurveType.SOFTERSTEP,
            coverSize = 0.65f,
            blurStart = 0.35f,
            blurEnd = 0.56f,
            blurStartY = 0.38f,
            blurEndY = 0.80f,
            maxBlurLevel = 5.95f,
            ambientBlend = 0.85f,
            curvePower = 0.96f,
            scrimMaxAlpha = 0.22f,
            scrimPower = 2.84f,
            blurSaturation = 1.28f,
            showDebugGuides = false,
        )

        fun defaultTabletPortrait(): ProgressiveBlurConfig = ProgressiveBlurConfig(
            orientationMode = ProgressiveOrientationMode.VERTICAL,
            blurMode = ProgressiveBlurMode.TRUE_PROGRESSIVE,
            curveType = ProgressiveCurveType.SOFTERSTEP,
            coverSize = 1.00f,
            blurStart = 0.44f,
            blurEnd = 0.84f,
            blurStartY = 0.48f,
            blurEndY = 0.76f,
            maxBlurLevel = 6.20f,
            ambientBlend = 0.68f,
            curvePower = 0.79f,
            scrimMaxAlpha = 0.26f,
            scrimPower = 1.41f,
            blurSaturation = 1.15f,
            showDebugGuides = false,
        )

        fun defaultPhoneLandscape(): ProgressiveBlurConfig = ProgressiveBlurConfig(
            orientationMode = ProgressiveOrientationMode.HORIZONTAL,
            blurMode = ProgressiveBlurMode.TRUE_PROGRESSIVE,
            curveType = ProgressiveCurveType.SOFTERSTEP,
            coverSize = 1.00f,
            blurStart = 0.33f,
            blurEnd = 0.57f,
            blurStartY = 0.48f,
            blurEndY = 0.76f,
            maxBlurLevel = 4.99f,
            ambientBlend = 0.49f,
            curvePower = 0.83f,
            scrimMaxAlpha = 0.11f,
            scrimPower = 0.96f,
            blurSaturation = 1.17f,
            showDebugGuides = false,
        )

        fun defaultPhonePortrait(): ProgressiveBlurConfig = ProgressiveBlurConfig(
            orientationMode = ProgressiveOrientationMode.VERTICAL,
            blurMode = ProgressiveBlurMode.TRUE_PROGRESSIVE,
            curveType = ProgressiveCurveType.SOFTERSTEP,
            coverSize = 1.00f,
            blurStart = 0.29f,
            blurEnd = 0.67f,
            blurStartY = 0.48f,
            blurEndY = 0.76f,
            maxBlurLevel = 6.20f,
            ambientBlend = 0.68f,
            curvePower = 0.79f,
            scrimMaxAlpha = 0.26f,
            scrimPower = 1.41f,
            blurSaturation = 1.15f,
            showDebugGuides = false,
        )

        fun defaultLandscape(): ProgressiveBlurConfig = defaultPhoneLandscape()

        fun defaultPortrait(): ProgressiveBlurConfig = defaultPhonePortrait()
    }
}

/**
 * Pure Kotlin reference math mirroring the progressive-blur GLSL shaders for unit tests and UI helpers.
 */
object ProgressiveBlurMath {

    const val TABLET_SPLIT_CONTROLS_CENTER_X = 0.225f
    const val TABLET_LANDSCAPE_REF_COVER_SIZE = 0.65f
    const val TABLET_LANDSCAPE_REF_SPLIT_X = 0.65f / 1.4f
    const val TABLET_NARROW_FULL_ASPECT = 1.22f
    const val TABLET_NARROW_EXIT_ASPECT = 4f / 3f
    const val TABLET_NARROW_MAX_SPLIT_X = 0.40f
    const val TABLET_NARROW_RIGHT_BLUR_LIMIT = 0.470f
    const val LEFT_BLUR_ORIGIN_RAMP = 0.008f
    const val TOP_BLUR_ORIGIN_RAMP = 0.008f
    const val TOP_BLUR_START_RATIO = 0.75f
    const val TOP_BLUR_END_RATIO = 1.15f
    const val NARROW_BOTTOM_BLUR_START_RATIO = 0.70f

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val span = max(edge1 - edge0, 0.0001f)
        val t = ((x - edge0) / span).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun softerstep(edge0: Float, edge1: Float, x: Float): Float {
        val span = max(edge1 - edge0, 0.0001f)
        val t = ((x - edge0) / span).coerceIn(0f, 1f)
        return t * t * t * (t * (t * 6f - 15f) + 10f)
    }

    fun resolveMirrorSplits(
        viewportWidth: Float,
        viewportHeight: Float,
        config: ProgressiveBlurConfig,
    ): ResolvedMirrorSplits {
        val c = config.sanitized()
        val w = max(viewportWidth, 1f)
        val h = max(viewportHeight, 1f)
        return when (c.orientationMode) {
            ProgressiveOrientationMode.HORIZONTAL -> ResolvedMirrorSplits(
                splitX = ((h * c.coverSize) / w).coerceIn(0.20f, 0.85f),
                splitY = 1f,
            )
            ProgressiveOrientationMode.VERTICAL -> ResolvedMirrorSplits(
                splitX = 1f,
                splitY = ((w * c.coverSize) / h).coerceIn(0.25f, 0.85f),
            )
            ProgressiveOrientationMode.TOP_LEFT_2D -> {
                val aspect = w / h
                val constrainedSide = if (aspect < TABLET_NARROW_EXIT_ASPECT) {
                    val baseSide = h * c.coverSize
                    val exitSplitX = (c.coverSize / TABLET_NARROW_EXIT_ASPECT).coerceIn(0.20f, 0.85f)
                    val coverScale = (c.coverSize / TABLET_LANDSCAPE_REF_COVER_SIZE).coerceIn(0.60f, 1.15f)
                    val narrowMaxSplitX = (TABLET_NARROW_MAX_SPLIT_X * coverScale).coerceIn(0.20f, exitSplitX)
                    val blendToStandard = smoothstep(
                        TABLET_NARROW_FULL_ASPECT,
                        TABLET_NARROW_EXIT_ASPECT,
                        aspect,
                    )
                    val maxSplitX = narrowMaxSplitX + (exitSplitX - narrowMaxSplitX) * blendToStandard
                    min(baseSide, w * maxSplitX)
                } else {
                    min(w, h) * c.coverSize
                }
                val rawSplitX = constrainedSide / w
                val rawSplitY = constrainedSide / h
                val boundScale = min(
                    0.85f / max(rawSplitX, 0.0001f),
                    0.85f / max(rawSplitY, 0.0001f),
                ).coerceAtMost(1f)
                val splitX = (rawSplitX * boundScale).coerceIn(0.20f, 0.85f)
                val splitY = (rawSplitY * boundScale).coerceIn(0.20f, 0.85f)
                val originY = ((c.coverSize - splitY) * 0.5f).coerceIn(0f, 0.35f)
                ResolvedMirrorSplits(
                    splitX = splitX,
                    splitY = splitY,
                    originY = originY,
                )
            }
        }
    }

    fun axisProgression(
        coord: Float,
        start: Float,
        end: Float,
        curveType: ProgressiveCurveType,
        curvePower: Float,
    ): Float {
        val safeEnd = max(end, start + 0.02f)
        val s = when (curveType) {
            ProgressiveCurveType.SOFTERSTEP -> softerstep(start, safeEnd, coord)
            ProgressiveCurveType.SMOOTHSTEP -> smoothstep(start, safeEnd, coord)
        }
        return s.coerceIn(0f, 1f).pow(curvePower.coerceAtLeast(0.1f))
    }

    fun progression(axis: Float, config: ProgressiveBlurConfig): Float {
        val c = config.sanitized()
        return axisProgression(axis, c.blurStart, c.blurEnd, c.curveType, c.curvePower)
    }

    fun progression2D(x: Float, y: Float, config: ProgressiveBlurConfig): Float {
        val c = config.sanitized()
        return when (c.orientationMode) {
            ProgressiveOrientationMode.HORIZONTAL ->
                axisProgression(x, c.blurStart, c.blurEnd, c.curveType, c.curvePower)
            ProgressiveOrientationMode.VERTICAL ->
                axisProgression(y, c.blurStart, c.blurEnd, c.curveType, c.curvePower)
            ProgressiveOrientationMode.TOP_LEFT_2D -> {
                val ux = axisProgression(x, c.blurStart, c.blurEnd, c.curveType, c.curvePower)
                val uy = axisProgression(y, c.blurStartY, c.blurEndY, c.curveType, c.curvePower)
                1f - (1f - ux) * (1f - uy)
            }
        }
    }

    /**
     * Normalized X origin when docked to the split-pane column in tablet landscape (`alignLeftProgress = 1`).
     * Flush-left (`0f`) on 4:3 and 7:5, and shifted right on wider ratios (e.g. 16:10, 16:9, 20:9)
     * so the 1:1 cover remains centered directly above the 45% left media column controls (`0.225f`).
     */
    fun dockedOriginX(splitX: Float): Float {
        val clampedSplit = splitX.coerceIn(0.20f, 0.85f)
        return (TABLET_SPLIT_CONTROLS_CENTER_X - clampedSplit * 0.5f).coerceAtLeast(0f)
    }

    /**
     * Normalized X origin of the primary cover tile when morphing between centered (`alignLeftProgress = 0`)
     * and docked (`alignLeftProgress = 1`) in tablet landscape.
     */
    fun centeredOriginX(splitX: Float, alignLeftProgress: Float): Float {
        val p = alignLeftProgress.coerceIn(0f, 1f)
        val clampedSplit = splitX.coerceIn(0.20f, 0.85f)
        val centered = ((1f - clampedSplit) * 0.5f).coerceAtLeast(0f)
        val docked = dockedOriginX(clampedSplit)
        return centered + (docked - centered) * p
    }

    /**
     * Resolves aspect-ratio-invariant horizontal blur transition edges for [ProgressiveOrientationMode.TOP_LEFT_2D].
     * Scales `blurStart`/`blurEnd` proportionally with [splitX] relative to the 7:5 tablet reference so the
     * cover-interior blur onset and seam blur stay consistent on elongated 16:10 / 16:9 / 20:9 screens.
     * When [originY] is positive (narrow/square foldables where the cover is constrained to the left column),
     * smoothly tightens the right blur tail so the cover dissolves before the right-pane lyrics column.
     */
    fun resolveHorizontalBlurEdges(
        splitX: Float,
        config: ProgressiveBlurConfig,
        originY: Float = 0f,
    ): Pair<Float, Float> {
        val c = config.sanitized()
        if (c.orientationMode != ProgressiveOrientationMode.TOP_LEFT_2D) {
            return c.blurStart to c.blurEnd
        }
        val clampedSplit = splitX.coerceIn(0.20f, 0.85f)
        val scaleX = (clampedSplit / TABLET_LANDSCAPE_REF_SPLIT_X).coerceIn(0.40f, 1.35f)
        val start = (c.blurStart * scaleX).coerceIn(0f, 0.90f)
        val rawEnd = (c.blurEnd * scaleX).coerceIn((start + 0.02f).coerceAtMost(1f), 1f)
        val topEnable = smoothstep(0f, TOP_BLUR_ORIGIN_RAMP, originY.coerceAtLeast(0f))
        if (topEnable <= 0f) {
            return start to rawEnd
        }
        val dockedX = dockedOriginX(clampedSplit)
        val minSafeEnd = max(start + 0.02f, clampedSplit * 1.08f)
        val limitedEnd = (TABLET_NARROW_RIGHT_BLUR_LIMIT - dockedX).coerceIn(minSafeEnd, 1f)
        val tightened = min(rawEnd, limitedEnd)
        val end = (rawEnd + (tightened - rawEnd) * topEnable)
            .coerceIn((start + 0.02f).coerceAtMost(1f), 1f)
        return start to end
    }

    /**
     * Resolves vertical bottom and top blur transition edges for [ProgressiveOrientationMode.TOP_LEFT_2D].
     * Flush-top viewports (`originY == 0`) keep the exact configured `blurStartY`/`blurEndY`;
     * top-padded narrow/square viewports (`originY > 0`) scale vertical edges proportionally with [splitY]
     * and add a symmetric top feather that protects the top mirror seam while keeping a crisp vertical core.
     */
    fun resolveVerticalBlurEdges(
        splitY: Float,
        originY: Float,
        config: ProgressiveBlurConfig,
    ): ResolvedVerticalBlurEdges {
        val c = config.sanitized()
        if (c.orientationMode != ProgressiveOrientationMode.TOP_LEFT_2D) {
            return ResolvedVerticalBlurEdges(
                bottomStart = c.blurStartY,
                bottomEnd = c.blurEndY,
                topStart = c.blurStartY,
                topEnd = c.blurEndY,
            )
        }
        val clampedSplitY = splitY.coerceIn(0.20f, 0.85f)
        val safeOriginY = originY.coerceIn(0f, 0.35f)
        val topEnable = smoothstep(0f, TOP_BLUR_ORIGIN_RAMP, safeOriginY)
        val topStart = (clampedSplitY * TOP_BLUR_START_RATIO).coerceIn(0f, 0.90f)
        val topEnd = (clampedSplitY * TOP_BLUR_END_RATIO)
            .coerceIn((topStart + 0.02f).coerceAtMost(1f), 1f)
        if (topEnable <= 0f) {
            return ResolvedVerticalBlurEdges(
                bottomStart = c.blurStartY,
                bottomEnd = c.blurEndY,
                topStart = topStart,
                topEnd = topEnd,
            )
        }
        val refCoverSize = c.coverSize.coerceAtLeast(0.20f)
        val scaleY = (clampedSplitY / refCoverSize).coerceIn(0.40f, 1.35f)
        val baseBottomStartRatio = (c.blurStartY / refCoverSize).coerceIn(0f, 0.90f)
        val narrowBottomStartRatio = max(baseBottomStartRatio, NARROW_BOTTOM_BLUR_START_RATIO)
        val effBottomStartRatio =
            baseBottomStartRatio + (narrowBottomStartRatio - baseBottomStartRatio) * topEnable
        val bottomStart = (clampedSplitY * effBottomStartRatio).coerceIn(0f, 0.90f)
        val bottomEnd = (c.blurEndY * scaleY).coerceIn((bottomStart + 0.02f).coerceAtMost(1f), 1f)
        return ResolvedVerticalBlurEdges(
            bottomStart = bottomStart,
            bottomEnd = bottomEnd,
            topStart = topStart,
            topEnd = topEnd,
        )
    }

    /**
     * Exact Kotlin mirror of the shader's 2D progression with horizontal [coverOriginX] and vertical
     * [coverOriginY] offsets. When either origin is non-zero, applies symmetric mirrored feathering
     * along that axis and combines X/Y smoothly via `1 - (1 - ux)(1 - uy)`.
     */
    fun progression2DWithOrigin(
        x: Float,
        y: Float,
        config: ProgressiveBlurConfig,
        splitX: Float,
        coverOriginX: Float,
        splitY: Float = config.sanitized().coverSize,
        coverOriginY: Float = 0f,
    ): Float {
        val c = config.sanitized()
        if (c.orientationMode != ProgressiveOrientationMode.TOP_LEFT_2D) {
            return progression2D(x, y, c)
        }
        val originX = coverOriginX.coerceIn(0f, 0.45f)
        val originY = coverOriginY.coerceIn(0f, 0.35f)
        val (effStartX, effEndX) = resolveHorizontalBlurEdges(splitX, c, originY)
        val uxRight = axisProgression(
            x,
            originX + effStartX,
            originX + effEndX,
            c.curveType,
            c.curvePower,
        )
        val clampedSplitX = splitX.coerceIn(0.20f, 0.85f)
        val leftEnable = smoothstep(0f, LEFT_BLUR_ORIGIN_RAMP, originX)
        val reflectedX = 2f * originX + clampedSplitX - x
        val uxLeft = if (leftEnable > 0f) {
            leftEnable * axisProgression(
                reflectedX,
                originX + effStartX,
                originX + effEndX,
                c.curveType,
                c.curvePower,
            )
        } else {
            0f
        }
        val ux = 1f - (1f - uxRight) * (1f - uxLeft)

        val clampedSplitY = splitY.coerceIn(0.20f, 0.85f)
        val verticalEdges = resolveVerticalBlurEdges(clampedSplitY, originY, c)
        val uyBottom = axisProgression(
            y,
            originY + verticalEdges.bottomStart,
            originY + verticalEdges.bottomEnd,
            c.curveType,
            c.curvePower,
        )
        val topEnable = smoothstep(0f, TOP_BLUR_ORIGIN_RAMP, originY)
        val reflectedY = 2f * originY + clampedSplitY - y
        val uyTop = if (topEnable > 0f) {
            topEnable * axisProgression(
                reflectedY,
                originY + verticalEdges.topStart,
                originY + verticalEdges.topEnd,
                c.curveType,
                c.curvePower,
            )
        } else {
            0f
        }
        val uy = 1f - (1f - uyBottom) * (1f - uyTop)
        return 1f - (1f - ux) * (1f - uy)
    }

    fun scrimAlpha(axis: Float, config: ProgressiveBlurConfig): Float {
        val c = config.sanitized()
        val u = progression(axis, c)
        return (c.scrimMaxAlpha * u.pow(c.scrimPower.coerceAtLeast(0.25f))).coerceIn(0f, 0.95f)
    }

    fun scrimAlpha2D(x: Float, y: Float, config: ProgressiveBlurConfig): Float {
        val c = config.sanitized()
        val u = progression2D(x, y, c)
        return (c.scrimMaxAlpha * u.pow(c.scrimPower.coerceAtLeast(0.25f))).coerceIn(0f, 0.95f)
    }

    /**
     * Triangle-wave reflection around [mirrorSplit], C0-continuous at `coord == mirrorSplit`
     * and smoothly folded across `[0, 1]` even when `mirrorSplit < 0.5f`.
     */
    fun mirroredTileCoord(coord: Float, mirrorSplit: Float): Float {
        val split = max(mirrorSplit, 0.001f)
        val uNorm = coord / split
        val period = ((uNorm % 2f) + 2f) % 2f
        return if (period <= 1f) period else 2f - period
    }

    /** Computes `(width, height)` for each downsampled Gaussian pyramid level, clamped to `>= 1`. */
    fun pyramidDimensions(baseWidth: Int, baseHeight: Int, levels: Int = 7): List<Pair<Int, Int>> {
        if (levels <= 0) return emptyList()
        var w = baseWidth.coerceAtLeast(1)
        var h = baseHeight.coerceAtLeast(1)
        return List(levels) {
            w = (w / 2).coerceAtLeast(1)
            h = (h / 2).coerceAtLeast(1)
            w to h
        }
    }
}
