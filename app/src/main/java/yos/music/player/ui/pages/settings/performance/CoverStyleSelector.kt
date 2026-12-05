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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode

/**
 * 封面样式双图选择器（「居中卡片」vs「全屏铺满」），
 * 采用与「浅色 / 深色」主题选择器一致的 Apple 图示语言，替代生硬的布尔开关。
 */
@Composable
fun CoverStyleOptions(
    isFullScreenProvider: () -> Boolean,
    onFullScreenChange: (Boolean) -> Unit,
) {
    val isFullScreen = isFullScreenProvider()
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        CoverStyleOption(
            selected = !isFullScreen,
            fullScreen = false,
            label = stringResource(id = R.string.settings_playback_cover_style_card),
            onSelect = {
                if (isFullScreen) {
                    Vibrator.click(context)
                    onFullScreenChange(false)
                }
            }
        )
        Spacer(modifier = Modifier.width(36.dp))
        CoverStyleOption(
            selected = isFullScreen,
            fullScreen = true,
            label = stringResource(id = R.string.settings_playback_cover_style_fullscreen),
            onSelect = {
                if (!isFullScreen) {
                    Vibrator.click(context)
                    onFullScreenChange(true)
                }
            }
        )
    }
}

@Composable
private fun CoverStyleOption(
    selected: Boolean,
    fullScreen: Boolean,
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

                if (fullScreen) {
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
                } else {
                    // 居中卡片：圆角方正封面
                    drawRoundRect(
                        color = accent.copy(alpha = 0.72f),
                        topLeft = Offset(padX, h * 0.14f),
                        size = Size(innerW, innerW),
                        cornerRadius = CornerRadius(w * 0.10f)
                    )
                }

                // 歌名/进度条/播放按钮占位
                val textAlpha = if (dark || fullScreen) 0.72f else 0.45f
                val barColor = if (fullScreen && !dark) Color(0xFF20222A).copy(alpha = 0.55f) else onSurface.copy(alpha = textAlpha)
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
            fontSize = 14.5.sp,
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
