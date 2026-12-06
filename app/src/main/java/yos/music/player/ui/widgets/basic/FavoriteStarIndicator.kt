package yos.music.player.ui.widgets.basic

import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import yos.music.player.R
import yos.music.player.data.libraries.FavPlayListLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.repositories.FavoriteRepository
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.MusicSource
import yos.music.player.ui.navigation.LocalBackdropSecondaryText

/** 左侧留白槽星标尺寸：配合小尺寸光学优化矢量图，在 18–20dp 槽位中克制清晰。 */
internal val FavoriteStarSize: Dp = 10.dp

/** 允许渲染左侧星标的最小槽宽，避免无左留白的紧凑容器里与封面重叠。 */
internal val FavoriteStarMinGutter: Dp = 14.dp

private const val StarMinScale = 0.45f

private val FavoriteStarEnterSpring = spring<Float>(
    dampingRatio = 0.62f,
    stiffness = 520f,
)

private val FavoriteStarExitSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = 600f,
)

/**
 * 智能分区配色：
 * - 彩色沉浸详情页（提供 [LocalBackdropSecondaryText]）使用随背景取色的自适应次级色（保证 ≥4.5:1 对比度）；
 * - 普通黑/白底页面使用软件主题强调色 [primaryColor]。
 */
internal fun resolveFavoriteStarColor(
    backdropSecondaryColor: Color?,
    primaryColor: Color,
): Color = backdropSecondaryColor ?: primaryColor

/** 星标缩放映射：允许弹簧轻微过冲（progress > 1f），但禁止出现负缩放。 */
internal fun favoriteStarScale(progress: Float): Float =
    (StarMinScale + (1f - StarMinScale) * progress).coerceAtLeast(0f)

/** 星标透明度映射：严格钳制在 [0f, 1f]，避免弹簧过冲越界。 */
internal fun favoriteStarAlpha(progress: Float): Float = progress.coerceIn(0f, 1f)

private fun isSystemAnimatorEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) > 0f
}.getOrDefault(true)

/**
 * 单行精准收藏态订阅：
 * - [enabled] == false 时直接短路，零 Compose 状态订阅（用于「我喜欢」歌单等全收藏页面）；
 * - [enabled] == true 时通过 [derivedStateOf] 仅订阅本行歌曲的布尔结果，切换某首歌收藏时
 *   列表内其余数百行零重组，且本地/云端均走 O(1) HashSet 查找。
 */
@Composable
fun rememberIsSongFavorite(
    music: YosMediaItem,
    enabled: Boolean = true,
): Boolean {
    if (!enabled) return false
    val source = FavoriteRepository.sourceOf(music)
    val key = FavoriteRepository.favoriteKey(music) ?: return false
    val favoriteState = remember(source, key) {
        derivedStateOf {
            when (source) {
                MusicSource.KUGOU -> KugouRepository.favoriteHashes.value.contains(key as String)
                MusicSource.LOCAL -> FavPlayListLibrary.favUriSet.contains(key as Uri)
            }
        }
    }
    return favoriteState.value
}

/**
 * 歌曲行左侧留白槽的收藏五角星指示器（独立叶子 Composable）：
 * - 平时列表滚动与首次绑定直接落位（零闪烁、未收藏行零额外节点与 GPU 绘制开销）；
 * - 仅当同一首歌在当前屏幕现场切换收藏状态时，在 graphicsLayer 绘制层播放轻盈弹簧缩放淡入/收起，
 *   动效期间零逐帧重组，并尊重系统「减弱动态效果」；
 * - 放在 [SongSwipeableWrapper] 内部，右滑露出操作项时随歌曲行自然同步位移。
 */
@Composable
fun FavoriteStarGutter(
    music: YosMediaItem,
    gutterWidth: Dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (!enabled || gutterWidth < FavoriteStarMinGutter) return
    val isFavorite = rememberIsSongFavorite(music, enabled = true)
    val songKey = FavoriteRepository.favoriteKey(music) ?: return

    // 闲置静态快路径：首次绑定未收藏直接返回、已收藏直接静绘，零 Animatable / LaunchedEffect 分配；
    // 仅当同一首歌在当前屏幕现场切换收藏状态时才挂入弹簧过渡子组件。
    var settledFavorite by remember(songKey) { mutableStateOf(isFavorite) }
    var animating by remember(songKey) { mutableStateOf(false) }

    if (!animating && isFavorite == settledFavorite) {
        if (!isFavorite) return
        val tint = resolveFavoriteStarColor(
            backdropSecondaryColor = LocalBackdropSecondaryText.current?.meta()?.color,
            primaryColor = MaterialTheme.colorScheme.primary,
        )
        Box(
            modifier = modifier.width(gutterWidth),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_song_favorite_star),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(FavoriteStarSize),
            )
        }
        return
    }

    FavoriteStarAnimatedGutter(
        songKey = songKey,
        initialFavorite = settledFavorite,
        isFavorite = isFavorite,
        gutterWidth = gutterWidth,
        onAnimationStart = { animating = true },
        onAnimationSettled = { targetFavorite ->
            settledFavorite = targetFavorite
            animating = false
        },
        modifier = modifier,
    )
}

@Composable
private fun FavoriteStarAnimatedGutter(
    songKey: Any,
    initialFavorite: Boolean,
    isFavorite: Boolean,
    gutterWidth: Dp,
    onAnimationStart: () -> Unit,
    onAnimationSettled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val progress = remember(songKey) { Animatable(if (initialFavorite) 1f else 0f) }

    LaunchedEffect(songKey, isFavorite) {
        onAnimationStart()
        val target = if (isFavorite) 1f else 0f
        if (progress.value != target) {
            if (isSystemAnimatorEnabled(context)) {
                progress.animateTo(
                    targetValue = target,
                    animationSpec = if (isFavorite) FavoriteStarEnterSpring else FavoriteStarExitSpring,
                )
            } else {
                progress.snapTo(target)
            }
        }
        onAnimationSettled(isFavorite)
    }

    val tint = resolveFavoriteStarColor(
        backdropSecondaryColor = LocalBackdropSecondaryText.current?.meta()?.color,
        primaryColor = MaterialTheme.colorScheme.primary,
    )

    Box(
        modifier = modifier.width(gutterWidth),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_song_favorite_star),
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(FavoriteStarSize)
                .graphicsLayer {
                    val value = progress.value
                    val scale = favoriteStarScale(value)
                    scaleX = scale
                    scaleY = scale
                    alpha = favoriteStarAlpha(value)
                },
        )
    }
}
