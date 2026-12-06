package yos.music.player.ui.widgets.lyricshare

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Gainmap
import android.graphics.PorterDuff
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import yos.music.player.R
import yos.music.player.code.hdr.LyricHdr
import yos.music.player.data.libraries.SettingsLibrary

/** Ultra HDR 导出默认峰值增益：继承用户 HDR 强度并保底 1.85×，确保相册中文字通透发光且不过曝。 */
internal fun resolvePosterHdrGain(): Float {
    val configured = LyricHdr.targetBoostFor(SettingsLibrary.LyricHdrStrength)
    return configured.coerceIn(1.85f, LyricHdr.MaxBoost)
}

internal fun posterBitmapForExport(bitmap: Bitmap): Bitmap {
    check(!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0)
    // Compose capture 返回的像素可能仍由 RenderNode/Painter 引用，必须拷贝出独占软件位图后再导出。
    return checkNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, true))
}

/** JPEG 无透明通道：将卡片圆角外透明区域铺平为深色底衬。 */
private fun flattenPosterForJpeg(bitmap: Bitmap) {
    Canvas(bitmap).drawColor(0xFF15171B.toInt(), PorterDuff.Mode.DST_OVER)
    bitmap.setHasAlpha(false)
}

/** 仅对独占导出位图附加 Android 14+ Ultra HDR Gainmap。 */
@RequiresApi(34)
internal fun attachLyricsGainmap(
    bitmap: Bitmap,
    hdrMask: Bitmap? = null,
    hdrGain: Float = resolvePosterHdrGain(),
): Bitmap {
    check(!bitmap.isRecycled && bitmap.config == Bitmap.Config.ARGB_8888)
    val gainmapWidth = (bitmap.width + 1) / 2
    val gainmapHeight = (bitmap.height + 1) / 2
    val row = IntArray(bitmap.width)
    val maskRow = hdrMask?.let {
        check(it.width == bitmap.width && it.height == bitmap.height)
        IntArray(bitmap.width)
    }
    val gainmapContents = Bitmap.createBitmap(gainmapWidth, gainmapHeight, Bitmap.Config.ARGB_8888)
    val gainmapRow = IntArray(gainmapWidth)
    for (y in 0 until gainmapHeight) {
        val sourceY = (y * 2).coerceAtMost(bitmap.height - 1)
        bitmap.getPixels(row, 0, bitmap.width, 0, sourceY, bitmap.width, 1)
        if (maskRow != null) {
            hdrMask.getPixels(maskRow, 0, bitmap.width, 0, sourceY, bitmap.width, 1)
        }
        for (x in 0 until gainmapWidth) {
            val sourceX = (x * 2).coerceAtMost(bitmap.width - 1)
            val color = row[sourceX]
            val intensity = if (maskRow != null) {
                android.graphics.Color.alpha(maskRow[sourceX])
            } else {
                lyricsShareHdrGainmapIntensity(
                    red = android.graphics.Color.red(color),
                    green = android.graphics.Color.green(color),
                    blue = android.graphics.Color.blue(color),
                    y = sourceY,
                    height = bitmap.height,
                )
            }
            gainmapRow[x] = (0xFF shl 24) or (intensity shl 16) or (intensity shl 8) or intensity
        }
        gainmapContents.setPixels(gainmapRow, 0, gainmapWidth, 0, y, gainmapWidth, 1)
    }

    val safeGain = hdrGain.coerceIn(1.1f, LyricHdr.MaxBoost)
    bitmap.gainmap = Gainmap(gainmapContents).apply {
        setRatioMin(1f, 1f, 1f)
        setRatioMax(safeGain, safeGain, safeGain)
        setGamma(1f, 1f, 1f)
        setMinDisplayRatioForHdrTransition(1f)
        setDisplayRatioForFullHdr(safeGain.coerceAtLeast(1.01f))
    }
    return gainmapContents
}

internal fun compressShareBitmap(
    bitmap: Bitmap,
    format: LyricsShareImageFormat,
    output: OutputStream,
) {
    val compressed = when (format) {
        LyricsShareImageFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        LyricsShareImageFormat.ULTRA_HDR_JPEG -> {
            check(Build.VERSION.SDK_INT >= 34 && bitmap.gainmap != null)
            // Android 14+ 挂载 Gainmap 后使用 JPEG 压缩即自动输出标准 Ultra HDR (JPEG/R)。
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
        }
    }
    check(compressed) { "Bitmap compression failed for $format" }
}

internal fun <T> withShareExportBitmap(
    bitmap: Bitmap,
    format: LyricsShareImageFormat,
    hdrMask: Bitmap? = null,
    hdrGain: Float = resolvePosterHdrGain(),
    write: (Bitmap) -> T,
): Result<T> = runCatching {
    val software = posterBitmapForExport(bitmap)
    var gainmapContents: Bitmap? = null
    var softwareMask: Bitmap? = null
    try {
        if (Build.VERSION.SDK_INT >= 34) software.gainmap = null
        check(format != LyricsShareImageFormat.ULTRA_HDR_JPEG || Build.VERSION.SDK_INT >= 34)
        if (format == LyricsShareImageFormat.ULTRA_HDR_JPEG && Build.VERSION.SDK_INT >= 34) {
            flattenPosterForJpeg(software)
            val exportMask = hdrMask?.let { mask ->
                if (Build.VERSION.SDK_INT >= 26 && mask.config == Bitmap.Config.HARDWARE) {
                    checkNotNull(mask.copy(Bitmap.Config.ARGB_8888, false)).also { softwareMask = it }
                } else {
                    mask
                }
            }
            gainmapContents = attachLyricsGainmap(software, exportMask, hdrGain)
        }
        write(software)
    } finally {
        if (Build.VERSION.SDK_INT >= 34 && gainmapContents != null) {
            software.gainmap = null
            gainmapContents.takeIf { !it.isRecycled }?.recycle()
        }
        softwareMask?.takeIf { !it.isRecycled }?.recycle()
        if (!software.isRecycled) software.recycle()
    }
}

internal fun saveLyricsShareToDocument(
    context: Context,
    bitmap: Bitmap,
    uri: Uri,
    format: LyricsShareImageFormat,
    hdrMask: Bitmap? = null,
    hdrGain: Float = resolvePosterHdrGain(),
): Result<Unit> = withShareExportBitmap(bitmap, format, hdrMask, hdrGain) { software ->
    requireNotNull(context.contentResolver.openOutputStream(uri)).use { output ->
        compressShareBitmap(software, format, output)
    }
}

internal fun saveLyricsShareToGallery(
    context: Context,
    bitmap: Bitmap,
    format: LyricsShareImageFormat,
    hdrMask: Bitmap? = null,
    hdrGain: Float = resolvePosterHdrGain(),
): Result<Unit> = withShareExportBitmap(bitmap, format, hdrMask, hdrGain) { software ->
    val values = ContentValues().apply {
        put(
            MediaStore.Images.Media.DISPLAY_NAME,
            "${context.getString(R.string.lyrics_share_filename, System.currentTimeMillis())}.${format.extension}",
        )
        put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Sonify")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    try {
        requireNotNull(resolver.openOutputStream(uri)).use { output ->
            compressShareBitmap(software, format, output)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        }
    } catch (error: Throwable) {
        runCatching { resolver.delete(uri, null, null) }
        throw error
    }
}

internal fun shareLyricsShareImage(
    context: Context,
    bitmap: Bitmap,
    format: LyricsShareImageFormat,
    hdrMask: Bitmap? = null,
    hdrGain: Float = resolvePosterHdrGain(),
): Result<Uri> = withShareExportBitmap(bitmap, format, hdrMask, hdrGain) { software ->
    val directory = File(context.cacheDir, "shared_images").apply { mkdirs() }
    pruneOldSharedImages(directory, maxKeep = 8)
    val file = File(directory, "sonify_lyrics_${System.currentTimeMillis()}.${format.extension}")
    FileOutputStream(file).use { output ->
        compressShareBitmap(software, format, output)
    }
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun pruneOldSharedImages(directory: File, maxKeep: Int) {
    runCatching {
        val files = directory.listFiles()?.filter { it.isFile } ?: return
        if (files.size <= maxKeep) return
        files.sortedByDescending { it.lastModified() }
            .drop(maxKeep)
            .forEach { it.delete() }
    }
}
