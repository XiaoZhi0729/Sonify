@file:Suppress("DEPRECATION")

package yos.music.player.ui.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.EaseOutQuart
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blankj.utilcode.util.TimeUtils
import kotlinx.coroutines.launch
import yos.music.player.ui.widgets.basic.navigationBarsPadding
import yos.music.player.ui.widgets.basic.statusBarsPadding
import yos.music.player.code.utils.lrc.LyricEntry
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.models.MainViewModel
import yos.music.player.data.models.MediaViewModel
import yos.music.player.ui.pages.NowPlayingPage.Album
import yos.music.player.ui.pages.NowPlayingPage.Comment
import yos.music.player.ui.pages.NowPlayingPage.Lyric
import yos.music.player.ui.pages.NowPlayingPage.PlayingList
import yos.music.player.ui.pages.comments.SongCommentsPanel
import yos.music.player.ui.widgets.TranslationToggleWithPopover
import yos.music.player.ui.widgets.YosLyricScrollState
import yos.music.player.ui.widgets.audio.VocalSeparationPill
import yos.music.player.ui.widgets.dropdown.PopupPositionProvider
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.ShadowImageWithCache
import yos.music.player.ui.widgets.basic.YosWrapper
import yos.music.player.ui.widgets.basic.kugouHash
import yos.music.player.ui.widgets.effects.CoverArtworkState
import yos.music.player.ui.widgets.effects.ArtworkCrossfadeLayers
import yos.music.player.ui.widgets.effects.LocalTrackArtworkTransition
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.effects.dropShadow
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.widgets.effects.overlayEffect
import androidx.compose.foundation.shape.CircleShape
import yos.music.player.ui.widgets.effects.coverArtworkEffect
import yos.music.player.ui.widgets.effects.coverArtworkGesture
import yos.music.player.ui.widgets.vinyl.VinylCenterDynamicCover
import yos.music.player.ui.widgets.vinyl.VinylDiscArtwork

/**
 * 播放页横屏适配入口：手机与平板是两套结构，在函数内按 smallestScreenWidthDp 分流。
 * - 平板（>= 600dp）：左媒体栏 + 右歌词/队列栏分栏（见下）
 * - 手机（< 600dp）：封面居左 + 竖排控件栈居右（见 [NowPlayingLandscapePhone]）
 *
 * 平板横屏：
 * - Album（无歌词）：封面+标题+控件 居中一列
 * - Lyric：左列同上（左对齐），右栏歌词
 * - PlayingList：左列同上，右栏播放队列
 * - 底部悬浮行：输出设备（左）、歌词/队列入口（右）；翻译切换（右上）
 *
 * 分栏与尺寸（以正确布局的真机截图为准，1120x800dp 横屏平板）：
 * - 左媒体栏 45%（504dp），右歌词/队列栏 58.5%（655dp，自屏幕右缘起算）
 * - 封面视觉正方形 = 45% 屏高，控件带 = 视觉封面 + 120dp
 * - 传输键 52/52.5dp、键间距 30dp（竖屏仍为 61/58.5dp、43dp）
 * - 内容区上 96dp / 下 44dp：下方留白不能再大，否则音量行会被 Column 挤成 0 高度
 * - 右栏不挂在内容区里：整屏定位上 72dp / 下 56dp，可视高度 672dp，
 *   上沿在顶部胶囊之下、下沿在底部悬浮入口行上方（歌词区最大化，且不压控件）
 * - 左列主内容（封面/标题/控件带）整体上抬 20dp；右栏与最底部悬浮入口行留在原位
 *
 * 实现要点（避免切换时"重载"感）：
 * - 左列媒体是常驻单一实例，"居中 ↔ 左对齐"仅对容器 start padding 做动画
 * - 右侧歌词/队列面板用 AnimatedVisibility，从屏幕外右侧以 ~365ms 滑入 + 淡入，
 *   离开时反向滑出 + 淡出；面板隐藏时会离开组合，歌词滚动位置由常驻层传入的
 *   YosLyricScrollState 保留，重新进入时无动画定位到当前行，不会从顶部重滚
 * - 控件在横屏下常显（由 NowPlaying 的触摸超时逻辑保证）
 */
@Composable
internal fun NowPlayingLandscape(
    mainViewModel: MainViewModel,
    mediaViewModel: MediaViewModel,
    isPlayingStatusLambda: () -> Boolean,
    isPlayingOnChanged: (Boolean) -> Unit,
    nowPageLambda: () -> String,
    showControl: MutableState<Boolean>,
    lastClickTime: MutableLongState,
    translation: MutableState<Boolean>,
    translationMenuOpen: MutableState<Boolean> = remember { mutableStateOf(false) },
    lrcEntries: () -> List<LyricEntry>,
    thisMusicPlayingLambda: () -> YosMediaItem?,
    shuffleModeEnabled: MutableState<Boolean>,
    repeatMode: MutableIntState,
    onPrevious: () -> Unit,
    onStatus: (Boolean) -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onLyrics: () -> Unit,
    onPlaylist: () -> Unit,
    onComments: () -> Unit,
    onSlider: () -> Unit,
    onWhile: suspend () -> Unit,
    lyricState: YosLyricScrollState,
    onControlGesture: (Boolean) -> Unit = {},
    // 外壳封面 morph：上报横屏全屏封面节点的 LayoutCoordinates。
    // 横屏左列封面常驻（Lyric/PlayingList 页也在左列显示同一封面），
    // 与竖屏不同，morph 在所有子页面均可触发。
    albumCoverCoordsOnChanged: (LayoutCoordinates) -> Unit = {},
    // 外壳封面 morph 进行中时为 true：本节点停止绘制，
    // 避免与外壳单封面层同时画出两张图。
    albumCoverSuppressed: () -> Boolean = { false },
    // 封面按压动效状态：由外壳层建立并传入（横屏与竖屏共用同一份）。
    // 切页后封面改由外壳 CoverMorphLayer 绘制，它也要读同一份状态才能把
    // 松手时的倾角接着画完；状态在这里 remember 则外壳读不到（松手一帧抹平）。
    coverState: CoverArtworkState,
    // 歌手名点击 → 艺人主页（导航与收回由外壳回调负责）
    onOpenArtist: (String) -> Unit = {},
    // 更多菜单「前往该歌曲专辑」（外壳在当前 Tab 内导航并收回播放页）
    onOpenAlbum: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    // 评论页未登录 → 去登录（由外壳在当前 Tab 内 push 登录页）
    onOpenLogin: () -> Unit = {},
    dynamicCoverActive: Boolean = true,
    showMiniPlayer: Boolean = false
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current

    // 手机横屏与平板横屏是两套结构，不是同一套的参数缩放：
    // 手机横屏只有 ~853x394dp，分栏（媒体栏 + 歌词/队列栏）放不下，
    // 改走「封面居左 + 竖排控件栈居右」。用 smallestScreenWidthDp 判定，
    // 因为它与方向无关；screenWidthDp 在横屏时手机也会超过 600。
    if (configuration.smallestScreenWidthDp < 600) {
        NowPlayingLandscapePhone(
            mainViewModel = mainViewModel,
            mediaViewModel = mediaViewModel,
            isPlayingStatusLambda = isPlayingStatusLambda,
            isPlayingOnChanged = isPlayingOnChanged,
            nowPageLambda = nowPageLambda,
            showControl = showControl,
            lastClickTime = lastClickTime,
            translation = translation,
            lrcEntries = lrcEntries,
            thisMusicPlayingLambda = thisMusicPlayingLambda,
            shuffleModeEnabled = shuffleModeEnabled,
            repeatMode = repeatMode,
            onPrevious = onPrevious,
            onStatus = onStatus,
            onNext = onNext,
            onSeek = onSeek,
            onLyrics = onLyrics,
            onPlaylist = onPlaylist,
            onComments = onComments,
            onSlider = onSlider,
            onWhile = onWhile,
            lyricState = lyricState,
            onControlGesture = onControlGesture,
            albumCoverCoordsOnChanged = albumCoverCoordsOnChanged,
            albumCoverSuppressed = albumCoverSuppressed,
            coverState = coverState,
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            onOpenEqualizer = onOpenEqualizer,
            onOpenLogin = onOpenLogin,
            dynamicCoverActive = dynamicCoverActive,
            showMiniPlayer = showMiniPlayer
        )
        return
    }

    // 外层用 BoxWithConstraints：底部悬浮行在分栏态要与左列控件带共用同一个左边界，
    // 而 mediaStartPadding 由整屏宽度算出，两个区域必须在同一作用域里读它。
    BoxWithConstraints(Modifier.fillMaxSize()) {

        val outerPaneWidth = maxWidth
        val outerScreenHeight = LocalConfiguration.current.screenHeightDp.dp
        val outerCoverVisual = minOf(
            outerScreenHeight * 0.45f,
            outerPaneWidth * 0.45f - 120.dp
        ).coerceAtLeast(120.dp)
        val outerContentWidth = outerCoverVisual + 120.dp
        val outerMediaPaneWidth = outerPaneWidth * 0.45f
        val outerPage = nowPageLambda()
        val pillMask = remember { LyricPillMask() }
        val outerPanesOpen = outerPage != Album
        // 底部行左缘：
        // - 分栏态（歌词/评论/队列）：与左列控件带的**墨迹左缘**对齐。
        //   控件带在 LandscapeTitleBlock / PlayerControl 内部各缩 25dp，
        //   墨迹左缘 = mediaStartPadding + 25dp。原来硬编码 20dp，
        //   分栏态 mediaStartPadding 变成 12dp 后控件带墨迹在 37dp，
        //   设备块停在 20dp，肉眼就是「设备那块比上面的组件偏左」。
        // - Album 态：封面与控件带整屏居中，底部行仍是铺满整屏的悬浮条，
        //   设备块贴屏幕左下角（20dp），保持原设计，不跟着居中跑。
        val bottomRowStartPaddingState = animateDpAsState(
            targetValue = if (outerPanesOpen) {
                ((outerMediaPaneWidth - outerContentWidth) / 2).coerceAtLeast(0.dp) + 25.dp
            } else {
                20.dp
            },
            animationSpec = tween(durationMillis = 300),
            label = "bottomRowStartPadding"
        )

        // ── 右侧歌词/评论/队列栏几何（只由整屏尺寸决定）─────────────────────────
        // 它不再挂在下面那块 96/44 内容区里：歌词区此前被「内容区上 96dp + 行内 32dp 顶垫」
        // 和「内容区下 44dp + 栏内 40dp 内缩」两头夹住，实占 588dp。
        // 现在改为整屏定位：
        // - 上沿 72dp：位于顶部小白条与右上角人声分离/翻译胶囊（≈36..102dp）之下；
        // - 下沿 744dp：停在底部悬浮入口行（≈758dp 起）上方 14dp；
        // - 可视高度 672dp（原 588dp，+14%）。
        // 栏宽 58.5%（655dp，原 638dp）是被点击区卡住的上限：栏左缘 465dp，
        // 而左列控件带的墨迹右缘实测 ≈454dp（进度条/音量条右端、收藏与更多按钮）。
        // 栏再往左（例如 60% → 448dp）歌词层那整块「点一下收起」的点击区就会盖住
        // 音量条右端与「更多」按钮，表现为「点按钮却把歌词收起来了」。
        // 宽度剩下的增量从右侧留白拿：应用侧右侧留白 16→4dp，
        // 文字左缘 = 465 + 16 + 16 = 497dp，右缘 1100dp，行宽 603dp（原 574dp）。
        val rightPaneFraction = 0.585f
        val rightPaneTopPadding = 72.dp
        val rightPaneBottomPadding = 56.dp

        // 主内容区（顶部给翻译按钮留白）。
        // 底部留白从 84dp 收到 44dp：媒体列在音量行之前的内容就接近 620dp，
        // 音量行（26.5dp）+ PlayerControl 底部 15dp 会被 Column 挤到 0 高度而“静默消失”
        // （真机实测：音量条区域零墨迹，不是被浅色背景吃掉）。
        // 收小后内容区 660dp ≥ 整列 658dp，音量行拿回完整高度；
        // 底部悬浮行在另一个 Box 里贴底对齐，与音量行在 x 上不重叠。
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 96.dp, bottom = 44.dp)
        ) {
            // 分栏几何统一取自外层：底部行的左边界要在同一份数值上加 25dp，
            // 两处不能各算一遍，否则改一个漏一个就又是错位。
            val paneWidth = outerPaneWidth

            // 平板横屏定版：左列（封面/标题/控件带）整体上抬 20dp。
            // 右栏（歌词·评论·队列）已改为整屏定位（见外层 rightPaneFraction），不参与这次平移。
            // 不能靠改内容区的上下 padding 实现——左列内容在内容区内「居中」，
            // 同一份 padding 变化只会让它走一半、与右栏错位。
            val contentLift = 20.dp

            // 分栏几何（以正确布局的真机截图为准，1120x800dp 横屏平板）：
            // - 左媒体栏 45%（504dp）：控件列中心 252dp
            // - 右栏宽与上下沿不在这里算：右栏已改为整屏定位，见外层 rightPaneFraction
            // 两栏在视觉上错开，不会互相压字。
            val mediaPaneWidth = outerMediaPaneWidth

            // 封面呼吸内缩：播放态 7dp、暂停态 42dp。
            // 横屏取 42dp（竖屏为 34dp）：参考图实测「封面下缘 → 歌名墨迹上缘」= 57.7dp，
            // 等于 内缩 + 标题顶垫 12dp + 行首留白 ≈ 4dp，只有 42dp 内缩能对上。
            val breathInsetMax = 42.dp

            // 视觉正方形：约 45% 屏高（参考图 362dp），并限制不超过左媒体栏可用宽度。
            // 注意这里约束的是「看得见的封面」，不是布局占位——占位还要留出两侧呼吸内缩，
            // 否则暂停态会内缩 84dp（原写法实测只剩 292dp，明显小于参考图）。
            val coverVisual = outerCoverVisual
            // 布局占位 = 视觉正方形 + 两侧最大内缩：呼吸只改视觉尺寸，不推动下方标题与控件。
            val coverSize = coverVisual + breathInsetMax * 2

            // 标题行/控件行与封面同轴的宽度：进度条比视觉封面左右各宽 60dp
            // （参考图：控件带 482dp / 视觉封面 362dp）
            val contentWidth = outerContentWidth

            val page = nowPageLambda()
            val paneOpen = page != Album

            // 左列媒体：Album 在整块 pane 内居中（保持原行为）；
            // 右栏打开后，再以 contentWidth 为基准在左媒体栏内居中。
            // 底部行的左缘（bottomRowStartPadding）就是在这个值上加 25dp 得来的，
            // 两者共用同一份分栏几何。
            val mediaStartPaddingState = animateDpAsState(
                targetValue = if (paneOpen) {
                    ((mediaPaneWidth - contentWidth) / 2).coerceAtLeast(0.dp)
                } else {
                    ((paneWidth - contentWidth) / 2).coerceAtLeast(0.dp)
                },
                animationSpec = tween(durationMillis = 300),
                label = "mediaStartPadding"
            )


            // 左列媒体（常驻实例：封面不重载、进度轮询不重启）
            Box(
                Modifier
                    .fillMaxSize()
                    .dynamicStartPadding(mediaStartPaddingState)
                    // 封面/标题/控件带整体上抬；封面 morph 上报的坐标随之同步。
                    .offset { androidx.compose.ui.unit.IntOffset(0, -contentLift.roundToPx()) }
            ) {
                LandscapeMediaColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(contentWidth),
                    coverSize = coverSize,
                    breathInsetMax = breathInsetMax,
                    contentWidth = contentWidth,
                    isPlayingStatusLambda = isPlayingStatusLambda,
                    isPlayingOnChanged = isPlayingOnChanged,
                    thisMusicPlayingLambda = thisMusicPlayingLambda,
                    page = outerPage,
                    shuffleModeEnabledLambda = { shuffleModeEnabled.value },
                    onShuffleChanged = { shuffleModeEnabled.value = it },
                    repeatModeLambda = { repeatMode.intValue },
                    onRepeatChanged = { repeatMode.intValue = it },
                    onPrevious = onPrevious,
                    onStatus = onStatus,
                    onNext = onNext,
                    onSeek = onSeek,
                    onSlider = onSlider,
                    onWhile = onWhile,
                    onControlGesture = onControlGesture,
                    albumCoverCoordsOnChanged = albumCoverCoordsOnChanged,
                    albumCoverSuppressed = albumCoverSuppressed,
                    coverState = coverState,
                    // 单击左列封面 = 开/关歌词（与右下歌词入口同一个 lambda）
                    onCoverClick = onLyrics,
                    onOpenArtist = onOpenArtist,
                    onOpenAlbum = onOpenAlbum,
                    onOpenEqualizer = onOpenEqualizer,
                    dynamicCoverActive = dynamicCoverActive,
                    showMiniPlayer = showMiniPlayer
                )
            }

        }

        // ── 右栏：歌词 / 队列 / 评论 ─────────────────────────────────────────────
        // 整屏定位（上 72dp / 下 56dp），不再挂在上面那块 96/44 的内容区里，
        // 也不跟着左列做 contentLift 平移——歌词区因此拿到 672dp 可视高度。
        // 采用懒加载 + 保活常驻（KeepAliveSubPageHost）：切走只做水平滑出/淡出并跳过 place，
        // 不再销毁整棵歌词/队列/评论树，来回切换零重建卡顿。
        val previousPage = remember { mutableStateOf(outerPage) }
        val lyricAlpha = remember { Animatable(if (outerPage == Lyric) 1f else 0f) }
        val listAlpha = remember { Animatable(if (outerPage == PlayingList) 1f else 0f) }
        val commentAlpha = remember { Animatable(if (outerPage == Comment) 1f else 0f) }
        val lyricSlideX = remember { Animatable(if (outerPage == Lyric) 0f else 1f) }
        val listSlideX = remember { Animatable(if (outerPage == PlayingList) 0f else 1f) }
        val commentSlideX = remember { Animatable(if (outerPage == Comment) 0f else 1f) }

        LaunchedEffect(outerPage, showMiniPlayer) {
            val from = previousPage.value
            previousPage.value = outerPage
            val slideInSpec = tween<Float>(durationMillis = 365, easing = FastOutSlowInEasing)
            val slideOutSpec = tween<Float>(durationMillis = 274, easing = FastOutSlowInEasing)
            val fadeInSpec = tween<Float>(durationMillis = 250)
            val fadeOutSpec = tween<Float>(durationMillis = 205)

            if (showMiniPlayer) {
                lyricAlpha.snapTo(if (outerPage == Lyric) 1f else 0f)
                listAlpha.snapTo(if (outerPage == PlayingList) 1f else 0f)
                commentAlpha.snapTo(if (outerPage == Comment) 1f else 0f)
                lyricSlideX.snapTo(if (outerPage == Lyric) 0f else 1f)
                listSlideX.snapTo(if (outerPage == PlayingList) 0f else 1f)
                commentSlideX.snapTo(if (outerPage == Comment) 0f else 1f)
                return@LaunchedEffect
            }

            fun animatePane(
                targetPage: String,
                alphaAnim: Animatable<Float, *>,
                slideAnim: Animatable<Float, *>,
            ) {
                val entering = outerPage == targetPage
                val leaving = from == targetPage && outerPage != targetPage
                when {
                    entering && from == Album -> {
                        launch {
                            slideAnim.snapTo(1f)
                            slideAnim.animateTo(0f, slideInSpec)
                        }
                        launch { alphaAnim.animateTo(1f, fadeInSpec) }
                    }
                    entering -> {
                        launch { slideAnim.snapTo(0f) }
                        launch { alphaAnim.animateTo(1f, fadeInSpec) }
                    }
                    leaving && outerPage == Album -> {
                        launch { slideAnim.animateTo(1f, slideOutSpec) }
                        launch { alphaAnim.animateTo(0f, fadeOutSpec) }
                    }
                    leaving -> {
                        launch { slideAnim.snapTo(0f) }
                        launch { alphaAnim.animateTo(0f, fadeOutSpec) }
                    }
                    else -> {
                        launch { alphaAnim.snapTo(0f) }
                        launch { slideAnim.snapTo(1f) }
                    }
                }
            }

            animatePane(Lyric, lyricAlpha, lyricSlideX)
            animatePane(PlayingList, listAlpha, listSlideX)
            animatePane(Comment, commentAlpha, commentSlideX)
        }

        // 固定右栏尺寸，内容只在 X 轴平移；不使用 AnimatedContent 的尺寸变换，
        // 因此不会出现从右下向左上的斜向/缩放运动。
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(rightPaneFraction)
                .padding(top = rightPaneTopPadding, bottom = rightPaneBottomPadding)
        ) {
            // 从 Album 打开歌词时水平滑入；从队列/评论切到歌词时只淡入淡出。
            KeepAliveSubPageHost(
                isSelected = outerPage == Lyric,
                isVisible = { outerPage == Lyric || lyricAlpha.value > 0.001f },
                modifier = Modifier.graphicsLayer {
                    translationX = size.width * lyricSlideX.value
                    alpha = lyricAlpha.value
                }
            ) {
                Lyric(
                    lyricState = lyricState,
                    lrcEntries = lrcEntries,
                    weightLambda = { false },
                    translationLambda = { translation.value },
                    mainViewModel = mainViewModel,
                    mediaViewModel = mediaViewModel,
                    onBackClick = {
                        showControl.value = true
                        lastClickTime.longValue = TimeUtils.getNowMills()
                    },
                    // 顶垫归零：可视高度已经给到 672dp，再多垫 32dp 会把当前行压到
                    // 0.12 x 672 ≈ 81dp 之外，整块歌词反而下坠、下方留白继续变多。
                    // 当前行中心落在 72 + 0.12 x 672 ≈ 153dp（原来 ≈ 179dp），
                    // 上方仍保留 1 行淡出行、下方多出约 48dp 可用高度。
                    topSpacerHeight = 0.dp,
                    topSpacerWithStatusBar = false,
                    // 标题栏贴着屏幕右缘：右侧留白收到 4dp，把 12dp 让给行宽；
                    // 左侧仍 16dp，和左列控件带之间保留约 43dp 空档。
                    startInset = 16.dp,
                    endInset = 4.dp,
                    modifier = Modifier.fillMaxSize(),
                    viewModifier = pillMask.lyricsLayer { outerPage == Lyric },
                    active = !showMiniPlayer && outerPage == Lyric,
                    isPlaying = isPlayingStatusLambda
                )
            }

            // 从 Album 打开队列时水平滑入；从歌词/评论切到队列时淡入淡出。
            // 透明度直传叶子 .overlayEffect { alpha }，宿主仅做水平位移不建离屏层，杜绝动画中变暗、结束闪亮。
            KeepAliveSubPageHost(
                isSelected = outerPage == PlayingList,
                isVisible = { outerPage == PlayingList || listAlpha.value > 0.001f },
                modifier = Modifier.graphicsLayer {
                    translationX = size.width * listSlideX.value
                }
            ) {
                PlayerQueuePage(
                    shuffleModeEnabledLambda = { shuffleModeEnabled.value },
                    shuffleModeOnChanged = { shuffleModeEnabled.value = it },
                    repeatModeLambda = { repeatMode.intValue },
                    repeatModeOnChanged = { repeatMode.intValue = it },
                    thisMusicPlayingLambda = thisMusicPlayingLambda,
                    horizontalPadding = 20.dp,
                    heightFraction = 1f,
                    modifier = Modifier.fillMaxSize(),
                    active = !showMiniPlayer && outerPage == PlayingList,
                    selected = !showMiniPlayer && outerPage == PlayingList,
                    inlineCurrent = true,
                    landscapeHeader = true,
                    contentAlpha = { listAlpha.value },
                )
            }

            // 评论：与歌词/队列同款编排（从 Album 进横滑入，页间切换只淡入淡出）
            KeepAliveSubPageHost(
                isSelected = outerPage == Comment,
                isVisible = { outerPage == Comment || commentAlpha.value > 0.001f },
                modifier = Modifier.graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    translationX = size.width * commentSlideX.value
                    alpha = commentAlpha.value
                }
            ) {
                SongCommentsPanel(
                    hash = thisMusicPlayingLambda()?.kugouHash(),
                    onOpenLogin = onOpenLogin,
                    modifier = Modifier.fillMaxSize(),
                    active = !showMiniPlayer && outerPage == Comment,
                )
            }
        }

        // 右上角悬浮控制：仅在歌词页显示（人声分离药丸向下展开 + 翻译切换按钮）
        AnimatedVisibility(
            visible = outerPage == Lyric,
            enter = fadeIn(animationSpec = tween(250)),
            exit = fadeOut(animationSpec = tween(205)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 20.dp, end = 30.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VocalSeparationPill(
                    modifier = pillMask.vocalButton,
                    enabled = !showMiniPlayer && outerPage == Lyric,
                    expandDownward = true
                )

                TranslationToggleWithPopover(
                    modifier = pillMask.translationButton,
                    translation = translation,
                    enabled = !showMiniPlayer && outerPage == Lyric,
                    menuOpen = translationMenuOpen,
                    alignment = PopupPositionProvider.Align.End,
                    preferAbove = false,
                    onInteraction = {
                        showControl.value = true
                        lastClickTime.longValue = TimeUtils.getNowMills()
                    },
                )
            }
        }

        // 底部悬浮行：输出设备（左）& 歌词/队列入口（右）
        //
        // 左缘由 bottomRowStartPadding 给出：分栏态与上方控件带的墨迹左缘严格对齐
        // （见该变量的注释），Album 态仍贴屏幕左下角 20dp。
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .overlayEffect { 0.4f }
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 4.dp)
                .dynamicStartPadding(bottomRowStartPaddingState),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AirPlay(fill = false)

            Spacer(Modifier.weight(1f))

            // 两个入口各自 56dp 定宽槽位、紧邻排布：参考图实测两个图标中心相距 55.5dp
            // （歌词 1016.5dp / 队列 1072.0dp），即槽位之间没有额外间隔。
            LyricsEntryButton(
                modifier = Modifier.width(56.dp),
                onLyrics = onLyrics,
                nowPage = nowPageLambda
            )

            // 本地歌曲没有评论资源：入口不出现；设置开关关闭同样隐藏
            if (SettingsLibrary.NowPlayingShowCommentsEntry && thisMusicPlayingLambda()?.kugouHash() != null) {
                CommentEntryButton(
                    modifier = Modifier.width(56.dp),
                    onComments = onComments,
                    nowPage = nowPageLambda
                )
            }

            QueueEntryButton(
                modifier = Modifier.width(56.dp),
                onPlaylist = onPlaylist,
                nowPage = nowPageLambda
            )
        }
    }
}

private fun Modifier.dynamicStartPadding(paddingState: State<Dp>): Modifier = layout { measurable, constraints ->
    val startPx = paddingState.value.roundToPx().coerceAtLeast(0)
    val innerMaxW = if (constraints.hasBoundedWidth) {
        (constraints.maxWidth - startPx).coerceAtLeast(0)
    } else {
        constraints.maxWidth
    }
    val innerMinW = if (constraints.hasBoundedWidth) {
        (constraints.minWidth - startPx).coerceIn(0, innerMaxW)
    } else {
        constraints.minWidth
    }
    val placeable = measurable.measure(
        constraints.copy(minWidth = innerMinW, maxWidth = innerMaxW)
    )
    val width = if (constraints.hasBoundedWidth) {
        constraints.maxWidth
    } else {
        (placeable.width + startPx).coerceAtLeast(constraints.minWidth)
    }
    layout(width, placeable.height) {
        placeable.placeRelative(startPx, 0)
    }
}

internal fun tabletLandscapeFittedCoverSize(targetSize: Dp, availableHeight: Dp): Dp =
    minOf(targetSize, (availableHeight - 8.dp).coerceAtLeast(0.dp))

/**
 * 横屏媒体列（平板）：封面 + 标题 + 控件（进度/时间/传输/音量），固定宽度、左对齐。
 * 所在容器的 start padding 由 [NowPlayingLandscape] 动画控制（居中 ↔ 左对齐）。
 * coverSize 是布局占位，看得见的正方形 = coverSize - 2 x 当前呼吸内缩。
 */
@Composable
private fun LandscapeMediaColumn(
    modifier: Modifier = Modifier,
    coverSize: Dp,
    breathInsetMax: Dp,
    contentWidth: Dp,
    isPlayingStatusLambda: () -> Boolean,
    isPlayingOnChanged: (Boolean) -> Unit,
    thisMusicPlayingLambda: () -> YosMediaItem?,
    page: String,
    shuffleModeEnabledLambda: () -> Boolean,
    onShuffleChanged: (Boolean) -> Unit,
    repeatModeLambda: () -> Int,
    onRepeatChanged: (Int) -> Unit,
    onPrevious: () -> Unit,
    onStatus: (Boolean) -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onSlider: () -> Unit,
    onWhile: suspend () -> Unit,
    onControlGesture: (Boolean) -> Unit = {},
    // 外壳封面 morph：上报横屏封面视觉矩形（内层正方形 Box）的 LayoutCoordinates。
    // 与竖屏结构对齐——外层 Box 承载呼吸 padding，内层 Box.fillMaxWidth().aspectRatio(1f)
    // 是 morph 终点的实际视觉正方形，交接时逐像素吻合。
    albumCoverCoordsOnChanged: (LayoutCoordinates) -> Unit = {},
    // 外壳封面 morph 进行中时为 true：本节点在图层面隐藏，由外壳单封面层接管。
    albumCoverSuppressed: () -> Boolean = { false },
    // 封面按压动效状态：由外壳层建立并传入（见 NowPlayingLandscape 的同名参数）。
    coverState: CoverArtworkState,
    // 单击封面 = 开/关歌词（与歌词入口按钮同一套逻辑）
    onCoverClick: () -> Unit = {},
    // 歌手名点击 → 艺人主页
    onOpenArtist: (String) -> Unit = {},
    // 更多菜单「前往该歌曲专辑」
    onOpenAlbum: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    dynamicCoverActive: Boolean = true,
    showMiniPlayer: Boolean = false
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.BottomCenter
        ) {
            if (SettingsLibrary.NowplayingStaticFullScreenAlbum) {
                // 全屏渐进模糊封面由底层 GLES 统一绘制，铺满标题上方完整封面槽位作为点击热区，
                // 避免折叠屏或暂停态因卡片呼吸内缩导致封面边缘出现点击死区。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onCoverClick
                        )
                )
            } else {
                val fittedCoverSize = tabletLandscapeFittedCoverSize(coverSize, maxHeight)
                LandscapeAlbumCover(
                    coverSize = fittedCoverSize,
                    breathInsetMax = breathInsetMax,
                    isPlayingStatusLambda = isPlayingStatusLambda,
                    thisMusicPlayingLambda = thisMusicPlayingLambda,
                    albumCoverCoordsOnChanged = albumCoverCoordsOnChanged,
                    albumCoverSuppressed = albumCoverSuppressed,
                    coverState = coverState,
                    onCoverClick = onCoverClick,
                    dynamicCoverActive = dynamicCoverActive
                )
            }
        }

        // 标题/歌手 + 收藏等（与进度条左右缘对齐：补偿 PlayerControl 内部 25dp padding）
        LandscapeTitleBlock(
            modifier = Modifier
                .padding(top = 12.dp)
                .width(contentWidth)
                .padding(horizontal = 25.dp),
            thisMusicPlayingLambda = thisMusicPlayingLambda,
            page = page,
            interactive = !showMiniPlayer,
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            onOpenEqualizer = onOpenEqualizer,
        )

        // 进度/时间/传输（五键 shuffle+prev/play/next+repeat）/音量，定高不扩展
        // 横屏传输键比竖屏小一档（参考图实测：prev/next 52dp、play 52.5dp、键间距 30dp，
        // 三键中心相距 82.5dp；竖屏的 61/58.5/43 会给出 102.75dp，明显偏大）
        PlayerControl(
            isPlayingLambda = isPlayingStatusLambda,
            isPlayingOnChanged = isPlayingOnChanged,
            onPrevious = onPrevious,
            onStatus = onStatus,
            onNext = onNext,
            onSeek = onSeek,
            onSlider = onSlider,
            shuffleModeEnabledLambda = shuffleModeEnabledLambda,
            onShuffleChanged = onShuffleChanged,
            repeatModeLambda = repeatModeLambda,
            onRepeatChanged = onRepeatChanged,
            transportExpands = false,
            showShuffleRepeat = true,
            showBottomRow = false,
            transportButtonSize = 52.dp,
            playButtonSize = 52.5.dp,
            transportSpacing = 30.dp,
            modifier = Modifier
                .padding(top = 6.dp)
                .width(contentWidth),
            onWhile = onWhile,
            onControlGesture = onControlGesture,
            active = !showMiniPlayer
        )
    }
}

/**
 * 横屏封面（手机/平板共用）：保留播放/暂停呼吸缩放。
 *
 * coverSize 是「布局占位」，看得见的正方形 = coverSize - 2 x 当前呼吸内缩；
 * 内缩播放态 breathInsetMin（默认 7dp）、暂停态 breathInsetMax。占位按最大内缩
 * 预留，因此呼吸只改变视觉尺寸，不会推动下方标题与控件（两处调用点若把内缩算错，
 * 就会出现「额定尺寸对得上、看得见的小一圈」——平板横屏曾经就是这样）。
 *
 * 内层 fillMaxWidth().aspectRatio(1f) 是 morph 终点的实际视觉正方形，
 * 坐标只上报这一层，与竖屏 Album 结构逐像素吻合；ShadowImageWithCache 默认
 * cornerRadius=8.dp，与 morphCornerEndDp=8f 一致。
 */
@Composable
private fun LandscapeAlbumCover(
    coverSize: Dp,
    breathInsetMax: Dp,
    // 播放态的最小内缩：手机横屏用它把「看得见的封面」钉在额定尺寸附近，
    // 平板与旧行为保持 7dp。
    breathInsetMin: Dp = 7.dp,
    isPlayingStatusLambda: () -> Boolean,
    thisMusicPlayingLambda: () -> YosMediaItem?,
    topPadding: Dp = 8.dp,
    albumCoverCoordsOnChanged: (LayoutCoordinates) -> Unit = {},
    albumCoverSuppressed: () -> Boolean = { false },
    // 封面按压动效状态：由外壳层建立并传入（见 NowPlayingLandscape 的同名参数）。
    coverState: CoverArtworkState,
    // 单击封面 = 开/关歌词（与歌词入口按钮同一套逻辑）
    onCoverClick: () -> Unit = {},
    dynamicCoverActive: Boolean = true
) {
    YosWrapper {
        val springSpec: AnimationSpec<Float> = remember("LandscapeAlbum_springSpec") {
            SpringSpec(stiffness = 300f, dampingRatio = 1f, visibilityThreshold = 0.001f)
        }

        val tweenSpec: AnimationSpec<Float> = remember("LandscapeAlbum_tweenSpec") {
            TweenSpec(durationMillis = 350, easing = EaseOutQuart)
        }

        val scaleState = animateFloatAsState(
            targetValue = if (isPlayingStatusLambda()) 0f else 1f,
            animationSpec = if (isPlayingStatusLambda()) springSpec else tweenSpec,
            visibilityThreshold = 0.001f
        )

        // 单击封面 = 开/关歌词：手势节点（外框）写状态，渲染面（图片）读状态。
        // 状态由外壳层建立并传入（见参数 coverState）——切页后外壳 CoverMorphLayer
        // 是唯一的封面绘制者，必须读同一份，否则松手时倾角被一帧抹平。
        // 闸门：横屏左列封面在所有子页面都是同一张大封面，没有"小封面态"，所以恒为 true。
        // 外壳封面 morph 期间不再作为闸门（那是 300~500ms 瞬时窗口，会把按下那一刻的动效
        // 整段挡掉；此刻真封面虽透明，但把动效挡掉只会让"点了没反应"，不做这件事）。
        val coverEnabled: () -> Boolean = { true }

        Box(
            modifier = Modifier.padding(top = topPadding),
            contentAlignment = Alignment.BottomCenter
        ) {
            // 外层：size(coverSize) 为布局占位；layout 内读取 scaleState 做呼吸内缩（零重组）。
            Box(
                modifier = Modifier
                    .size(coverSize)
                    .layout { measurable, constraints ->
                        val insetDp = breathInsetMin + (breathInsetMax - breathInsetMin) * scaleState.value
                        val insetPx = insetDp.roundToPx().coerceAtLeast(0)
                        val innerW = (constraints.maxWidth - insetPx * 2).coerceAtLeast(0)
                        val innerH = (constraints.maxHeight - insetPx).coerceAtLeast(0)
                        val placeable = measurable.measure(Constraints.fixed(innerW, innerH))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.placeRelative(insetPx, 0)
                        }
                    },
                contentAlignment = Alignment.BottomCenter
            ) {
                // 内层：fillMaxWidth().aspectRatio(1f) 为实际视觉正方形，
                // onGloballyPositioned 上报给 CoverMorphGeometry.album
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .onGloballyPositioned { albumCoverCoordsOnChanged(it) }
                        // 点击面严格等于封面正方形（点击会等按下动效跑满再发）
                        .coverArtworkGesture(
                            state = coverState,
                            enabled = coverEnabled,
                            onClick = onCoverClick
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // 开启全屏渐进模糊封面时由底层 GLES 统一绘制横屏左/居中封面，此处仅保留布局占位、坐标上报与点击交互。
                    if (!SettingsLibrary.NowplayingStaticFullScreenAlbum) {
                        val vinylMode = SettingsLibrary.NowplayingVinylCover
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    // morph 期间由外壳单封面层接管，本节点在图层面隐藏；
                                    // 读 State 只失效图层，不触发重组、不改布局占位。
                                    alpha = if (albumCoverSuppressed()) 0f else 1f
                                }
                                // 交互动效层（3D 倾斜/缩放 + 涟漪 + 描边高光）：变换不动上报给外壳
                                // morph 的那个外层 aspectRatio 节点，几何端点不受影响。
                                .coverArtworkEffect(
                                    state = coverState,
                                    shape = if (vinylMode) CircleShape else null,
                                    rimHighlight = !vinylMode
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            // 阴影层：独立于封面图层，只按封面尺寸画一次。
                            // 必须挂在图层之外——dropShadow 是原生 Canvas + BlurMaskFilter
                            // 的绘制，依赖所在图层 alpha 为 1；交叉淡化时每张封面自己的图层
                            // alpha 在 0..1 之间，阴影会被一并抹掉（"切歌时阴影消失"）。
                            // 参数与 ShadowImageWithCache 的默认投影逐项一致
                            // （0.23f / Large / overlay），交接瞬间不跳。
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .dropShadow(
                                        shape = if (vinylMode) {
                                            CircleShape
                                        } else {
                                            remember("LandscapeAlbum_shadowShape") {
                                                YosRoundedCornerShape(8.dp)
                                            }
                                        },
                                        shadowAlpha = 0.23f,
                                        shadowType = ShadowType.Large,
                                        overlay = true
                                    )
                            )
                            // 新旧封面交叉淡化：与竖屏大封面、背景共用同一条时间轴。
                            ArtworkCrossfadeLayers(
                                transition = LocalTrackArtworkTransition.current,
                                artwork = { thisMusicPlayingLambda()?.thumb },
                                scaleOnTransition = true
                            ) { layerArtwork, layerModifier ->
                                if (vinylMode) {
                                    VinylDiscArtwork(
                                        data = layerArtwork,
                                        highRes = true,
                                        modifier = layerModifier.fillMaxSize()
                                    )
                                } else {
                                    ShadowImageWithCache(
                                        dataLambda = { layerArtwork },
                                        contentDescription = null,
                                        modifier = layerModifier.fillMaxSize(),
                                        imageQuality = ImageQuality.RAW,
                                        // 与竖屏大封面同档位：400 档在横屏同样被放大到发虚。
                                        hiresCover = true,
                                        shadowOverlay = true,
                                        // 投影由外层容器画过，逐图层再画会被图层 alpha 抹淡。
                                        drawShadow = false
                                    )
                                }
                            }
                            if (vinylMode) {
                                VinylCenterDynamicCover(
                                    videoUri = yos.music.player.data.objects.DynamicCoverState.videoUri,
                                    isPlaying = isPlayingStatusLambda,
                                    active = dynamicCoverActive,
                                    suppressed = albumCoverSuppressed
                                )
                            } else {
                                yos.music.player.ui.widgets.basic.DynamicCoverVideoOverlay(
                                    videoUri = yos.music.player.data.objects.DynamicCoverState.videoUri,
                                    isPlaying = isPlayingStatusLambda,
                                    active = dynamicCoverActive,
                                    suppressed = albumCoverSuppressed,
                                    modifier = Modifier.clip(
                                        remember("LandscapeAlbum_dycoverShape") {
                                            YosRoundedCornerShape(8.dp)
                                        }
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 横屏标题块（手机/平板共用）：歌名 + 歌手 + 收藏/更多，与进度条左右缘对齐。
 * 横向 padding 由调用方给：控件带用 25dp（补偿 PlayerControl 内部 padding），
 * 手机横屏沿用竖屏的 32dp（参考图里标题比轨道再内收约 7dp）。
 */
@Composable
private fun LandscapeTitleBlock(
    modifier: Modifier = Modifier,
    thisMusicPlayingLambda: () -> YosMediaItem?,
    page: String,
    interactive: Boolean,
    // 歌手名点击 → 艺人主页（导航与收回由外壳回调负责）
    onOpenArtist: (String) -> Unit = {},
    // 更多菜单「前往该歌曲专辑」（导航与收回同上）
    onOpenAlbum: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
) {
    YosWrapper {
        val currentTrack = thisMusicPlayingLambda()
        AnimatedContent(
            targetState = currentTrack,
            transitionSpec = {
                fadeIn() togetherWith fadeOut() using SizeTransform(clip = false)
            },
            modifier = modifier
        ) { track ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val metadataActive = interactive && track == currentTrack
                NowPlayingMetadata(
                    track = track,
                    page = page,
                    onArtistClick = onOpenArtist,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(end = 15.dp),
                    interactive = metadataActive,
                    marqueeEnabled = metadataActive,
                )

                YosWrapper {
                    ActionButtonsRow(
                        thisMusicPlayingLambda,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        onOpenEqualizer = onOpenEqualizer,
                    )
                }
            }
        }
    }
}

/**
 * 播放页横屏（手机）适配布局：封面居左 + 竖排控件栈居右。
 *
 * 手机横屏只有约 853x394dp，放不下平板那套「左媒体栏 + 右歌词/队列栏」分栏，
 * 因此按参考图改成：封面在左侧垂直居中，右侧一列沿用竖屏顺序
 * （歌名/歌手 → 进度 → 时间 → 传输 → 音量）。打开歌词或队列时整块控件区被
 * 替换，封面与标题不动，底部行始终留在列尾——切换时不产生整页重排。
 *
 * 参考图实测（Album 态与歌词态两张互相校验）：
 * - 封面左缘 79.8dp；额定尺寸按屏高 0.78x 取（在整窗口垂直居中，不受右列高度封顶，
 *   实见 ≈300dp、占窗高约 76%；旧写法实见仅 ≈0.57x屏高，用户反馈“看不出大”）
 * - 控件带（进度条实占）410.6..801.2，中心 605.9
 * - 传输只有三键（手机横屏不放随机/循环）：prev/play/next 中心
 *   490.0 / 605.6 / 721.0 → 按钮沿用竖屏 61 / 58.5dp，键间距取 56dp
 * - 底部行中心 435.4 / 606.4 / 777.1，与「56dp 槽位 + SpaceBetween 铺在控件带内」吻合
 */
@Composable
private fun NowPlayingLandscapePhone(
    mainViewModel: MainViewModel,
    mediaViewModel: MediaViewModel,
    isPlayingStatusLambda: () -> Boolean,
    isPlayingOnChanged: (Boolean) -> Unit,
    nowPageLambda: () -> String,
    showControl: MutableState<Boolean>,
    lastClickTime: MutableLongState,
    translation: MutableState<Boolean>,
    lrcEntries: () -> List<LyricEntry>,
    thisMusicPlayingLambda: () -> YosMediaItem?,
    shuffleModeEnabled: MutableState<Boolean>,
    repeatMode: MutableIntState,
    onPrevious: () -> Unit,
    onStatus: (Boolean) -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onLyrics: () -> Unit,
    onPlaylist: () -> Unit,
    onComments: () -> Unit,
    onSlider: () -> Unit,
    onWhile: suspend () -> Unit,
    lyricState: YosLyricScrollState,
    onControlGesture: (Boolean) -> Unit,
    albumCoverCoordsOnChanged: (LayoutCoordinates) -> Unit,
    albumCoverSuppressed: () -> Boolean,
    // 封面按压动效状态：由外壳层建立并传入（见 NowPlayingLandscape 的同名参数）。
    coverState: CoverArtworkState,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onOpenLogin: () -> Unit = {},
    dynamicCoverActive: Boolean = true,
    showMiniPlayer: Boolean = false
) {
    val context = LocalContext.current

    Box(Modifier.fillMaxSize()) {
        // 底部吃 navigationBarsPadding（真实手势条 inset）。
        // 左侧封面保持 top=56.dp / bottom=18.dp 居中（与小白条和整体视觉标定一致）；
        // 右侧列顶部对齐左侧封面顶边、底部对齐左侧封面底边（让底栏 4 按钮落到封面底边，腾出更多内容区高度），
        // 且所有页面恒定不随切页跳动。
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            val density = LocalDensity.current

            // 封面尺寸按用户参考图（红框）标定，且区分两态：
            // - 播放态（开始播放后放大）看得见的正方形 ≈305dp，填满红框（x53→374、y50→351）；
            // - 暂停态 ≈228dp。呼吸只改视觉尺寸、不改占位，因此不推动右列。
            // 占位 coverSize = 播放态视觉 + 2 x 播放内缩；暂停内缩 = 播放内缩 + (播放-暂停)/2。
            val playInset = 4.dp
            val coverPlayVisible = 305.dp
            val coverPauseVisible = 228.dp
            val breathInsetMax = playInset + (coverPlayVisible - coverPauseVisible) / 2f
            val coverSize = coverPlayVisible + playInset * 2f

            // 计算左侧封面（播放态）视觉顶边与底边：封面在 top=56.dp / bottom=18.dp 区域内垂直居中。
            // - LandscapeTitleBlock 内歌名文字顶边比容器顶低约 5.6dp，减 6dp 后文字顶边与左侧封面顶边齐平，
            //   同时下限 38.dp 保证永远留出状态栏下方呼吸空间、绝不撞状态栏；
            // - 右侧底栏 4 按钮向下落到左侧封面底边附近（保留至少 2dp 在手势条安全区之上），释放更多显示高度。
            val coverBoxHeight = (maxHeight - 56.dp - 18.dp).coerceAtLeast(0.dp)
            val coverVisualTop = 56.dp + (coverBoxHeight - coverPlayVisible) / 2f
            val coverVisualBottom = coverVisualTop + coverPlayVisible
            val rightColumnTopPadding = (coverVisualTop - 6.dp).coerceIn(38.dp, 50.dp)
            val rightColumnBottomPadding = (maxHeight - coverVisualBottom - 8.dp).coerceAtLeast(2.dp)

            val page = nowPageLambda()

            // 歌词页底部 4 图标显隐弹簧（与竖屏 BottomDock 完全同一套弹簧/缩放/透明度/位移曲线）：
            // 非歌词页常显；歌词页由 showControl 驱动（上滑歌词或 2.5s 静默隐藏，点按/下滑歌词唤醒）。
            val phoneBottomDockMotion = rememberPlayerControlLayeredMotion(
                visible = page != Lyric || showControl.value,
                snapImmediately = showMiniPlayer,
            )
            val bottomDockSlideDistancePx = with(density) {
                PlayerControlMotionTier.BottomDock.slideDistanceDp.dp.toPx()
            }
            val bottomOcclusion = remember { PlayerControlOcclusion() }
            val phoneHiddenTapRegion = remember { PlayerHiddenControlTapRegion() }
            var bottomDockHeightPx by remember { mutableIntStateOf(0) }
            val bottomDockReserve = if (bottomDockHeightPx > 0) {
                with(density) { bottomDockHeightPx.toDp() }
            } else {
                48.dp
            }

            val phoneLyricAlpha = remember { Animatable(if (page == Lyric) 1f else 0f) }
            val phoneListAlpha = remember { Animatable(if (page == PlayingList) 1f else 0f) }
            val phoneCommentAlpha = remember { Animatable(if (page == Comment) 1f else 0f) }
            LaunchedEffect(page, showMiniPlayer) {
                if (showMiniPlayer) {
                    phoneLyricAlpha.snapTo(if (page == Lyric) 1f else 0f)
                    phoneListAlpha.snapTo(if (page == PlayingList) 1f else 0f)
                    phoneCommentAlpha.snapTo(if (page == Comment) 1f else 0f)
                } else {
                    launch {
                        phoneLyricAlpha.animateTo(
                            if (page == Lyric) 1f else 0f,
                            PlayerControlsFadeSpec
                        )
                    }
                    launch {
                        phoneListAlpha.animateTo(
                            if (page == PlayingList) 1f else 0f,
                            PlayerControlsFadeSpec
                        )
                    }
                    launch {
                        phoneCommentAlpha.animateTo(
                            if (page == Comment) 1f else 0f,
                            PlayerControlsFadeSpec
                        )
                    }
                }
            }

            // 封面：左缘按红框取 start=49dp（播放态内缩 4dp 后视觉左缘≈53dp），
            // 在原 top=56.dp / bottom=18.dp 区域内垂直居中；不再作为 Row 子项，避免右列高度反过来封顶封面。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 56.dp, bottom = 18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 49.dp)
                ) {
                    LandscapeAlbumCover(
                        coverSize = coverSize,
                        breathInsetMax = breathInsetMax,
                        breathInsetMin = playInset,
                        topPadding = 0.dp,
                        isPlayingStatusLambda = isPlayingStatusLambda,
                        thisMusicPlayingLambda = thisMusicPlayingLambda,
                        albumCoverCoordsOnChanged = albumCoverCoordsOnChanged,
                        albumCoverSuppressed = albumCoverSuppressed,
                        coverState = coverState,
                        // 单击封面 = 开/关歌词
                        onCoverClick = onLyrics,
                        dynamicCoverActive = dynamicCoverActive
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = rightColumnTopPadding, bottom = rightColumnBottomPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 右列起点固定在参考图位置（标题左缘≈427dp）：封面 49dp + 占位 313dp + 空档 34dp
                Spacer(Modifier.width(49.dp + coverSize + 34.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(end = 27.dp)
                ) {
                    LandscapeTitleBlock(
                        // 固定底距 6.dp（PlayerControl 内部另补 14.dp 维持原 20.dp 观感）：
                        // 切换 Album ↔ 歌词/队列/评论 时标题与淡出中的控件均零跳动。
                        // 左右统一 26.dp，与进度条（25dp）、评论输入框（26dp）、歌词（10+16=26dp）和底栏严格齐平。
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .padding(horizontal = 26.dp),
                        thisMusicPlayingLambda = thisMusicPlayingLambda,
                        page = page,
                        interactive = !showMiniPlayer,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        onOpenEqualizer = onOpenEqualizer,
                    )

                    // 控件区 / 歌词 / 队列 / 评论 + 底部悬浮入口行：
                    // - 歌词页铺满整块剩余高度，底栏（zIndex=2f）盖在上面并通过 playerLyricsControlMask 随底栏同频收放；
                    // - 控件 / 队列 / 评论页保留 bottomDockReserve，避免与底栏重叠。
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (page != Lyric) 1f else 0f)
                                .padding(bottom = bottomDockReserve)
                        ) {
                            val controlsAlphaState = rememberPlayerControlsFadeAlpha(
                                visible = page == Album,
                                snapImmediately = showMiniPlayer,
                                label = "PhoneLandscapeControlsAlpha",
                            )

                            // 控件常驻组合：进度轮询与滑块位置都挂在它身上。
                            // 使用 playerControlFadeHost（ModulateAlpha + 稳态撤层 + 隐态零 place）：
                            // - 切换页时与右侧面板同走 220ms FastOutSlowInEasing 平滑交叉淡入淡出；
                            // - ModulateAlpha 保持 overlayEffect Plus 加性提亮不发灰；
                            // - 隐态跳过 place，零绘制开销且保留 sliderPosition 不重置。
                            PlayerControl(
                                isPlayingLambda = isPlayingStatusLambda,
                                isPlayingOnChanged = isPlayingOnChanged,
                                onPrevious = onPrevious,
                                onStatus = onStatus,
                                onNext = onNext,
                                onSeek = onSeek,
                                onSlider = onSlider,
                                shuffleModeEnabledLambda = { shuffleModeEnabled.value },
                                onShuffleChanged = { shuffleModeEnabled.value = it },
                                repeatModeLambda = { repeatMode.intValue },
                                onRepeatChanged = { repeatMode.intValue = it },
                                transportExpands = true,
                                showShuffleRepeat = false,
                                showBottomRow = false,
                                transportSpacing = 56.dp,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 14.dp)
                                    .playerControlFadeHost(
                                        opacity = { controlsAlphaState.value },
                                    ),
                                onWhile = onWhile,
                                onControlGesture = onControlGesture,
                                active = !showMiniPlayer
                            )

                            if (page != Album) {
                                // 收起期间挡住控件触摸：看不见但还能点的播放键不能留。
                                // 放在歌词/队列之前，上层面板仍然吃得到自己的手势。
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {}
                                        )
                                )
                            }

                            KeepAliveSubPageHost(
                                isSelected = page == PlayingList,
                                isVisible = { page == PlayingList || phoneListAlpha.value > 0.001f },
                                modifier = Modifier.graphicsLayer { alpha = phoneListAlpha.value }
                            ) {
                                PlayerQueuePage(
                                    shuffleModeEnabledLambda = { shuffleModeEnabled.value },
                                    shuffleModeOnChanged = { shuffleModeEnabled.value = it },
                                    repeatModeLambda = { repeatMode.intValue },
                                    repeatModeOnChanged = { repeatMode.intValue = it },
                                    thisMusicPlayingLambda = thisMusicPlayingLambda,
                                    horizontalPadding = 16.dp,
                                    heightFraction = 1f,
                                    modifier = Modifier.fillMaxSize(),
                                    active = !showMiniPlayer && page == PlayingList,
                                    selected = !showMiniPlayer && page == PlayingList,
                                    inlineCurrent = false,
                                    landscapeHeader = false,
                                )
                            }

                            KeepAliveSubPageHost(
                                isSelected = page == Comment,
                                isVisible = { page == Comment || phoneCommentAlpha.value > 0.001f },
                                modifier = Modifier.graphicsLayer { alpha = phoneCommentAlpha.value }
                            ) {
                                SongCommentsPanel(
                                    hash = thisMusicPlayingLambda()?.kugouHash(),
                                    onOpenLogin = onOpenLogin,
                                    modifier = Modifier.fillMaxSize(),
                                    active = !showMiniPlayer && page == Comment,
                                )
                            }
                        }

                        KeepAliveSubPageHost(
                            isSelected = page == Lyric,
                            isVisible = { page == Lyric || phoneLyricAlpha.value > 0.001f },
                            zIndex = if (page == Lyric) 1f else 0f,
                            modifier = Modifier.graphicsLayer { alpha = phoneLyricAlpha.value }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .playerHiddenControlsTapToReveal(
                                        region = phoneHiddenTapRegion,
                                        hidden = { page == Lyric && !showControl.value },
                                        onReveal = {
                                            showControl.value = true
                                            lastClickTime.longValue = TimeUtils.getNowMills()
                                        },
                                    )
                                    .playerLyricsControlMask(
                                        occlusion = bottomOcclusion,
                                        opacity = {
                                            computeTierAlpha(
                                                phoneBottomDockMotion.progressOf(PlayerControlMotionTier.BottomDock)
                                            )
                                        },
                                        translationY = {
                                            computeTierSlideOffsetY(
                                                progress = phoneBottomDockMotion.progressOf(PlayerControlMotionTier.BottomDock),
                                                slideDistancePx = bottomDockSlideDistancePx,
                                            )
                                        },
                                        featherTop = 18.dp,
                                        featherBottom = 16.dp,
                                        featherSides = 12.dp,
                                    )
                            ) {
                                Lyric(
                                    lyricState = lyricState,
                                    lrcEntries = lrcEntries,
                                    weightLambda = { false },
                                    translationLambda = { translation.value },
                                    mainViewModel = mainViewModel,
                                    mediaViewModel = mediaViewModel,
                                    onBackClick = {
                                        showControl.value = true
                                        lastClickTime.longValue = TimeUtils.getNowMills()
                                    },
                                    topSpacerHeight = 0.dp,
                                    topSpacerWithStatusBar = false,
                                    // 库内部左右留白 16dp + 10dp = 26dp，与标题/输入框/底栏对齐同一条左右网格线
                                    startInset = 10.dp,
                                    endInset = 10.dp,
                                    controlOcclusion = bottomOcclusion,
                                    controlVisibility = {
                                        phoneBottomDockMotion.progressOf(PlayerControlMotionTier.BottomDock)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    active = !showMiniPlayer && page == Lyric,
                                    isPlaying = isPlayingStatusLambda
                                )
                            }
                        }

                        // 底部行：歌词入口 / 输出设备 / 队列入口（评论入口按设置与曲目可用性插入）。
                        // 外层静止容器钉在 zIndex=2f 并锁定已测高度，隐藏跳过 place 时绝不塌成 0 高度，
                        // 确保遮罩边界与隐藏态点按唤醒区域始终精确；内层按竖屏 BottomDock 弹簧退场/回弹。
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .zIndex(2f)
                                .fillMaxWidth()
                                .then(
                                    if (bottomDockHeightPx > 0) {
                                        Modifier.heightIn(min = with(density) { bottomDockHeightPx.toDp() })
                                    } else {
                                        Modifier
                                    }
                                )
                                .playerControlBounds(bottomOcclusion)
                                .onGloballyPositioned { coords ->
                                    if (coords.size.height > 0) {
                                        phoneHiddenTapRegion.bounds = coords.boundsInRoot()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (page == Lyric && showControl.value) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {}
                                        )
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .playerControlKeepAliveHost(
                                        visible = {
                                            page != Lyric ||
                                                phoneBottomDockMotion.progressOf(PlayerControlMotionTier.BottomDock) > 0.001f ||
                                                phoneBottomDockMotion.isTierRunning(PlayerControlMotionTier.BottomDock)
                                        },
                                    )
                                    .onGloballyPositioned { coords ->
                                        if (coords.size.height > 0 && coords.size.height != bottomDockHeightPx) {
                                            bottomDockHeightPx = coords.size.height
                                        }
                                    }
                                    .playerControlMotionTier(
                                        motion = phoneBottomDockMotion,
                                        tier = PlayerControlMotionTier.BottomDock,
                                    )
                                    .overlayEffect { 0.4f }
                                    .padding(horizontal = 26.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // AirPlay 是 RowScope 扩展，套进 Box 后隐式接收者失效，
                                // 这里先捕获本 Row 的 receiver 再传进去。
                                val rowScope = this

                                LyricsEntryButton(
                                    modifier = Modifier.width(36.dp),
                                    onLyrics = onLyrics,
                                    nowPage = nowPageLambda
                                )

                                // 本地歌曲没有评论资源：入口不出现；设置开关关闭同样隐藏
                                if (SettingsLibrary.NowPlayingShowCommentsEntry && thisMusicPlayingLambda()?.kugouHash() != null) {
                                    CommentEntryButton(
                                        modifier = Modifier.width(36.dp),
                                        onComments = onComments,
                                        nowPage = nowPageLambda
                                    )
                                }

                                Box(
                                    modifier = Modifier.widthIn(min = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    rowScope.AirPlay(fill = false)
                                }

                                QueueEntryButton(
                                    modifier = Modifier.width(36.dp),
                                    onPlaylist = onPlaylist,
                                    nowPage = nowPageLambda
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
