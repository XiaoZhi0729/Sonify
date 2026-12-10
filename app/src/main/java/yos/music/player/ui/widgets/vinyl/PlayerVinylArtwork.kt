package yos.music.player.ui.widgets.vinyl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import yos.music.player.ui.widgets.basic.hiresCoverUrl
import kotlin.math.roundToInt

private const val Tag = "PlayerVinyl"
private const val ObsidianFallbackFile = "obsidian-black.webp"
private const val ThumbLabelPx = 128
private const val ExpandedLabelPx = 512
private const val MaxExpandedTexturePx = 1080
private const val MinThumbTexturePx = 160

private data class VinylTextureKey(
    val file: String,
    val sizePx: Int,
    val color: Int,
    val adjustment: VinylAdjustment,
)

private val tintedTextures = object : LruCache<VinylTextureKey, ImageBitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: VinylTextureKey, value: ImageBitmap): Int =
        value.width * value.height * 4
}

/**
 * 顶层黑胶准备与旋转物理驱动器。
 *
 * - 关闭黑胶样式（[enabled] == false）时彻底休眠：不加载纹理、不解码封面、不挂帧循环。
 * - 开启时自动提取当前曲目封面量化色 → 匹配 60 款实拍彩胶 → 生成缩略图与高清两档着色纹理。
 * - 旋转引擎支持真实唱盘惯性启停，停稳后自动退出 `withFrameNanos` 循环，零后台耗电。
 */
@Composable
internal fun PreparePlayerVinylArtwork(
    state: PlayerVinylArtworkState,
    enabled: Boolean,
    artworkData: Any?,
    playing: Boolean,
) {
    val context = LocalContext.current.applicationContext
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current

    val thumbTexturePx = remember(density) {
        with(density) { 69.dp.roundToPx() }.coerceAtLeast(MinThumbTexturePx)
    }
    val expandedTexturePx = remember(density, configuration.screenWidthDp, configuration.screenHeightDp) {
        val minSideDp = minOf(configuration.screenWidthDp, configuration.screenHeightDp).coerceAtMost(460)
        with(density) { minSideDp.dp.roundToPx() }.coerceIn(MinThumbTexturePx, MaxExpandedTexturePx)
    }

    val coverKey = vinylCoverKey(artworkData)

    // 1. 封面量化取色 + 彩胶匹配 + 双档纹理与中心贴纸准备
    LaunchedEffect(context, state, enabled, coverKey, thumbTexturePx, expandedTexturePx) {
        if (!enabled) return@LaunchedEffect
        state.currentCoverKey = coverKey

        val appearance = resolveVinylAppearance(context, coverKey, artworkData)
        state.appearance = appearance

        val hiresData = hiresCoverUrl(artworkData)
        coroutineScope {
            // 缩略图档（迷你播放条 26/40dp + 顶栏 69dp）优先落地，确保立即出图
            val thumbJob = async {
                val textureDeferred = async { prepareVinylTexture(context, appearance, thumbTexturePx) }
                val labelDeferred = async { loadCircularLabelBitmap(context, artworkData, ThumbLabelPx) }
                val painter = buildVinylPainter(
                    state = state,
                    texture = textureDeferred.await(),
                    label = labelDeferred.await(),
                )
                state.publishThumb(coverKey, painter)
            }

            // 高清档（播放页大封面 / 横屏 / 外壳形变层）并行解码着色
            val expandedJob = async {
                val textureDeferred = async { prepareVinylTexture(context, appearance, expandedTexturePx) }
                val labelDeferred = async { loadCircularLabelBitmap(context, hiresData, ExpandedLabelPx) }
                val painter = buildVinylPainter(
                    state = state,
                    texture = textureDeferred.await(),
                    label = labelDeferred.await(),
                )
                state.publishExpanded(coverKey, painter)
            }

            thumbJob.await()
            expandedJob.await()
        }
    }

    // 2. 物理惯性旋转驱动（启动平滑加速至 18°/s，暂停柔和滑停并自动挂起帧循环）
    LaunchedEffect(state, enabled, playing, lifecycle) {
        if (!enabled || !lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
            state.angularVelocity = 0f
            return@LaunchedEffect
        }
        if (!playing && state.angularVelocity < VinylStopEpsilonDegPerSec) {
            state.angularVelocity = 0f
            return@LaunchedEffect
        }
        var previousNanos: Long? = null
        while (isActive) {
            var shouldStop = false
            withFrameNanos { now ->
                previousNanos?.let { prev ->
                    val dtSec = (now - prev) / 1_000_000_000f
                    val step = stepVinylRotation(
                        currentAngleDeg = state.rotation.floatValue,
                        currentVelocityDegPerSec = state.angularVelocity,
                        playing = playing,
                        dtSec = dtSec,
                    )
                    state.rotation.floatValue = step.angleDeg
                    state.angularVelocity = step.velocityDegPerSec
                    shouldStop = step.settledStopped
                }
                previousNanos = now
            }
            if (shouldStop) break
        }
    }
}

/**
 * 渲染一张与全局黑胶状态同步旋转的唱片。
 *
 * @param data 当前图层对应的封面数据（用于切歌双图层交叉淡化时分别取出旧/新彩胶）。
 * @param highRes true 使用大封面/形变层高清纹理；false 使用迷你条/顶栏缩略图纹理。
 * @param dynamicCoverOverlay 可选的动态封面视频叠加层：会自动裁剪为正圆精准嵌入 37% 圆心贴纸并随唱片同步旋转。
 */
@Composable
internal fun VinylDiscArtwork(
    data: Any?,
    modifier: Modifier = Modifier,
    highRes: Boolean = true,
    state: PlayerVinylArtworkState? = LocalPlayerVinylState.current,
    dynamicCoverOverlay: (@Composable () -> Unit)? = null,
) {
    val activeState = state ?: remember { PlayerVinylArtworkState() }
    val painter = activeState.painterFor(data, highRes = highRes)
    // 旋转角交由独立硬件图层 graphicsLayer.rotationZ 驱动，避免 120Hz 每帧失效
    // Painter Canvas 并重录 1100px 唱片位图 + 圆心贴纸 + 描边指令列表。
    val staticPainter = when (painter) {
        is PlayerVinylPainter -> painter.staticPainter
        is PlayerVinylPlaceholderPainter -> painter.staticPainter
        else -> painter
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = activeState.rotation.floatValue
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = staticPainter,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            if (dynamicCoverOverlay != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(VinylLabelFraction)
                        .graphicsLayer {
                            clip = true
                            shape = CircleShape
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    dynamicCoverOverlay()
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val side = size.minDimension
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.25f),
                            radius = side / 2f,
                            style = Stroke(width = (side * 0.006f).coerceAtLeast(1f)),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 将动态封面视频（TextureView）精准裁剪为正圆并嵌入黑胶中心 37% 贴纸区域，
 * 跟随全局黑胶状态同步旋转（角度在 graphicsLayer 阶段读取，零重组）。
 * 无动态视频或未挂载黑胶状态时直接返回，零额外节点开销。
 */
@Composable
internal fun VinylCenterDynamicCover(
    videoUri: Uri?,
    isPlaying: () -> Boolean,
    active: Boolean,
    suppressed: () -> Boolean = { false },
    state: PlayerVinylArtworkState? = LocalPlayerVinylState.current,
) {
    if (videoUri == null) return
    val activeState = state ?: return
    Box(
        modifier = Modifier
            .fillMaxSize(VinylLabelFraction)
            .graphicsLayer {
                alpha = if (suppressed()) 0f else 1f
                rotationZ = activeState.rotation.floatValue
                clip = true
                shape = CircleShape
            },
        contentAlignment = Alignment.Center,
    ) {
        yos.music.player.ui.widgets.basic.DynamicCoverVideoOverlay(
            videoUri = videoUri,
            isPlaying = isPlaying,
            active = active,
            suppressed = suppressed,
            circularClip = true,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = size.minDimension
            drawCircle(
                color = Color.Black.copy(alpha = 0.25f),
                radius = side / 2f,
                style = Stroke(width = (side * 0.006f).coerceAtLeast(1f)),
            )
        }
    }
}

/**
 * 设置页顶部实时微缩预览专用黑胶 Painter。
 *
 * 若用户已处于黑胶模式且全局状态已备好当前歌曲彩胶，直接复用；
 * 否则在设置页本地轻量加载一张匹配当前封面的微缩彩胶，保证预览立即可见、所见即所得。
 */
@Composable
internal fun rememberPreviewVinylPainter(
    artworkData: Any?,
    rotation: State<Float>,
    sizePx: Int,
): Painter {
    val context = LocalContext.current.applicationContext
    val coverKey = vinylCoverKey(artworkData)
    val prepared by produceState<Painter?>(
        initialValue = null,
        context,
        coverKey,
        sizePx,
    ) {
        val appearance = resolveVinylAppearance(context, coverKey, artworkData)
        val texture = prepareVinylTexture(context, appearance, sizePx.coerceAtLeast(160))
        val label = loadCircularLabelBitmap(context, artworkData, ThumbLabelPx)
        value = if (texture == null) {
            PlayerVinylPlaceholderPainter(rotation, label)
        } else {
            PlayerVinylPainter(texture, label, rotation)
        }
    }
    return prepared ?: remember(rotation) { PlayerVinylPlaceholderPainter(rotation) }
}

private suspend fun resolveVinylAppearance(
    context: Context,
    coverKey: String,
    artworkData: Any?,
): VinylAppearance {
    val match = try {
        withContext(Dispatchers.Default) {
            val catalog = VinylCatalog.load(context)
            val fallbackRecord = catalog.firstOrNull { it.file == ObsidianFallbackFile }
                ?: catalog.first()
            if (coverKey.isEmpty() || artworkData == null) {
                VinylAppearance(
                    coverKey = coverKey,
                    match = VinylMatch(fallbackRecord, VinylAdjustment(0f, 0f, 0f)),
                    color = null,
                )
            } else {
                val quantization = VinylPaletteExtractor.extract(context, coverKey, artworkData)
                if (quantization == null) {
                    VinylAppearance(
                        coverKey = coverKey,
                        match = VinylMatch(fallbackRecord, VinylAdjustment(0f, 0f, 0f)),
                        color = null,
                    )
                } else {
                    val matched = VinylMatcher.match(
                        coverColors = quantization.quantizedColors.ifEmpty { mapOf(quantization.seed to 1) },
                        records = catalog,
                        primaryColor = quantization.seed,
                    ) ?: VinylMatch(fallbackRecord, VinylAdjustment(0f, 0f, 0f))
                    VinylAppearance(
                        coverKey = coverKey,
                        match = matched,
                        color = quantization.seed,
                    )
                }
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Log.w(Tag, "Could not match vinyl artwork", error)
        VinylAppearance(coverKey = coverKey, match = null, color = null)
    }
    return match
}

private fun buildVinylPainter(
    state: PlayerVinylArtworkState,
    texture: ImageBitmap?,
    label: ImageBitmap?,
): Painter = if (texture == null) {
    PlayerVinylPlaceholderPainter(state.rotation, label)
} else {
    PlayerVinylPainter(texture, label, state.rotation)
}

/**
 * 将专辑封面一次性预裁为带抗锯齿透明外圈的正圆位图（含外圈 0.25 细描边）。
 *
 * 绘制阶段直接 `drawImage` 即可呈现完美正圆贴纸，彻底消除每帧 `Path.reset()` 与
 * 嵌套旋转 `clipPath` 在形变动画中闪帧抽成正方形的硬件渲染问题。
 */
private suspend fun loadCircularLabelBitmap(
    context: Context,
    artworkData: Any?,
    sizePx: Int,
): ImageBitmap? {
    if (artworkData == null) return null
    return try {
        val request = ImageRequest.Builder(context)
            .data(artworkData)
            .size(sizePx)
            .precision(Precision.INEXACT)
            .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        withContext(Dispatchers.Default) {
            val raw = result.drawable.toBitmap()
            bakeCircularLabelBitmap(raw, sizePx)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Log.w(Tag, "Could not load vinyl label artwork", error)
        null
    }
}

private fun bakeCircularLabelBitmap(source: Bitmap, maxSidePx: Int): ImageBitmap? {
    val srcW = source.width
    val srcH = source.height
    if (srcW <= 0 || srcH <= 0) return null
    val side = minOf(srcW, srcH).coerceAtMost(maxSidePx).coerceAtLeast(1)
    val output = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(output)
    val scale = side.toFloat() / minOf(srcW, srcH).toFloat()
    val dx = (side - srcW * scale) * 0.5f
    val dy = (side - srcH * scale) * 0.5f
    val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(AndroidMatrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        })
    }
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
        this.shader = shader
    }
    val radius = side * 0.5f
    canvas.drawCircle(radius, radius, radius, paint)
    return output.asImageBitmap()
}

private suspend fun prepareVinylTexture(
    context: Context,
    appearance: VinylAppearance,
    sizePx: Int,
): ImageBitmap? {
    return try {
        appearance.match?.let { loadVinylTexture(context, it, appearance.color, sizePx) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Log.w(Tag, "Could not prepare vinyl texture", error)
        null
    }
}

private suspend fun loadVinylTexture(
    context: Context,
    match: VinylMatch,
    color: Int?,
    sizePx: Int,
): ImageBitmap? {
    val file = match.record.file
    val tintColor = color?.takeUnless { match.record.monochrome }
    val key = VinylTextureKey(
        file = file,
        sizePx = sizePx,
        color = tintColor ?: 0,
        adjustment = if (tintColor == null) VinylAdjustment(0f, 0f, 0f) else match.adjustment,
    )
    tintedTextures.get(key)?.let { return it }

    return withContext(Dispatchers.Default) {
        tintedTextures.get(key)?.let { return@withContext it }

        val decoded = decodeAssetVinylBitmap(context, file, sizePx) ?: return@withContext null
        val side = sizePx.coerceAtMost(minOf(decoded.width, decoded.height)).coerceAtLeast(1)
        val scaled = if (decoded.width == side && decoded.height == side) {
            decoded
        } else {
            decoded.scale(side, side, filter = true).also {
                if (it !== decoded) decoded.recycle()
            }
        }

        val finalBitmap = if (tintColor == null) {
            scaled.asImageBitmap()
        } else {
            val pixels = IntArray(side * side)
            scaled.getPixels(pixels, 0, side, 0, 0, side, side)
            scaled.recycle()
            VinylTint.apply(pixels, tintColor, match.adjustment)
            Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
        tintedTextures.put(key, finalBitmap)
        finalBitmap
    }
}

private fun decodeAssetVinylBitmap(
    context: Context,
    file: String,
    targetSizePx: Int,
): Bitmap? {
    val assetPath = "vinyl/$file"
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.assets.open(assetPath).use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    val minDim = minOf(bounds.outWidth, bounds.outHeight)
    while ((minDim / (sampleSize * 2)) >= targetSizePx) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inScaled = false
    }
    return context.assets.open(assetPath).use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
    }
}

/**
 * 直接在指定矩形区域 `(left, top, side × side)` 内绘制黑胶圆盘与预裁正圆中心贴纸。
 *
 * 供 `CoverMorphLayer` 单 Canvas 形变层直接调用，避免 `Painter.draw(size)` 的 `inset()`
 * 缩放裁切和每帧可变 `clipPath` 嵌套导致的闪烁。
 */
internal fun DrawScope.drawVinylPainterInRect(
    painter: Painter,
    left: Float,
    top: Float,
    side: Float,
) {
    if (side <= 0f) return
    val discCenter = Offset(left + side * 0.5f, top + side * 0.5f)
    when (painter) {
        is PlayerVinylPainter -> painter.drawInRect(this, left, top, side, discCenter)
        is PlayerVinylPlaceholderPainter -> painter.drawInRect(this, discCenter, side)
        else -> {
            translate(left, top) {
                with(painter) { draw(Size(side, side)) }
            }
        }
    }
}

internal class PlayerVinylPainter(
    private val image: ImageBitmap,
    private val label: ImageBitmap?,
    private val rotation: State<Float>,
) : Painter() {
    override val intrinsicSize = Size(image.width.toFloat(), image.height.toFloat())

    /**
     * 静态（零旋转状态读取）绘制代理，供 [VinylDiscArtwork] 配合 `graphicsLayer { rotationZ }`
     * 做纯硬件图层旋转，避免每帧触发 Canvas DisplayList 重录。
     */
    val staticPainter: Painter = object : Painter() {
        override val intrinsicSize: Size
            get() = this@PlayerVinylPainter.intrinsicSize

        override fun DrawScope.onDraw() {
            val side = size.minDimension
            val left = (size.width - side) * 0.5f
            val top = (size.height - side) * 0.5f
            drawStaticInRect(this, left, top, side, center)
        }
    }

    override fun DrawScope.onDraw() {
        val side = size.minDimension
        val left = (size.width - side) * 0.5f
        val top = (size.height - side) * 0.5f
        drawInRect(this, left, top, side, center)
    }

    internal fun drawInRect(
        scope: DrawScope,
        left: Float,
        top: Float,
        side: Float,
        discCenter: Offset,
    ) = with(scope) {
        rotate(rotation.value, pivot = discCenter) {
            drawStaticInRect(this, left, top, side, discCenter)
        }
    }

    private fun drawStaticInRect(
        scope: DrawScope,
        left: Float,
        top: Float,
        side: Float,
        discCenter: Offset,
    ) = with(scope) {
        drawImage(
            image = image,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(side.roundToInt(), side.roundToInt()),
            filterQuality = FilterQuality.High,
        )
        drawVinylLabel(label, discCenter, side)
    }
}

internal class PlayerVinylPlaceholderPainter(
    private val rotation: State<Float>,
    private val label: ImageBitmap? = null,
) : Painter() {
    override val intrinsicSize = Size(640f, 640f)

    val staticPainter: Painter = object : Painter() {
        override val intrinsicSize: Size
            get() = this@PlayerVinylPlaceholderPainter.intrinsicSize

        override fun DrawScope.onDraw() {
            drawStaticInRect(this, center, size.minDimension)
        }
    }

    override fun DrawScope.onDraw() {
        drawInRect(this, center, size.minDimension)
    }

    internal fun drawInRect(
        scope: DrawScope,
        discCenter: Offset,
        side: Float,
    ) = with(scope) {
        rotate(rotation.value, pivot = discCenter) {
            drawStaticInRect(this, discCenter, side)
        }
    }

    private fun drawStaticInRect(
        scope: DrawScope,
        discCenter: Offset,
        side: Float,
    ) = with(scope) {
        drawCircle(Color(0xFF171717), radius = side * 0.5f, center = discCenter)
        drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = side * 0.44f,
            center = discCenter,
            style = Stroke(width = (side * 0.004f).coerceAtLeast(1f)),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.04f),
            radius = side * 0.34f,
            center = discCenter,
            style = Stroke(width = (side * 0.003f).coerceAtLeast(1f)),
        )
        drawVinylLabel(label, discCenter, side)
    }
}

private fun DrawScope.drawVinylLabel(
    label: ImageBitmap?,
    discCenter: Offset,
    side: Float,
) {
    val labelSide = side * VinylLabelFraction
    val labelRadius = labelSide * 0.5f
    drawCircle(
        color = if (label == null) Color(0xFF3A3A3E) else Color.Black,
        radius = labelRadius,
        center = discCenter,
    )
    if (label != null) {
        val labelLeft = discCenter.x - labelRadius
        val labelTop = discCenter.y - labelRadius
        val labelPx = labelSide.roundToInt().coerceAtLeast(1)
        drawImage(
            image = label,
            dstOffset = IntOffset(labelLeft.roundToInt(), labelTop.roundToInt()),
            dstSize = IntSize(labelPx, labelPx),
            filterQuality = FilterQuality.High,
        )
    } else {
        drawCircle(
            color = Color(0xFF171717),
            radius = labelSide * 0.12f,
            center = discCenter,
        )
    }
    drawCircle(
        color = Color.Black.copy(alpha = 0.25f),
        radius = labelRadius,
        center = discCenter,
        style = Stroke(width = (side * 0.002f).coerceAtLeast(1f)),
    )
}
