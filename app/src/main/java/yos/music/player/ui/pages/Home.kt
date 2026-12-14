package yos.music.player.ui.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import yos.music.player.ui.navigation.cirro.cirroCornerMaskClipInLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultAlbum
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.data.models.ImageViewModel
import yos.music.player.data.objects.RecommendBlurCache
import yos.music.player.ui.UI
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.theme.placeholderMusicArtworkRes
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.toUI
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.YosWrapper
import yos.music.player.ui.widgets.effects.overlayEffect
import yos.music.player.ui.widgets.effects.progressiveblur.RecommendCardBlurBaker

@Composable
fun Home(
    navController: NavController,
    imageViewModel: ImageViewModel
) = Title(
    title = stringResource(id = R.string.page_home_title),
        topRightIcon = Icons.Filled.MoreVert,
        onTopRightIcon = {
            navController.toUI(UI.Settings.Main)
        },
        extraTopPadding = 37.dp,
        content = {
            item("RecommendCard") {
                RecommendCard(imageViewModel)
            }
        })

@Composable
fun RecommendCard(imageViewModel: ImageViewModel) {
    val musicList = runCatching { MusicLibrary.songs }.getOrDefault(emptyList())

    val showRecommend = remember(musicList/*,"MainActivity_showRecommend"*/) {
        derivedStateOf { musicList.isNotEmpty() }
    }

    if (showRecommend.value) {
        val randomMusicList = remember("RecommendCard_randomMusicList") {
            imageViewModel.recommendMusicList
        }

        YosWrapper {
            LaunchedEffect(showRecommend.value) {
                if (randomMusicList.value.isNotEmpty()) return@LaunchedEffect
                randomMusicList.value = musicList.shuffled().take(5)
            }
        }

        val pagerState = rememberPagerState(pageCount = { randomMusicList.value.size })

        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            Text(
                text = stringResource(id = R.string.home_recommend_title),
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            val scope = rememberCoroutineScope()


            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(278.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 136.dp),
                key = { randomMusicList.value[it] },
                beyondViewportPageCount = 1
            ) { page ->
                val music = randomMusicList.value[page]
                RecommendCardItem(subTitle = stringResource(id = R.string.home_recommend_subtitle),
                    music = music,
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            MediaController.prepare(
                                music,
                                randomMusicList.value
                            )
                        }
                    })
            }
        }
    }
}

internal val RecommendCardWidth = 220.dp
internal val RecommendCardHeight = 296.dp
internal val RecommendCardCornerRadius = 16.dp
private const val RecommendBlurStripHeightFraction = RecommendCardBlurBaker.STRIP_HEIGHT_FRACTION

private const val SmoothScrimSamples = 32

// 对齐 Cirro CardShade：32 段 smoothStep 黑色平滑渐变（start=0, end=1.5, intensity=0.5），
// 在底部 50% 区域柔和压暗封面，配合下方 BlendMode.Plus 白字透出底色且避免过曝。
private val RecommendCardScrimColors: List<Color> = List(SmoothScrimSamples + 1) { index ->
    val p = index / SmoothScrimSamples.toFloat()
    val t = (p / 1.5f).coerceIn(0f, 1f)
    val mask = t * t * (3f - 2f * t)
    Color.Black.copy(alpha = (0.5f * mask).coerceIn(0f, 1f))
}

@Composable
fun RecommendCardItem(subTitle: String, music: YosMediaItem, onClick: () -> Unit) =
    Column(Modifier.width(RecommendCardWidth)) {

        val context = LocalContext.current
        val density = LocalDensity.current

        // 底部渐进模糊条带：优先同步命中内存缓存，避免首帧跳变；未命中则在后台一次性烘焙后淡入
        val blurKey = remember(music.thumb) { RecommendBlurCache.keyOf(music.thumb) }
        val initialBlurStrip = remember(blurKey) { RecommendBlurCache.peek(blurKey) }
        var blurStrip by remember(blurKey) { mutableStateOf(initialBlurStrip) }
        val needsFadeIn = remember(blurKey) { initialBlurStrip == null }
        val blurAlpha = remember(blurKey) { Animatable(if (initialBlurStrip != null) 1f else 0f) }
        var retryTick by remember(blurKey) { mutableIntStateOf(0) }
        var blurLoadFailed by remember(blurKey) { mutableStateOf(false) }
        var coverLoaded by remember(blurKey) { mutableStateOf(false) }

        if (needsFadeIn && blurKey != null) {
            LaunchedEffect(blurKey, retryTick) {
                if (blurStrip == null) {
                    var resolved = RecommendBlurCache.ensure(context, music.thumb)
                    if (resolved == null && coverLoaded) {
                        resolved = RecommendBlurCache.ensure(context, music.thumb)
                    }
                    if (resolved != null) {
                        blurLoadFailed = false
                        blurStrip = resolved
                    } else {
                        blurLoadFailed = true
                        return@LaunchedEffect
                    }
                }
                if (blurAlpha.value < 1f) {
                    blurAlpha.animateTo(1f, tween(180))
                }
            }
        }

        if (subTitle.isNotEmpty()) {
            Text(text = subTitle, fontSize = 15.sp, lineHeight = 15.sp, modifier = Modifier.alpha(0.6f))
        }

        val shape = remember { YosRoundedCornerShape(RecommendCardCornerRadius) }
        val cardCorners = remember { yos.music.player.ui.navigation.cirro.CirroCornerSpec(RecommendCardCornerRadius) }
        val borderColor = Color.Black.copy(alpha = 0.08f) withNight Color.White.copy(alpha = 0.14f)

        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = if (subTitle.isNotEmpty()) 14.dp else 0.dp)
                .height(RecommendCardHeight)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .cirroCornerMaskClipInLayer(corners = cardCorners)
                .clickable(onClick = onClick)
        ) {
            val placeholderRes = placeholderMusicArtworkRes()
            AsyncImage(
                model = remember(music.thumb, context, placeholderRes) {
                    ImageRequest.Builder(context)
                        .data(data = music.thumb)
                        .size(440)
                        .precision(Precision.INEXACT)
                        .apply {
                            music.thumb?.let { memoryCacheKey("recommend-card-cover:$it") }
                        }
                        .crossfade(true)
                        .error(placeholderRes)
                        .placeholder(placeholderRes)
                        .fallback(placeholderRes)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = {
                    coverLoaded = true
                    if (blurStrip == null && blurLoadFailed && retryTick < 1) {
                        retryTick++
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            blurStrip?.let { imageBitmap ->
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(RecommendBlurStripHeightFraction)
                        .then(
                            if (needsFadeIn) Modifier.graphicsLayer { alpha = blurAlpha.value }
                            else Modifier
                        )
                )
            }

            // 32 段 smoothStep 暗色渐变遮罩 + 0.5dp 细描边：保留原图色调同时为 BlendMode.Plus 文字垫底
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val shadeTop = size.height * 0.50f
                        val scrimBrush = Brush.verticalGradient(
                            colors = RecommendCardScrimColors,
                            startY = shadeTop,
                            endY = size.height
                        )
                        val outline = shape.createOutline(
                            Size(size.width, size.height),
                            LayoutDirection.Ltr,
                            density
                        )
                        val strokeWidth = 0.5.dp.toPx()
                        onDrawWithContent {
                            drawRect(
                                brush = scrimBrush,
                                topLeft = Offset(0f, shadeTop),
                                size = Size(size.width, size.height - shadeTop)
                            )
                            drawOutline(
                                outline = outline,
                                color = borderColor,
                                style = Stroke(width = strokeWidth)
                            )
                        }
                    }
            )

            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .overlayEffect()
            ) {
                Text(
                    text = music.album ?: defaultAlbum,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = Color.White.copy(alpha = 0.4f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = music.title ?: defaultTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = music.artistsName ?: defaultArtistsName,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
