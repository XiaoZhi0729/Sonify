package yos.music.player.ui.widgets.lyricshare

import android.graphics.Bitmap
import android.graphics.Paint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.kyant.capsule.ContinuousRoundedRectangle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import io.github.alexzhirkevich.cupertino.icons.CupertinoIcons
import io.github.alexzhirkevich.cupertino.icons.outlined.MusicNote
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.flow.first
import yos.music.player.ui.theme.HelloFontFamily
import yos.music.player.ui.theme.HelloTextFeatures

internal class LyricsShareCaptureController {
    internal var triggerCapture: (suspend () -> ImageBitmap)? = null

    suspend fun capture(ready: () -> Boolean = { true }): ImageBitmap {
        while (true) {
            snapshotFlow { ready() }.first { it }
            // 等待字体、封面与开关变更落入最新录制帧后再导出，确保预览与成图完全一致。
            withFrameNanos { }
            withFrameNanos { }
            if (ready()) {
                return checkNotNull(triggerCapture) { "Lyrics share preview is no longer attached" }.invoke()
            }
        }
    }
}

@Composable
internal fun rememberLyricsShareCaptureController(): LyricsShareCaptureController =
    remember { LyricsShareCaptureController() }

@Composable
internal fun LyricsShareCapturable(
    controller: LyricsShareCaptureController,
    modifier: Modifier = Modifier,
    renderToScreen: Boolean = true,
    content: @Composable () -> Unit,
) {
    val graphicsLayer = rememberGraphicsLayer()
    DisposableEffect(controller, graphicsLayer) {
        controller.triggerCapture = { graphicsLayer.toImageBitmap() }
        onDispose { controller.triggerCapture = null }
    }
    Box(
        modifier = modifier.drawWithContent {
            graphicsLayer.record { this@drawWithContent.drawContent() }
            if (renderToScreen) drawLayer(graphicsLayer)
        }
    ) {
        content()
    }
}

/**
 * Sonify 官方双段流光歌词卡片：
 * - 左上角：欢迎页同款手写体 "Sonify"（纯粹连笔，无多余边框徽章）
 * - 主视觉区：PearMesh 专辑流光渐变底 + 饱满粗体歌词（继承自定义字体/字重/译文/音译，支持 Android 14+ 真 HDR 发光字）
 * - 底部磨砂信息带：圆角封面 + 宽敞干净的歌名与歌手，右下角零杂物
 */
@Composable
internal fun LyricsShareCard(
    selectedLines: List<ISyncedLine>,
    title: String,
    artist: String,
    artworkPainter: Painter,
    backdropPainter: Painter?,
    footerBackdropPainter: Painter?,
    posterFormat: LyricsShareImageFormat,
    unknownTitle: String,
    unknownArtist: String,
    showTranslation: Boolean,
    showPhonetic: Boolean,
    fontFamily: FontFamily?,
    fontWeight: Int,
    fontScale: Float,
    hdrPreviewActive: Boolean = false,
    maskOnly: Boolean = false,
) {
    val textScale = lyricsShareFontScale(fontScale)
    val primaryText = if (maskOnly) Color.Transparent else Color.White
    val glyphColor = if (maskOnly) Color.White else primaryText
    val secondaryText = if (maskOnly) Color.Transparent else Color.White.copy(alpha = 0.68f)
    val textShadow = Shadow(
        color = Color.Black.copy(alpha = 0.36f),
        offset = Offset(0f, 2f),
        blurRadius = 6f,
    )
    val showLiveHdr = Build.VERSION.SDK_INT >= 34 &&
        !maskOnly &&
        hdrPreviewActive &&
        posterFormat == LyricsShareImageFormat.ULTRA_HDR_JPEG

    val posterCardShape = remember { ContinuousRoundedRectangle(24.dp) }
    val posterCoverShape = remember { ContinuousRoundedRectangle(11.dp) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(posterCardShape),
    ) {
        if (backdropPainter != null) {
            Image(
                painter = backdropPainter,
                contentDescription = null,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (maskOnly) 0f else 1f),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(if (maskOnly) Color.Transparent else Color(0xFF1A1C22))
            )
        }

        Column(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = 26.dp, end = 24.dp, bottom = 26.dp),
            ) {
                // 左上角：欢迎页同款手写体 "Sonify"（大写 S + 原始连笔 + 不设负字距 + 放开溢出裁剪，避免 f/y 降部与收尾连笔被切）
                Text(
                    text = "Sonify",
                    color = if (maskOnly) Color.Transparent else Color.White.copy(alpha = 0.90f),
                    fontFamily = HelloFontFamily,
                    fontSize = 27.sp,
                    lineHeight = 36.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Visible,
                    softWrap = false,
                    style = TextStyle(
                        fontFeatureSettings = HelloTextFeatures,
                        letterSpacing = 0.sp,
                        shadow = if (maskOnly) null else Shadow(
                            color = Color.Black.copy(alpha = 0.26f),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 4f,
                        ),
                    ),
                )

                Spacer(Modifier.height(20.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy((16 * textScale).dp),
                ) {
                    selectedLines.forEach { line ->
                        val mainText = line.shareText().trim()
                        if (mainText.isBlank()) return@forEach
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy((5 * textScale).dp),
                        ) {
                            val mainStyle = TextStyle(
                                color = glyphColor,
                                fontSize = (32 * textScale).sp,
                                lineHeight = (39 * textScale).sp,
                                fontFamily = fontFamily,
                                fontWeight = FontWeight(fontWeight.coerceIn(400, 900)),
                                letterSpacing = (-0.3).sp,
                                shadow = if (maskOnly) null else textShadow,
                            )
                            if (showLiveHdr && Build.VERSION.SDK_INT >= 34) {
                                LyricsShareHdrPreviewText(
                                    text = mainText,
                                    style = mainStyle,
                                    hdrGain = resolvePosterHdrGain(),
                                )
                            } else {
                                Text(text = mainText, style = mainStyle)
                            }

                            if (showPhonetic) {
                                line.sharePhonetic()?.trim()?.takeIf { it.isNotEmpty() }?.let { phonetic ->
                                    Text(
                                        text = phonetic,
                                        color = secondaryText,
                                        fontFamily = fontFamily,
                                        fontSize = (16 * textScale).sp,
                                        lineHeight = (21 * textScale).sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            if (showTranslation) {
                                line.shareTranslation()?.trim()?.takeIf { it.isNotEmpty() }?.let { translation ->
                                    Text(
                                        text = translation,
                                        color = secondaryText,
                                        fontFamily = fontFamily,
                                        fontSize = (17 * textScale).sp,
                                        lineHeight = (23 * textScale).sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 底部磨砂信息带：纯封面 + 歌名 + 歌手，宽敞克制
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (maskOnly) 0f else 1f),
            ) {
                if (footerBackdropPainter != null) {
                    Image(
                        painter = footerBackdropPainter,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color(0xFF282A30))
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                        .align(Alignment.TopCenter),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(posterCoverShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(
                                width = 0.6.dp,
                                color = Color.White.copy(alpha = 0.18f),
                                shape = posterCoverShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (artworkPainter is AsyncImagePainter && artworkPainter.state !is AsyncImagePainter.State.Success) {
                            Icon(
                                imageVector = CupertinoIcons.Outlined.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.60f),
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Image(
                                painter = artworkPainter,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = title.ifBlank { unknownTitle },
                            color = Color.White,
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = artist.ifBlank { unknownArtist },
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 16.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Android 14+ 实时 HDR 预览文字组件：
 * Android TextPaint 默认只输出 8-bit ARGB，通过给文字位图挂载局部 Gainmap 突破 SDR 亮度上限，
 * 在预览阶段就能直观看到 Ultra HDR 发光字效果。
 */
@RequiresApi(34)
@Composable
private fun LyricsShareHdrPreviewText(
    text: String,
    style: TextStyle,
    hdrGain: Float,
) {
    var layout by remember(text, style) { mutableStateOf<TextLayoutResult?>(null) }
    val glyphs = remember(layout, hdrGain) {
        layout?.let { createHdrGlyphBitmap(it, hdrGain) }
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    Text(
        text = text,
        style = style,
        onTextLayout = { layout = it },
        modifier = Modifier.drawWithContent {
            val ready = glyphs
            if (ready == null) {
                drawContent()
            } else {
                drawIntoCanvas {
                    it.nativeCanvas.drawBitmap(ready.bitmap, -ready.inset, -ready.inset, paint)
                }
            }
        },
    )
}

private data class HdrGlyphBitmap(val bitmap: Bitmap, val inset: Float)

@RequiresApi(34)
private fun createHdrGlyphBitmap(
    layout: TextLayoutResult,
    hdrGain: Float,
): HdrGlyphBitmap {
    val input = layout.layoutInput
    val shadow = input.style.shadow ?: Shadow.None
    val inset = ceil(
        maxOf(2f, shadow.blurRadius * 2f + maxOf(abs(shadow.offset.x), abs(shadow.offset.y)))
    ).toInt()
    val width = layout.size.width.coerceAtLeast(1) + inset * 2
    val height = layout.size.height.coerceAtLeast(1) + inset * 2
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap.asImageBitmap())
        canvas.translate(inset.toFloat(), inset.toFloat())
        layout.multiParagraph.paint(canvas, color = input.style.color, shadow = shadow)

        val maskCanvas = Canvas(mask.asImageBitmap())
        maskCanvas.translate(inset.toFloat(), inset.toFloat())
        layout.multiParagraph.paint(maskCanvas, color = Color.White, shadow = Shadow.None)

        attachLyricsGainmap(bitmap, mask, hdrGain)
        return HdrGlyphBitmap(bitmap, inset.toFloat())
    } finally {
        mask.recycle()
    }
}
