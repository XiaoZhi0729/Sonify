package yos.music.player.ui.pages.library

import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.LocalHeroCardId
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.pages.discovery.rememberFmHue
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.placeholderMusicArtworkRes
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.SongNameField
import yos.music.player.ui.widgets.basic.calculateAdaptiveImageLayout
import yos.music.player.ui.widgets.basic.copySongName
import yos.music.player.ui.widgets.liquid.claimHorizontalDragGestures
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiButton
import yos.music.player.ui.widgets.mochi.MochiButtonDefaults
import yos.music.player.ui.widgets.mochi.MochiButtonStyle
import yos.music.player.ui.widgets.mochi.MochiPageControl
import yos.music.player.ui.widgets.mochi.MochiPeerTransition
import yos.music.player.ui.widgets.mochi.MochiPeerTransitionSpec
import yos.music.player.ui.widgets.mochi.MochiSprings
import yos.music.player.ui.widgets.mochi.mochiHorizontalOverscroll
import yos.music.player.ui.widgets.mochi.mochiPressDeform
import yos.music.player.ui.widgets.mochi.rememberMochiSnapFlingBehavior
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class LocalArtistPreview(
    val name: String,
    val coverThumb: Uri?,
    val songCount: Int,
)

internal fun localSongIdentity(song: YosMediaItem): String =
    song.uri?.toString()?.takeIf { it.isNotBlank() }
        ?: song.mediaId?.takeIf { it.isNotBlank() }
        ?: "${song.title.orEmpty()}|${song.artists.orEmpty()}|${song.duration}"

internal fun isSameLocalSong(song: YosMediaItem, playing: YosMediaItem?): Boolean {
    if (playing == null) return false
    val sUri = song.uri
    val pUri = playing.uri
    if (sUri != null && pUri != null && sUri == pUri) return true
    val sId = song.mediaId
    val pId = playing.mediaId
    return !sId.isNullOrBlank() && sId == pId
}

@Composable
private fun localCardSurfaceColor(): Color {
    val activeGradient = LocalPageGradient.current?.current()
    val fallback = if (yos.music.player.ui.theme.LocalMonetThemeStatus.current?.isSurfaceTintEnabled == true) {
        MaterialTheme.colorScheme.onSecondary
    } else {
        Color(0xFFF5F5F7) withNight Color(0xFF1C1C1E)
    }
    return activeGradient?.cardSurface ?: fallback
}

/**
 * 本地音乐顶部三功能小组件自适应容器（与在线页 [LibraryHeroWidgetRail] 同构同高 176dp）：
 * - 宽屏（>= 600dp）：三卡并排占满屏幕宽度；
 * - 手机（< 600dp）：HorizontalPager 单屏完整展示一张，下方悬浮灵动指示点。
 */
@Composable
fun LocalLibraryHeroWidgetRail(
    containerWidth: Dp,
    pagerState: PagerState,
    cardOrder: List<LocalHeroCardId> = LocalHeroCardId.entries.toList(),
    dailySongs: List<YosMediaItem>,
    roamSongs: List<YosMediaItem>,
    roamIndex: Int,
    recentAddedSongs: List<YosMediaItem>,
    totalSongCount: Int,
    totalAlbumCount: Int,
    nowPlayingProvider: () -> YosMediaItem?,
    isGlobalPlayingProvider: () -> Boolean,
    onPlayDailyToggle: () -> Unit,
    onPlayDailySongAt: (Int) -> Unit,
    onOpenDailyDetail: () -> Unit,
    onSwitchRoam: (Int) -> Unit,
    onPlayCurrentRoamToggle: () -> Unit,
    onShuffleRoam: () -> Unit,
    onOpenAllSongs: () -> Unit,
    onPlayRecentAddedToggle: () -> Unit,
    onPlayRecentAddedAt: (Int) -> Unit,
) {
    val isWide = containerWidth >= 600.dp
    val isCompactPhone = containerWidth < 370.dp

    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            cardOrder.forEach { cardId ->
                when (cardId) {
                    LocalHeroCardId.LocalDaily -> LocalDailyRecommendWidgetCard(
                        modifier = Modifier.weight(1f),
                        isCompactPhone = false,
                        dailySongs = dailySongs,
                        nowPlayingProvider = nowPlayingProvider,
                        isGlobalPlayingProvider = isGlobalPlayingProvider,
                        onPlayToggle = onPlayDailyToggle,
                        onPlaySongAt = onPlayDailySongAt,
                        onOpenDetail = onOpenDailyDetail
                    )
                    LocalHeroCardId.LocalRoam -> LocalRoamGalleryWidgetCard(
                        modifier = Modifier.weight(1f),
                        isCompactPhone = false,
                        roamSongs = roamSongs,
                        roamIndex = roamIndex,
                        nowPlayingProvider = nowPlayingProvider,
                        isGlobalPlayingProvider = isGlobalPlayingProvider,
                        onSwitchRoam = onSwitchRoam,
                        onPlayCurrentToggle = onPlayCurrentRoamToggle,
                        onShuffleRoam = onShuffleRoam,
                        onOpenAllSongs = onOpenAllSongs
                    )
                    LocalHeroCardId.RecentAdded -> LocalRecentAddedWidgetCard(
                        modifier = Modifier.weight(1f),
                        isCompactPhone = false,
                        recentAddedSongs = recentAddedSongs,
                        totalSongCount = totalSongCount,
                        totalAlbumCount = totalAlbumCount,
                        nowPlayingProvider = nowPlayingProvider,
                        isGlobalPlayingProvider = isGlobalPlayingProvider,
                        onPlayToggle = onPlayRecentAddedToggle,
                        onPlaySongAt = onPlayRecentAddedAt,
                        onOpenAllSongs = onOpenAllSongs
                    )
                }
            }
        }
    } else {
        Layout(
            content = {
                HorizontalPager(
                    state = pagerState,
                    key = { page ->
                        cardOrder.getOrElse(page) { LocalHeroCardId.entries[page] }.key
                    },
                    pageSize = PageSize.Fill,
                    pageSpacing = 12.dp,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    when (cardOrder.getOrElse(page) { LocalHeroCardId.entries[page] }) {
                        LocalHeroCardId.LocalDaily -> LocalDailyRecommendWidgetCard(
                            modifier = Modifier.fillMaxWidth(),
                            isCompactPhone = isCompactPhone,
                            dailySongs = dailySongs,
                            nowPlayingProvider = nowPlayingProvider,
                            isGlobalPlayingProvider = isGlobalPlayingProvider,
                            onPlayToggle = onPlayDailyToggle,
                            onPlaySongAt = onPlayDailySongAt,
                            onOpenDetail = onOpenDailyDetail
                        )
                        LocalHeroCardId.LocalRoam -> LocalRoamGalleryWidgetCard(
                            modifier = Modifier.fillMaxWidth(),
                            isCompactPhone = isCompactPhone,
                            roamSongs = roamSongs,
                            roamIndex = roamIndex,
                            nowPlayingProvider = nowPlayingProvider,
                            isGlobalPlayingProvider = isGlobalPlayingProvider,
                            onSwitchRoam = onSwitchRoam,
                            onPlayCurrentToggle = onPlayCurrentRoamToggle,
                            onShuffleRoam = onShuffleRoam,
                            onOpenAllSongs = onOpenAllSongs
                        )
                        LocalHeroCardId.RecentAdded -> LocalRecentAddedWidgetCard(
                            modifier = Modifier.fillMaxWidth(),
                            isCompactPhone = isCompactPhone,
                            recentAddedSongs = recentAddedSongs,
                            totalSongCount = totalSongCount,
                            totalAlbumCount = totalAlbumCount,
                            nowPlayingProvider = nowPlayingProvider,
                            isGlobalPlayingProvider = isGlobalPlayingProvider,
                            onPlayToggle = onPlayRecentAddedToggle,
                            onPlaySongAt = onPlayRecentAddedAt,
                            onOpenAllSongs = onOpenAllSongs
                        )
                    }
                }

                MochiPageControl(
                    state = pagerState,
                    dotSize = 7.dp,
                    activeWidth = 18.dp,
                    pitch = 16.dp,
                    height = 22.dp,
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(1f)
        ) { measurables, constraints ->
            val pagerPlaceable = measurables[0].measure(constraints)
            val indicatorPlaceable = measurables[1].measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(pagerPlaceable.width, pagerPlaceable.height) {
                pagerPlaceable.placeRelative(0, 0)
                val indicatorX = (pagerPlaceable.width - indicatorPlaceable.width) / 2
                indicatorPlaceable.placeRelative(indicatorX, pagerPlaceable.height)
            }
        }
    }
}

/**
 * 本地漫游画廊卡：沿用在线漫游电台的 HCT 封面取色氛围渐变 + 5 卡扇形封面物理栈。
 */
@Composable
private fun LocalRoamGalleryWidgetCard(
    modifier: Modifier = Modifier,
    isCompactPhone: Boolean,
    roamSongs: List<YosMediaItem>,
    roamIndex: Int,
    nowPlayingProvider: () -> YosMediaItem?,
    isGlobalPlayingProvider: () -> Boolean,
    onSwitchRoam: (Int) -> Unit,
    onPlayCurrentToggle: () -> Unit,
    onShuffleRoam: () -> Unit,
    onOpenAllSongs: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = isFlamingoInDarkMode()
    val safeIndex = if (roamSongs.isEmpty()) 0 else roamIndex.coerceIn(0, roamSongs.lastIndex)

    val latestSongs = rememberUpdatedState(roamSongs)
    val latestOnSwitch = rememberUpdatedState(onSwitchRoam)

    val scrollAnim = remember { Animatable(safeIndex.toFloat()) }
    val dragYAnim = remember { Animatable(0f) }
    val pressScaleAnim = remember { Animatable(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var commitJob by remember { mutableStateOf<Job?>(null) }
    var activeTarget by remember { mutableStateOf<Int?>(null) }
    var lastCommittedWrapped by remember { mutableIntStateOf(safeIndex) }
    var lastHapticAbsIndex by remember { mutableIntStateOf(safeIndex) }

    val displayAbsIndex by remember {
        derivedStateOf { scrollAnim.value.roundToInt() }
    }
    val displayWrappedIndex = if (roamSongs.isEmpty()) 0 else FmCoverStackPhysics.wrapIndex(displayAbsIndex, roamSongs.size)
    val currentSong = roamSongs.getOrNull(displayWrappedIndex)

    // 动态封面 HCT 取色：让每张本地专辑封面都映射出高级低饱和度氛围底色
    val extractedHue = rememberFmHue(currentSong?.thumb?.toString())
    var lastValidHue by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(extractedHue, roamSongs.isEmpty()) {
        if (roamSongs.isEmpty()) {
            lastValidHue = null
        } else if (extractedHue != null) {
            lastValidHue = extractedHue
        }
    }
    val effectiveHue = extractedHue ?: lastValidHue
    val targetPalette = remember(effectiveHue, isDark) {
        resolveFmWidgetPalette(effectiveHue, isDark)
    }
    val colorAnimSpec = remember { tween<Color>(durationMillis = 420, easing = FastOutSlowInEasing) }
    val bgStartState = animateColorAsState(targetPalette.bgStart, colorAnimSpec, label = "local_roam_bg_start")
    val bgEndState = animateColorAsState(targetPalette.bgEnd, colorAnimSpec, label = "local_roam_bg_end")
    val glowState = animateColorAsState(targetPalette.glow, colorAnimSpec, label = "local_roam_glow")
    val borderState = animateColorAsState(targetPalette.border, colorAnimSpec, label = "local_roam_border")
    val primaryTextState = animateColorAsState(targetPalette.primaryText, colorAnimSpec, label = "local_roam_primary_text")
    val secondaryTextState = animateColorAsState(targetPalette.secondaryText, colorAnimSpec, label = "local_roam_secondary_text")
    val buttonContainerState = animateColorAsState(targetPalette.buttonContainer, colorAnimSpec, label = "local_roam_btn_container")
    val buttonContentState = animateColorAsState(targetPalette.buttonContent, colorAnimSpec, label = "local_roam_btn_content")
    val buttonGlowState = animateColorAsState(targetPalette.buttonGlow, colorAnimSpec, label = "local_roam_btn_glow")
    val listActionTextState = animateColorAsState(targetPalette.listActionText, colorAnimSpec, label = "local_roam_list_text")

    LaunchedEffect(displayAbsIndex, roamSongs.size, isDragging) {
        if (roamSongs.size > 1 && displayAbsIndex != lastHapticAbsIndex) {
            lastHapticAbsIndex = displayAbsIndex
            if (isDragging) {
                Vibrator.tick(context)
            }
        }
    }

    fun settleTo(
        targetAbs: Int,
        initialVelocityCardsPerSec: Float,
        hasMomentum: Boolean,
        commitPlayback: Boolean,
        isTap: Boolean = false,
    ) {
        settleJob?.cancel()
        commitJob?.cancel()
        activeTarget = targetAbs
        val (damping, stiffness) = when {
            isTap -> 1.0f to 225f
            hasMomentum -> 1.0f to 240f
            else -> 1.0f to 280f
        }
        if (commitPlayback) {
            commitJob = scope.launch {
                delay(110L)
                val songs = latestSongs.value
                if (songs.isEmpty()) return@launch
                val targetWrapped = FmCoverStackPhysics.wrapIndex(targetAbs, songs.size)
                if (targetWrapped != lastCommittedWrapped) {
                    lastCommittedWrapped = targetWrapped
                    latestOnSwitch.value(targetWrapped)
                }
            }
        } else {
            commitJob = null
        }

        settleJob = scope.launch {
            try {
                scrollAnim.animateTo(
                    targetValue = targetAbs.toFloat(),
                    initialVelocity = initialVelocityCardsPerSec,
                    animationSpec = spring(
                        dampingRatio = damping,
                        stiffness = stiffness,
                        visibilityThreshold = 0.001f
                    )
                )
            } finally {
                if (activeTarget == targetAbs) {
                    activeTarget = null
                    settleJob = null
                }
            }
        }
    }

    LaunchedEffect(safeIndex, roamSongs) {
        val songs = latestSongs.value
        if (songs.isEmpty() || isDragging || settleJob != null) return@LaunchedEffect
        val currentWrapped = FmCoverStackPhysics.wrapIndex(scrollAnim.value.roundToInt(), songs.size)
        if (currentWrapped != safeIndex) {
            val eqTarget = FmCoverStackPhysics.nearestEquivalentScroll(scrollAnim.value, safeIndex, songs.size)
            lastHapticAbsIndex = eqTarget.roundToInt()
            lastCommittedWrapped = safeIndex
            scrollAnim.animateTo(
                targetValue = eqTarget,
                animationSpec = spring(dampingRatio = 1.0f, stiffness = 240f, visibilityThreshold = 0.001f)
            )
        } else {
            lastCommittedWrapped = safeIndex
        }
    }

    val cardShape = remember { ContinuousRoundedRectangle(18.dp) }

    Box(
        modifier = modifier
            .height(176.dp)
            .clip(cardShape)
            .drawWithCache {
                val outline = cardShape.createOutline(size, layoutDirection, this)
                val borderStroke = Stroke(width = 0.5.dp.toPx())
                val glowCenter = Offset(size.width * 0.78f, size.height * 0.48f)
                val glowRadius = size.width * 0.54f
                onDrawWithContent {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(bgStartState.value, bgEndState.value),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowState.value, Color.Transparent),
                            center = glowCenter,
                            radius = glowRadius
                        ),
                        center = glowCenter,
                        radius = glowRadius
                    )
                    drawContent()
                    drawOutline(
                        outline = outline,
                        color = borderState.value,
                        style = borderStroke
                    )
                }
            }
            .clickable(onClick = onOpenAllSongs)
            .padding(horizontal = 15.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useCompactStack = isCompactPhone || maxWidth < 310.dp
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LocalRoamInfoColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 15.dp),
                    currentSong = currentSong,
                    primaryTextState = primaryTextState,
                    secondaryTextState = secondaryTextState,
                    buttonContainerState = buttonContainerState,
                    buttonContentState = buttonContentState,
                    buttonGlowState = buttonGlowState,
                    listActionTextState = listActionTextState,
                    onShuffleRoam = onShuffleRoam,
                    onOpenAllSongs = onOpenAllSongs
                )

                LocalRoamCoverStack(
                    isCompactPhone = useCompactStack,
                    isDark = isDark,
                    roamSongs = roamSongs,
                    scrollAnim = scrollAnim,
                    dragYAnim = dragYAnim,
                    pressScaleAnim = pressScaleAnim,
                    nowPlayingProvider = nowPlayingProvider,
                    isGlobalPlayingProvider = isGlobalPlayingProvider,
                    emptyCoverBg = targetPalette.emptyCoverBg,
                    emptyCoverBorder = targetPalette.emptyCoverBorder,
                    coverBorderProvider = { targetPalette.coverBorder },
                    onInterruptAnimation = {
                        settleJob?.cancel()
                        settleJob = null
                        commitJob?.cancel()
                        commitJob = null
                        activeTarget = null
                        isDragging = true
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            scrollAnim.stop()
                            dragYAnim.stop()
                        }
                    },
                    onDragFinish = { velocityCardsPerSec, netScroll, startScroll ->
                        isDragging = false
                        scope.launch {
                            pressScaleAnim.animateTo(1f, spring(dampingRatio = 1.0f, stiffness = 360f))
                        }
                        scope.launch {
                            dragYAnim.animateTo(0f, spring(dampingRatio = 0.92f, stiffness = 320f))
                        }
                        if (roamSongs.size <= 1) {
                            settleTo(
                                targetAbs = startScroll.roundToInt(),
                                initialVelocityCardsPerSec = 0f,
                                hasMomentum = false,
                                commitPlayback = false
                            )
                        } else {
                            val targetAbs = FmCoverStackPhysics.projectTarget(
                                currentScroll = scrollAnim.value,
                                velocityCardsPerSec = velocityCardsPerSec,
                                gestureNetScroll = netScroll,
                                startScroll = startScroll
                            )
                            val hasMomentum = abs(velocityCardsPerSec) > 0.6f || targetAbs != startScroll.roundToInt()
                            settleTo(
                                targetAbs = targetAbs,
                                initialVelocityCardsPerSec = velocityCardsPerSec,
                                hasMomentum = hasMomentum,
                                commitPlayback = true
                            )
                        }
                    },
                    onCardTap = {
                        if (roamSongs.size > 1) {
                            val base = activeTarget ?: scrollAnim.value.roundToInt()
                            val carryV = if (settleJob != null) scrollAnim.velocity else 0f
                            settleTo(
                                targetAbs = base + 1,
                                initialVelocityCardsPerSec = carryV,
                                hasMomentum = false,
                                commitPlayback = true,
                                isTap = true
                            )
                        } else {
                            onPlayCurrentToggle()
                        }
                    },
                    onPlayCurrentToggle = onPlayCurrentToggle
                )
            }
        }
    }
}

@Composable
private fun LocalRoamInfoColumn(
    modifier: Modifier,
    currentSong: YosMediaItem?,
    primaryTextState: State<Color>,
    secondaryTextState: State<Color>,
    buttonContainerState: State<Color>,
    buttonContentState: State<Color>,
    buttonGlowState: State<Color>,
    listActionTextState: State<Color>,
    onShuffleRoam: () -> Unit,
    onOpenAllSongs: () -> Unit,
) {
    val unknownTitle = defaultTitle
    val unknownArtist = defaultArtistsName
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = stringResource(id = R.string.library_local_roam_heading),
                color = primaryTextState.value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(Modifier.height(8.dp))
            if (currentSong != null) {
                AnimatedContent(
                    targetState = currentSong,
                    contentKey = { localSongIdentity(it) },
                    transitionSpec = {
                        val enterSpec = tween<Float>(260, easing = FastOutSlowInEasing)
                        val exitSpec = tween<Float>(200, easing = FastOutSlowInEasing)
                        val enterSlideSpec = tween<IntOffset>(260, easing = FastOutSlowInEasing)
                        val exitSlideSpec = tween<IntOffset>(200, easing = FastOutSlowInEasing)
                        (fadeIn(enterSpec) + slideInVertically(enterSlideSpec) { it / 6 }) togetherWith
                            (fadeOut(exitSpec) + slideOutVertically(exitSlideSpec) { -it / 6 })
                    },
                    label = "local_roam_song_meta"
                ) { song ->
                    Column {
                        Text(
                            text = song.title?.takeIf { it.isNotBlank() } ?: unknownTitle,
                            color = primaryTextState.value,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = song.artists?.takeIf { it.isNotBlank() } ?: unknownArtist,
                            color = secondaryTextState.value,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(id = R.string.library_local_roam_empty),
                    color = secondaryTextState.value,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val baseTonal = MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
            MochiButton(
                onClick = onShuffleRoam,
                enabled = currentSong != null,
                style = MochiButtonStyle.Tonal,
                colors = baseTonal.copy(
                    container = buttonContainerState.value,
                    content = buttonContentState.value,
                    glow = buttonGlowState.value
                ),
                minHeight = 32.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.library_local_roam_shuffle),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Text(
                text = "${stringResource(id = R.string.library_action_all)} ›",
                color = listActionTextState.value,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenAllSongs)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun LocalRoamCoverStack(
    isCompactPhone: Boolean,
    isDark: Boolean,
    roamSongs: List<YosMediaItem>,
    scrollAnim: Animatable<Float, *>,
    dragYAnim: Animatable<Float, *>,
    pressScaleAnim: Animatable<Float, *>,
    nowPlayingProvider: () -> YosMediaItem?,
    isGlobalPlayingProvider: () -> Boolean,
    emptyCoverBg: Color,
    emptyCoverBorder: Color,
    coverBorderProvider: () -> Color,
    onInterruptAnimation: () -> Unit,
    onDragFinish: (velocityCardsPerSec: Float, netScroll: Float, startScroll: Float) -> Unit,
    onCardTap: () -> Unit,
    onPlayCurrentToggle: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dragStepPx = with(density) { FmCoverStackPhysics.dragStepDp(isCompactPhone).dp.toPx() }
    val verticalLimitPx = with(density) { FmCoverStackPhysics.VERTICAL_RUBBER_LIMIT_DP.dp.toPx() }

    val latestSongs = rememberUpdatedState(roamSongs)
    val latestInterrupt = rememberUpdatedState(onInterruptAnimation)
    val latestDragFinish = rememberUpdatedState(onDragFinish)
    val latestCardTap = rememberUpdatedState(onCardTap)
    val latestPlayToggle = rememberUpdatedState(onPlayCurrentToggle)

    val stageWidth = if (isCompactPhone) 130.dp else 150.dp
    val stageHeight = if (isCompactPhone) 138.dp else 150.dp
    val coverSize = if (isCompactPhone) 108.dp else 124.dp
    val cornerRadius = if (isCompactPhone) 13.dp else 15.dp
    val cornerShape = remember(cornerRadius) { ContinuousRoundedRectangle(cornerRadius) }
    val nodeSize = coverSize + FmCoverShadowPad * 2
    val shadowPadPx = with(density) { FmCoverShadowPad.toPx() }
    val sharedShadowImage = rememberFmCoverShadow(coverSize, cornerShape)
    val shadowBaseAlpha = if (isDark) 1.0f else 0.72f

    val windowAnchor by remember {
        derivedStateOf { scrollAnim.value.roundToInt() }
    }

    Box(
        modifier = Modifier
            .width(stageWidth)
            .height(stageHeight)
            .pointerInput(dragStepPx) {
                val tracker = VelocityTracker()
                var pointerPos = Offset.Zero
                var startScroll = 0f
                var liveScroll = 0f
                var rawYAccum = 0f
                var netScroll = 0f
                var didDrag = false

                claimHorizontalDragGestures(
                    onStart = { down ->
                        didDrag = false
                        rawYAccum = 0f
                        netScroll = 0f
                        pointerPos = down.position
                        tracker.resetTracking()
                        tracker.addPosition(SystemClock.uptimeMillis(), pointerPos)
                    },
                    onDrag = { delta ->
                        if (!didDrag) {
                            didDrag = true
                            startScroll = scrollAnim.value
                            liveScroll = startScroll
                            rawYAccum = FmCoverStackPhysics.inverseRubberBand(dragYAnim.value, verticalLimitPx)
                            latestInterrupt.value()
                        }
                        pointerPos += delta
                        tracker.addPosition(SystemClock.uptimeMillis(), pointerPos)

                        val songs = latestSongs.value
                        val dScroll = -delta.x / dragStepPx
                        netScroll += dScroll
                        liveScroll += dScroll
                        rawYAccum += delta.y

                        val nextScroll = if (songs.size <= 1) {
                            startScroll + FmCoverStackPhysics.rubberBand(netScroll, 0.35f)
                        } else {
                            liveScroll
                        }
                        val dampedY = FmCoverStackPhysics.rubberBand(rawYAccum, verticalLimitPx)

                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            scrollAnim.snapTo(nextScroll)
                            dragYAnim.snapTo(dampedY)
                        }
                    },
                    onEnd = {
                        if (!didDrag) return@claimHorizontalDragGestures
                        val vxPxPerSec = tracker.calculateVelocity().x
                        val vCardsPerSec = (-vxPxPerSec / dragStepPx).coerceIn(-18f, 18f)
                        latestDragFinish.value(vCardsPerSec, netScroll, startScroll)
                    },
                    onCancel = {
                        if (!didDrag) return@claimHorizontalDragGestures
                        latestDragFinish.value(0f, netScroll, startScroll)
                    }
                )
            }
    ) {
        if (roamSongs.isEmpty()) {
            Box(
                modifier = Modifier
                    .size(coverSize)
                    .offset(x = 2.dp, y = 10.dp)
                    .clip(cornerShape)
                    .background(emptyCoverBg)
                    .border(0.5.dp, emptyCoverBorder, cornerShape)
            )
        } else {
            val len = roamSongs.size
            for (slotOffset in 3 downTo -1) {
                val absIdx = windowAnchor + slotOffset
                val songIdx = FmCoverStackPhysics.wrapIndex(absIdx, len)
                val song = roamSongs[songIdx]

                key(absIdx) {
                    Box(
                        modifier = Modifier
                            .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                            .size(nodeSize)
                            .graphicsLayer {
                                val relDepth = absIdx - scrollAnim.value
                                val t = FmCoverStackPhysics.cardTransform(relDepth, isCompactPhone)

                                val extraY = dragYAnim.value * FmCoverStackPhysics.dragYWeight(relDepth)
                                val pressWeight = FmCoverStackPhysics.pressWeight(relDepth)
                                val pressFactor = 1f + (pressScaleAnim.value - 1f) * pressWeight

                                translationX = t.offsetXDp * density.density - shadowPadPx
                                translationY = t.offsetYDp * density.density + extraY - shadowPadPx
                                scaleX = t.scale * pressFactor
                                scaleY = t.scale * pressFactor
                                rotationZ = t.rotationZ
                                rotationY = t.rotationY
                                cameraDistance = 12f * density.density
                                alpha = t.alpha
                            }
                            .drawBehind {
                                val img = sharedShadowImage ?: return@drawBehind
                                val relDepth = absIdx - scrollAnim.value
                                val t = FmCoverStackPhysics.cardTransform(relDepth, isCompactPhone)
                                val shadowFactor = (t.shadowElevationDp / 10f).coerceIn(0f, 1f)
                                val drawAlpha = shadowBaseAlpha * shadowFactor
                                if (drawAlpha > 0.001f) {
                                    drawImage(
                                        image = img,
                                        topLeft = Offset.Zero,
                                        alpha = drawAlpha
                                    )
                                }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(FmCoverShadowPad)
                                .clip(cornerShape)
                                .drawWithCache {
                                    val outline = cornerShape.createOutline(size, layoutDirection, this)
                                    val stroke = Stroke(width = 0.5.dp.toPx())
                                    onDrawWithContent {
                                        drawContent()
                                        drawOutline(
                                            outline = outline,
                                            color = coverBorderProvider(),
                                            style = stroke
                                        )
                                    }
                                }
                                .then(
                                    if (slotOffset == 0) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { latestCardTap.value() }
                                        )
                                    } else Modifier
                                )
                        ) {
                            val placeholderRes = placeholderMusicArtworkRes()
                            AsyncImage(
                                model = remember(song.thumb, placeholderRes) {
                                    ImageRequest.Builder(context)
                                        .data(song.thumb ?: placeholderRes)
                                        .size(320)
                                        .precision(Precision.INEXACT)
                                        .placeholder(placeholderRes)
                                        .error(placeholderRes)
                                        .fallback(placeholderRes)
                                        .build()
                                },
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (slotOffset in -1..1) {
                                            Modifier.artworkCornerScrim(0.dp) {
                                                FmCoverStackPhysics.focusOverlayProgress(absIdx - scrollAnim.value)
                                            }
                                        } else Modifier
                                    )
                            )
                            if (slotOffset in -1..1) {
                                key(localSongIdentity(song)) {
                                    BarePlayButton(
                                        isPlayingProvider = {
                                            isGlobalPlayingProvider() && isSameLocalSong(song, nowPlayingProvider())
                                        },
                                        onClick = {
                                            if (FmCoverStackPhysics.focusOverlayProgress(absIdx - scrollAnim.value) > 0.35f) {
                                                latestPlayToggle.value()
                                            }
                                        },
                                        contentDescription = song.title,
                                        glyphSize = 30.dp,
                                        enabled = slotOffset == 0,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .graphicsLayer {
                                                val p = FmCoverStackPhysics.focusOverlayProgress(absIdx - scrollAnim.value)
                                                alpha = p
                                                val s = 0.84f + 0.16f * p
                                                scaleX = s
                                                scaleY = s
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 本地「每日推荐」卡片：复刻在线版日历印章 + 3 首微缩歌曲上下翻页列表。
 */
@Composable
private fun LocalDailyRecommendWidgetCard(
    modifier: Modifier = Modifier,
    isCompactPhone: Boolean,
    dailySongs: List<YosMediaItem>,
    nowPlayingProvider: () -> YosMediaItem?,
    isGlobalPlayingProvider: () -> Boolean,
    onPlayToggle: () -> Unit,
    onPlaySongAt: (Int) -> Unit,
    onOpenDetail: () -> Unit,
) {
    val (monthWeekday, dayOfMonth) = remember { DailyDateCache.today() }
    LocalTwoColumnSongsWidgetCard(
        modifier = modifier,
        isCompactPhone = isCompactPhone,
        kicker = monthWeekday,
        bigNumber = dayOfMonth,
        title = stringResource(id = R.string.home_everyday_recommend_title),
        subtitle = stringResource(id = R.string.library_daily_count_fmt, dailySongs.size),
        emptyHint = stringResource(id = R.string.library_local_daily_empty),
        songs = dailySongs,
        nowPlayingProvider = nowPlayingProvider,
        isGlobalPlayingProvider = isGlobalPlayingProvider,
        onPlayToggle = onPlayToggle,
        onPlaySongAt = onPlaySongAt,
        onOpenCard = onOpenDetail
    )
}

/**
 * 本地「最近添加」双栏小组件卡。
 */
@Composable
private fun LocalRecentAddedWidgetCard(
    modifier: Modifier = Modifier,
    isCompactPhone: Boolean,
    recentAddedSongs: List<YosMediaItem>,
    totalSongCount: Int,
    totalAlbumCount: Int,
    nowPlayingProvider: () -> YosMediaItem?,
    isGlobalPlayingProvider: () -> Boolean,
    onPlayToggle: () -> Unit,
    onPlaySongAt: (Int) -> Unit,
    onOpenAllSongs: () -> Unit,
) {
    LocalTwoColumnSongsWidgetCard(
        modifier = modifier,
        isCompactPhone = isCompactPhone,
        kicker = stringResource(id = R.string.library_local_card_kicker),
        bigNumber = totalSongCount.toString(),
        title = stringResource(id = R.string.library_local_recent_added),
        subtitle = stringResource(id = R.string.library_local_album_count_fmt, totalAlbumCount),
        emptyHint = stringResource(id = R.string.library_local_recent_added_empty),
        songs = recentAddedSongs,
        nowPlayingProvider = nowPlayingProvider,
        isGlobalPlayingProvider = isGlobalPlayingProvider,
        onPlayToggle = onPlayToggle,
        onPlaySongAt = onPlaySongAt,
        onOpenCard = onOpenAllSongs
    )
}

@Composable
private fun LocalTwoColumnSongsWidgetCard(
    modifier: Modifier = Modifier,
    isCompactPhone: Boolean,
    kicker: String,
    bigNumber: String,
    title: String,
    subtitle: String,
    emptyHint: String,
    songs: List<YosMediaItem>,
    nowPlayingProvider: () -> YosMediaItem?,
    isGlobalPlayingProvider: () -> Boolean,
    onPlayToggle: () -> Unit,
    onPlaySongAt: (Int) -> Unit,
    onOpenCard: () -> Unit,
) {
    val surfaceColor = localCardSurfaceColor()
    val hairline = libraryHairlineColor()
    val cardShape = remember { ContinuousRoundedRectangle(18.dp) }
    val context = LocalContext.current
    val density = LocalDensity.current

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)
    val playBtnColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
        container = primary,
        content = onPrimary
    )

    val nowPlaying = nowPlayingProvider()
    val isGlobalPlaying = isGlobalPlayingProvider()
    val isListActive = nowPlaying != null && songs.any { isSameLocalSong(it, nowPlaying) }
    val isListPlaying = isListActive && isGlobalPlaying

    val pageCount = DailyRecommendPaging.pageCount(songs.size)
    var currentPage by remember { mutableIntStateOf(0) }

    LaunchedEffect(pageCount) {
        if (pageCount == 0 && currentPage != 0) {
            currentPage = 0
        } else if (pageCount > 0 && currentPage >= pageCount) {
            currentPage = pageCount - 1
        }
    }
    val safePage = if (pageCount == 0) 0 else currentPage.coerceIn(0, pageCount - 1)

    fun switchToPage(target: Int) {
        if (target == currentPage) return
        currentPage = target
        Vibrator.click(context)
    }

    val countFontSize = when {
        bigNumber.length >= 5 -> if (isCompactPhone) 24.sp else 27.sp
        bigNumber.length == 4 -> if (isCompactPhone) 27.sp else 31.sp
        else -> if (isCompactPhone) 32.sp else 36.sp
    }

    Row(
        modifier = modifier
            .height(176.dp)
            .clip(cardShape)
            .background(surfaceColor)
            .border(0.5.dp, hairline, cardShape)
            .clickable(onClick = onOpenCard)
            .padding(start = 14.dp, end = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .width(if (isCompactPhone) 94.dp else 104.dp)
                .fillMaxHeight()
                .padding(top = 13.dp, bottom = 12.dp, end = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = kicker,
                    color = primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = bigNumber,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = countFontSize,
                    lineHeight = if (isCompactPhone) 34.sp else 38.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.2).sp,
                    maxLines = 1
                )
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            MochiButton(
                onClick = onPlayToggle,
                enabled = songs.isNotEmpty(),
                style = MochiButtonStyle.Filled,
                colors = playBtnColors,
                minHeight = 32.dp,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = isListPlaying,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.3f) + fadeIn()).togetherWith(
                            scaleOut(targetScale = 0.3f) + fadeOut()
                        )
                    },
                    label = "local_card_play_pause_anim"
                ) { playing ->
                    Icon(
                        painter = painterResource(
                            id = if (playing) R.drawable.ic_nowplaying_mp_pause else R.drawable.ic_nowplaying_mp_play
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = stringResource(
                        id = if (isListPlaying) R.string.widget_pause else R.string.library_daily_play
                    ),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(top = 13.dp, bottom = 12.dp)
                .width(0.5.dp)
                .background(hairline)
        )

        if (songs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 10.dp, top = 13.dp, bottom = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = emptyHint,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        } else {
            val pages = remember(pageCount) { (0 until pageCount).toList() }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MochiPeerTransition(
                    targetState = safePage,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    pages = pages,
                    onPageChange = { target -> switchToPage(target) },
                    orientation = Orientation.Vertical,
                    background = Color.Transparent,
                    backdrop = Color.Transparent,
                    edgeFadeExtent = 20.dp,
                    spec = MochiPeerTransitionSpec(),
                    retainPages = false,
                ) { page ->
                    val range = DailyRecommendPaging.pageRange(songs.size, page)
                    val rowCount = if (range.isEmpty()) 0 else (range.last - range.first + 1)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 13.dp, bottom = 12.dp)
                    ) {
                        for (slot in 0 until DailyRecommendPaging.PAGE_SIZE) {
                            if (slot < rowCount) {
                                val globalIdx = range.first + slot
                                val song = songs[globalIdx]
                                val isCurrent = isSameLocalSong(song, nowPlaying)
                                LocalMiniSongRow(
                                    song = song,
                                    isCurrent = isCurrent,
                                    onClick = { onPlaySongAt(globalIdx) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                            if (slot < DailyRecommendPaging.PAGE_SIZE - 1) {
                                if (slot < rowCount - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(hairline)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(0.5.dp))
                                }
                            }
                        }
                    }
                }

                if (pageCount > 1) {
                    val trackHeight = 44.dp
                    val thumbHeight = (trackHeight / pageCount).coerceIn(10.dp, 22.dp)
                    val thumbProgress by animateFloatAsState(
                        targetValue = safePage.toFloat() / (pageCount - 1),
                        animationSpec = MochiSprings.crisp(320),
                        label = "local_card_page_thumb"
                    )
                    val travelPx = with(density) { (trackHeight - thumbHeight).toPx() }
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .fillMaxHeight()
                            .padding(top = 13.dp, bottom = 12.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { switchToPage((safePage + 1) % pageCount) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(trackHeight)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(0, (travelPx * thumbProgress).roundToInt()) }
                                    .width(3.dp)
                                    .height(thumbHeight)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.50f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalMiniSongRow(
    song: YosMediaItem,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val placeholderRes = placeholderMusicArtworkRes()
    val unknownTitle = defaultTitle
    val unknownArtist = defaultArtistsName
    val sourceKey = song.mediaId ?: song.uri

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AsyncImage(
            model = remember(song.thumb, placeholderRes) {
                ImageRequest.Builder(context)
                    .data(song.thumb ?: placeholderRes)
                    .size(120)
                    .precision(Precision.INEXACT)
                    .placeholder(placeholderRes)
                    .error(placeholderRes)
                    .fallback(placeholderRes)
                    .build()
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(0.5.dp, libraryCoverRingColor(), RoundedCornerShape(6.dp))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title?.takeIf { it.isNotBlank() } ?: unknownTitle,
                modifier = Modifier.copySongName(song.title, SongNameField.Title, onClick, sourceKey = sourceKey),
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artists?.takeIf { it.isNotBlank() } ?: unknownArtist,
                modifier = Modifier.copySongName(song.artists, SongNameField.Artist, onClick, sourceKey = sourceKey),
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 本地音乐轻量化快捷胶囊入口栏（替代旧版三行文字列表，保持高呼吸感与 Apple 质感）。
 */
@Composable
fun LocalQuickNavPillsRow(
    songCount: Int,
    favoriteCount: Int,
    albumCount: Int,
    artistCount: Int,
    playlistCount: Int,
    onSongsClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onAlbumsClick: () -> Unit,
    onArtistsClick: () -> Unit,
    onPlaylistsClick: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .mochiHorizontalOverscroll(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item("pill_playlists") {
            LocalNavPill(
                icon = painterResource(id = R.drawable.ic_library_link_icon_playlists),
                label = stringResource(id = R.string.library_local_playlists_pill),
                count = playlistCount,
                onClick = onPlaylistsClick
            )
        }
        item("pill_songs") {
            LocalNavPill(
                icon = painterResource(id = R.drawable.ic_library_link_icon_songs),
                label = stringResource(id = R.string.page_library_songs),
                count = songCount,
                onClick = onSongsClick
            )
        }
        item("pill_favorites") {
            LocalNavPill(
                icon = painterResource(id = R.drawable.ic_library_link_icon_heart),
                label = stringResource(id = R.string.page_library_playlists_fav_title),
                count = favoriteCount,
                onClick = onFavoritesClick
            )
        }
        item("pill_albums") {
            LocalNavPill(
                icon = painterResource(id = R.drawable.ic_library_link_icon_album),
                label = stringResource(id = R.string.page_library_albums),
                count = albumCount,
                onClick = onAlbumsClick
            )
        }
        item("pill_artists") {
            LocalNavPill(
                icon = painterResource(id = R.drawable.ic_library_link_icon_artists),
                label = stringResource(id = R.string.page_library_artists),
                count = artistCount,
                onClick = onArtistsClick
            )
        }
    }
}

@Composable
private fun LocalNavPill(
    icon: Painter,
    label: String,
    count: Int,
    onClick: () -> Unit,
) {
    val surface = localCardSurfaceColor()
    val hairline = libraryHairlineColor()
    val secondaryColor = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.54f).color

    Row(
        modifier = Modifier
            .mochiPressDeform(scale = 0.95f, follow = 1.dp)
            .height(38.dp)
            .clip(CircleShape)
            .background(surface)
            .border(0.5.dp, hairline, CircleShape)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            maxLines = 1
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                color = secondaryColor,
                maxLines = 1
            )
        }
    }
}

/**
 * 本地艺人横向圆形头像墙（与在线页 [LibraryFollowedArtistsRail] 尺寸、描边与吸附手感完全统一）。
 */
@Composable
fun LibraryLocalArtistsRail(
    artists: List<LocalArtistPreview>,
    containerWidth: Dp,
    onArtistClick: (LocalArtistPreview) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layout = remember(containerWidth) {
        calculateAdaptiveImageLayout(
            containerWidth = containerWidth,
            startPadding = 20.dp,
            endPadding = 20.dp,
            minImageSize = 96.dp,
            spacing = 14.dp
        )
    }

    LazyRow(
        state = listState,
        flingBehavior = rememberMochiSnapFlingBehavior(
            lazyListState = listState,
            snapPosition = SnapPosition.Start
        ),
        modifier = Modifier
            .fillMaxWidth()
            .mochiHorizontalOverscroll(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(
            items = artists,
            key = { "local_artist:${it.name}" },
            contentType = { "local_artist_avatar" }
        ) { artist ->
            Column(
                modifier = Modifier
                    .width(layout.itemSize)
                    .clickable { onArtistClick(artist) },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(
                    model = remember(artist.coverThumb) {
                        ImageRequest.Builder(context)
                            .data(artist.coverThumb)
                            .crossfade(true)
                            .placeholder(R.drawable.songcredits_monogram_person)
                            .error(R.drawable.songcredits_monogram_person)
                            .fallback(R.drawable.songcredits_monogram_person)
                            .allowHardware(true)
                            .precision(Precision.EXACT)
                            .size(400)
                            .build()
                    },
                    contentDescription = artist.name,
                    filterQuality = FilterQuality.High,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                            clip = true
                            shape = CircleShape
                        }
                        .drawWithCache {
                            val outline = CircleShape.createOutline(
                                Size(size.width, size.height),
                                LayoutDirection.Ltr,
                                density
                            )
                            onDrawWithContent {
                                drawContent()
                                drawOutline(
                                    outline = outline,
                                    color = Color.DarkGray.copy(alpha = 0.08f),
                                    style = Stroke(width = 6f)
                                )
                                drawOutline(
                                    outline = outline,
                                    color = Color.DarkGray.copy(alpha = 0.4f),
                                    style = Stroke(width = 6f),
                                    blendMode = BlendMode.Overlay
                                )
                            }
                        }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = artist.name,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.alpha(0.9f)
                )
            }
        }
    }
}

/**
 * 本地曲库为空时的 Apple 风格引导卡片：一键扫描或进入曲库管理。
 */
@Composable
fun LocalLibraryEmptyCard(
    scanning: Boolean,
    onScanNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = isFlamingoInDarkMode()
    val surface = localCardSurfaceColor()
    val hairline = libraryHairlineColor()
    val cardShape = remember { ContinuousRoundedRectangle(22.dp) }
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)

    val primaryColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
        container = primary,
        content = onPrimary
    )
    val secondaryColors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal).copy(
        container = MaterialTheme.colorScheme.onBackground.copy(alpha = if (isDark) 0.11f else 0.08f),
        content = MaterialTheme.colorScheme.onBackground
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(cardShape)
            .background(surface)
            .border(0.5.dp, hairline, cardShape)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(primary.copy(alpha = if (isDark) 0.18f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_library_link_icon_songs),
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(id = R.string.library_local_empty_title),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(id = R.string.library_local_empty_desc),
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
            color = rememberBackdropSecondaryTextStyle(defaultAlpha = 0.62f).color
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MochiButton(
                onClick = onScanNow,
                enabled = !scanning,
                style = MochiButtonStyle.Filled,
                colors = primaryColors,
                minHeight = 42.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (scanning) {
                    MochiActivityIndicator(size = 15.dp, color = onPrimary)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = stringResource(
                        id = if (scanning) R.string.tip_scanning else R.string.library_local_scan_now
                    ),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            MochiButton(
                onClick = onOpenSettings,
                style = MochiButtonStyle.Tonal,
                colors = secondaryColors,
                minHeight = 42.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(id = R.string.library_local_manage),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
