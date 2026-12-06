package yos.music.player.ui.pages.settings.performance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import kotlinx.coroutines.isActive
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.NowPlayingCoverStyle
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.placeholderMusicArtworkRes
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.effects.dropShadow
import yos.music.player.ui.widgets.effects.pearmesh.isPearMeshSupported
import yos.music.player.ui.widgets.vinyl.LocalPlayerVinylState
import yos.music.player.ui.widgets.vinyl.VinylTargetAngularSpeedDegPerSec
import yos.music.player.ui.widgets.vinyl.rememberPreviewVinylPainter
import kotlin.math.cos
import kotlin.math.sin

/**
 * 音乐播放页顶部实时微缩预览舞台：
 *
 * 将「全屏封面 / 动态封面 / 背景效果 / 隐藏状态栏 / 高潮标记 / 音量条 / 评论入口」
 * 全部以直观的空间反馈实时呈现，避免进页直接面对一堵纯开关列表。
 */
@Composable
fun NowPlayingPreviewCard() {
    val context = LocalContext.current
    val dark = isFlamingoInDarkMode()
    val coverStyle = SettingsLibrary.nowPlayingCoverStyle
    val fullScreen = coverStyle == NowPlayingCoverStyle.FullScreen
    val vinylMode = coverStyle == NowPlayingCoverStyle.Vinyl
    val dynamicCover = SettingsLibrary.NowPlayingDynamicCover
    val showVolumeBar = SettingsLibrary.NowPlayingShowVolumeBar
    val showComments = SettingsLibrary.NowPlayingShowCommentsEntry
    val showClimaxMark = SettingsLibrary.NowPlayingShowClimaxMark
    val hideStatusBar = SettingsLibrary.NowPlayingAutoHideStatusBar
    val bgEffect = SettingsLibrary.NowplayingBackgroundEffect
    val meshSupported = isPearMeshSupported(context)
    val isMesh = bgEffect &&
        SettingsLibrary.NowplayingBackgroundMode == SettingsLibrary.BACKGROUND_MODE_MESH &&
        meshSupported
    val isDrift = bgEffect && !isMesh

    val accent = MaterialTheme.colorScheme.primary
    val stageShape = ContinuousRoundedRectangle(22.dp)
    val stageBg = if (dark) Color(0xFF16171D) else Color(0xFFECEEF3)
    val stageBorder = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

    val phoneShape = ContinuousRoundedRectangle(26.dp)
    val currentTrack = MediaController.musicPlaying.value
    val artworkUri = MediaViewModelObject.bitmap.value
    val trackTitle = currentTrack?.title?.takeIf { it.isNotBlank() }
        ?: stringResource(id = R.string.settings_playback_preview_sample_title)
    val trackArtist = currentTrack?.artists?.takeIf { it.isNotBlank() }
        ?: stringResource(id = R.string.settings_playback_preview_sample_artist)

    val orbPrimaryColor by animateColorAsState(
        targetValue = when {
            isMesh -> accent.copy(alpha = 0.55f)
            isDrift -> accent.copy(alpha = 0.34f)
            else -> Color.Transparent
        },
        animationSpec = tween(320),
        label = "orbPrimary"
    )
    val orbSecondaryColor by animateColorAsState(
        targetValue = when {
            isMesh -> Color(0xFF6B5CE7).copy(alpha = 0.45f)
            isDrift -> Color(0xFF3A7BD5).copy(alpha = 0.25f)
            else -> Color.Transparent
        },
        animationSpec = tween(320),
        label = "orbSecondary"
    )

    val baseDensity = LocalDensity.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(stageShape)
            .background(stageBg)
            .border(0.75.dp, stageBorder, stageShape)
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        // 微缩手机模型保持固定几何比例，不受系统大字体倍率的纵向撑开挤压
        CompositionLocalProvider(
            LocalDensity provides Density(density = baseDensity.density, fontScale = 1f)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .width(188.dp)
                    .height(308.dp)
                    .clip(phoneShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1F212B),
                                Color(0xFF111218),
                            )
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.14f), phoneShape)
            ) {
                val phoneWidth = maxWidth

                // 1. 背景动态氛围层（仅开启漂移/流体网格时挂载无限动画，关闭态零帧消耗）
                if (isDrift || isMesh) {
                    PreviewAnimatedBackdrop(
                        isMesh = isMesh,
                        orbPrimaryColor = orbPrimaryColor,
                        orbSecondaryColor = orbSecondaryColor,
                    )
                }

                // 2. 全屏静态封面（铺满上部分，带底部渐隐过渡）
                val fullCoverAlpha by animateFloatAsState(
                    targetValue = if (fullScreen) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 360f),
                    label = "fullCoverAlpha"
                )
                if (fullCoverAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(198.dp)
                            .alpha(fullCoverAlpha)
                    ) {
                        PreviewArtworkImage(
                            artworkUri = artworkUri,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.12f),
                                        0.55f to Color.Transparent,
                                        1f to Color(0xFF111218)
                                    )
                                )
                        )
                    }
                }

                // 3. 播放页内容层
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 顶部状态栏（受「隐藏状态栏」开关控制）
                    AnimatedVisibility(
                        visible = !hideStatusBar,
                        enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                        exit = fadeOut(tween(160)) + shrinkVertically(tween(200)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "9:41",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(width = 8.dp, height = 4.dp)
                                        .clip(Capsule())
                                        .background(Color.White.copy(alpha = 0.72f))
                                )
                                Box(
                                    Modifier
                                        .size(width = 11.dp, height = 5.dp)
                                        .clip(ContinuousRoundedRectangle(2.dp))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.75f), ContinuousRoundedRectangle(2.dp))
                                        .padding(1.dp)
                                        .background(Color.White.copy(alpha = 0.85f))
                                )
                            }
                        }
                    }

                    // 顶部抓取把手
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(3.dp)
                            .clip(Capsule())
                            .background(Color.White.copy(alpha = 0.28f))
                    )

                    // 居中卡片封面区（全屏封面时平滑收起，保持统一容器避免高度跳变）
                    val cardArtworkSize by animateDpAsState(
                        targetValue = if (fullScreen) 0.dp else (phoneWidth - 52.dp),
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
                        label = "cardArtworkSize"
                    )
                    val cardSpacerTop by animateDpAsState(
                        targetValue = if (fullScreen) 128.dp else 12.dp,
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
                        label = "cardSpacerTop"
                    )

                    Spacer(modifier = Modifier.height(cardSpacerTop))

                    if (cardArtworkSize > 1.dp) {
                        val vinylAlpha by animateFloatAsState(
                            targetValue = if (vinylMode) 1f else 0f,
                            animationSpec = tween(240),
                            label = "previewVinylAlpha"
                        )
                        Box(
                            modifier = Modifier.size(cardArtworkSize),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (vinylAlpha < 0.99f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(1f - vinylAlpha)
                                        .clip(ContinuousRoundedRectangle(12.dp))
                                        .border(
                                            0.75.dp,
                                            Color.White.copy(alpha = 0.14f),
                                            ContinuousRoundedRectangle(12.dp)
                                        )
                                ) {
                                    PreviewArtworkImage(
                                        artworkUri = artworkUri,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            if (vinylAlpha > 0.01f) {
                                val sharedVinyl = LocalPlayerVinylState.current
                                val previewRotation = remember { mutableFloatStateOf(sharedVinyl?.rotation?.floatValue ?: 0f) }
                                LaunchedEffect(vinylMode) {
                                    if (!vinylMode) return@LaunchedEffect
                                    var prev: Long? = null
                                    while (isActive) {
                                        withFrameNanos { now ->
                                            prev?.let {
                                                val dt = ((now - it) / 1_000_000_000f).coerceIn(0f, 0.1f)
                                                previewRotation.floatValue =
                                                    (previewRotation.floatValue + dt * VinylTargetAngularSpeedDegPerSec) % 360f
                                            }
                                            prev = now
                                        }
                                    }
                                }
                                val previewSizePx = with(baseDensity) { (phoneWidth - 52.dp).roundToPx() }
                                val previewVinylPainter = rememberPreviewVinylPainter(
                                    artworkData = artworkUri,
                                    rotation = previewRotation,
                                    sizePx = previewSizePx,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(vinylAlpha)
                                        .dropShadow(
                                            shape = CircleShape,
                                            shadowAlpha = 0.24f,
                                            shadowType = ShadowType.Small,
                                            overlay = false,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        painter = previewVinylPainter,
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // 歌曲名与艺人
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = trackTitle,
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = trackArtist,
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            color = Color.White.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 进度条 + 高潮片段标记（按真实进度条宽度比例定位）
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val climaxOffset = (maxWidth * 0.64f - 3.dp).coerceAtLeast(0.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(Capsule())
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.36f)
                                    .height(3.dp)
                                    .clip(Capsule())
                                    .background(Color.White.copy(alpha = 0.88f))
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showClimaxMark,
                            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.5f),
                            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.5f),
                            modifier = Modifier.offset(x = climaxOffset)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                                    .border(1.dp, Color.White, CircleShape)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 播放控制按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.86f),
                            modifier = Modifier.size(16.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.86f),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    // 音量条（受「显示音量条」控制）
                    AnimatedVisibility(
                        visible = showVolumeBar,
                        enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(200)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(10.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(2.5.dp)
                                    .clip(Capsule())
                                    .background(Color.White.copy(alpha = 0.2f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.62f)
                                        .height(2.5.dp)
                                        .clip(Capsule())
                                        .background(Color.White.copy(alpha = 0.72f))
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 底部功能图标栏（歌词 / 评论入口 / 播放队列）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.58f),
                            modifier = Modifier.size(12.dp)
                        )
                        AnimatedVisibility(
                            visible = showComments,
                            enter = fadeIn(tween(180)) + expandHorizontally(tween(200)) + scaleIn(initialScale = 0.7f),
                            exit = fadeOut(tween(140)) + shrinkHorizontally(tween(180)) + scaleOut(targetScale = 0.7f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.58f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                // 4. 独立悬浮的动态封面角标（避免切换全屏封面时触发高度跳变）
                val badgeTop by animateDpAsState(
                    targetValue = when {
                        fullScreen && hideStatusBar -> 22.dp
                        fullScreen -> 36.dp
                        hideStatusBar -> 32.dp
                        else -> 46.dp
                    },
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
                    label = "dynamicBadgeTop"
                )
                val badgeEnd by animateDpAsState(
                    targetValue = if (fullScreen) 14.dp else 32.dp,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
                    label = "dynamicBadgeEnd"
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = dynamicCover,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.82f),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.82f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = badgeTop, end = badgeEnd)
                ) {
                    DynamicCoverPill()
                }
            }
        }
    }
}

@Composable
private fun PreviewAnimatedBackdrop(
    isMesh: Boolean,
    orbPrimaryColor: Color,
    orbSecondaryColor: Color,
) {
    val bgPhase by rememberInfiniteTransition(label = "previewBgMotion").animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isMesh) 5200 else 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "previewBgPhase"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx1 = size.width * (0.35f + 0.18f * cos(bgPhase))
        val cy1 = size.height * (0.30f + 0.12f * sin(bgPhase))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orbPrimaryColor, Color.Transparent),
                center = Offset(cx1, cy1),
                radius = size.width * 0.85f
            ),
            radius = size.width * 0.85f,
            center = Offset(cx1, cy1)
        )

        val cx2 = size.width * (0.68f + 0.16f * sin(bgPhase * 0.8f))
        val cy2 = size.height * (0.66f + 0.14f * cos(bgPhase * 0.8f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orbSecondaryColor, Color.Transparent),
                center = Offset(cx2, cy2),
                radius = size.width * 0.78f
            ),
            radius = size.width * 0.78f,
            center = Offset(cx2, cy2)
        )
    }
}

@Composable
private fun PreviewArtworkImage(
    artworkUri: Any?,
    modifier: Modifier = Modifier,
) {
    val placeholderRes = placeholderMusicArtworkRes()
    if (artworkUri != null) {
        AsyncImage(
            model = artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            error = painterResource(id = placeholderRes),
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                        Color(0xFF2B2D3A),
                    )
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = placeholderRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.35f)
            )
        }
    }
}

@Composable
private fun DynamicCoverPill() {
    Row(
        modifier = Modifier
            .clip(Capsule())
            .background(Color.Black.copy(alpha = 0.45f))
            .border(0.5.dp, Color.White.copy(alpha = 0.24f), Capsule())
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(Color(0xFF34C759))
        )
        Text(
            text = stringResource(id = R.string.settings_playback_dynamic_cover_badge),
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White
        )
    }
}
