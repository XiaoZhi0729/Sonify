package yos.music.player.ui.widgets.effects.progressiveblur

import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow

internal data class PyramidLevelSpec(
    val downsample: Int,
    val passes: Int,
    val radius: Int,
    val effectiveBlurRadiusPx: Float
)

internal val SmoothPyramidLevels: Array<PyramidLevelSpec> = arrayOf(
    PyramidLevelSpec(downsample = 1, passes = 0, radius = 0, effectiveBlurRadiusPx = 0f),
    PyramidLevelSpec(downsample = 2, passes = 1, radius = 1, effectiveBlurRadiusPx = 3.7f),
    PyramidLevelSpec(downsample = 4, passes = 2, radius = 1, effectiveBlurRadiusPx = 10.2f),
    PyramidLevelSpec(downsample = 4, passes = 3, radius = 2, effectiveBlurRadiusPx = 21.2f),
    PyramidLevelSpec(downsample = 4, passes = 3, radius = 4, effectiveBlurRadiusPx = 38.5f),
    PyramidLevelSpec(downsample = 8, passes = 3, radius = 4, effectiveBlurRadiusPx = 77.1f),
    PyramidLevelSpec(downsample = 8, passes = 3, radius = 8, effectiveBlurRadiusPx = 146.1f),
    PyramidLevelSpec(downsample = 8, passes = 3, radius = 15, effectiveBlurRadiusPx = 266.5f)
)

internal class PixelBuffer(
    val pixels: IntArray,
    val width: Int,
    val height: Int
)

internal fun downsample2x(src: PixelBuffer): PixelBuffer {
    val sw = src.width.coerceAtLeast(1)
    val sh = src.height.coerceAtLeast(1)
    val dw = (sw / 2).coerceAtLeast(1)
    val dh = (sh / 2).coerceAtLeast(1)
    val srcPixels = src.pixels
    val dst = IntArray(dw * dh)
    for (dy in 0 until dh) {
        val sy0 = (dy * 2).coerceAtMost(sh - 1)
        val sy1 = (sy0 + 1).coerceAtMost(sh - 1)
        val row0 = sy0 * sw
        val row1 = sy1 * sw
        val dstRow = dy * dw
        for (dx in 0 until dw) {
            val sx0 = (dx * 2).coerceAtMost(sw - 1)
            val sx1 = (sx0 + 1).coerceAtMost(sw - 1)
            val c00 = srcPixels[row0 + sx0]
            val c10 = srcPixels[row0 + sx1]
            val c01 = srcPixels[row1 + sx0]
            val c11 = srcPixels[row1 + sx1]
            val r = (((c00 ushr 16) and 0xFF) + ((c10 ushr 16) and 0xFF) +
                ((c01 ushr 16) and 0xFF) + ((c11 ushr 16) and 0xFF) + 2) ushr 2
            val g = (((c00 ushr 8) and 0xFF) + ((c10 ushr 8) and 0xFF) +
                ((c01 ushr 8) and 0xFF) + ((c11 ushr 8) and 0xFF) + 2) ushr 2
            val b = ((c00 and 0xFF) + (c10 and 0xFF) +
                (c01 and 0xFF) + (c11 and 0xFF) + 2) ushr 2
            dst[dstRow + dx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    return PixelBuffer(dst, dw, dh)
}

internal fun boxBlurSeparable(
    pixels: IntArray,
    scratch: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    passes: Int
) {
    if (radius <= 0 || passes <= 0 || width <= 0 || height <= 0) return
    val div = 2 * radius + 1
    val halfDiv = div ushr 1
    repeat(passes) {
        for (y in 0 until height) {
            val rowOff = y * width
            val first = pixels[rowOff]
            var rSum = ((first ushr 16) and 0xFF) * (radius + 1)
            var gSum = ((first ushr 8) and 0xFF) * (radius + 1)
            var bSum = (first and 0xFF) * (radius + 1)
            for (k in 1..radius) {
                val c = pixels[rowOff + k.coerceAtMost(width - 1)]
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until width) {
                val r = (rSum + halfDiv) / div
                val g = (gSum + halfDiv) / div
                val b = (bSum + halfDiv) / div
                scratch[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                val addC = pixels[rowOff + (x + radius + 1).coerceAtMost(width - 1)]
                val subC = pixels[rowOff + (x - radius).coerceAtLeast(0)]
                rSum += ((addC ushr 16) and 0xFF) - ((subC ushr 16) and 0xFF)
                gSum += ((addC ushr 8) and 0xFF) - ((subC ushr 8) and 0xFF)
                bSum += (addC and 0xFF) - (subC and 0xFF)
            }
        }
        for (x in 0 until width) {
            val first = scratch[x]
            var rSum = ((first ushr 16) and 0xFF) * (radius + 1)
            var gSum = ((first ushr 8) and 0xFF) * (radius + 1)
            var bSum = (first and 0xFF) * (radius + 1)
            for (k in 1..radius) {
                val c = scratch[k.coerceAtMost(height - 1) * width + x]
                rSum += (c ushr 16) and 0xFF
                gSum += (c ushr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until height) {
                val r = (rSum + halfDiv) / div
                val g = (gSum + halfDiv) / div
                val b = (bSum + halfDiv) / div
                pixels[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                val addC = scratch[(y + radius + 1).coerceAtMost(height - 1) * width + x]
                val subC = scratch[(y - radius).coerceAtLeast(0) * width + x]
                rSum += ((addC ushr 16) and 0xFF) - ((subC ushr 16) and 0xFF)
                gSum += ((addC ushr 8) and 0xFF) - ((subC ushr 8) and 0xFF)
                bSum += (addC and 0xFF) - (subC and 0xFF)
            }
        }
    }
}

internal fun continuousPyramidLod(
    t: Float,
    maxBlurRadiusPx: Float,
    levelRadii: FloatArray,
    blurPower: Float
): Float {
    if (t <= 0f || maxBlurRadiusPx < 0.5f || levelRadii.size <= 1) return 0f
    val r = maxBlurRadiusPx * t.coerceIn(0f, 1f).pow(blurPower)
    if (r >= levelRadii.last()) return levelRadii.lastIndex.toFloat()
    if (r <= levelRadii[1]) return (r / levelRadii[1]).coerceIn(0f, 1f)
    for (k in 1 until levelRadii.lastIndex) {
        val rLo = levelRadii[k]
        val rHi = levelRadii[k + 1]
        if (r <= rHi) {
            return k + (ln((r / rLo).toDouble()) / ln((rHi / rLo).toDouble())).toFloat().coerceIn(0f, 1f)
        }
    }
    return levelRadii.lastIndex.toFloat()
}

private class HorizontalSampleTable(
    val bw: Int,
    val bh: Int,
    val x0: IntArray,
    val x1: IntArray,
    val fx: IntArray
)

private fun buildHorizontalSampleTable(widthPx: Int, bw: Int, bh: Int): HorizontalSampleTable {
    val x0 = IntArray(widthPx)
    val x1 = IntArray(widthPx)
    val fx = IntArray(widthPx)
    val maxX = (bw - 1).coerceAtLeast(0)
    val maxXf = maxX.toFloat()
    for (x in 0 until widthPx) {
        val u = ((x + 0.5f) * bw / widthPx - 0.5f).coerceIn(0f, maxXf)
        val ix0 = floor(u).toInt().coerceIn(0, maxX)
        x0[x] = ix0
        x1[x] = (ix0 + 1).coerceAtMost(maxX)
        fx[x] = ((u - ix0) * 256f + 0.5f).toInt().coerceIn(0, 256)
    }
    return HorizontalSampleTable(bw, bh, x0, x1, fx)
}

private fun sampleBilinearFixed(
    buf: IntArray,
    bw: Int,
    x0: Int,
    x1: Int,
    fx: Int,
    y0: Int,
    y1: Int,
    fy: Int
): Int {
    val row0 = y0 * bw
    val row1 = y1 * bw
    val c00 = buf[row0 + x0]
    val c10 = buf[row0 + x1]
    val c01 = buf[row1 + x0]
    val c11 = buf[row1 + x1]
    val invFx = 256 - fx
    val invFy = 256 - fy
    val w00 = invFx * invFy
    val w10 = fx * invFy
    val w01 = invFx * fy
    val w11 = fx * fy
    val r = (((c00 ushr 16) and 0xFF) * w00 + ((c10 ushr 16) and 0xFF) * w10 +
        ((c01 ushr 16) and 0xFF) * w01 + ((c11 ushr 16) and 0xFF) * w11 + 32768) ushr 16
    val g = (((c00 ushr 8) and 0xFF) * w00 + ((c10 ushr 8) and 0xFF) * w10 +
        ((c01 ushr 8) and 0xFF) * w01 + ((c11 ushr 8) and 0xFF) * w11 + 32768) ushr 16
    val b = ((c00 and 0xFF) * w00 + (c10 and 0xFF) * w10 +
        (c01 and 0xFF) * w01 + (c11 and 0xFF) * w11 + 32768) ushr 16
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * 共享可分离盒式高斯金字塔 + 逐像素连续三线性插值渐进模糊引擎。
 *
 * 按 `t = 1 - invTx[x] * invTy[y]` 计算局部模糊进度，供 2D（歌手页倒影）与 1D 纵向（推荐大卡）共用。
 */
internal fun applyPyramidProgressiveBlurPixels(
    pixels: IntArray,
    widthPx: Int,
    heightPx: Int,
    maxBlurRadiusPx: Float,
    blurPower: Float,
    invTx: FloatArray?,
    invTy: FloatArray
) {
    if (widthPx <= 0 || heightPx <= 0 || maxBlurRadiusPx < 0.5f || pixels.size < widthPx * heightPx) return

    var maxBuiltLevel = SmoothPyramidLevels.lastIndex
    for (k in 1 until SmoothPyramidLevels.size) {
        if (SmoothPyramidLevels[k].effectiveBlurRadiusPx >= maxBlurRadiusPx) {
            maxBuiltLevel = k
            break
        }
    }

    val base = PixelBuffer(pixels, widthPx, heightPx)
    val half = downsample2x(base)
    val quarter = if (maxBuiltLevel >= 2) downsample2x(half) else null
    val eighth = if (maxBuiltLevel >= 5) downsample2x(quarter!!) else null

    val scratch = IntArray(half.pixels.size)
    val levels = arrayOfNulls<PixelBuffer>(maxBuiltLevel + 1)
    for (k in 1..maxBuiltLevel) {
        val spec = SmoothPyramidLevels[k]
        val srcBuf = when (spec.downsample) {
            2 -> half
            4 -> quarter!!
            else -> eighth!!
        }
        val bufPixels = srcBuf.pixels.copyOf()
        boxBlurSeparable(bufPixels, scratch, srcBuf.width, srcBuf.height, spec.radius, spec.passes)
        levels[k] = PixelBuffer(bufPixels, srcBuf.width, srcBuf.height)
    }

    val levelRadii = FloatArray(maxBuiltLevel + 1) { SmoothPyramidLevels[it].effectiveBlurRadiusPx }
    val lodLut = FloatArray(1024) { i ->
        continuousPyramidLod(i / 1023f, maxBlurRadiusPx, levelRadii, blurPower)
            .coerceIn(0f, maxBuiltLevel.toFloat())
    }

    val halfTable = buildHorizontalSampleTable(widthPx, half.width, half.height)
    val quarterTable = quarter?.let { buildHorizontalSampleTable(widthPx, it.width, it.height) }
    val eighthTable = eighth?.let { buildHorizontalSampleTable(widthPx, it.width, it.height) }
    val levelTables = arrayOfNulls<HorizontalSampleTable>(maxBuiltLevel + 1)
    for (k in 1..maxBuiltLevel) {
        levelTables[k] = when (SmoothPyramidLevels[k].downsample) {
            2 -> halfTable
            4 -> quarterTable!!
            else -> eighthTable!!
        }
    }

    val levelY0 = IntArray(maxBuiltLevel + 1)
    val levelY1 = IntArray(maxBuiltLevel + 1)
    val levelFy = IntArray(maxBuiltLevel + 1)

    for (y in 0 until heightPx) {
        val invTY = invTy[y]
        if (invTx == null && invTY >= 1f) continue

        val pyCenter = y + 0.5f

        val halfMaxY = (half.height - 1).coerceAtLeast(0)
        val hv = (pyCenter * half.height / heightPx - 0.5f).coerceIn(0f, halfMaxY.toFloat())
        val hy0 = floor(hv).toInt().coerceIn(0, halfMaxY)
        val hy1 = (hy0 + 1).coerceAtMost(halfMaxY)
        val hfy = ((hv - hy0) * 256f + 0.5f).toInt().coerceIn(0, 256)

        var qy0 = 0
        var qy1 = 0
        var qfy = 0
        if (quarter != null) {
            val qMaxY = (quarter.height - 1).coerceAtLeast(0)
            val qv = (pyCenter * quarter.height / heightPx - 0.5f).coerceIn(0f, qMaxY.toFloat())
            qy0 = floor(qv).toInt().coerceIn(0, qMaxY)
            qy1 = (qy0 + 1).coerceAtMost(qMaxY)
            qfy = ((qv - qy0) * 256f + 0.5f).toInt().coerceIn(0, 256)
        }

        var ey0 = 0
        var ey1 = 0
        var efy = 0
        if (eighth != null) {
            val eMaxY = (eighth.height - 1).coerceAtLeast(0)
            val ev = (pyCenter * eighth.height / heightPx - 0.5f).coerceIn(0f, eMaxY.toFloat())
            ey0 = floor(ev).toInt().coerceIn(0, eMaxY)
            ey1 = (ey0 + 1).coerceAtMost(eMaxY)
            efy = ((ev - ey0) * 256f + 0.5f).toInt().coerceIn(0, 256)
        }

        for (k in 1..maxBuiltLevel) {
            when (SmoothPyramidLevels[k].downsample) {
                2 -> {
                    levelY0[k] = hy0; levelY1[k] = hy1; levelFy[k] = hfy
                }
                4 -> {
                    levelY0[k] = qy0; levelY1[k] = qy1; levelFy[k] = qfy
                }
                else -> {
                    levelY0[k] = ey0; levelY1[k] = ey1; levelFy[k] = efy
                }
            }
        }

        val rowOff = y * widthPx
        for (x in 0 until widthPx) {
            val t = if (invTx != null) 1f - invTx[x] * invTY else 1f - invTY
            if (t <= 0f) continue

            val scaledT = (t * 1023f).coerceIn(0f, 1023f)
            val lutIdx = scaledT.toInt().coerceAtMost(1022)
            val lutFrac = scaledT - lutIdx
            val lod = (lodLut[lutIdx] + (lodLut[lutIdx + 1] - lodLut[lutIdx]) * lutFrac)
                .coerceIn(0f, maxBuiltLevel.toFloat())

            val lo = lod.toInt().coerceIn(0, maxBuiltLevel - 1)
            val hi = lo + 1
            val alpha256 = ((lod - lo) * 256f + 0.5f).toInt().coerceIn(0, 256)
            val invAlpha256 = 256 - alpha256

            val cLo = if (lo == 0) {
                pixels[rowOff + x]
            } else {
                val tbl = levelTables[lo]!!
                sampleBilinearFixed(
                    levels[lo]!!.pixels, tbl.bw,
                    tbl.x0[x], tbl.x1[x], tbl.fx[x],
                    levelY0[lo], levelY1[lo], levelFy[lo]
                )
            }
            val tblHi = levelTables[hi]!!
            val cHi = sampleBilinearFixed(
                levels[hi]!!.pixels, tblHi.bw,
                tblHi.x0[x], tblHi.x1[x], tblHi.fx[x],
                levelY0[hi], levelY1[hi], levelFy[hi]
            )

            val r = (((cLo ushr 16) and 0xFF) * invAlpha256 + ((cHi ushr 16) and 0xFF) * alpha256 + 128) ushr 8
            val g = (((cLo ushr 8) and 0xFF) * invAlpha256 + ((cHi ushr 8) and 0xFF) * alpha256 + 128) ushr 8
            val b = ((cLo and 0xFF) * invAlpha256 + (cHi and 0xFF) * alpha256 + 128) ushr 8
            pixels[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}

/**
 * 1D 纵向渐进模糊：从 [blurStartY] 递增至 [blurEndY]（其下方保持最大模糊）。
 */
internal fun applyVerticalSmoothPyramidBlurPixels(
    pixels: IntArray,
    widthPx: Int,
    heightPx: Int,
    blurStartY: Float,
    blurEndY: Float,
    maxBlurRadiusPx: Float,
    blurPower: Float
) {
    if (widthPx <= 0 || heightPx <= 0) return
    val spanY = (blurEndY - blurStartY).coerceAtLeast(1f)
    val invTy = FloatArray(heightPx) { y ->
        val py = y + 0.5f
        val ty = ((py - blurStartY) / spanY).coerceIn(0f, 1f)
        1f - ty
    }
    applyPyramidProgressiveBlurPixels(
        pixels = pixels,
        widthPx = widthPx,
        heightPx = heightPx,
        maxBlurRadiusPx = maxBlurRadiusPx,
        blurPower = blurPower,
        invTx = null,
        invTy = invTy
    )
}
