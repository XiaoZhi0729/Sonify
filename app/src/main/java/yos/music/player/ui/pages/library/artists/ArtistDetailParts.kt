package yos.music.player.ui.pages.library.artists

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.data.objects.OnlineAlbumObject
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouNewSong
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.navigation.artistSecondaryTextStyle
import yos.music.player.ui.navigation.cirro.LocalNavigationCallerLauncher
import yos.music.player.ui.navigation.cirro.NavigationCaller
import yos.music.player.ui.navigation.cirro.navigationCaller
import yos.music.player.ui.navigation.cirro.rememberNavigationCaller
import yos.music.player.ui.navigation.preloadAlbumBackdropColor
import yos.music.player.ui.pages.discovery.DiscoveryRailSnapDistance
import yos.music.player.ui.pages.discovery.NewAlbumCard
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.pages.library.OnlineListItemDivider
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.CardRailSkeleton
import yos.music.player.ui.widgets.basic.FadeInContent
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.SharedCoverStyle
import yos.music.player.ui.widgets.basic.ShadowImage
import yos.music.player.ui.widgets.basic.SkeletonShimmer
import yos.music.player.ui.widgets.basic.preloadRawCover
import yos.music.player.ui.widgets.basic.skeleton
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.effects.dropShadow
import yos.music.player.ui.widgets.mochi.mochiHorizontalOverscroll
import yos.music.player.ui.widgets.mochi.rememberMochiPagerFlingBehavior
import yos.music.player.ui.widgets.effects.overlayEffect
import java.text.SimpleDateFormat
import java.util.Locale

internal data class ArtistPagingSnapshot(
    val current: Int,
    val count: Int,
    val page: Int,
    val loading: Boolean,
    val error: String?,
    val endReached: Boolean
)

@Composable
internal fun ArtistSectionHeader(
    title: String,
    bottomPadding: Dp = 14.dp,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = bottomPadding)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 24.sp,
            modifier = Modifier.heightIn(min = 24.dp)
        )
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            val chevronStyle = yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle(
                defaultAlpha = 0.35f
            )
            Icon(
                painterResource(R.drawable.ic_chevron_right), contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .then(if (chevronStyle.useOverlayEffect) Modifier.overlayEffect() else Modifier),
                tint = chevronStyle.color
            )
        }
    }
}

@Composable
internal fun ArtistSectionError(error: String, busy: Boolean = false, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp)) {
        Text(error, fontSize = 15.sp, modifier = Modifier.alpha(0.65f))
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.artist_detail_retry),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(enabled = !busy, role = Role.Button, onClick = onRetry)
                .padding(vertical = 6.dp).alpha(if (busy) 0.45f else 1f)
        )
    }
}

@Composable
private fun ArtistEmptyStatus(text: String) {
    Text(text, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp).alpha(0.6f))
}

/** 列表页分页错误行（艺人热门/全部歌曲与专辑大全页共用）：整块文案 + 可点重试。 */
@Composable
internal fun ArtistSongsError(
    message: String,
    onRetry: () -> Unit,
    compact: Boolean = false
) {
    Column(Modifier.padding(horizontal = 22.dp, vertical = if (compact) 8.dp else 10.dp)) {
        Text(
            text = message,
            fontSize = if (compact) 14.sp else 18.sp,
            modifier = Modifier.alpha(0.6f)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.load_more_failed),
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onRetry)
        )
    }
}

/** 列表页翻页页脚：居中小号“加载中”文案。 */
@Composable
internal fun ArtistListFooterLoading() {
    Text(
        text = stringResource(R.string.online_playlists_loading),
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .wrapContentWidth(Alignment.CenterHorizontally)
            .alpha(0.5f)
    )
}

@Composable
internal fun ArtistSongSection(
    songs: List<KugouNewSong>,
    loading: Boolean,
    error: String?,
    pagerState: PagerState,
    shimmer: SkeletonShimmer,
    onRetry: () -> Unit,
    onPlayAt: (Int) -> Unit,
    probeName: String = "",
    columnsPerViewport: Int = 1,
    rowsPerColumn: Int = 4
) {
    // 整个区块装在**一个** lazy item 内部，没有 LazyColumn 的"item 不重叠"限制，
    // 所以骨架可以直接叠在内容上淡出（与主页 DiscoverySectionSlot 同款）。
    //
    // 无内容时的三种情况由 skeleton 槽位自己区分：
    //  - 仍在加载          → 骨架
    //  - 加载完但确实没歌  → 空态文案
    //  - 报错              → 什么都不画（错误行由下方单独渲染）
    Column(Modifier.fillMaxWidth().measureProbe(probeName).drawProbe(probeName)) {
        FadeInContent(
            hasData = songs.isNotEmpty(),
            skeleton = {
                when {
                    loading -> ArtistSongsSkeleton(shimmer, columnsPerViewport, rowsPerColumn)
                    error == null -> ArtistEmptyStatus(stringResource(R.string.artist_detail_empty))
                }
            }
        ) {
            SongsPagerSection(songs, pagerState, onPlayAt, columnsPerViewport, rowsPerColumn)
        }
        // Appended-page failures remain visible without hiding already loaded songs.
        if (error != null) ArtistSectionError(error, loading, onRetry)
        if (loading && songs.isNotEmpty()) {
            Text(
                stringResource(R.string.online_playlists_loading), fontSize = 13.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).alpha(0.5f)
            )
        }
    }
}

@Composable
internal fun SongsPagerSection(
    songs: List<KugouNewSong>,
    pagerState: PagerState,
    onPlayAt: (Int) -> Unit,
    columnsPerViewport: Int = 1,
    rowsPerColumn: Int = 4
) {
    val safeRows = rowsPerColumn.coerceAtLeast(1)
    val displaySongs = remember(songs) {
        val t0 = System.nanoTime()
        val r = songs.map { KugouRepository.toDisplayMediaItem(it) }
        val ms = (System.nanoTime() - t0) / 1_000_000.0
        if (ms >= 2.0) android.util.Log.w("ArtistPerf", "mapDisplay n=${songs.size} ${"%.1f".format(ms)}ms")
        r
    }
    val pageKeys = remember(songs, safeRows) {
        val t0 = System.nanoTime()
        val r = songs.chunked(safeRows).mapIndexed { index, column -> "artist-page-$index-${column.first().hash}" }
        val ms = (System.nanoTime() - t0) / 1_000_000.0
        if (ms >= 2.0) android.util.Log.w("ArtistPerf", "pageKeys n=${songs.size} ${"%.1f".format(ms)}ms")
        r
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val safeColumns = columnsPerViewport.coerceAtLeast(1)
        val startInset = 20.dp
        val endInset = 39.dp
        val pageWidth = ((maxWidth - startInset - endInset) / safeColumns).coerceAtLeast(1.dp)
        HorizontalPager(
            state = pagerState,
            flingBehavior = rememberMochiPagerFlingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(Int.MAX_VALUE)
            ),
            pageSize = PageSize.Fixed(pageWidth),
            // 同 DiscoveryPagedSongColumns：左侧 20dp 内移进每列 MusicList 作为星标槽，零裁切零偏移
            contentPadding = PaddingValues(start = 0.dp, end = startInset + endInset),
            verticalAlignment = Alignment.Top,
            key = { page -> pageKeys.getOrElse(page) { "artist-page-$page-empty" } },
            // 0 而非 1：每页 4 行 MusicList（每行带 ShadowImage 离屏层），预组合前后各一页
            // 意味着单个 Pager 常驻 12 行、本页两个 Pager 共 24 行。滑动时这些行的组合/
            // 布局在单帧内成批发生（实测平板 p90 组合+测量 91ms）。翻页动画由 Pager 自己
            // 处理，预组合只为「翻页瞬间不空」，代价远大于收益。
            beyondViewportPageCount = 0,
            modifier = Modifier.mochiHorizontalOverscroll()
        ) { page ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .measureProbe("Page$page")
                    .drawProbe("Page$page")
            ) {
                repeat(safeRows) { row ->
                    val index = page * safeRows + row
                    val item = displaySongs.getOrNull(index) ?: return@repeat
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth().measureProbe("Row$row").drawProbe("Row$row")
                    ) {
                        MusicList(
                            item,
                            startPadding = startInset,
                            endPadding = 0.dp,
                            enableSwipeRight = false
                        ) { onPlayAt(index) }
                    }
                    if (row < safeRows - 1 && index + 1 < songs.size) {
                        OnlineListItemDivider(startPadding = 88.dp, endPadding = 12.dp)
                    }
                }
            }
        }
    }
}

/**
 * 艺人页歌曲区骨架。
 *
 * [shimmer] 为 null 时退化为静态灰块（历史行为）；传了扫光则整页共用同一道光。
 */
@Composable
internal fun ArtistSongsSkeleton(
    shimmer: SkeletonShimmer? = null,
    columnsPerViewport: Int = 1,
    rowsPerColumn: Int = 4
) {
    val safeColumns = columnsPerViewport.coerceAtLeast(1)
    val safeRows = rowsPerColumn.coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        repeat(safeColumns) {
            Column(Modifier.weight(1f)) {
                repeat(safeRows) {
                    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                        ArtistSkeletonBlock(Modifier.size(52.dp), shimmer)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArtistSkeletonBlock(Modifier.fillMaxWidth(0.65f).height(13.dp), shimmer)
                            ArtistSkeletonBlock(Modifier.fillMaxWidth(0.42f).height(11.dp), shimmer)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArtistHeaderSkeleton(shimmer: SkeletonShimmer? = null) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ArtistSkeletonBlock(Modifier.width(150.dp).height(14.dp), shimmer)
        ArtistSkeletonBlock(Modifier.width(108.dp).height(10.dp), shimmer)
    }
}

/**
 * 艺人页的骨架块。
 *
 * 底色取自 `LocalContentColor`（艺人页用提取色注入），因此骨架会跟着页面主色走；
 * 有扫光时把同一组色转交 [skeleton]，保持与其它页一致的材质。
 */
@Composable
internal fun ArtistSkeletonBlock(modifier: Modifier, shimmer: SkeletonShimmer? = null) {
    val base = LocalContentColor.current.copy(alpha = 0.09f)
    if (shimmer == null) {
        Box(modifier.clip(RoundedCornerShape(6.dp)).background(base))
    } else {
        Box(
            modifier.skeleton(
                shimmer = shimmer,
                cornerRadius = 6.dp,
                baseColorOverride = base,
                highlightColorOverride = LocalContentColor.current.copy(alpha = 0.16f)
            )
        )
    }
}

/** 艺人专辑横排定版几何：卡宽 150dp（[NewAlbumCard] 历史定版）+ 卡间距 12dp。 */
internal val ArtistAlbumRailCardWidth = 150.dp
internal val ArtistAlbumRailCardGap = 12.dp

/** 一个 Page 的占位宽度 = 卡宽 + 卡间距：卡贴 Page 左缘，右侧余量即卡间距。 */
internal val ArtistAlbumRailPageSize = ArtistAlbumRailCardWidth + ArtistAlbumRailCardGap

/**
 * 吸附距离策略：直接复用主页横排的 [DiscoveryRailSnapDistance]（快甩保留自然衰减目标、
 * 慢拖吸附相邻卡），保证本横排与主页「精选歌单 / 本周新发行」手感逐字一致——
 * 主页那边改策略，这里自动跟随。
 */
internal val ArtistAlbumRailSnapDistance = DiscoveryRailSnapDistance

@Composable
internal fun ArtistAlbumsSection(
    albums: List<KugouNewAlbum>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpen: (KugouNewAlbum) -> Unit,
    shimmer: SkeletonShimmer,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    probeName: String = ""
) {
    // 同 ArtistSongSection：整个区块在一个 lazy item 内，可以真交叉淡化。
    Column(Modifier.fillMaxWidth().measureProbe(probeName).drawProbe(probeName)) {
        FadeInContent(
            hasData = albums.isNotEmpty(),
            skeleton = {
                when {
                    loading -> CardRailSkeleton(shimmer = shimmer)
                    error == null -> ArtistEmptyStatus(
                        stringResource(R.string.artist_detail_albums_empty)
                    )
                }
            }
        ) {
            ArtistAlbumRail(
                albums = albums,
                onOpen = onOpen,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope
            )
        }
        if (error != null) ArtistSectionError(error, loading, onRetry)
    }
}

/**
 * 艺人专辑吸附横排：几何与外观逐字沿用旧 LazyRow（150dp 卡宽 / 12dp 间距 / 20dp 左右内边距、
 * 卡贴左缘、右侧留白），只把滚动容器由 LazyRow 换成 HorizontalPager——
 * 松手吸附（[PagerDefaults.flingBehavior] + [ArtistAlbumRailSnapDistance]，与主页横排同源）
 * 是 LazyRow（自由滚动、只在边缘受限）无法提供的，也是本组件从主页「精选歌单 / 本周新发行」
 * 抄过来的唯一目的。
 *
 * 吸附等式：card(150) + gap(12) → pageSize = 162 = 卡宽 + 间距，卡固定在 Page 左缘，
 * 20dp contentPadding 保证每个 Page 吸附后卡左缘都落在 x=20（含末页），每滑一页正好走一张卡。
 * 与主页横排的唯一差别是这里不做自适应变宽（卡宽必须锁死 150dp 才与旧观感一致）。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ArtistAlbumRail(
    albums: List<KugouNewAlbum>,
    onOpen: (KugouNewAlbum) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val pagerState = rememberPagerState(pageCount = { albums.size })
    HorizontalPager(
        state = pagerState,
        // 与主页「精选歌单 / 本周新发行」同一套吸附参数（PagerDefaults + DiscoveryRailSnapDistance）
        flingBehavior = rememberMochiPagerFlingBehavior(
            state = pagerState,
            pagerSnapDistance = ArtistAlbumRailSnapDistance
        ),
        pageSize = PageSize.Fixed(ArtistAlbumRailPageSize),
        contentPadding = PaddingValues(horizontal = 20.dp),
        // 卡片高度由内容撑开；Pager 默认 CenterVertically 会让不同高度的卡纵向居中，
        // 显式 Top 让所有 Page 统一顶部对齐（与旧 LazyRow 行为一致）。
        verticalAlignment = Alignment.Top,
        // key 带下标：上游偶发重复 albumId 时，纯 albumId 作 key 会触发 Pager 的
        // 「Key was already used」崩溃；旧 LazyRow 的 key 同样带下标，行为保持一致。
        key = { page -> "artist-album-$page-${albums[page].albumId}" },
        // 同上：专辑横排也去掉前后页预组合（卡片带阴影离屏层，成本同样成批落在单帧）
        beyondViewportPageCount = 0,
        modifier = Modifier.mochiHorizontalOverscroll()
    ) { page ->
        val album = albums[page]
        NewAlbumCard(
            album = album,
            modifier = Modifier.width(ArtistAlbumRailCardWidth),
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope
        ) { onOpen(album) }
    }
}

/**
 * 推荐专辑卡片（艺人页头部下方，Apple Music 式）：半透明白圆角容器 + 顶部亮、底部收的
 * 白色渐变描边；左侧封面带投影，右侧自上而下为发行日期 / 专辑名 / 歌曲数。
 * 日期与歌曲数沿用专辑详情页「N 首」的发亮 primary 色；数据取艺人最新发布的专辑。
 */
private val albumInputDateFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
}

private val albumOutputDateFormat = object : ThreadLocal<java.text.DateFormat>() {
    override fun initialValue(): java.text.DateFormat =
        java.text.DateFormat.getDateInstance(java.text.DateFormat.DEFAULT, Locale.getDefault())
}

@Composable
private fun rememberAlbumDateText(publishTime: String?): String? = remember(publishTime) {
    publishTime?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
        runCatching {
            val parsed = albumInputDateFormat.get()?.parse(raw.take(10))
            parsed?.let { albumOutputDateFormat.get()?.format(it) }
        }.getOrNull() ?: raw
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ArtistLatestAlbumCover(
    album: KugouNewAlbum,
    coverSize: Dp,
    caller: NavigationCaller,
) {
    Box(
        Modifier
            .size(coverSize)
            .navigationCaller(caller)
    ) {
        ShadowImage(
            modifier = Modifier.fillMaxSize(),
            dataLambda = { album.coverUrl.takeIf { it.isNotEmpty() } },
            contentDescription = album.name,
            cornerRadius = 10.dp,
            imageQuality = ImageQuality.HIGH,
            matchDisplaySize = true,
            shadowType = ShadowType.Medium
        )
    }
}

@Composable
private fun ArtistLatestAlbumMetaColumn(
    dateText: String?,
    albumName: String,
    titleMaxLines: Int,
    songCount: Int,
    surfaceColor: Color,
    onCardSurface: Boolean,
    modifier: Modifier = Modifier
) {
    // 次级文字色（日期/歌曲数）：带胶囊卡片时走高质感卡片档（36.0），无胶囊横屏版走裸底档（28.0）。
    val metaStyle = artistSecondaryTextStyle(
        surfaceColor = surfaceColor,
        maxChroma = if (onCardSurface) 36.0 else 28.0,
        onCardSurface = onCardSurface
    )
    val secondaryText = metaStyle.color
    val secondaryGlow = if (metaStyle.useOverlayEffect) Modifier.overlayEffect() else Modifier
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        dateText?.let {
            Text(it, fontSize = 12.5.sp, lineHeight = 16.sp, color = secondaryText, modifier = secondaryGlow)
        }
        Text(
            albumName,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis
        )
        if (songCount > 0) {
            Text(
                stringResource(R.string.artist_detail_songs, songCount),
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = secondaryText,
                modifier = secondaryGlow
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ArtistLatestAlbumCard(
    album: KugouNewAlbum,
    songCount: Int,
    underlayColor: Color,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    probeName: String = "",
    modifier: Modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
    titleMaxLines: Int = 1,
    onOpen: (KugouNewAlbum) -> Unit
) {
    val isDark = isFlamingoInDarkMode()
    // 同心圆角规则（用户定版）：外圆角 = 内圆角 + 内边距 —— 封面 10dp + 垂直内边距 12dp = 22dp
    val shape = YosRoundedCornerShape(22.dp)
    val context = LocalContext.current
    val prefetchScope = rememberCoroutineScope()
    LaunchedEffect(album.albumId, album.coverUrl) {
        preloadAlbumBackdropColor(context, album.albumId, album.coverUrl)
    }
    val dateText = rememberAlbumDateText(album.publishTime)
    val callerKey = "album/latest/${album.albumId}"
    val caller = rememberNavigationCaller(cornerRadius = 10.dp, key = callerKey)
    val callerLauncher = LocalNavigationCallerLauncher.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .measureProbe(probeName)
            .drawProbe(probeName)
            .dropShadow(shape, 0.16f, ShadowType.Small)
            .clip(shape)
            // 不透明垫底：卡片悬在纯色页面上，垫上同色后视觉与半透明完全一致，
            // 却能把 dropShadow 挡在形状之外——阴影只出现在矩形外，不再透底发黑
            .background(underlayColor)
            .background(Color.White.copy(alpha = if (isDark) 0.12f else 0.22f))
            .border(
                width = 0.5.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.15f))
                ),
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button
            ) {
                SharedCoverStyle.lastSourceCorner = 10.dp
                OnlineAlbumObject.setSharedCoverKey(album.albumId, callerKey)
                if (callerLauncher != null) {
                    callerLauncher.openFromCaller(caller, callerKey) { onOpen(album) }
                } else {
                    onOpen(album)
                }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtistLatestAlbumCover(album, 92.dp, caller)
        Spacer(Modifier.width(16.dp))
        val cardOverlay = Color.White.copy(alpha = if (isDark) 0.12f else 0.22f)
        val cardSurfaceColor = cardOverlay.compositeOver(underlayColor)
        ArtistLatestAlbumMetaColumn(
            dateText = dateText,
            albumName = album.name,
            titleMaxLines = titleMaxLines,
            songCount = songCount,
            surfaceColor = cardSurfaceColor,
            onCardSurface = true,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * 横屏「最新发行」无框大封面版：左侧方形大封面占满与右侧歌曲区等高的剩余高度，
 * 右侧信息列垂直居中且靠左对齐，去掉外层半透明卡片框。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ArtistLandscapeFeaturedAlbum(
    album: KugouNewAlbum,
    songCount: Int,
    underlayColor: Color,
    targetHeight: Dp,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    probeName: String = "",
    modifier: Modifier = Modifier.padding(start = 20.dp, end = 4.dp),
    onOpen: (KugouNewAlbum) -> Unit
) {
    val context = LocalContext.current
    val prefetchScope = rememberCoroutineScope()
    LaunchedEffect(album.albumId, album.coverUrl) {
        preloadAlbumBackdropColor(context, album.albumId, album.coverUrl)
    }
    val dateText = rememberAlbumDateText(album.publishTime)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .measureProbe(probeName)
            .drawProbe(probeName)
    ) {
        val coverSize = minOf(targetHeight, maxWidth * 0.62f).coerceAtLeast(92.dp)
        val callerKey = "album/latest/${album.albumId}"
        val caller = rememberNavigationCaller(cornerRadius = 10.dp, key = callerKey)
        val callerLauncher = LocalNavigationCallerLauncher.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button
                ) {
                    SharedCoverStyle.lastSourceCorner = 10.dp
                    OnlineAlbumObject.setSharedCoverKey(album.albumId, callerKey)
                    if (callerLauncher != null) {
                        callerLauncher.openFromCaller(caller, callerKey) { onOpen(album) }
                    } else {
                        onOpen(album)
                    }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtistLatestAlbumCover(album, coverSize, caller)
            Spacer(Modifier.width(16.dp))
            ArtistLatestAlbumMetaColumn(
                dateText = dateText,
                albumName = album.name,
                titleMaxLines = 2,
                songCount = songCount,
                surfaceColor = underlayColor,
                onCardSurface = false,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun ArtistLandscapeFeaturedAlbumSkeleton(
    targetHeight: Dp,
    shimmer: SkeletonShimmer? = null,
    modifier: Modifier = Modifier.padding(start = 20.dp, end = 4.dp)
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val coverSize = minOf(targetHeight, maxWidth * 0.62f).coerceAtLeast(92.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtistSkeletonBlock(Modifier.size(coverSize), shimmer)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ArtistSkeletonBlock(Modifier.fillMaxWidth(0.45f).height(11.dp), shimmer)
                ArtistSkeletonBlock(Modifier.fillMaxWidth(0.8f).height(15.dp), shimmer)
                ArtistSkeletonBlock(Modifier.fillMaxWidth(0.35f).height(11.dp), shimmer)
            }
        }
    }
}

@Composable
internal fun ArtistLatestAlbumSkeleton(
    shimmer: SkeletonShimmer? = null,
    modifier: Modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
) {
    val shape = YosRoundedCornerShape(22.dp)
    val cardBase = LocalContentColor.current.copy(alpha = 0.08f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardBase)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtistSkeletonBlock(Modifier.size(92.dp), shimmer)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ArtistSkeletonBlock(Modifier.fillMaxWidth(0.45f).height(11.dp), shimmer)
            ArtistSkeletonBlock(Modifier.fillMaxWidth(0.8f).height(15.dp), shimmer)
            ArtistSkeletonBlock(Modifier.fillMaxWidth(0.35f).height(11.dp), shimmer)
        }
    }
}
