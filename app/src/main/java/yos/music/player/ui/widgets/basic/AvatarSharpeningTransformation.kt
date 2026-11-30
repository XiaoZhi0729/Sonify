package yos.music.player.ui.widgets.basic

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation

/**
 * 头像锐化：酷狗头像原图通常只有 165×165 左右，400 / 1080 档都是服务端插值放大，
 * 直接缩到 42dp 圆形头像上会显得发虚。这里在解码后做一遍温和的反锐化 + 轻微对比度提升，
 * 让边缘在小尺寸下更“立”，不改变构图与色彩。
 *
 * 只挂在头像请求上，封面 / 艺人图等其它图片链路不受影响。
 */
object AvatarSharpeningTransformation : Transformation {

    /** 锐化强度（四邻权重）：0 = 不锐化，越大边缘越硬。 */
    private const val SHARPEN_AMOUNT = 0.35f

    /** 对比度系数：1 = 不变；略大于 1 让淡彩头像在小尺寸上不至于糊成一片。 */
    private const val CONTRAST = 1.06f

    override val cacheKey: String = "avatar-sharpen-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 3 || h < 3) return input

        // 输入可能是硬件位图或不可变位图，先取一份可读的软件位图
        val src = if (input.config == Bitmap.Config.ARGB_8888 && input.isMutable) {
            input
        } else {
            input.copy(Bitmap.Config.ARGB_8888, true) ?: return input
        }

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)

        // 中心权重 1 + 4a、四邻权重 -a，权重和为 1：只增强边缘，不整体提亮
        val centerW = 1f + 4f * SHARPEN_AMOUNT

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                val c = pixels[idx]
                // 最外圈没有完整四邻，原样保留，避免边缘出现暗边
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) {
                    out[idx] = c
                    continue
                }
                val up = pixels[idx - w]
                val down = pixels[idx + w]
                val left = pixels[idx - 1]
                val right = pixels[idx + 1]

                val r = channel(c, up, down, left, right, 16, centerW)
                val g = channel(c, up, down, left, right, 8, centerW)
                val b = channel(c, up, down, left, right, 0, centerW)
                out[idx] = (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * 单通道处理：先按四邻做反锐化，再按 [CONTRAST] 以 128 为中心拉伸，最后夹到 0..255。
     */
    private fun channel(
        c: Int,
        up: Int,
        down: Int,
        left: Int,
        right: Int,
        shift: Int,
        centerW: Float
    ): Int {
        val cv = (c shr shift) and 0xFF
        val neighbors = ((up shr shift) and 0xFF) +
            ((down shr shift) and 0xFF) +
            ((left shr shift) and 0xFF) +
            ((right shr shift) and 0xFF)
        val sharp = cv * centerW - neighbors * SHARPEN_AMOUNT
        val contrasted = (sharp - 128f) * CONTRAST + 128f
        return contrasted.toInt().coerceIn(0, 255)
    }
}
