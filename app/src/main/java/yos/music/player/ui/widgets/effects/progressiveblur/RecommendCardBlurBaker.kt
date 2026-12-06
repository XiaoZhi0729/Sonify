package yos.music.player.ui.widgets.effects.progressiveblur

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.hardware.HardwareBuffer
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 推荐大卡（220dp × 296dp）底部渐进模糊烘焙器。
 *
 * 与歌手页 [yos.music.player.ui.pages.library.artists.ArtistHeroReflection] 同源：
 * 1. API 33+ 走 HardwareRenderer + AGSL 32 点黄金角抖动渐进模糊 + 8 点小半径去噪；
 * 2. API 23–32 走共享可分离盒式高斯金字塔 + 逐像素连续三线性插值。
 *
 * 为保证卡片顶部始终维持原生 Coil 封面锐度并降低内存占用，内部在全卡尺寸（330×444）上完成
 * 居中 Crop 与跨区域模糊采样后，仅裁剪输出底部 40.5%（y = 0.595..1.00，约 330×180 px）渐进模糊条带，
 * 并在条带最顶端施加柔和 DST_IN 羽化过渡，确保与底层清晰封面无缝衔接。
 */
internal object RecommendCardBlurBaker {

    /** 配方版本号：调整模糊曲线、裁剪区间或半径时递增以自动失效旧磁盘缓存。 */
    const val RECIPE_VERSION = 3

    const val BAKE_WIDTH_PX = 330
    const val BAKE_HEIGHT_PX = 444

    // 对齐 Cirro 倒影模糊斜坡：起点 180/288 = 0.625，终点 288/288 = 1.00（模糊路径长度 37.5%），
    // 曲线幂次 1.5，最大半径按 32dp / 216dp 折算到 330px 约 48px。
    const val BLUR_START_FRACTION = 0.625f
    const val BLUR_END_FRACTION = 1.00f
    const val STRIP_TOP_FRACTION = 0.595f
    const val STRIP_HEIGHT_FRACTION = 1f - STRIP_TOP_FRACTION
    private const val STRIP_FADE_FRACTION = 0.07f

    const val BLUR_POWER = 1.5f
    const val MAX_BLUR_RADIUS_PX = 48f

    fun bakeBottomProgressiveBlur(src: Bitmap): Bitmap {
        val safeSrc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && src.config == Bitmap.Config.HARDWARE) {
            src.copy(Bitmap.Config.ARGB_8888, false) ?: src
        } else {
            src
        }
        val shouldRecycleSafeSrc = safeSrc !== src
        try {
            val widthPx = BAKE_WIDTH_PX
            val heightPx = BAKE_HEIGHT_PX
            val fullBaked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching {
                    RecommendCardBlurApi33.bake(
                        src = safeSrc,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        blurStartY = heightPx * BLUR_START_FRACTION,
                        blurEndY = heightPx * BLUR_END_FRACTION,
                        maxBlurRadiusPx = MAX_BLUR_RADIUS_PX,
                        blurPower = BLUR_POWER
                    )
                }.getOrNull() ?: bakeWithPyramidFallback(safeSrc, widthPx, heightPx)
            } else {
                bakeWithPyramidFallback(safeSrc, widthPx, heightPx)
            }

            val stripTopPx = (heightPx * STRIP_TOP_FRACTION).roundToInt().coerceIn(0, heightPx - 1)
            val stripHeightPx = (heightPx - stripTopPx).coerceAtLeast(1)
            val strip = Bitmap.createBitmap(fullBaked, 0, stripTopPx, widthPx, stripHeightPx)
            if (strip !== fullBaked) {
                runCatching { fullBaked.recycle() }
            }
            return applyTopEdgeFeather(strip)
        } finally {
            if (shouldRecycleSafeSrc) {
                runCatching { safeSrc.recycle() }
            }
        }
    }

    private fun bakeWithPyramidFallback(src: Bitmap, widthPx: Int, heightPx: Int): Bitmap {
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawCenterCroppedCover(canvas, src, widthPx, heightPx)
        val pixels = IntArray(widthPx * heightPx)
        out.getPixels(pixels, 0, widthPx, 0, 0, widthPx, heightPx)
        applyVerticalSmoothPyramidBlurPixels(
            pixels = pixels,
            widthPx = widthPx,
            heightPx = heightPx,
            blurStartY = heightPx * BLUR_START_FRACTION,
            blurEndY = heightPx * BLUR_END_FRACTION,
            maxBlurRadiusPx = MAX_BLUR_RADIUS_PX,
            blurPower = BLUR_POWER
        )
        out.setPixels(pixels, 0, widthPx, 0, 0, widthPx, heightPx)
        return out
    }

    private fun applyTopEdgeFeather(strip: Bitmap): Bitmap {
        val out = if (strip.isMutable) strip else {
            val copy = runCatching { strip.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return strip
            runCatching { strip.recycle() }
            copy
        }
        val fadeHeight = (out.height * STRIP_FADE_FRACTION).coerceAtLeast(4f)
        val canvas = Canvas(out)
        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, 0f, fadeHeight,
                0x00FFFFFF, 0xFFFFFFFF.toInt(),
                android.graphics.Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        canvas.drawRect(0f, 0f, out.width.toFloat(), fadeHeight, fadePaint)
        fadePaint.xfermode = null
        fadePaint.shader = null
        return out
    }
}

internal fun drawCenterCroppedCover(
    canvas: Canvas,
    src: Bitmap,
    targetWidthPx: Int,
    targetHeightPx: Int
) {
    val sw = src.width.coerceAtLeast(1)
    val sh = src.height.coerceAtLeast(1)
    val tw = targetWidthPx.toFloat().coerceAtLeast(1f)
    val th = targetHeightPx.toFloat().coerceAtLeast(1f)
    val scale = maxOf(tw / sw, th / sh)
    val dw = sw * scale
    val dh = sh * scale
    val cropOffsetX = (tw - dw) / 2f
    val cropOffsetY = (th - dh) / 2f

    val srcLeft = ceil(((-cropOffsetX) / dw * sw).coerceIn(0f, sw.toFloat())).toInt()
        .coerceIn(0, sw - 1)
    val srcRight = floor(((tw - cropOffsetX) / dw * sw).coerceIn(0f, sw.toFloat())).toInt()
        .coerceIn(srcLeft + 1, sw)
    val srcTop = ceil(((-cropOffsetY) / dh * sh).coerceIn(0f, sh.toFloat())).toInt()
        .coerceIn(0, sh - 1)
    val srcBottom = floor(((th - cropOffsetY) / dh * sh).coerceIn(0f, sh.toFloat())).toInt()
        .coerceIn(srcTop + 1, sh)

    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    canvas.drawBitmap(
        src,
        Rect(srcLeft, srcTop, srcRight, srcBottom),
        android.graphics.RectF(0f, 0f, tw, th),
        paint
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object RecommendCardBlurApi33 {
    fun bake(
        src: Bitmap,
        widthPx: Int,
        heightPx: Int,
        blurStartY: Float,
        blurEndY: Float,
        maxBlurRadiusPx: Float,
        blurPower: Float
    ): Bitmap {
        val blurShader = RuntimeShader(CARD_PROGRESSIVE_BLUR_SHADER).apply {
            setFloatUniform("layerSize", widthPx.toFloat(), heightPx.toFloat())
            setFloatUniform("blurStart", blurStartY)
            setFloatUniform("blurEnd", blurEndY)
            setFloatUniform("maxRadius", maxBlurRadiusPx)
            setFloatUniform("blurPower", blurPower)
        }
        val denoiseShader = RuntimeShader(CARD_DENOISE_SHADER).apply {
            setFloatUniform("layerSize", widthPx.toFloat(), heightPx.toFloat())
            setFloatUniform("blurStart", blurStartY)
            setFloatUniform("blurEnd", blurEndY)
            setFloatUniform("maxRadius", maxBlurRadiusPx)
            setFloatUniform("blurPower", blurPower)
        }
        val node = RenderNode("recommendCardBlurBake").apply { setPosition(0, 0, widthPx, heightPx) }
        val canvas = node.beginRecording(widthPx, heightPx)
        drawCenterCroppedCover(canvas, src, widthPx, heightPx)
        node.endRecording()

        val blurEffect = RenderEffect.createRuntimeShaderEffect(blurShader, "content")
        val denoiseEffect = RenderEffect.createRuntimeShaderEffect(denoiseShader, "content")
        node.setRenderEffect(RenderEffect.createChainEffect(blurEffect, denoiseEffect))

        val renderer = HardwareRenderer()
        val reader = android.media.ImageReader.newInstance(
            widthPx, heightPx, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE
        )
        try {
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            var image: android.media.Image? = null
            val deadline = android.os.SystemClock.uptimeMillis() + 3000
            while (image == null && android.os.SystemClock.uptimeMillis() < deadline) {
                image = reader.acquireLatestImage()
                if (image == null) Thread.sleep(4)
            }
            val hardwareBuffer = image?.hardwareBuffer
                ?: throw IllegalStateException("card blur bake: no image from HardwareRenderer")
            val bitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, ColorSpace.get(ColorSpace.Named.SRGB))
                ?: throw IllegalStateException("card blur bake: wrapHardwareBuffer failed")
            val software = bitmap.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw IllegalStateException("card blur bake: copy to ARGB_8888 failed")
            bitmap.recycle()
            image.close()
            return software
        } finally {
            renderer.setSurface(null)
            renderer.destroy()
            reader.close()
        }
    }
}

private const val CARD_PROGRESSIVE_BLUR_SHADER = """
uniform shader content;
uniform float2 layerSize;
uniform float blurStart;
uniform float blurEnd;
uniform float maxRadius;
uniform float blurPower;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 coord) {
    float2 bounds = max(layerSize - 1.0, float2(0.0));
    float spanY = max(blurEnd - blurStart, 1.0);
    float t = clamp((coord.y - blurStart) / spanY, 0.0, 1.0);
    float radius = maxRadius * pow(t, blurPower);
    if (radius < 0.5) {
        return content.eval(clamp(coord, float2(0.0), bounds));
    }
    float h = hash12(coord);
    float2 dir = float2(cos(h * 6.2831853), sin(h * 6.2831853));
    float2 g = float2(cos(2.39996323), sin(2.39996323));
    half4 sum = half4(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 32; i++) {
        float fi = float(i);
        float ff = (fi + 0.5) / 32.0;
        float r = radius * sqrt(ff);
        r *= 0.90 + 0.20 * fract(h * 93.9898 + fi * 0.7548776662);
        float2 o = dir * r;
        float w = exp(-ff / 0.85);
        half4 c = content.eval(clamp(coord + o, float2(0.0), bounds));
        sum += c * w;
        wsum += w;
        dir = float2(dir.x * g.x - dir.y * g.y, dir.x * g.y + dir.y * g.x);
    }
    return wsum < 0.0001 ? content.eval(clamp(coord, float2(0.0), bounds)) : sum / wsum;
}
"""

private const val CARD_DENOISE_SHADER = """
uniform shader content;
uniform float2 layerSize;
uniform float blurStart;
uniform float blurEnd;
uniform float maxRadius;
uniform float blurPower;

half4 main(float2 coord) {
    float2 bounds = max(layerSize - 1.0, float2(0.0));
    float spanY = max(blurEnd - blurStart, 1.0);
    float t = clamp((coord.y - blurStart) / spanY, 0.0, 1.0);
    float r = maxRadius * pow(t, blurPower) * 0.18;
    float2 c0 = clamp(coord, float2(0.0), bounds);
    if (r < 0.4) {
        return content.eval(c0);
    }
    half4 sum = content.eval(c0);
    float wsum = 1.0;
    float2 dir = float2(1.0, 0.0);
    float2 g = float2(cos(0.7853981634), sin(0.7853981634));
    for (int i = 0; i < 8; i++) {
        float2 sc = clamp(coord + dir * r, float2(0.0), bounds);
        sum += content.eval(sc);
        wsum += 1.0;
        dir = float2(dir.x * g.x - dir.y * g.y, dir.x * g.y + dir.y * g.x);
    }
    return sum / wsum;
}
"""
