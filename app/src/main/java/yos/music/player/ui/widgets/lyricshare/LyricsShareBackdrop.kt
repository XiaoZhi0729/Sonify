package yos.music.player.ui.widgets.lyricshare

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImagePainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.widgets.effects.imageResolve
import yos.music.player.ui.widgets.effects.pearmesh.PearMeshState
import yos.music.player.ui.widgets.effects.pearmesh.renderPearSnapshot

@Immutable
internal data class LyricsShareBackdrop(
    val posterBitmap: Bitmap?,
    val footerBitmap: Bitmap?,
    val selectionBitmap: Bitmap?,
    val settled: Boolean,
)

@Composable
internal fun rememberLyricsShareBackdrop(
    artwork: Uri?,
    artworkState: AsyncImagePainter.State,
): LyricsShareBackdrop {
    val context = LocalContext.current
    val blurMultiplier = PearMeshState.blurMultiplierFor(SettingsLibrary.NowplayingBackgroundBlurStrength)
    var backdrop by remember(artwork, blurMultiplier) {
        mutableStateOf(
            LyricsShareBackdrop(
                posterBitmap = null,
                footerBitmap = null,
                selectionBitmap = null,
                settled = false,
            )
        )
    }
    LaunchedEffect(artworkState, artwork, blurMultiplier) {
        val drawable = when (artworkState) {
            is AsyncImagePainter.State.Success -> artworkState.result.drawable
            is AsyncImagePainter.State.Error -> ColorDrawable(android.graphics.Color.DKGRAY)
            is AsyncImagePainter.State.Loading -> {
                backdrop = backdrop.copy(settled = false)
                return@LaunchedEffect
            }
            AsyncImagePainter.State.Empty -> {
                if (artwork != null) {
                    backdrop = backdrop.copy(settled = false)
                    return@LaunchedEffect
                }
                ColorDrawable(android.graphics.Color.DKGRAY)
            }
        }
        backdrop = backdrop.copy(settled = false)
        val generated = withContext(Dispatchers.Default) {
            buildShareBackdropBitmaps(context, drawable, blurMultiplier)
        }
        backdrop = generated
    }
    return backdrop
}

private fun buildShareBackdropBitmaps(
    context: Context,
    drawable: Drawable,
    blurMultiplier: Float,
): LyricsShareBackdrop {
    val pear = renderPearBackdropFromDrawable(context, drawable, blurMultiplier)
    if (pear != null) {
        val footer = buildPearFooterBitmap(pear)
        val selection = buildSelectionGlowBitmap(pear)
        return LyricsShareBackdrop(
            posterBitmap = pear,
            footerBitmap = footer,
            selectionBitmap = selection,
            settled = true,
        )
    }
    val fallbackPoster = buildFallbackBlurredArtwork(context, drawable, footer = false)
    val fallbackFooter = buildFallbackBlurredArtwork(context, drawable, footer = true)
    val fallbackSelection = fallbackPoster?.let { buildSelectionGlowBitmap(it) }
    return LyricsShareBackdrop(
        posterBitmap = fallbackPoster,
        footerBitmap = fallbackFooter,
        selectionBitmap = fallbackSelection,
        settled = true,
    )
}

private fun renderPearBackdropFromDrawable(
    context: Context,
    drawable: Drawable,
    blurMultiplier: Float,
): Bitmap? {
    val borrowed = (drawable as? BitmapDrawable)?.bitmap
    var input: Bitmap? = null
    return try {
        input = when {
            borrowed?.isRecycled == true -> return null
            Build.VERSION.SDK_INT >= 26 && borrowed?.config == Bitmap.Config.HARDWARE ->
                borrowed.copy(Bitmap.Config.ARGB_8888, false)
            borrowed != null -> borrowed
            else -> drawable.toBitmap(512, 512, Bitmap.Config.ARGB_8888)
        }
        input?.let { renderPearSnapshot(context, it, blurMultiplier) }
    } catch (error: Throwable) {
        Log.w("LyricsShare", "PearMesh snapshot unavailable, falling back to Gaussian blur", error)
        null
    } finally {
        if (input !== borrowed && input != null && !input.isRecycled) {
            input.recycle()
        }
    }
}

/** 底部磨砂信息带：截取主画布底部 1/4 区域并覆盖柔和暗色雾面，确保曲目信息清晰可读。 */
private fun buildPearFooterBitmap(backdrop: Bitmap): Bitmap =
    Bitmap.createBitmap(256, 96, Bitmap.Config.ARGB_8888).also { output ->
        Canvas(output).apply {
            drawBitmap(
                backdrop,
                Rect(0, backdrop.height * 3 / 4, backdrop.width, backdrop.height),
                Rect(0, 0, output.width, output.height),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
            drawColor(0x4A1A1A1E)
        }
    }

/**
 * 选词卡片的连续流光底图：在 PearMesh 基础上略微柔和饱和度与亮度压暗，
 * 让 Apple Music 风格的选中卡片既有丰富专辑氛围色彩，又保证纯白粗体歌词在任何封面下都高对比清晰。
 */
private fun buildSelectionGlowBitmap(backdrop: Bitmap): Bitmap =
    Bitmap.createBitmap(backdrop.width, backdrop.height, Bitmap.Config.ARGB_8888).also { output ->
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix().apply { setSaturation(0.92f) }
            )
        }
        Canvas(output).apply {
            drawBitmap(backdrop, 0f, 0f, paint)
            drawColor(0x30141418)
        }
    }

private fun buildFallbackBlurredArtwork(
    context: Context,
    drawable: Drawable,
    footer: Boolean,
): Bitmap? {
    val sourceBitmap = (drawable as? BitmapDrawable)?.bitmap
    val inputBitmap = runCatching {
        when {
            sourceBitmap == null -> drawable.toBitmap(256, 256, Bitmap.Config.ARGB_8888)
            sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0 -> null
            Build.VERSION.SDK_INT >= 26 && sourceBitmap.config == Bitmap.Config.HARDWARE ->
                sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
            else -> sourceBitmap
        }
    }.getOrNull() ?: return null

    var sampled: Bitmap? = null
    var resolved: Bitmap? = null
    return try {
        val sample = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
        sampled = sample
        val side = minOf(inputBitmap.width, inputBitmap.height)
        val left = (inputBitmap.width - side) / 2
        val top = (inputBitmap.height - side) / 2
        Canvas(sample).drawBitmap(
            inputBitmap,
            Rect(left, top, left + side, top + side),
            Rect(0, 0, sample.width, sample.height),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        val mixed = imageResolve(context, sample)
        resolved = mixed
        val output = Bitmap.createBitmap(mixed.width, mixed.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix().apply { setSaturation(if (footer) 0.22f else 0.55f) }
            )
        }
        Canvas(output).apply {
            drawBitmap(mixed, 0f, 0f, paint)
            drawColor(if (footer) 0x99343338.toInt() else 0x7A10141C.toInt())
        }
        output
    } catch (_: Throwable) {
        null
    } finally {
        resolved?.takeIf { it !== inputBitmap && !it.isRecycled }?.recycle()
        sampled?.takeIf { it !== inputBitmap && !it.isRecycled }?.recycle()
        if (inputBitmap !== sourceBitmap && !inputBitmap.isRecycled) inputBitmap.recycle()
    }
}
