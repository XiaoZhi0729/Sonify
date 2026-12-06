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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.NowPlayingCoverStyle
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode

/**
 * 封面样式三图选择器（「居中卡片」vs「全屏铺满」vs「黑胶唱片」），
 * 采用与「浅色 / 深色」主题选择器一致的 Apple 图示语言。
 */
@Composable
fun CoverStyleOptions(
    styleProvider: () -> NowPlayingCoverStyle,
    onStyleChange: (NowPlayingCoverStyle) -> Unit,
) {
    val currentStyle = styleProvider()
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 14.dp, start = 12.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
    ) {
        CoverStyleOption(
            selected = currentStyle == NowPlayingCoverStyle.Card,
            style = NowPlayingCoverStyle.Card,
            label = stringResource(id = R.string.settings_playback_cover_style_card),
            onSelect = {
                if (currentStyle != NowPlayingCoverStyle.Card) {
                    Vibrator.click(context)
                    onStyleChange(NowPlayingCoverStyle.Card)
                }
            }
        )
        CoverStyleOption(
            selected = currentStyle == NowPlayingCoverStyle.FullScreen,
            style = NowPlayingCoverStyle.FullScreen,
            label = stringResource(id = R.string.settings_playback_cover_style_fullscreen),
            onSelect = {
                if (currentStyle != NowPlayingCoverStyle.FullScreen) {
                    Vibrator.click(context)
                    onStyleChange(NowPlayingCoverStyle.FullScreen)
                }
            }
        )
        CoverStyleOption(
            selected = currentStyle == NowPlayingCoverStyle.Vinyl,
            style = NowPlayingCoverStyle.Vinyl,
            label = stringResource(id = R.string.settings_playback_cover_style_vinyl),
            onSelect = {
                if (currentStyle != NowPlayingCoverStyle.Vinyl) {
                    Vibrator.click(context)
                    onStyleChange(NowPlayingCoverStyle.Vinyl)
                }
            }
        )
    }
}

@Composable
private fun CoverStyleOption(
    selected: Boolean,
    style: NowPlayingCoverStyle,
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
        label = "coverOptionBorder"
    )
    val frameShape = remember { ContinuousRoundedRectangle(14.dp) }
    val playTriangle = remember { Path() }
    val isFullScreen = style == NowPlayingCoverStyle.FullScreen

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
                val padX = w * 0.16f
                val innerW = w - padX * 2f

                when (style) {
                    NowPlayingCoverStyle.FullScreen -> {
                        // 全屏铺满：上半部无缝撑满并渐变融入底色
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to accent.copy(alpha = 0.78f),
                                0.55f to accent.copy(alpha = 0.42f),
                                1f to Color.Transparent
                            ),
                            topLeft = Offset.Zero,
                            size = Size(w, h * 0.64f)
                        )
                    }

                    NowPlayingCoverStyle.Card -> {
                        // 居中卡片：圆角方正封面
                        drawRoundRect(
                            color = accent.copy(alpha = 0.72f),
                            topLeft = Offset(padX, h * 0.14f),
                            size = Size(innerW, innerW),
                            cornerRadius = CornerRadius(w * 0.10f)
                        )
                    }

                    NowPlayingCoverStyle.Vinyl -> {
                        // 黑胶唱片：圆盘主体 + 同心纹路 + 中心圆标
                        val discRadius = innerW * 0.51f
                        val discCenter = Offset(w * 0.5f, h * 0.14f + innerW * 0.5f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.84f),
                                    accent.copy(alpha = 0.62f),
                                    if (dark) Color(0xFF14151B) else Color(0xFF282B36),
                                ),
                                center = discCenter,
                                radius = discRadius * 1.15f,
                            ),
                            radius = discRadius,
                            center = discCenter,
                        )
                        val grooveColor = Color.White.copy(alpha = if (dark) 0.18f else 0.24f)
                        drawCircle(
                            color = grooveColor,
                            radius = discRadius * 0.80f,
                            center = discCenter,
                            style = Stroke(width = w * 0.012f),
                        )
                        drawCircle(
                            color = grooveColor.copy(alpha = 0.12f),
                            radius = discRadius * 0.60f,
                            center = discCenter,
                            style = Stroke(width = w * 0.010f),
                        )
                        drawCircle(
                            color = if (dark) Color(0xFFF3F4F8) else Color.White,
                            radius = discRadius * 0.37f,
                            center = discCenter,
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.85f),
                            radius = discRadius * 0.32f,
                            center = discCenter,
                        )
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.22f),
                            radius = discRadius * 0.37f,
                            center = discCenter,
                            style = Stroke(width = w * 0.010f),
                        )
                    }
                }

                // 歌名/进度条/播放按钮占位
                val textAlpha = if (dark || isFullScreen) 0.72f else 0.45f
                val barColor = if (isFullScreen && !dark) Color(0xFF20222A).copy(alpha = 0.55f) else onSurface.copy(alpha = textAlpha)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(padX, h * 0.64f),
                    size = Size(innerW * 0.72f, h * 0.045f),
                    cornerRadius = CornerRadius(h * 0.02f)
                )
                drawRoundRect(
                    color = barColor.copy(alpha = 0.45f),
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
                drawPath(playTriangle, color = barColor)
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

        CoverRadioDot(selected = selected)
    }
}

@Composable
private fun CoverRadioDot(selected: Boolean) {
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
