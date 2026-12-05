package yos.music.player.ui.widgets.mochi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.AvatarSharpeningTransformation

/**
 * Mochi 圆形头像组件（对齐 Apple / Sonify 头像质感）：
 * - 有有效 [url] 时加载真实头像并带锐化与淡入；
 * - 无头像或加载失败时平滑回退到柔和配色首字母圆块；
 * - 支持外环镂空描边（[ringColor] + [ringWidth]），便于在叠层头像组中与底色融为一体。
 */
@Composable
fun MochiAvatar(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    ringColor: Color = Color.Transparent,
    ringWidth: Dp = 0.dp,
) {
    val context = LocalContext.current
    val isDark = isFlamingoInDarkMode()
    val accent = MaterialTheme.colorScheme.primary
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "听"
    var failed by remember(url) { mutableStateOf(false) }
    val showImage = !url.isNullOrBlank() && !failed
    val fallbackBg = remember(accent, isDark) {
        accent.copy(alpha = if (isDark) 0.24f else 0.14f)
    }
    val subtleRing = if (ringWidth > 0.dp) ringColor else {
        if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    }
    val effectiveRingWidth = if (ringWidth > 0.dp) ringWidth else 0.5.dp

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(fallbackBg)
            .border(effectiveRingWidth, subtleRing, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (showImage) {
            AsyncImage(
                model = remember(url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(true)
                        .precision(Precision.INEXACT)
                        .size(160)
                        .transformations(AvatarSharpeningTransformation)
                        .build()
                },
                contentDescription = name,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .border(effectiveRingWidth, subtleRing, CircleShape),
            )
        } else {
            Text(
                text = initial,
                color = accent,
                fontSize = (size.value * 0.4f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Mochi 叠层头像组（Apple SharePlay / 协作歌单同款紧凑次级在线成员展示）：
 * - 最多平铺 [maxVisible] 个微重叠圆头像，每个头像带与底面一致的镂空描边；
 * - 若真实总数 [totalCount] 超过可见数量，末尾自动追加柔和 `+N` 计数圆徽标。
 */
@Composable
fun MochiAvatarStack(
    avatars: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    totalCount: Int = avatars.size,
    maxVisible: Int = 4,
    avatarSize: Dp = 24.dp,
    overlap: Dp = 7.dp,
    ringColor: Color = if (isFlamingoInDarkMode()) Color(0xFF2C2C2E) else Color.White,
    ringWidth: Dp = 1.8.dp,
) {
    if (avatars.isEmpty()) return
    val visible = avatars.take(maxVisible)
    val overflow = (maxOf(totalCount, avatars.size) - visible.size).coerceAtLeast(0)
    val slotCount = visible.size + if (overflow > 0) 1 else 0
    val step = (avatarSize - overlap).coerceAtLeast(8.dp)
    val totalWidth = avatarSize + step * (slotCount - 1)
    val isDark = isFlamingoInDarkMode()

    Box(
        modifier = modifier.width(totalWidth),
        contentAlignment = Alignment.CenterStart,
    ) {
        visible.forEachIndexed { index, (url, name) ->
            MochiAvatar(
                url = url,
                name = name,
                size = avatarSize,
                ringColor = ringColor,
                ringWidth = ringWidth,
                modifier = Modifier
                    .offset(x = step * index)
                    .zIndex((slotCount - index).toFloat()),
            )
        }
        if (overflow > 0) {
            Box(
                modifier = Modifier
                    .offset(x = step * visible.size)
                    .zIndex(0f)
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA))
                    .border(ringWidth, ringColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+${overflow.coerceAtMost(99)}",
                    fontSize = (avatarSize.value * 0.36f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    maxLines = 1,
                )
            }
        }
    }
}
