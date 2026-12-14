package yos.music.player.ui.navigation.cirro

import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangularShape
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// 留足外延擦除裕量：转场起止阶段卡片小圆角相对设备屏幕大圆角可能被缩至 0.2x~0.3x，
// 12px 原始留边缩放后仍保留 >= 2.4px 实心 DstOut 区域，彻底盖过双线性采样边沿与子像素抗锯齿残边。
private const val CornerMaskPadding = 12f

/**
 * 物理像素单位的四角半径（顺序：左上、右上、右下、左下）。
 */
@Immutable
data class CirroCornerRadii(
    val topLeft: Float = 0f,
    val topRight: Float = 0f,
    val bottomRight: Float = 0f,
    val bottomLeft: Float = 0f,
) {
    val maxRadius: Float
        get() = maxOf(topLeft, topRight, bottomRight, bottomLeft)

    val isZero: Boolean
        get() = topLeft <= 0f && topRight <= 0f && bottomRight <= 0f && bottomLeft <= 0f

    companion object {
        val Zero = CirroCornerRadii()
    }
}

/**
 * 与 `Dp` / `RoundedRectangularShape` 统一的圆角定义，避免每帧分配 Compose Shape 对象。
 */
@Immutable
data class CirroCornerSpec(
    val topStart: Dp = 0.dp,
    val topEnd: Dp = 0.dp,
    val bottomEnd: Dp = 0.dp,
    val bottomStart: Dp = 0.dp,
    val shapeOverride: RoundedRectangularShape? = null,
) {
    constructor(radius: Dp) : this(radius, radius, radius, radius)

    constructor(shape: RoundedRectangularShape) : this(shapeOverride = shape)

    fun resolve(size: Size, direction: LayoutDirection, density: Density): CirroCornerRadii {
        val maxHalf = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(0f)
        shapeOverride?.let { shape ->
            val corners = shape.corners(size, direction, density)
            return CirroCornerRadii(
                topLeft = corners.topLeft.coerceIn(0f, maxHalf),
                topRight = corners.topRight.coerceIn(0f, maxHalf),
                bottomRight = corners.bottomRight.coerceIn(0f, maxHalf),
                bottomLeft = corners.bottomLeft.coerceIn(0f, maxHalf),
            )
        }
        val ts = with(density) { topStart.toPx() }.coerceIn(0f, maxHalf)
        val te = with(density) { topEnd.toPx() }.coerceIn(0f, maxHalf)
        val be = with(density) { bottomEnd.toPx() }.coerceIn(0f, maxHalf)
        val bs = with(density) { bottomStart.toPx() }.coerceIn(0f, maxHalf)
        return if (direction == LayoutDirection.Ltr) {
            CirroCornerRadii(topLeft = ts, topRight = te, bottomRight = be, bottomLeft = bs)
        } else {
            CirroCornerRadii(topLeft = te, topRight = ts, bottomRight = bs, bottomLeft = be)
        }
    }

    companion object {
        val Zero = CirroCornerSpec(0.dp)
    }
}

/**
 * 1:1 移植自 Cirro `CornerMaskClip.kt`：在已有的 `CompositingStrategy.Offscreen` 图层内，
 * 使用预烘焙的 G3 连续曲率 Alpha8 纹理通过 `BlendMode.DstOut` 擦除四角，零每帧路径光栅化。
 */
internal fun Modifier.cirroCornerMaskClipInLayer(
    corners: CirroCornerSpec,
    enabled: () -> Boolean = { true },
    overlayColor: Color? = null,
): Modifier = drawWithCache {
    val bounds = Rect(Offset.Zero, size)
    val resolved = corners.resolve(size, layoutDirection, this)
    val tintFilter = overlayColor?.let { ColorFilter.tint(it) }
    onDrawWithContent {
        drawContent()
        if (enabled()) {
            drawCornerMasks(bounds, resolved, colorFilter = tintFilter)
        }
    }
}

/**
 * 1:1 移植自 Cirro `CornerMaskClip.kt` 动态矩形重载：
 * 提前锁定 `maximumRadiusPx` 对应的单张最大角遮罩强引用（防止转场中途被 LRU 驱逐），
 * 每帧按 `currentRadius / maskRadius` 缩放绘制四角，120fps 零分配。
 */
internal fun Modifier.cirroCornerMaskClipInLayer(
    bounds: (Size) -> Rect,
    corners: (Size) -> CirroCornerRadii,
    maximumRadiusPx: Float? = null,
    enabled: () -> Boolean = { true },
    overlayColor: Color? = null,
): Modifier = drawWithCache {
    val maskRadius = maximumRadiusPx?.let { ceil(it) }
    val mask = maskRadius?.takeIf { it > 0f }?.let {
        CornerMaskCache.obtain(it, it * 4f, it * 4f)
    }
    val tintFilter = overlayColor?.let { ColorFilter.tint(it) }
    onDrawWithContent {
        if (!enabled()) {
            drawContent()
            return@onDrawWithContent
        }
        val rect = bounds(size)
        if (rect.width <= 0f || rect.height <= 0f) return@onDrawWithContent
        val resolved = corners(rect.size)
        val canvas = drawContext.canvas
        canvas.save()
        try {
            canvas.clipRect(rect)
            drawContent()
            // SrcOver 覆盖模式（挂在静态 Offscreen 图层外部，零离屏重建）必须在 clipRect 内绘角，
            // 防止 12px CornerMaskPadding 越过 rect 边界渗入左侧侧栏。
            if (tintFilter != null && !resolved.isZero) {
                if (maskRadius == null) {
                    drawCornerMasks(rect, resolved, colorFilter = tintFilter)
                } else if (mask != null) {
                    drawScaledCornerMasks(mask, maskRadius, rect, resolved, colorFilter = tintFilter)
                }
            }
        } finally {
            canvas.restore()
        }
        // DstOut 模式在 clipRect 恢复后执行四角擦除，避免 CornerMaskPadding 外延裕量被 rect 裁断，
        // 消除子像素平移/缩放时四边外沿冒出的 1px 同色闪烁细线。
        if (tintFilter == null && !resolved.isZero) {
            if (maskRadius == null) {
                drawCornerMasks(rect, resolved)
            } else if (mask != null) {
                drawScaledCornerMasks(mask, maskRadius, rect, resolved)
            }
        }
    }
}

private fun DrawScope.drawCornerMasks(
    bounds: Rect,
    corners: CirroCornerRadii,
    colorFilter: ColorFilter? = null,
) {
    val topLeft = CornerMaskCache.obtain(corners.topLeft, bounds.width, bounds.height)
    val topRight = CornerMaskCache.obtain(corners.topRight, bounds.width, bounds.height)
    val bottomRight = CornerMaskCache.obtain(corners.bottomRight, bounds.width, bounds.height)
    val bottomLeft = CornerMaskCache.obtain(corners.bottomLeft, bounds.width, bounds.height)
    if (topLeft != null) drawCornerMask(topLeft, bounds, false, false, colorFilter)
    if (topRight != null) drawCornerMask(topRight, bounds, true, false, colorFilter)
    if (bottomRight != null) drawCornerMask(bottomRight, bounds, true, true, colorFilter)
    if (bottomLeft != null) drawCornerMask(bottomLeft, bounds, false, true, colorFilter)
}

private fun DrawScope.drawCornerMask(
    mask: ImageBitmap,
    bounds: Rect,
    mirrorX: Boolean,
    mirrorY: Boolean,
    colorFilter: ColorFilter?,
    scale: Float = 1f,
) {
    if (!mirrorX && !mirrorY && scale == 1f) {
        drawImage(
            mask,
            topLeft = bounds.topLeft - Offset(CornerMaskPadding, CornerMaskPadding),
            colorFilter = colorFilter,
            blendMode = if (colorFilter == null) BlendMode.DstOut else BlendMode.SrcOver,
        )
        return
    }

    val canvas = drawContext.canvas
    canvas.save()
    try {
        canvas.translate(
            if (mirrorX) bounds.right else bounds.left,
            if (mirrorY) bounds.bottom else bounds.top,
        )
        canvas.scale(
            if (mirrorX) -scale else scale,
            if (mirrorY) -scale else scale,
        )
        drawImage(
            mask,
            topLeft = Offset(-CornerMaskPadding, -CornerMaskPadding),
            colorFilter = colorFilter,
            blendMode = if (colorFilter == null) BlendMode.DstOut else BlendMode.SrcOver,
        )
    } finally {
        canvas.restore()
    }
}

private fun DrawScope.drawScaledCornerMasks(
    mask: ImageBitmap,
    maskRadius: Float,
    bounds: Rect,
    corners: CirroCornerRadii,
    colorFilter: ColorFilter? = null,
) {
    if (corners.topLeft > 0f) {
        drawCornerMask(mask, bounds, false, false, colorFilter, corners.topLeft / maskRadius)
    }
    if (corners.topRight > 0f) {
        drawCornerMask(mask, bounds, true, false, colorFilter, corners.topRight / maskRadius)
    }
    if (corners.bottomRight > 0f) {
        drawCornerMask(mask, bounds, true, true, colorFilter, corners.bottomRight / maskRadius)
    }
    if (corners.bottomLeft > 0f) {
        drawCornerMask(mask, bounds, false, true, colorFilter, corners.bottomLeft / maskRadius)
    }
}

private object CornerMaskCache {
    private const val RADIUS_STEPS = 4
    private const val T_STEPS = 64
    private const val MAX_PIXELS = 512 * 1024

    private val cache = object : LruCache<Long, ImageBitmap>(MAX_PIXELS) {
        override fun sizeOf(key: Long, value: ImageBitmap): Int = value.width * value.height
    }

    fun obtain(radiusPx: Float, width: Float, height: Float): ImageBitmap? {
        if (radiusPx <= 0f) return null
        val tW = ((width * 0.5f - radiusPx) / radiusPx).coerceIn(0f, 1f)
        val tH = ((height * 0.5f - radiusPx) / radiusPx).coerceIn(0f, 1f)

        val radiusKey = (radiusPx * RADIUS_STEPS).roundToInt()
        if (radiusKey <= 0) return null
        val tWKey = (tW * T_STEPS).roundToInt()
        val tHKey = (tH * T_STEPS).roundToInt()
        val key = (radiusKey.toLong() shl 20) or (tWKey.toLong() shl 10) or tHKey.toLong()

        cache.get(key)?.let { return it }

        val bitmap = createCornerMask(
            radius = radiusKey.toFloat() / RADIUS_STEPS,
            tW = tWKey.toFloat() / T_STEPS,
            tH = tHKey.toFloat() / T_STEPS,
        ) ?: return null
        cache.put(key, bitmap)
        return bitmap
    }
}

private fun createCornerMask(radius: Float, tW: Float, tH: Float): ImageBitmap? {
    val points = continuousCurvatureCornerPoints(tW.toDouble(), tH.toDouble())
    if (points.size < 20) return null

    var maxX = 0f
    var maxY = 0f
    var index = 0
    while (index < 20) {
        val x = (1.0 - points[index]).toFloat() * radius
        val y = points[index + 1].toFloat() * radius
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
        index += 2
    }

    val width = ceil(maxX + CornerMaskPadding + 1f).toInt()
    val height = ceil(maxY + CornerMaskPadding + 1f).toInt()
    if (width <= 0 || height <= 0) return null

    val path = Path()
    path.moveTo(
        (1.0 - points[0]).toFloat() * radius + CornerMaskPadding,
        points[1].toFloat() * radius + CornerMaskPadding,
    )
    index = 2
    while (index <= 14) {
        path.cubicTo(
            (1.0 - points[index]).toFloat() * radius + CornerMaskPadding,
            points[index + 1].toFloat() * radius + CornerMaskPadding,
            (1.0 - points[index + 2]).toFloat() * radius + CornerMaskPadding,
            points[index + 3].toFloat() * radius + CornerMaskPadding,
            (1.0 - points[index + 4]).toFloat() * radius + CornerMaskPadding,
            points[index + 5].toFloat() * radius + CornerMaskPadding,
        )
        index += 6
    }
    path.lineTo(0f, maxY + CornerMaskPadding)
    path.lineTo(0f, 0f)
    path.lineTo(maxX + CornerMaskPadding, 0f)
    path.close()

    val bitmap = ImageBitmap(width, height, ImageBitmapConfig.Alpha8)
    val canvas = Canvas(bitmap)
    canvas.drawPath(path, MaskFillPaint)
    return bitmap
}

private val MaskFillPaint = Paint().apply {
    color = Color.White
}

/**
 * 1:1 移植自 Cirro `:shapes` (`ContinuousCurvatureRoundedRectangleCornerBuilder`)：
 * 生成 Apple 连续曲率（G2/G3 超椭圆平滑过渡）单角 10 个归一化贝塞尔控制点。
 */
internal fun continuousCurvatureCornerPoints(
    tH: Double = 1.0,
    tV: Double = 1.0,
): DoubleArray = ContinuousCurvatureCornerBuilder.Default.getCornerBezierPoints(tH, tV)

private class ContinuousCurvatureCornerBuilder(
    val extendedFraction: Double = 2.0 / 3.0,
    val arcFraction: Double = 0.5,
) {
    private val theta = (1.0 - arcFraction) * FRAC_PI_4
    private val cos = cos(theta)
    private val sin = sin(theta)
    private val cot = 1.0 / tan(theta)
    private val cos2 = cos * cos
    private val sin2 = sin * sin
    private val cos3 = cos2 * cos
    private val sin3 = sin2 * sin

    private val k0 =
        27.0 * (SQRT_2 - 6.0 * cos + 6.0 * SQRT_2 * cos2 - 4.0 * cos3) * cot +
            2.0 * sin * (-9.0 + 2.0 * (SQRT_2 - 2.0 * sin) * sin3 + 2.0 * SQRT_2 * cos * (9.0 + sin2) - 2.0 * cos2 * (9.0 + 2.0 * sin2))
    private val k1 =
        -81.0 * (-2.0 + SQRT_2 + 4.0 * (-1.0 + SQRT_2) * cos + 2.0 * (-2.0 + SQRT_2) * cos2) * cot -
            4.0 * sin * (-9.0 + 9.0 * SQRT_2 + SQRT_2 * sin3 + (-2.0 + SQRT_2) * cos * (9.0 + sin2))
    private val k2 =
        9.0 * (9.0 * (-4.0 + 3.0 * SQRT_2 + (-6.0 + 4.0 * SQRT_2) * cos) * cot + (-6.0 + 4.0 * SQRT_2) * sin)
    private val k3 =
        27.0 * (10.0 - 7.0 * SQRT_2) * cot

    private val cache = arrayOf(
        arrayOf(
            buildEvenCornerBezierPoints(0.0),
            buildUnevenCornerBezierPoints(0.0, 1.0),
        ),
        arrayOf(
            buildUnevenCornerBezierPoints(1.0, 0.0),
            buildEvenCornerBezierPoints(1.0),
        ),
    )

    fun getCornerBezierPoints(tH: Double = 1.0, tV: Double = 1.0): DoubleArray {
        val i = when (tH) {
            0.0 -> 0
            1.0 -> 1
            else -> return buildCornerBezierPoints(tH, tV)
        }
        val j = when (tV) {
            0.0 -> 0
            1.0 -> 1
            else -> return buildCornerBezierPoints(tH, tV)
        }
        return cache[i][j]
    }

    private fun buildCornerBezierPoints(tH: Double, tV: Double): DoubleArray =
        if (tH == tV) buildEvenCornerBezierPoints(tH) else buildUnevenCornerBezierPoints(tH, tV)

    private fun buildEvenCornerBezierPoints(t: Double): DoubleArray {
        val k = extendedFraction * t
        val kappa = solveCubicSingle(k3, k2, k1 + 8.0 * (-k) * sin3 * sin, k0)

        val x3 = FRAC_1_SQRT_2 + (-FRAC_1_SQRT_2 + sin) / kappa
        val y3 = 1.0 - FRAC_1_SQRT_2 + (FRAC_1_SQRT_2 - cos) / kappa
        val x2 = x3 - y3 * cot
        val x1 = x2 - 1.5 * kappa * y3 * y3 / sin3
        val x0 = -k

        val x6 = 1.0 - y3
        val y6 = 1.0 - x3
        val y7 = 1.0 - x2
        val y8 = 1.0 - x1
        val y9 = 1.0 - x0

        val a = 1.5 * kappa
        val g = cos2 - sin2
        val x36 = x6 - x3
        val y36 = y6 - y3
        val c = -(cos * y36 - sin * x36)
        val lambda = (-g + sqrt(g * g - 4.0 * a * c)) / (2.0 * a)
        val x4 = x3 + lambda * cos
        val y4 = y3 + lambda * sin
        val x5 = x6 - lambda * sin
        val y5 = y6 - lambda * cos

        return doubleArrayOf(x0, 0.0, x1, 0.0, x2, 0.0, x3, y3, x4, y4, x5, y5, x6, y6, 1.0, y7, 1.0, y8, 1.0, y9)
    }

    private fun buildUnevenCornerBezierPoints(tH: Double, tV: Double): DoubleArray {
        val kH = extendedFraction * tH
        val kV = extendedFraction * tV

        val kappa3 = solveCubicSingle(k3, k2, k1 + 8.0 * (-kH) * sin3 * sin, k0)
        val kappa6 = solveCubicSingle(k3, k2, k1 + 8.0 * (-kV) * sin3 * sin, k0)

        val x3 = FRAC_1_SQRT_2 + (-FRAC_1_SQRT_2 + sin) / kappa3
        val y3 = 1.0 - FRAC_1_SQRT_2 + (FRAC_1_SQRT_2 - cos) / kappa3
        val x2 = x3 - y3 * cot
        val x1 = x2 - 1.5 * kappa3 * y3 * y3 / sin3
        val x0 = -kH

        val x3p = FRAC_1_SQRT_2 + (-FRAC_1_SQRT_2 + sin) / kappa6
        val y3p = 1.0 - FRAC_1_SQRT_2 + (FRAC_1_SQRT_2 - cos) / kappa6
        val x2p = x3p - y3p * cot
        val x1p = x2p - 1.5 * kappa6 * y3p * y3p / sin3
        val x0p = -kV
        val x6 = 1.0 - y3p
        val y6 = 1.0 - x3p
        val y7 = 1.0 - x2p
        val y8 = 1.0 - x1p
        val y9 = 1.0 - x0p

        val x36 = x6 - x3
        val y36 = y6 - y3
        val cross36 = cos * y36 - sin * x36
        val cross63 = sin * y36 - cos * x36

        val a3 = 1.5 * kappa3
        val a6 = 1.5 * kappa6
        val g = cos2 - sin2
        val lambda3 = (-g + sqrt(g * g + 4.0 * a3 * cross36)) / (2.0 * a3)
        val lambda6 = (-g + sqrt(g * g - 4.0 * a6 * cross63)) / (2.0 * a6)

        val x4 = x3 + lambda3 * cos
        val y4 = y3 + lambda3 * sin
        val x5 = x6 - lambda6 * sin
        val y5 = y6 - lambda6 * cos

        return doubleArrayOf(x0, 0.0, x1, 0.0, x2, 0.0, x3, y3, x4, y4, x5, y5, x6, y6, 1.0, y7, 1.0, y8, 1.0, y9)
    }

    private fun solveCubicSingle(a: Double, b: Double, c: Double, d: Double): Double {
        val invA = 1.0 / a
        val p = b * invA
        val q = c * invA
        val r = d * invA
        val p3 = p / 3.0
        val u = q - p * p3
        val v = r - p3 * (q - 2.0 * p3 * p3)
        val halfV = 0.5 * v
        val thirdU = u / 3.0
        val disc = halfV * halfV + thirdU * thirdU * thirdU
        val root = if (disc >= 0.0) {
            val sqrtDisc = sqrt(disc)
            cbrt(-halfV + sqrtDisc) + cbrt(-halfV - sqrtDisc)
        } else {
            val rho = sqrt(-thirdU * thirdU * thirdU)
            val phi = acos((-halfV / rho).coerceIn(-1.0, 1.0))
            2.0 * sqrt(-thirdU) * cos(phi / 3.0)
        }
        return root - p3
    }

    companion object {
        private const val FRAC_PI_4 = PI / 4.0
        private val SQRT_2 = sqrt(2.0)
        private val FRAC_1_SQRT_2 = 1.0 / SQRT_2
        val Default = ContinuousCurvatureCornerBuilder()
    }
}
