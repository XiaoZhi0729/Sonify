package yos.music.player.ui.pages.settings.performance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.NowPlayingLyricLayoutStyle
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode

/**
 * 歌词页排版双图选择器（「经典顶部」vs「底部信息」），
 * 采用与 [CoverStyleOptions] 一致的 Apple 迷你机身图示语言。
 */
@Composable
fun LyricLayoutStyleOptions(
    styleProvider: () -> NowPlayingLyricLayoutStyle,
    onStyleChange: (NowPlayingLyricLayoutStyle) -> Unit,
) {
    val currentStyle = styleProvider()
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 14.dp, start = 12.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
    ) {
        LyricLayoutStyleOption(
            selected = currentStyle == NowPlayingLyricLayoutStyle.TopHeader,
            style = NowPlayingLyricLayoutStyle.TopHeader,
            label = stringResource(id = R.string.settings_playback_lyric_layout_top_header),
            onSelect = {
                if (currentStyle != NowPlayingLyricLayoutStyle.TopHeader) {
                    Vibrator.click(context)
                    onStyleChange(NowPlayingLyricLayoutStyle.TopHeader)
                }
            }
        )
        LyricLayoutStyleOption(
            selected = currentStyle == NowPlayingLyricLayoutStyle.BottomHeader,
            style = NowPlayingLyricLayoutStyle.BottomHeader,
            label = stringResource(id = R.string.settings_playback_lyric_layout_bottom_header),
            onSelect = {
                if (currentStyle != NowPlayingLyricLayoutStyle.BottomHeader) {
                    Vibrator.click(context)
                    onStyleChange(NowPlayingLyricLayoutStyle.BottomHeader)
                }
            }
        )
    }
}

@Composable
private fun LyricLayoutStyleOption(
    selected: Boolean,
    style: NowPlayingLyricLayoutStyle,
    label: String,
    onSelect: () -> Unit,
) {
    val dark = isFlamingoInDarkMode()
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val frameBg = if (dark) Color(0xFF1F212B) else Color(0xFFE7E9F0)
    val frameBorderColor by animateColorAsState(
        targetValue = if (selected) accent else onSurface.copy(alpha = if (dark) 0.14f else 0.10f),
        animationSpec = tween(180),
        label = "lyricLayoutOptionBorder"
    )
    val frameShape = remember { ContinuousRoundedRectangle(14.dp) }
    val playTriangle = remember { Path() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.RadioButton,
            onClick = onSelect
        )
    ) {
        Box(
            modifier = Modifier
                .width(64.dp)
                .height(112.dp)
                .clip(frameShape)
                .background(frameBg)
                .border(if (selected) 1.5.dp else 0.75.dp, frameBorderColor, frameShape)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val padX = w * 0.14f
                val innerW = w - padX * 2f
                val textAlpha = if (dark) 0.72f else 0.48f
                val primaryLine = onSurface.copy(alpha = textAlpha)
                val faintLine = onSurface.copy(alpha = if (dark) 0.24f else 0.20f)

                when (style) {
                    NowPlayingLyricLayoutStyle.TopHeader -> {
                        // 顶部小封面 + 歌名/歌手条
                        val coverSide = w * 0.22f
                        val headerTop = h * 0.12f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.78f),
                            topLeft = Offset(padX, headerTop),
                            size = Size(coverSide, coverSide),
                            cornerRadius = CornerRadius(w * 0.04f)
                        )
                        val textX = padX + coverSide + w * 0.07f
                        val textW = (w - padX - textX).coerceAtLeast(0f)
                        drawRoundRect(
                            color = primaryLine,
                            topLeft = Offset(textX, headerTop + coverSide * 0.18f),
                            size = Size(textW * 0.85f, h * 0.032f),
                            cornerRadius = CornerRadius(h * 0.015f)
                        )
                        drawRoundRect(
                            color = faintLine,
                            topLeft = Offset(textX, headerTop + coverSide * 0.60f),
                            size = Size(textW * 0.60f, h * 0.025f),
                            cornerRadius = CornerRadius(h * 0.012f)
                        )

                        // 中部歌词行（第 1 行为高亮当前句）
                        val lyricWidths = floatArrayOf(0.84f, 0.66f, 0.74f)
                        lyricWidths.forEachIndexed { idx, frac ->
                            val y = h * (0.33f + idx * 0.095f)
                            drawRoundRect(
                                color = if (idx == 0) primaryLine else faintLine,
                                topLeft = Offset(padX, y),
                                size = Size(innerW * frac, h * 0.042f),
                                cornerRadius = CornerRadius(h * 0.02f)
                            )
                        }
                    }

                    NowPlayingLyricLayoutStyle.BottomHeader -> {
                        // 顶部大面积歌词（第 2 行为高亮当前句）
                        val lyricWidths = floatArrayOf(0.70f, 0.88f, 0.62f, 0.76f)
                        lyricWidths.forEachIndexed { idx, frac ->
                            val y = h * (0.12f + idx * 0.095f)
                            drawRoundRect(
                                color = if (idx == 1) primaryLine else faintLine,
                                topLeft = Offset(padX, y),
                                size = Size(innerW * frac, h * 0.042f),
                                cornerRadius = CornerRadius(h * 0.02f)
                            )
                        }

                        // 底部紧凑小封面（更小一档）+ 歌名/歌手条，紧贴进度条正上方
                        val coverSide = w * 0.17f
                        val headerTop = h * 0.56f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.80f),
                            topLeft = Offset(padX, headerTop),
                            size = Size(coverSide, coverSide),
                            cornerRadius = CornerRadius(w * 0.038f)
                        )
                        val textX = padX + coverSide + w * 0.07f
                        val textW = (w - padX - textX).coerceAtLeast(0f)
                        drawRoundRect(
                            color = primaryLine,
                            topLeft = Offset(textX, headerTop + coverSide * 0.14f),
                            size = Size(textW * 0.82f, h * 0.030f),
                            cornerRadius = CornerRadius(h * 0.014f)
                        )
                        drawRoundRect(
                            color = faintLine,
                            topLeft = Offset(textX, headerTop + coverSide * 0.58f),
                            size = Size(textW * 0.56f, h * 0.024f),
                            cornerRadius = CornerRadius(h * 0.012f)
                        )
                    }
                }

                // 底部进度条与播放按钮（两种排版位置一致）
                drawRoundRect(
                    color = primaryLine.copy(alpha = 0.45f),
                    topLeft = Offset(padX, h * 0.73f),
                    size = Size(innerW, h * 0.03f),
                    cornerRadius = CornerRadius(h * 0.015f)
                )
                val cx = w * 0.5f
                val cy = h * 0.85f
                val r = w * 0.08f
                playTriangle.rewind()
                playTriangle.moveTo(cx - r * 0.45f, cy - r * 0.65f)
                playTriangle.lineTo(cx + r * 0.75f, cy)
                playTriangle.lineTo(cx - r * 0.45f, cy + r * 0.65f)
                playTriangle.close()
                drawPath(playTriangle, color = primaryLine)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = label,
            fontSize = 14.sp,
            lineHeight = 16.sp,
            color = onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        LyricLayoutRadioDot(selected = selected)
    }
}

@Composable
private fun LyricLayoutRadioDot(selected: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(accent)
    val dark = isFlamingoInDarkMode()
    val strokeColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.30f else 0.24f)

    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .border(
                width = if (selected) 0.dp else 1.5.dp,
                color = if (selected) Color.Transparent else strokeColor,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                painter = painterResource(id = R.drawable.ic_checkmark),
                contentDescription = null,
                tint = onPrimary,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}
