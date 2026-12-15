@file:Suppress("DEPRECATION")

package yos.music.player.ui.pages

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.EaseOutQuart
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangle
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.ripple
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderPositions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.BoundsTransform
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import android.graphics.BlurMaskFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import androidx.annotation.RequiresApi
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as onSemanticsClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastMap
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.blankj.utilcode.util.TimeUtils
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import yos.music.player.ui.widgets.basic.navigationBarsPadding
import yos.music.player.ui.widgets.basic.rawNavigationBarsBottomDp
import yos.music.player.ui.widgets.basic.rawStatusBarsTopDp
import yos.music.player.ui.widgets.basic.kugouHash
import yos.music.player.ui.widgets.basic.SongSwipeActionsRow
import yos.music.player.ui.widgets.mochi.LocalMochiToast
import yos.music.player.ui.widgets.lyricshare.LocalLyricsShareHost
import yos.music.player.ui.widgets.lyricshare.LyricsShareHost
import yos.music.player.ui.widgets.lyricshare.rememberLyricsShareHostState
import yos.music.player.ui.widgets.lyricshare.shareText
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.SideEffect
import yos.music.player.ui.widgets.audiooutput.AudioOutputButtonTrigger
import yos.music.player.ui.widgets.audiooutput.AudioOutputPopupHost
import yos.music.player.ui.widgets.audiooutput.rememberAudioOutputPopupHostState
import yos.music.player.code.utils.lrc.resolveSyncedLyrics
import yos.music.player.ui.pages.comments.SongCommentsPanel
import yos.music.player.ui.widgets.basic.statusBarsHeight
import yos.music.player.ui.widgets.basic.statusBarsPadding
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.MediaController.mediaControl
import yos.music.player.code.MediaController.musicPlaying
import yos.music.player.code.MediaController.playingMusicList
import yos.music.player.code.SystemMediaControlResolver
import yos.music.player.code.VolumeChangeReceiver
import yos.music.player.code.YosPlaybackService
import yos.music.player.code.hdr.LyricHdr
import yos.music.player.code.qualityLabelResOf
import yos.music.player.code.utils.lrc.YosMediaEvent
import yos.music.player.code.utils.lrc.YosUIConfig
import yos.music.player.code.utils.lrc.LyricEntry
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.utils.player.AppVolumeController
import yos.music.player.code.utils.player.AppVolumePolicy
import yos.music.player.code.utils.player.FadeExo.fadePause
import yos.music.player.code.utils.player.FadeExo.fadePlay
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.listentogether.toPlayableYosMediaItem
import yos.music.player.data.listentogether.toRoomSong
import yos.music.player.data.repositories.FavoriteRepository
import yos.music.player.data.repositories.KugouQuality
import yos.music.player.ui.pages.listentogether.AnimatedWaveformBars
import yos.music.player.ui.pages.listentogether.NowPlayingListenTogetherCapsule
import yos.music.player.data.libraries.NowPlayingLyricLayoutStyle
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.data.models.MainViewModel
import yos.music.player.data.models.MediaViewModel
import yos.music.player.data.objects.MainViewModelObject
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.data.objects.SongClimaxState
import yos.music.player.data.repositories.climaxMarkFraction
import yos.music.player.ui.pages.NowPlayingPage.Album
import yos.music.player.ui.pages.NowPlayingPage.Lyric
import yos.music.player.ui.pages.NowPlayingPage.Comment
import yos.music.player.ui.pages.NowPlayingPage.PlayingList
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.YosLyricScrollState
import yos.music.player.ui.widgets.YosLyricViewLib
import yos.music.player.ui.widgets.LAST_LINE_OBSTRUCTION_FRACTION
import yos.music.player.ui.widgets.LYRIC_ACTIVE_ANCHOR_FRACTION
import yos.music.player.ui.widgets.LYRIC_TOP_FADE_INSET_DP
import yos.music.player.ui.widgets.lyricTopMaskEndPx
import yos.music.player.ui.widgets.effects.YosFloatingLight
import yos.music.player.ui.widgets.audio.MusicQualityIndicator
import yos.music.player.ui.widgets.audio.VocalSeparationPill
import yos.music.player.ui.widgets.audio.VocalSeparationPillHeight
import yos.music.player.ui.widgets.basic.AddToPlaylistPickerPanel
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.LiquidDropdownColumn
import yos.music.player.ui.widgets.basic.LiquidDropdownLayout
import yos.music.player.ui.widgets.basic.LiquidDropdownPlacement
import yos.music.player.ui.widgets.basic.LiquidDropdownProgress
import yos.music.player.ui.widgets.basic.LiquidDropdownRow
import yos.music.player.ui.widgets.basic.liquidDropdownAnchorFollow
import yos.music.player.ui.widgets.basic.liquidDropdownHeightCap
import yos.music.player.ui.widgets.basic.rememberLiquidDropdownFollowState
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.OptionDialog
import yos.music.player.ui.widgets.basic.PlaybackBlockChip
import yos.music.player.ui.widgets.basic.ShadowImageWithCache
import yos.music.player.ui.widgets.basic.YosWrapper
import yos.music.player.ui.widgets.liquid.YosSwitch
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.effects.dropShadow
import yos.music.player.ui.widgets.effects.overlayEffect
import yos.music.player.ui.widgets.effects.CoverArtworkState
import yos.music.player.ui.widgets.effects.ArtworkCrossfadeLayers
import yos.music.player.ui.widgets.effects.LocalTrackArtworkTransition
import androidx.compose.foundation.shape.CircleShape
import yos.music.player.ui.widgets.effects.coverArtworkEffect
import yos.music.player.ui.widgets.effects.coverArtworkGesture
import yos.music.player.ui.widgets.vinyl.VinylCenterDynamicCover
import yos.music.player.ui.widgets.vinyl.VinylDiscArtwork
import yos.music.player.ui.widgets.basic.LocalBottomOverlayHeight
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import yos.music.player.ui.widgets.dropdown.DropdownPanelDragSelectState
import yos.music.player.ui.widgets.dropdown.DropdownTriggerState
import yos.music.player.ui.widgets.dropdown.LiquidDropdownLayout
import yos.music.player.ui.widgets.dropdown.LiquidOverlayDropdownPopup
import yos.music.player.ui.widgets.dropdown.LocalCascadingSubmenuChild
import yos.music.player.ui.widgets.dropdown.LocalMenuEntryAutoNavigateDelayMillis
import yos.music.player.ui.widgets.dropdown.SonifyCascadingHeaderState
import yos.music.player.ui.widgets.dropdown.SonifyCascadingSubmenuHeader
import yos.music.player.ui.widgets.dropdown.SonifyCascadingSubmenuOverlay
import yos.music.player.ui.widgets.dropdown.cascadingSourceRowBounds
import yos.music.player.ui.widgets.dropdown.dropdownTriggerAlpha
import yos.music.player.ui.widgets.dropdown.dropdownTriggerGesture
import yos.music.player.ui.widgets.dropdown.dropdownTriggerMeasure
import yos.music.player.ui.widgets.dropdown.rememberDropdownTriggerGestureState
import yos.music.player.ui.widgets.dropdown.rememberDropdownTriggerState
import yos.music.player.ui.widgets.dropdown.rememberSonifyCascadingState


@Stable
object NowPlayingPage {
    const val Album = "Album"
    const val PlayingList = "PlayingList"
    const val Lyric = "Lyric"
    const val Comment = "Comment"
}

/**
 * 播放页子面板（歌词 / 播放列表 / 评论）的懒加载 + 保活宿主：
 * - 首次被选中时才挂载子树，不增加进入播放页的冷启动负担；
 * - 切走动画完成后不再销毁子树，而是通过跳过 place 彻底关闭绘制与触摸命中，
 *   同时保持真实测量约束与列表/排版状态，再次切回时零重建瞬开。
 */
@Composable
internal fun KeepAliveSubPageHost(
    isSelected: Boolean,
    isVisible: () -> Boolean,
    zIndex: Float = if (isSelected) 1f else 0f,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var mounted by remember { mutableStateOf(isSelected) }
    if (isSelected && !mounted) {
        mounted = true
    }
    if (!mounted) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(zIndex)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                if (isVisible()) {
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                } else {
                    layout(placeable.width, placeable.height) {}
                }
            }
    ) {
        content()
    }
}

internal fun isPlayingBarPage(page: String): Boolean =
    page == NowPlayingPage.Lyric ||
        page == NowPlayingPage.PlayingList ||
        page == NowPlayingPage.Comment

internal fun isTopPlayingBarPage(
    page: String,
    bottomHeaderLyricLayout: Boolean,
): Boolean = !bottomHeaderLyricLayout && isPlayingBarPage(page)

internal fun isBottomPlayingBarPage(
    page: String,
    bottomHeaderLyricLayout: Boolean,
): Boolean = bottomHeaderLyricLayout && isPlayingBarPage(page)

internal fun canWarmPlayingBar(
    showMiniPlayer: Boolean,
    coverLayerActive: Boolean,
    page: String,
    alreadyWarmed: Boolean,
): Boolean = !alreadyWarmed && showMiniPlayer && !coverLayerActive && page == NowPlayingPage.Album

internal fun resolvePlayingBarVisibility(
    page: String,
    barWarm: Boolean,
    showMiniPlayer: Boolean,
    coverLayerActive: Boolean,
): Boolean {
    if (isPlayingBarPage(page)) return true
    // 预热只在完全收起静止态（播放页 alpha≡0）允许临时点亮顶栏共享元素；
    // 只要开始展开、外壳接管或离开大封面页，立刻收口为 false，杜绝与 Album 页
    // 同时 visible=true 导致屏幕上并存两套歌名/按钮。
    return barWarm && showMiniPlayer && !coverLayerActive && page == NowPlayingPage.Album
}

internal fun resolveTopPlayingBarVisibility(
    page: String,
    bottomHeaderLyricLayout: Boolean,
    barWarm: Boolean,
    showMiniPlayer: Boolean,
    coverLayerActive: Boolean,
): Boolean {
    if (isTopPlayingBarPage(page, bottomHeaderLyricLayout)) return true
    return !bottomHeaderLyricLayout &&
        barWarm &&
        showMiniPlayer &&
        !coverLayerActive &&
        page == NowPlayingPage.Album
}

internal fun resolveBottomPlayingBarVisibility(
    page: String,
    bottomHeaderLyricLayout: Boolean,
    barWarm: Boolean,
    showMiniPlayer: Boolean,
    coverLayerActive: Boolean,
): Boolean {
    if (isBottomPlayingBarPage(page, bottomHeaderLyricLayout)) return true
    return bottomHeaderLyricLayout &&
        barWarm &&
        showMiniPlayer &&
        !coverLayerActive &&
        page == NowPlayingPage.Album
}

@Composable
private fun PlayingBarWarmupDriver(
    showMiniPlayer: Boolean,
    coverLayerActiveNow: State<Boolean>,
    page: String,
    barWarm: MutableState<Boolean>,
    barWarmed: MutableState<Boolean>,
) {
    if (barWarmed.value) return
    val coverLayerActive = coverLayerActiveNow.value
    LaunchedEffect(showMiniPlayer, coverLayerActive, page) {
        if (canWarmPlayingBar(showMiniPlayer, coverLayerActive, page, barWarmed.value)) {
            try {
                withFrameNanos { }
                barWarm.value = true
                repeat(4) { withFrameNanos { } }
                barWarmed.value = true
            } finally {
                barWarm.value = false
            }
        } else {
            barWarm.value = false
        }
    }
}

// 底部控件带占内容区高度的比例（控制层 fillMaxHeight(0.420f)）。
// 评论页据此让出空间：控件带顶部有 40dp 常驻 clickable 死区，输入框落进去会点不动。
internal const val PlayerControlBandFraction = 0.420f

// 平板竖屏：屏幕更高而控件内容高度几乎不变，沿用手机比例会让传输行上下留白偏大。
// 手机竖屏从 0.437 随紧凑音量条收紧并回调至 0.420 / 0.612 / 0.562，平板竖屏保持 0.397 / 0.635 / 0.585；
// 三者同进同退，标题行↔进度条、列表↔控件的相对间距保持一致。
private const val PlayerControlBandFractionTabletPortrait = 0.397f
private const val AlbumContentFraction = 0.612f
private const val AlbumContentFractionTabletPortrait = 0.635f
private const val PlayingListFraction = 0.562f
private const val PlayingListFractionTabletPortrait = 0.585f

private const val ShareAlbumKey = "album"

// 歌名/歌手列的共享元素 key：与大封面同一套 morph 机制（同默认 spring 曲线），
// 大封面↔歌词切换时文字跟随封面一起飞往顶部 PlayingBar 的目标位置。
private const val ShareTitleKey = "titleArtist"

// 收藏/更多按钮行的共享元素 key：随封面/文字一起 morph 到目标页对应位置。
private const val ShareActionsKey = "actionButtons"

// Flamingo（yos.music.player）逆向得出的页面编排曲线：全部页面过渡动画统一用
// spring(1.2f, 800f, 0.001f) —— 过阻尼（>1）起手利落、收尾极软；歌词/歌单滑移、
// 字号插值、保位淡出、共享元素 morph（下方 BoundsTransform）必须同款才同曲线同拍。
// 勿改回 tween（硬停生硬）或默认 spring(400)（拖沓）。
private val MorphFloatSpec = spring<Float>(
    dampingRatio = 0.96f,
    stiffness = 400f,
    visibilityThreshold = 0.0005f
)

private val MorphBoundsSpec = BoundsTransform { _, _ ->
    // 单位 IntRect 与本项目 Miuix 的 unit.IntRect 导入冲突，故不指定 visibilityThreshold
    // （仅影响收尾判定精度，观感无差）
    spring(dampingRatio = 0.96f, stiffness = 400f)
}
private const val AnimDurationMillis = 300

// 手机竖屏：播放页内容整体下移 21.5dp（0.5cm≈31.5dp 基础上按用户校准上抬 10dp）。
// 背景层在 MainActivity 的 PlayerShell 内、顶部小把手单独绘制，均不跟随此偏移。
private val PhonePortraitContentShift = 21.5.dp

// ===== 控件带最小高度（只为"控件永不被压成 0"兜底，不改变任何控件尺寸）=====
//
// 控件带里除传输行外全是固定高度，合计 206.5dp：
//   调用点顶 padding 52 + 主进度条 16.5（轨道 10.5 + 6） + 时间行 30
//   + 紧凑音量行 40（Slider 限高 28 + 底留白 12） + 底部入口行 53（AirPlay）+ 底 padding 15
// 传输行是唯一带 weight(1f) 的子项，窗口一变矮它第一个被压成 0——表现不是被裁掉
// 一条边，而是"上一首/播放/下一首"整块零墨迹消失（小窗/分屏/自由窗口）。
// 与平板横屏 0471caa 修的是同一个病：固定尺寸之和超过容器高度，weight 子项被挤成 0。
//
// 这里的策略是"把控件带撑够、让封面去让位"，**绝不缩小任何控件**：
// 常规竖屏下比例算出来的高度本来就够，最小值不生效，观感与旧版逐像素一致。
private val PlayerControlFixedHeight = 206.5.dp

// 传输行至少要放得下一个播放键（三键里最大者 58.5dp）。
private val PlayerControlTransportMinSlot = 58.5.dp

// 紧凑音量条固定槽位高度（Slider 限高 28dp + 底留白 12dp）。
internal val VolumeSliderSlotHeight = 40.dp

// 关闭「显示音量条」且不在一起听房间时的整体下移量：比完整槽位（40dp）略小，
// 让传输键下方与底部 4 图标之间保留更舒展的呼吸空间；大封面同步按 0.7 比例轻微下移以保持页面均衡。
internal val VolumeBarHiddenShiftAmount = 26.dp

internal fun volumeBarHiddenShift(
    showVolumeBar: Boolean,
    inListenTogetherRoom: Boolean,
): Dp = if (!showVolumeBar && !inListenTogetherRoom) VolumeBarHiddenShiftAmount else 0.dp

internal fun coverVolumeHiddenShift(
    showVolumeBar: Boolean,
    inListenTogetherRoom: Boolean,
): Dp = volumeBarHiddenShift(showVolumeBar, inListenTogetherRoom) * 0.7f

// 「底部信息栏」歌词页排版常量：小封面从 69dp 缩小至 48dp，左右外边距 26dp 与进度条/音量条可见边缘齐平，
// 紧贴在进度条上方 18dp 处；翻译与人声分离药丸位于底部信息栏上方 14dp 处，左右同样对齐 26dp 网格线。
internal val BottomPlayingBarCoverSize = 48.dp
internal val BottomPlayingBarHeight = 52.dp
internal val BottomPlayingBarHorizontalPadding = 26.dp
internal val BottomPlayingBarGapAboveProgress = 18.dp
internal val BottomPlayingBarGapBelowPills = 14.dp
internal val BottomHeaderLyricTopSpacer = 8.dp
internal const val BottomHeaderLyricAnchorFraction = 0.20f

/**
 * 计算「经典顶部」歌词排版中，控件可见时进度条顶边在歌词视口内的归一化纵坐标（0..1）。
 * 随控件带高度与关闭音量条的下移量实时联动，关闭音量条后歌词可视区与底部渐隐同步向下扩展。
 */
internal fun topHeaderLyricVisibleEndFraction(
    screenHeightDp: Float,
    statusBarTopDp: Float,
    navBarBottomDp: Float,
    bandHeightDp: Float,
    contentShiftDp: Float,
    volumeHiddenShiftDp: Float,
): Float {
    val lyricTop = statusBarTopDp + 110f
    val lyricViewportHeight = (screenHeightDp - lyricTop).coerceAtLeast(1f)
    val controlBandTop = screenHeightDp - navBarBottomDp + contentShiftDp - bandHeightDp
    val progressTop = controlBandTop + 52f + volumeHiddenShiftDp
    val visibleHeight = (progressTop - lyricTop).coerceAtLeast(0f)
    return (visibleHeight / lyricViewportHeight).coerceIn(0.35f, 0.85f)
}

/**
 * 计算「底部信息栏」歌词排版中，底部信息栏顶边在歌词视口内的归一化纵坐标（0..1）。
 * 歌词底部渐隐终点与硬裁剪线均锚定于小封面顶边处，保证预告歌词自然向下延伸至药丸区并柔和隐没，永不压到歌名栏。
 */
internal fun bottomHeaderLyricVisibleEndFraction(
    screenHeightDp: Float,
    statusBarTopDp: Float,
    navBarBottomDp: Float,
    bandHeightDp: Float,
    contentShiftDp: Float,
    volumeHiddenShiftDp: Float,
): Float {
    val lyricTop = statusBarTopDp + BottomHeaderLyricTopSpacer.value
    val lyricViewportHeight = (screenHeightDp - lyricTop).coerceAtLeast(1f)
    val controlBandTop = screenHeightDp - navBarBottomDp + contentShiftDp - bandHeightDp
    val progressTop = controlBandTop + 52f + volumeHiddenShiftDp
    // 52dp 行高内 48dp 封面上下各留 2dp，终点对准封面可见顶边附近（+2dp），消除药丸与歌名栏间空洞。
    val bottomBarVisualTop =
        progressTop - BottomPlayingBarGapAboveProgress.value - BottomPlayingBarHeight.value + 2f
    val visibleHeight = (bottomBarVisualTop - lyricTop).coerceAtLeast(0f)
    return (visibleHeight / lyricViewportHeight).coerceIn(0.35f, 0.85f)
}

internal fun playerControlBandMinHeight(): Dp =
    PlayerControlFixedHeight + PlayerControlTransportMinSlot +
        if (ListenTogetherObject.inRoom) 40.dp else 0.dp

/**
 * 控件带实际高度：比例目标与"装得下控件"的最小高度取较大者，且不超过可用高度。
 *
 * 只在窗口矮到比例值装不下控件时才会比比例值大；此时多出来的高度由调用方
 * 从上方内容区扣掉（见 NowPlaying 里 albumContentFraction 的收紧逻辑），
 * 保证封面让位而不是控件被压扁。
 */
internal fun playerControlBandHeight(availableHeight: Dp, bandFraction: Float): Dp {
    if (availableHeight <= 0.dp) return 0.dp
    val minHeight = playerControlBandMinHeight().coerceAtMost(availableHeight)
    return (availableHeight * bandFraction).coerceIn(minHeight, availableHeight)
}

/*
private val MaterialFadeInTransitionSpec
    get() = SharedElementsTransitionSpec(
        pathMotionFactory = LinearMotionFactory,
        durationMillis = AnimDurationMillis,
        fadeMode = FadeMode.In,
        easing = EaseOutQuart
    )

private val MaterialFadeOutTransitionSpec
    get() = SharedElementsTransitionSpec(
        pathMotionFactory = LinearMotionFactory,
        durationMillis = AnimDurationMillis,
        fadeMode = FadeMode.Out,
        easing = EaseOutQuart
    )
*/

@ExperimentalSharedTransitionApi
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun NowPlaying(
    mainViewModel: MainViewModel,
    mediaViewModel: MediaViewModel,
    navController: NavController,
    // 歌手名点击 → 艺人主页：由外壳在当前 Tab 的 NavHost 内导航并收回播放页。
    // 名字有效性（空/Unknown Artist）由外壳回调内部过滤。
    onOpenArtist: (String) -> Unit = {},
    // 更多菜单「前往该歌曲专辑」：同样由外壳在当前 Tab 内导航并收回播放页。
    // 目标曲、专辑解析与失败提示都在外壳回调内完成，这里只传一个空参回调。
    onOpenAlbum: () -> Unit = {},
    isPlayingStatusLambda: () -> Boolean,
    isPlayingOnChanged: (Boolean) -> Unit,
    nowPageLambda: () -> String,
    showMiniPlayer: Boolean,
    nowPageOnChanged: (String) -> Unit,
    // 控件（音量条/进度条）按下与抬起：true 表示本次手势已由控件占用，
    // 外层 shell 的竖直收起拖拽需要让位。
    onControlGesture: (Boolean) -> Unit = {},
    // 外壳封面 morph：上报全屏 Album 封面节点的 LayoutCoordinates，
    // 由外壳在绘制阶段换算到外壳坐标系，得到帧间不变量。
    albumCoverCoordsOnChanged: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
    // 外壳封面 morph：上报顶栏 PlayingBar 69dp 小封面节点的 LayoutCoordinates
    // （歌词/播放列表页的页面封面端点）。该节点常驻组合，任何时候都可上报。
    barCoverCoordsOnChanged: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
    // 外壳封面 morph：上报「底部信息栏」歌词页 48dp 小封面节点的 LayoutCoordinates。
    bottomBarCoverCoordsOnChanged: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
    // 外壳封面 morph 进行中时为 true：本节点停止绘制，
    // 避免与外壳的单封面层同时画出两张图。
    albumCoverSuppressed: () -> Boolean = { false },
    // 封面按压动效状态：**由外壳层建立并传入**（不是这里 remember）。
    // 切页后封面改由外壳 CoverMorphLayer 绘制，它也要读同一份状态才能把
    // 松手时的倾角接着画完；状态建在本函数内则外壳读不到（松手一帧抹平）。
    coverState: CoverArtworkState,
    // 评论页未登录时点「去登录」：由外壳在当前 Tab 的房子内 push 登录页并收回播放页
    // （播放页的 rootNavController 只挂 SharedNavHost，不能直接 navigate）。
    onOpenLogin: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // 控件区"焦点占用"观察层：任一指针按住（点击/长按/拖拽）期间为 true。
    //
    // 必须挂在**播放器的共同祖先**（Surface 根节点）上。若挂在控制带那种
    // 与标题行重叠的兄弟层上，pointerInput 节点即使不消费事件也会成为该区域的
    // HitTest 目标，从而抢走标题行 ⋯/★ 按钮下半部分的点击——真机表现就是
    // "只有按钮上沿能点"。控制带（0.437f）与封面页标题行（0.595f）本就重叠
    // ≈80px，任何铺在控制带顶部的指针节点都会落在 ⋯ 上。挂在祖先上则只观察、
    // 不遮蔽任何后代（标题行与控制带都是它的后代）。
    val controlPointerPressed = remember { mutableStateOf(false) }

    // 播放页根节点坐标：评论页的进度条让位量必须相对**页面**测量。
    // 用窗口坐标会在页面整体位移（外壳收起时整页随壳顶下移）时跟着漂，使面板
    // 底边（输入框/发送键/底部渐隐钉在这条边上）走出两倍行程。
    val pageRootCoordsRef = remember {
        object {
            var rootCoords: LayoutCoordinates? = null
            var sliderCoords: LayoutCoordinates? = null
        }
    }
    // 上报回调在非组合上下文执行，密度必须在这里取好。
    val pageDensity = LocalDensity.current
    // 评论页输入框底边跟随进度条真实位置（null=尚未测量，用比例公式兜底）。
    // 不能用固定 dp：控件带高度随屏高、字号、机型变化。
    val progressTopFromBottom = remember { mutableStateOf<Dp?>(null) }
    fun refreshProgressTopFromBottom() {
        val root = pageRootCoordsRef.rootCoords
        val sliderCoords = pageRootCoordsRef.sliderCoords
        if (root != null && root.isAttached && sliderCoords != null && sliderCoords.isAttached) {
            val y = root.localPositionOf(sliderCoords, Offset.Zero).y
            val next = with(pageDensity) { (root.size.height - y).toDp() }
            if (next != progressTopFromBottom.value) {
                progressTopFromBottom.value = next
            }
        }
    }

    val lyricsShareHostState = rememberLyricsShareHostState()
    val audioOutputHostState = rememberAudioOutputPopupHostState()
    AudioOutputPopupHost(
        state = audioOutputHostState,
        modifier = modifier,
    ) {
    CompositionLocalProvider(
        LocalLyricsShareHost provides lyricsShareHostState,
    ) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                pageRootCoordsRef.rootCoords = it
                if (nowPageLambda() == Comment || nowPageLambda() == PlayingList) {
                    refreshProgressTopFromBottom()
                }
            }
            .pointerInput(Unit) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.any { it.pressed }
                            if (pressed != controlPointerPressed.value) {
                                controlPointerPressed.value = pressed
                            }
                        }
                    }
                } finally {
                    // 离开组合/手势取消时复位，避免"按下"状态卡死导致控件永不自动隐藏。
                    controlPointerPressed.value = false
                }
            },
        contentColor = Color.White,
        color = Color.Transparent
    ) {
        val context = LocalContext.current

        // 平板适配：仅横屏走分栏适配布局；竖屏保持手机单列逻辑（内容限宽居中做平板适配）
        val configuration = LocalConfiguration.current
        val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
        val isTabletLandscape = isLandscape && configuration.smallestScreenWidthDp >= 600
        // 平板（screenWidthDp >= 600，同项目其余页面判定）与横屏不做整体下移。
        val isPhonePortrait = !isLandscape && configuration.screenWidthDp < 600
        // 平板竖屏：控件带与上方内容比例各收/放一档（见文件头常量注释）。
        val isTabletPortrait = !isLandscape && configuration.screenWidthDp >= 600
        val controlBandFraction = if (isTabletPortrait) {
            PlayerControlBandFractionTabletPortrait
        } else {
            PlayerControlBandFraction
        }
        // 控件带可用高度 = 窗口高 − 状态栏 − 导航条（控件 Column 自带这两个 padding）。
        // 这里只用于「是否需要为控件让位」的估算；真正参与布局的是下面控件区里
        // BoxWithConstraints 量到的实测高度，避免配置值与布局高度不同源。
        val controlAvailableHeight =
            (configuration.screenHeightDp.dp - rawStatusBarsTopDp() - rawNavigationBarsBottomDp())
                .coerceAtLeast(0.dp)
        val actualBandHeight = playerControlBandHeight(controlAvailableHeight, controlBandFraction)
        val actualBandFraction = if (controlAvailableHeight > 0.dp) {
            (actualBandHeight.value / controlAvailableHeight.value).coerceIn(0f, 1f)
        } else {
            controlBandFraction
        }
        // 关闭「显示音量条」（且不在一起听房间）时，标题/进度条/传输键作为一个刚性整体下移，
        // 大封面按 0.7 比例轻微随动下移以保持竖屏上下视觉均衡，顶部小把手与底部 4 图标保持原位。
        val volumeHiddenShift = if (!isLandscape) {
            volumeBarHiddenShift(
                showVolumeBar = SettingsLibrary.NowPlayingShowVolumeBar,
                inListenTogetherRoom = ListenTogetherObject.inRoom,
            )
        } else {
            0.dp
        }
        val coverHiddenShift = if (!isLandscape) {
            coverVolumeHiddenShift(
                showVolumeBar = SettingsLibrary.NowPlayingShowVolumeBar,
                inListenTogetherRoom = ListenTogetherObject.inRoom,
            )
        } else {
            0.dp
        }
        val volumeShiftFraction = if (controlAvailableHeight > 0.dp) {
            (volumeHiddenShift.value / controlAvailableHeight.value).coerceIn(0f, 0.25f)
        } else {
            0f
        }
        val isBottomHeaderLyricLayout = !isLandscape &&
            SettingsLibrary.nowPlayingLyricLayoutStyle == NowPlayingLyricLayoutStyle.BottomHeader
        // 内容区让位：只扣掉控件带**额外撑高**的那一部分，不是取 1-fraction。
        // 正常竖屏 actualBandFraction == controlBandFraction → 增量为 0 → 取原常量，
        // 标题行/歌手/收藏/更多的位置与旧版完全一致。
        // （注意不能写成 min(原常量, 1-fraction)：0.595 与 1-0.437=0.563 一比就会把
        //   整排文字顶上去，且会吃掉 0.595+0.437=1.032 那 80px 刻意的重叠。）
        val bandExtraFraction = (actualBandFraction - controlBandFraction).coerceAtLeast(0f)
        val albumContentFraction = (
            if (isTabletPortrait) AlbumContentFractionTabletPortrait else AlbumContentFraction
        ) - bandExtraFraction
        val playingListFraction = (
            (if (isTabletPortrait) PlayingListFractionTabletPortrait else PlayingListFraction) -
                bandExtraFraction + volumeShiftFraction
        ).coerceIn(0.35f, 0.85f)
        // 歌词可视区底边比例：无论「经典顶部」还是「底部信息栏」，控件可见时的底部渐隐终点
        // 与硬裁剪线均实时跟随控件带高度及关闭音量条的下移量，保证关闭音量条后歌词可视区同步向下扩展。
        val portraitLyricVisibleEnd = if (isBottomHeaderLyricLayout) {
            bottomHeaderLyricVisibleEndFraction(
                screenHeightDp = configuration.screenHeightDp.toFloat(),
                statusBarTopDp = rawStatusBarsTopDp().value,
                navBarBottomDp = rawNavigationBarsBottomDp().value,
                bandHeightDp = actualBandHeight.value,
                contentShiftDp = if (isPhonePortrait) PhonePortraitContentShift.value else 0f,
                volumeHiddenShiftDp = volumeHiddenShift.value,
            )
        } else {
            topHeaderLyricVisibleEndFraction(
                screenHeightDp = configuration.screenHeightDp.toFloat(),
                statusBarTopDp = rawStatusBarsTopDp().value,
                navBarBottomDp = rawNavigationBarsBottomDp().value,
                bandHeightDp = actualBandHeight.value,
                contentShiftDp = if (isPhonePortrait) PhonePortraitContentShift.value else 0f,
                volumeHiddenShiftDp = volumeHiddenShift.value,
            )
        }
        val lyricObstructionFraction = (1f - portraitLyricVisibleEnd).coerceIn(0.15f, 0.65f)
        // 必须用 offset（布局位移）而不是 graphicsLayer.translationY（绘制位移）：
        // sharedElement 的动画落点读取布局坐标，graphicsLayer 会导致切大封面时
        // 动画终点停在未偏移的旧位置、结束后再跳到新位置。
        val phonePortraitShift = if (isPhonePortrait) {
            Modifier.offset(y = PhonePortraitContentShift)
        } else {
            Modifier
        }
        // 竖屏整体下移 PhonePortraitContentShift 假设导航条 inset 会兜住底部：
        // 内容底边距屏幕底 = inset + 15dp(PlayerControl 底 padding) − 21.5dp。
        // 系统隐藏小白条（inset=0 或很小）时净值为负，底行（蓝牙设备名最贴底）
        // 会越界屏幕。差额部分补回 PlayerControl 底部；inset ≥ 21.5dp 时补偿为 0，
        // 现有校准观感不变。
        // 用 raw insets（ProvideRawWindowInsets）：HyperOS 派发的 insets 恒为 0，
        // foundation/accompanist 读数不可用（详见 RawWindowInsets.kt）。
        val portraitBottomCompensation = if (isPhonePortrait) {
            (PhonePortraitContentShift - rawNavigationBarsBottomDp())
                .coerceAtLeast(0.dp)
        } else {
            0.dp
        }

        val lrcEntries: MutableState<List<LyricEntry>> =
            MediaViewModelObject.lrcEntries
        val bitmap: MutableState<Uri?> = MediaViewModelObject.bitmap
        val page = nowPageLambda()

        val thisMusicPlaying = remember("NowPlaying_thisMusicPlaying") {
            musicPlaying
        }

        val lastClickTime = rememberSaveable(key = "NowPlaying_lastClickTime") {
            mutableLongStateOf(0L)
        }

        // 歌词滚动状态提升到常驻层：竖屏歌词页、横屏歌词面板在开启/关闭、
        // 歌词↔队列切换时都会整体离开组合，位置由这里保留，重建时无动画定位，不再重滚。
        val lyricScrollState = remember { YosLyricScrollState() }

        val showControl = rememberSaveable(key = "NowPlaying_showControl") {
            mutableStateOf(!showMiniPlayer)
        }
        val manualLyricsHidden = rememberSaveable(key = "NowPlaying_manualLyricsHidden") {
            mutableStateOf(false)
        }
        // 冷启动幕布退场且空闲后静默预热 PlayerControl（收起态外层 progress<=0.001 门控零绘制、
        // 进度条轮询 active=!showMiniPlayer 零计时），消除首次展开播放页到 p=0.16 时的冷挂载尖刺。
        var controlPrewarmed by remember { mutableStateOf(!showMiniPlayer) }
        LaunchedEffect(Unit) {
            if (!controlPrewarmed) {
                delay(1200L)
                controlPrewarmed = true
                if (nowPageLambda() != Lyric) {
                    showControl.value = true
                }
            }
        }
        LaunchedEffect(showMiniPlayer, page) {
            if (!showMiniPlayer) {
                controlPrewarmed = true
                showControl.value = true
            }
            if (page == Comment || page == PlayingList) {
                refreshProgressTopFromBottom()
            }
        }

        // 下方控件区的「焦点占用」：任一指针按住（点击/长按/拖拽）或音质下拉展开时为 true。
        // 原实现只按 lastClickTime 计时，于是两件事都会误判为空闲：
        // 1) 手指按住某个控件但尚未触发 click（long press 期间、拖动过程中）——计时照走，
        //    控件在手指下淡出，松手后按钮动作照常触发，观感像"操作到一半自己消失"；
        // 2) 打开音质下拉——展开只改 menuOpen，不写 lastClickTime，2.5s 后整组控件淡出，
        //    只剩一个 panel 孤零零留在屏上。
        // 只要按住或有面板展开，就不该自动隐藏，因此把这两路信号并入计时条件。
        // controlPointerPressed 由挂在 Surface 根节点上的观察层写入（见函数顶部），此处只读。
        val qualityMenuOpen = remember { mutableStateOf(false) }

        val translation = rememberSaveable(key = "NowPlaying_translation") {
            mutableStateOf(SettingsLibrary.NowPlayingTranslation)
        }

        val shuffleModeEnabled = MediaViewModelObject.shuffleModeEnabled
        val repeatMode = MediaViewModelObject.repeatMode

        /*val nowPage = rememberSaveable(key = "NowPlaying_nowPage") {
            MainViewModelObject.nowPage
        }*/


        val isBottomHeaderLyricActive = isBottomHeaderLyricLayout && page == Lyric
        val isBottomHeaderSubPageActive = isBottomPlayingBarPage(page, isBottomHeaderLyricLayout)

        // 触摸超时（移植自 Kasumi PlayerControlAutoHide 并针对 Sonify 优化）：
        // - 独立 RecomposeScope，读取按住/菜单/输出面板/播放状态与时间戳不触发外层 NowPlaying 重组；
        // - 播放中 2.5s 自动隐藏；暂停时恢复自动隐藏的控件，但尊重手动拖歌词隐藏的选择；
        // - 平板横屏与竖屏「底部信息栏」歌词排版常显控件；手机横屏歌词页同竖屏一样自动隐藏底栏。
        PlayerControlAutoHide(
            visible = showControl,
            lyricsPage = page == Lyric,
            playing = isPlayingStatusLambda,
            landscape = isTabletLandscape,
            interacting = { controlPointerPressed.value || qualityMenuOpen.value },
            lastInteractionMs = { lastClickTime.longValue },
            playerVisible = !showMiniPlayer,
            keepVisible = !isLandscape && isBottomHeaderLyricActive,
            manualLyricsHidden = manualLyricsHidden,
        )


        // 播放控制回调：横竖屏共用一份
        val onPreviousAction: () -> Unit = {
            MediaController.userSkipPrevious()
            showControl.value = true
            lastClickTime.longValue = TimeUtils.getNowMills()
        }
        val onStatusAction: (Boolean) -> Unit = { status ->
            if (status) {
                mediaControl?.fadePlay()
            } else {
                mediaControl?.fadePause()
            }
            showControl.value = true
            lastClickTime.longValue = TimeUtils.getNowMills()
        }
        val onNextAction: () -> Unit = {
            MediaController.userSkipNext()
            showControl.value = true
            lastClickTime.longValue = TimeUtils.getNowMills()
        }
        val onSeekAction: (Float) -> Unit = { position ->
            YosDiagnostics.log("SEEK_SRC", "fn" to "progress_bar", "to" to position.toLong())
            mediaControl?.seekTo(position.toLong())
        }
        val onLyricsAction: () -> Unit = {
            if (nowPageLambda() == Lyric) {
                nowPageOnChanged(Album)
            } else {
                nowPageOnChanged(Lyric)
            }
        }
        val onPlaylistAction: () -> Unit = {
            if (nowPageLambda() == PlayingList) {
                nowPageOnChanged(Album)
            } else {
                nowPageOnChanged(PlayingList)
            }
        }
        val onCommentsAction: () -> Unit = {
            if (nowPageLambda() == Comment) {
                nowPageOnChanged(Album)
            } else {
                nowPageOnChanged(Comment)
            }
        }
        // 本地歌曲没有酷狗评论资源：入口按钮整个不出现（底部行退回三个入口）。
        // 判定与评论区内部一致，都用在线 hash（kugouHash 只对 kugou-online-* 生效）。
        // 设置开关关闭时同样隐藏，评论页自动退回逻辑复用同一判定。
        val showCommentsEntry =
            SettingsLibrary.NowPlayingShowCommentsEntry && thisMusicPlaying.value?.kugouHash() != null
        // 正在看评论时切到本地歌：入口已隐藏，必须自动退回封面页，否则用户没有出口。
        // showCommentsEntry 也作 key：停在评论页时关掉设置开关，同样要立即退回。
        LaunchedEffect(thisMusicPlaying.value?.mediaId, showCommentsEntry) {
            if (nowPageLambda() == Comment && !showCommentsEntry) {
                nowPageOnChanged(Album)
            }
        }
        val onSliderAction: () -> Unit = {
            showControl.value = true
            lastClickTime.longValue = TimeUtils.getNowMills()
        }
        // 人声分离引擎故障：处理器已自行退回原声，这里只负责告知一次（避免"声音突然变了"
        // 却没有任何解释）。用 phase 作为 key，同一次故障不会重复弹。
        val vocalSepPhase = yos.music.player.data.objects.VocalSeparationState.phase
        val networkVersion = yos.music.player.data.repositories.NetworkObserver.version.intValue
        LaunchedEffect(networkVersion) {
            yos.music.player.data.objects.DynamicCoverState.onNetworkChanged()
        }
        val vocalSepContext = LocalContext.current
        LaunchedEffect(vocalSepPhase) {
            if (vocalSepPhase == yos.music.player.data.objects.VocalSeparationState.Phase.Failed) {
                Toast.makeText(
                    vocalSepContext,
                    vocalSepContext.getString(R.string.vocal_separation_failed),
                    Toast.LENGTH_SHORT
                ).show()
                yos.music.player.data.objects.VocalSeparationState.acknowledgeFailure()
            }
        }
        val onWhileAction: suspend () -> Unit = {
            shuffleModeEnabled.value = mediaControl?.shuffleModeEnabled ?: false
            repeatMode.intValue = mediaControl?.repeatMode ?: REPEAT_MODE_OFF
        }


        // 实际显示区
        CompositionLocalProvider(LocalPlayerManualLyricsScroll provides {
            // 经典竖屏与手机横屏歌词页响应手动拖动隐藏控件；平板横屏与竖屏底部信息栏模式常显控件。
            if (!isTabletLandscape && (isLandscape || !isBottomHeaderLyricLayout)) {
                manualLyricsHidden.value = true
                showControl.value = false
            }
        }) {
        YosWrapper {
            if (isLandscape) {
                // 横屏把手按用户参考图（红椭圆）标定：墨迹中心≈ y33dp（把手高 4.5dp，
                // 4.5/2 + top = 33 → top=30dp）；现按需求整体上抬 5dp → top=25dp。
                YosWrapper { NowPlayingHandle(topOverride = 25.dp) }
                NowPlayingLandscape(
                    mainViewModel = mainViewModel,
                    mediaViewModel = mediaViewModel,
                    isPlayingStatusLambda = isPlayingStatusLambda,
                    isPlayingOnChanged = isPlayingOnChanged,
                    nowPageLambda = nowPageLambda,
                    showControl = showControl,
                    lastClickTime = lastClickTime,
                    translation = translation,
                    lrcEntries = { lrcEntries.value },
                    thisMusicPlayingLambda = { thisMusicPlaying.value },
                    shuffleModeEnabled = shuffleModeEnabled,
                    repeatMode = repeatMode,
                    onPrevious = onPreviousAction,
                    onStatus = onStatusAction,
                    onNext = onNextAction,
                    onSeek = onSeekAction,
                    onLyrics = onLyricsAction,
                    onPlaylist = onPlaylistAction,
                    onComments = onCommentsAction,
                    onSlider = onSliderAction,
                    onWhile = onWhileAction,
                    lyricState = lyricScrollState,
                    onControlGesture = onControlGesture,
                    coverState = coverState,
                    albumCoverCoordsOnChanged = albumCoverCoordsOnChanged,
                    albumCoverSuppressed = albumCoverSuppressed,
                    onOpenArtist = onOpenArtist,
                    onOpenAlbum = onOpenAlbum,
                    onOpenLogin = onOpenLogin,
                    dynamicCoverActive = !showMiniPlayer,
                    showMiniPlayer = showMiniPlayer
                )
                return@YosWrapper
            }

            // 竖屏底部控件显隐五层独立弹簧协调器（0=隐态下沉、1=显态就位）：
            // 驱动 5 个功能层错落级联位移 + 景深微缩放 + 氛围暗幕 + 歌词羽化遮罩同步平推，
            // 仅在 Draw / derived Layout 阶段读取，动画全程零重组、打断即刻自适应反向。
            val portraitLayeredMotion = rememberPlayerControlLayeredMotion(
                visible = showControl.value,
                snapImmediately = showMiniPlayer,
            )
            val portraitMaskSlideDistancePx = with(pageDensity) {
                PlayerControlMotionTier.Progress.slideDistanceDp.dp.toPx()
            }
            val pillMask = remember { LyricPillMask() }
            val portraitControlOcclusion = remember { PlayerControlOcclusion() }
            val portraitHiddenTapRegion = remember { PlayerHiddenControlTapRegion() }
            /*
        val controlAlpha = animateFloatAsState(
            targetValue = if (showControl.value) 1f else 0f,
            tween(200)
        )

        val buttonEnabled = remember("NowPlaying_buttonEnabled") {
            derivedStateOf { controlAlpha.value != 0f }
        }

        val translationButtonEnabled = remember("NowPlaying_translationButtonEnabled") {
            derivedStateOf { buttonEnabled.value && alpha.value != 0f }
        }*/

            // 封面交互动效状态由外壳层建立并传入（见参数 coverState）：
            // 切页后外壳 CoverMorphLayer 是唯一的封面绘制者，必须读同一份状态。

            val scope = rememberCoroutineScope()

            val alphaAnim = remember { Animatable(0f) }

            val skipPageTransition = showMiniPlayer

            // 内容块入出场滑移（大封面↔歌词/播放列表专用编排）：0=就位，1=完全滑出
            // 区域下方。提升到页面宿主外用 Animatable 驱动 graphicsLayer（零 alpha），
            // 出场时旧页面仍组合中，读同一状态滑回下方。仅 与 Album 配对的切换跑滑动；
            // 其余组合（如 歌词↔播放列表 上推）内容必须就地归位（0）随页面整体位移，
            // 判据是"自己的页面在 from 或 page 中"——否则退出页内容会瞬间消失。
            val lyricSlide = remember { Animatable(1f) }
            val listSlide = remember { Animatable(1f) }
            // 评论页内容块：与大封面/歌词/播放列表同款编排（从区域底部滑入 + 缩放）
            val commentSlide = remember { Animatable(1f) }
            // 内容块 presence（1=就位，0=缺席）：歌词↔播放列表切换时驱动内容块缩放
            // （scale = 0.9 + 0.1×presence）。只在 graphicsLayer 块读取，零重组零重排。
            val lyricPresence = remember { Animatable(if (page == Lyric) 1f else 0f) }
            val listPresence = remember { Animatable(if (page == PlayingList) 1f else 0f) }
            val commentPresence = remember { Animatable(if (page == Comment) 1f else 0f) }
            // 保活面板页面级 alpha：替代原 AnimatedContent 的页面级 fadeIn/fadeOut，
            // 动画结束后 alpha 归零并由 KeepAliveSubPageHost 跳过 place（零绘制、零触摸拦截）。
            val lyricAlpha = remember { Animatable(if (page == Lyric) 1f else 0f) }
            val listAlpha = remember { Animatable(if (page == PlayingList) 1f else 0f) }
            val commentAlpha = remember { Animatable(if (page == Comment) 1f else 0f) }
            val slidePrevPage = remember { mutableStateOf(page) }
            val skipPageTransitionState = rememberUpdatedState(skipPageTransition)
            LaunchedEffect(page) {
                val skipNow = skipPageTransitionState.value
                val from = slidePrevPage.value
                slidePrevPage.value = page
                val lyricTarget = if (page == Lyric) 0f else 1f
                val listTarget = if (page == PlayingList) 0f else 1f
                val commentTarget = if (page == Comment) 0f else 1f
                val toLyric = (from == Album && page == Lyric) ||
                        (from == Lyric && page == Album)
                val toList = (from == Album && page == PlayingList) ||
                        (from == PlayingList && page == Album)
                val toComment = (from == Album && page == Comment) ||
                        (from == Comment && page == Album)
                when {
                    skipNow -> {
                        lyricSlide.snapTo(lyricTarget)
                        listSlide.snapTo(listTarget)
                        commentSlide.snapTo(commentTarget)
                        lyricPresence.snapTo(if (page == Lyric) 1f else 0f)
                        listPresence.snapTo(if (page == PlayingList) 1f else 0f)
                        commentPresence.snapTo(if (page == Comment) 1f else 0f)
                        lyricAlpha.snapTo(if (page == Lyric) 1f else 0f)
                        listAlpha.snapTo(if (page == PlayingList) 1f else 0f)
                        commentAlpha.snapTo(if (page == Comment) 1f else 0f)
                    }
                    toLyric -> {
                        listPresence.snapTo(0f)
                        commentPresence.snapTo(0f)
                        lyricPresence.snapTo(1f)
                        listSlide.snapTo(1f)
                        commentSlide.snapTo(1f)
                        listAlpha.snapTo(0f)
                        commentAlpha.snapTo(0f)
                        lyricSlide.snapTo(1f - lyricTarget)
                        if (page == Lyric) {
                            lyricAlpha.snapTo(1f)
                            lyricSlide.animateTo(lyricTarget, MorphFloatSpec)
                        } else {
                            launch { lyricAlpha.animateTo(0f, MorphFloatSpec) }
                            lyricSlide.animateTo(lyricTarget, MorphFloatSpec)
                        }
                    }
                    toList -> {
                        lyricPresence.snapTo(0f)
                        commentPresence.snapTo(0f)
                        listPresence.snapTo(1f)
                        lyricSlide.snapTo(1f)
                        commentSlide.snapTo(1f)
                        lyricAlpha.snapTo(0f)
                        commentAlpha.snapTo(0f)
                        listSlide.snapTo(1f - listTarget)
                        if (page == PlayingList) {
                            listAlpha.snapTo(1f)
                            listSlide.animateTo(listTarget, MorphFloatSpec)
                        } else {
                            launch { listAlpha.animateTo(0f, MorphFloatSpec) }
                            listSlide.animateTo(listTarget, MorphFloatSpec)
                        }
                    }
                    toComment -> {
                        lyricPresence.snapTo(0f)
                        listPresence.snapTo(0f)
                        commentPresence.snapTo(1f)
                        lyricSlide.snapTo(1f)
                        listSlide.snapTo(1f)
                        lyricAlpha.snapTo(0f)
                        listAlpha.snapTo(0f)
                        commentSlide.snapTo(1f - commentTarget)
                        if (page == Comment) {
                            commentAlpha.snapTo(1f)
                            commentSlide.animateTo(commentTarget, MorphFloatSpec)
                        } else {
                            launch { commentAlpha.animateTo(0f, MorphFloatSpec) }
                            commentSlide.animateTo(commentTarget, MorphFloatSpec)
                        }
                    }
                    else -> {
                        lyricSlide.snapTo(if (from == Lyric || page == Lyric) 0f else 1f)
                        listSlide.snapTo(if (from == PlayingList || page == PlayingList) 0f else 1f)
                        commentSlide.snapTo(if (from == Comment || page == Comment) 0f else 1f)
                        // 歌词↔播放列表↔评论：内容块缩放（0.9↔1）与页面级淡入淡出同拍并行。
                        // 缩放只能挂内容块——页面级 scale 会拖拽共享元素 morph 边界带动顶栏。
                        launch {
                            lyricPresence.animateTo(if (page == Lyric) 1f else 0f, MorphFloatSpec)
                        }
                        launch {
                            listPresence.animateTo(if (page == PlayingList) 1f else 0f, MorphFloatSpec)
                        }
                        launch {
                            commentPresence.animateTo(if (page == Comment) 1f else 0f, MorphFloatSpec)
                        }
                        launch {
                            lyricAlpha.animateTo(if (page == Lyric) 1f else 0f, MorphFloatSpec)
                        }
                        launch {
                            listAlpha.animateTo(if (page == PlayingList) 1f else 0f, MorphFloatSpec)
                        }
                        launch {
                            commentAlpha.animateTo(if (page == Comment) 1f else 0f, MorphFloatSpec)
                        }
                    }
                }
            }

            // 文字字号随 morph 进度渐变（与封面/滑移同款 spring）：1=大封面档
            // （标题 19.5sp / 歌手 18.5sp），0=顶部条档（16.5/15sp）。共享元素 morph
            // 只动边界不缩放文字内容——字号必须由这里驱动，飞行中才平滑变大变小。
            val titleFontProgress = remember { Animatable(if (page == Album) 1f else 0f) }
            LaunchedEffect(page) {
                val target = if (page == Album) 1f else 0f
                if (skipPageTransitionState.value) {
                    if (titleFontProgress.value != target) titleFontProgress.snapTo(target)
                } else if (titleFontProgress.targetValue != target || kotlin.math.abs(titleFontProgress.value - target) > 0.001f) {
                    titleFontProgress.animateTo(target, MorphFloatSpec)
                }
            }

            // alphaAnim 只服务于歌词页相关的轻量控制项（翻译与人声分离药丸），不再控制整棵歌词树。
            // 歌词树由下方唯一的页面宿主管理，避免 PlayerShell、alphaAnim 与 Crossfade
            // 同时对全屏歌词做三层透明度合成。使用与页面过渡同款的 MorphFloatSpec，进出场曲线一致。
            YosWrapper {
                LaunchedEffect(page, showMiniPlayer) {
                    val targetAlpha = when {
                        showMiniPlayer -> 0f
                        page == Lyric -> 1f
                        else -> 0f
                    }
                    if (showMiniPlayer) {
                        if (alphaAnim.value != targetAlpha) {
                            alphaAnim.snapTo(targetAlpha)
                        }
                    } else if (alphaAnim.targetValue != targetAlpha || kotlin.math.abs(alphaAnim.value - targetAlpha) > 0.001f) {
                        alphaAnim.animateTo(
                            targetAlpha,
                            animationSpec = MorphFloatSpec
                        )
                    }
                }
            }

            // 竖屏控制层顶部翻译按钮可点性。
            // 反例（曾导致冷启动点不动）：remember("<常量键>"){ derivedStateOf { showControl.value && page == Lyric } }
            // —— page 是普通 String（404 行 nowPageLambda() 返回值，非 State），常量键 remember
            // 只执行一次，会把它永久冻结在冷启动时的值（Album），enabled 恒 false；横屏切回
            // 竖屏时子树重建才恢复。derivedStateOf 内必须读实时状态：这里改读 nowPageLambda()。
            val translationButtonEnabled = remember {
                derivedStateOf { showControl.value && nowPageLambda() == Lyric }
            }

            // 这是小把手：竖屏且开启全屏封面时，仅大封面页（Album）隐藏；
            // 「底部信息栏」排版下进入歌词/播放列表/评论页时均平滑淡出，让顶部内容不被小把手压住。
            val portraitHandleVisible =
                (!SettingsLibrary.NowplayingStaticFullScreenAlbum || page != Album) &&
                    !isBottomHeaderSubPageActive
            val portraitHandleAlpha = remember {
                Animatable(if (portraitHandleVisible) 1f else 0f)
            }
            LaunchedEffect(portraitHandleVisible) {
                val target = if (portraitHandleVisible) 1f else 0f
                if (skipPageTransitionState.value) {
                    if (portraitHandleAlpha.value != target) portraitHandleAlpha.snapTo(target)
                } else if (portraitHandleAlpha.targetValue != target || kotlin.math.abs(portraitHandleAlpha.value - target) > 0.001f) {
                    portraitHandleAlpha.animateTo(target, MorphFloatSpec)
                }
            }
            YosWrapper {
                NowPlayingHandle(alphaProvider = { portraitHandleAlpha.value })
            }

            // 主 View
            YosWrapper {
                SharedTransitionLayout {
                    // 顶部 PlayingBar 提升到页面宿主之外：全局单实例常驻。歌词↔播放列表
                    // 切换时是同一批节点（visible 恒 true），不存在"旧实例隐藏→overlay
                    // 接管→新实例交回"的交接，物理上不可能闪；与大封面页的封面/文字/
                    // 按钮仍经共享元素 morph 配对（caller-managed 可见性即为此用法）。
                    Box(Modifier.fillMaxSize()) {
                    // 大封面页仍保留 AnimatedContent：切到子面板期间保持大封面组合以完成共享元素 morph 退场，
                    // 动画结束后释放；歌词 / 播放列表 / 评论区已提升到下方独立保活宿主，切走不再销毁重建。
                    AnimatedContent(
                        targetState = page == Album,
                        transitionSpec = {
                            if (skipPageTransition) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                EnterTransition.None togetherWith fadeOut(MorphFloatSpec)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "nowPlayingAlbumSwitch"
                    ) { showAlbum ->
                        if (showAlbum) {
                                // 全屏静态封面（设置项，与 Flamingo 同项）：封面改由整页静态层承担——
                                // 该层铺满页面、不吃 statusBarsPadding / phonePortraitShift，
                                // 封面因此铺到状态栏下；开关关闭时完全走原路径。
                                val staticFullScreenCover =
                                    SettingsLibrary.NowplayingStaticFullScreenAlbum
                                Box(Modifier.fillMaxSize()) {
                                    if (staticFullScreenCover) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .onGloballyPositioned { albumCoverCoordsOnChanged(it) }
                                                .coverArtworkGesture(
                                                    state = coverState,
                                                    enabled = { nowPageLambda() == Album },
                                                    onClick = onLyricsAction
                                                )
                                        )
                                    }
                                    Column(
                                        Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding()
                                            .padding(top = 22.dp)
                                            .clickable(enabled = false, onClick = {})
                                            .then(phonePortraitShift)
                                    ) {
                                        YosWrapper {
                                            Column(Modifier.fillMaxHeight(albumContentFraction)) {
                                                val isVisible = page == Album

                                                if (staticFullScreenCover) {
                                                    // 封面已由静态层绘制：这里只留等权占位，
                                                    // 歌名/歌手行位置与关闭时完全一致。
                                                    Spacer(Modifier.weight(1f))
                                                } else {
                                                    Album(
                                                        // 封面 morph 已收敛到外壳单封面层（CoverMorphLayer）：
                                                        // 大封面节点退役 sharedElement，改为普通节点，由
                                                        // suppressed（=外壳 coverLayerActive）在过渡期隐藏，
                                                        // 静止态自行绘制。标题/按钮仍是共享元素。
                                                        modifier = Modifier,
                                                        albumUrl = { thisMusicPlaying.value?.thumb },
                                                        isPlaying = isPlayingStatusLambda,
                                                        phonePortraitExtraInset = if (isPhonePortrait) 5.dp else 0.dp,
                                                        phonePortraitBouncyScale = isPhonePortrait,
                                                        verticalOffset = coverHiddenShift,
                                                        // 单击大封面 = 开/关歌词（与底部歌词按钮同一个 lambda）
                                                        onCoverClick = onLyricsAction,
                                                        coverState = coverState,
                                                        // 小封面态与外壳封面 morph 期间：动效与点击都不发生。
                                                        // 只判"当前在大封面页"——**不判外壳封面 morph**：那是个
                                                        // 300~500ms 的瞬时窗口（点开播放页后马上点封面就会落进去），
                                                        // 一旦按下那刻被挡、抬手时窗口已过而放行，就会出现
                                                        // "点击生效（进歌词）但动效整段没播"的怪象。
                                                        coverEnabled = {
                                                            val onAlbum = nowPageLambda() == Album
                                                            if (yos.music.player.BuildConfig.DEBUG) {
                                                                android.util.Log.d(
                                                                    "CoverFx",
                                                                    "gate：onAlbum=$onAlbum" +
                                                                        " suppressed=${albumCoverSuppressed()}"
                                                                )
                                                            }
                                                            onAlbum
                                                    },
                                                    coordsOnChanged = albumCoverCoordsOnChanged,
                                                    suppressed = albumCoverSuppressed,
                                                    dynamicCoverActive = !showMiniPlayer && nowPageLambda() == Album
                                                )
                                                }
                                                // 切歌时标题/歌手/按钮就地瞬时更新：任何 alpha 交叉淡化
                                                // 都会让半透明/加色内容产生亮度脉冲（同步=变暗、
                                                // 错峰=变亮），这里只能瞬换，不能 fade。
                                                // 左右外边距与下方进度条可见两端（25dp + 1dp = 26dp）严格齐平。
                                                Box(
                                                    modifier = Modifier
                                                        .offset(y = volumeHiddenShift)
                                                        .padding(bottom = 20.dp)
                                                        .padding(horizontal = BottomPlayingBarHorizontalPadding)
                                                ) {
                                                    val nowMusic = thisMusicPlaying.value
                                                    Row(
                                                        Modifier
                                                            .fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(
                                                            Modifier
                                                                .weight(1f)
                                                                .padding(end = 15.dp)
                                                                // 歌名/歌手与大封面同套共享元素 morph：
                                                                // 放在 padding 之后使共享边界精确紧贴文字本身，
                                                                // 避免与 PlayingBar 的 start padding 错位造成飞行跳变或截断。
                                                                .sharedElementWithCallerManagedVisibility(
                                                                    sharedContentState = rememberSharedContentState(
                                                                        key = ShareTitleKey
                                                                    ),
                                                                    visible = isVisible,
                                                                    boundsTransform = MorphBoundsSpec
                                                                )
                                                                .fillMaxWidth()
                                                        ) {
                                                            val albumMarqueeEnabled = !showMiniPlayer && nowPageLambda() == Album
                                                            val albumTitleBaseSp = if (isBottomHeaderLyricLayout) {
                                                                17.5f
                                                            } else {
                                                                16.5f
                                                            }
                                                            FadingMarqueeText(
                                                                text = nowMusic?.title
                                                                    ?: defaultTitle,
                                                                fontSize = 19.5.sp,
                                                                // 字号渐变走 graphicsLayer 缩放（进度只在
                                                                // 图层块读取）：逐帧改 fontSize 会触发整页
                                                                // 每帧重新测量排版，是页面卡顿的真凶。
                                                                modifier = Modifier.graphicsLayer {
                                                                    val s = (albumTitleBaseSp + (19.5f - albumTitleBaseSp) * titleFontProgress.value) / 19.5f
                                                                    scaleX = s
                                                                    scaleY = s
                                                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                                                    clip = false
                                                                },
                                                                fontWeight = FontWeight.Medium,
                                                                marqueeEnabled = albumMarqueeEnabled,
                                                                leftFadeWidth = 14.dp,
                                                                rightFadeWidth = 20.dp
                                                            )
                                                            // 点击歌手名 → 艺人主页（命中具体歌手由
                                                            // ArtistsTapText 定位；导航与收回由外壳回调
                                                            // 负责，无效名字在回调内过滤）
                                                            ArtistsTapText(
                                                                artistsName = nowMusic?.artistsName,
                                                                placeholder = defaultArtistsName,
                                                                fontSize = 18.5.sp,
                                                                modifier = Modifier
                                                                    .graphicsLayer {
                                                                        val s = (15f + 3.5f * titleFontProgress.value) / 18.5f
                                                                        scaleX = s
                                                                        scaleY = s
                                                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                                                        clip = false
                                                                    },
                                                                marqueeEnabled = albumMarqueeEnabled,
                                                                leftFadeWidth = 14.dp,
                                                                rightFadeWidth = 20.dp,
                                                                onArtistClick = onOpenArtist
                                                            )
                                                        }

                                                        YosWrapper {
                                                            ActionButtonsRow(
                                                                musicPlayingLambda = { nowMusic },
                                                                modifier = Modifier.sharedElementWithCallerManagedVisibility(
                                                                    sharedContentState = rememberSharedContentState(
                                                                        key = ShareActionsKey
                                                                    ),
                                                                    visible = isVisible,
                                                                boundsTransform = MorphBoundsSpec
                                                                ),
                                                                // 此前漏传：竖屏 Album 页「更多」里的「前往艺人」
                                                                // 点了没反应，只有歌词/队列页与横屏生效
                                                                onOpenArtist = onOpenArtist,
                                                                onOpenAlbum = onOpenAlbum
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

                    // 歌词页：懒加载 + 保活常驻（切走跳过 place，零重建、零绘制、零触摸拦截）
                    KeepAliveSubPageHost(
                        isSelected = page == Lyric,
                        isVisible = { page == Lyric || lyricAlpha.value > 0.001f },
                        modifier = Modifier.graphicsLayer { alpha = lyricAlpha.value }
                    ) {
                                val usePortraitOcclusionMask = !isBottomHeaderLyricLayout
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (usePortraitOcclusionMask) {
                                                Modifier
                                                    .playerHiddenControlsTapToReveal(
                                                        region = portraitHiddenTapRegion,
                                                        hidden = { !showControl.value },
                                                        onReveal = {
                                                            manualLyricsHidden.value = false
                                                            showControl.value = true
                                                            lastClickTime.longValue = TimeUtils.getNowMills()
                                                        },
                                                    )
                                                    .playerLyricsControlMask(
                                                        occlusion = portraitControlOcclusion,
                                                        opacity = {
                                                            computeTierAlpha(portraitLayeredMotion.backdropProgress)
                                                        },
                                                        translationY = {
                                                            computeTierSlideOffsetY(
                                                                progress = portraitLayeredMotion.backdropProgress,
                                                                slideDistancePx = portraitMaskSlideDistancePx,
                                                            )
                                                        },
                                                    )
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    YosWrapper {
                                        Lyric(
                                            lyricState = lyricScrollState,
                                            lrcEntries = { lrcEntries.value },
                                            weightLambda = { showControl.value },
                                            translationLambda = { translation.value },
                                            onBackClick = {
                                                manualLyricsHidden.value = false
                                                showControl.value = true
                                                lastClickTime.longValue =
                                                    TimeUtils.getNowMills()
                                            },
                                            mainViewModel = mainViewModel,
                                            mediaViewModel = mediaViewModel,
                                            topSpacerHeight = if (isBottomHeaderLyricLayout) {
                                                BottomHeaderLyricTopSpacer
                                            } else {
                                                110.dp
                                            },
                                            // 库内部左右留白 16dp + 10dp = 26dp，
                                            // 与顶部/底部 PlayingBar、翻译/人声药丸及进度条左右缘严格对齐同一条网格线。
                                            startInset = 10.dp,
                                            endInset = 10.dp,
                                            activeAnchorFraction = if (isBottomHeaderLyricLayout) {
                                                BottomHeaderLyricAnchorFraction
                                            } else {
                                                LYRIC_ACTIVE_ANCHOR_FRACTION
                                            },
                                            customBottomFadeEndFraction = portraitLyricVisibleEnd,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                // 歌词↔播放列表切换时的内容块缩放（页面级只做
                                                // 淡入淡出，缩放绝不能放页面级——会拖拽共享
                                                // 元素 morph 边界带动顶栏）
                                                .graphicsLayer {
                                                    val s = 0.9f + 0.1f * lyricPresence.value
                                                    scaleX = s
                                                    scaleY = s
                                                },
                                            // 歌词块从区域底部滑入/滑出（lyricSlide 驱动，
                                            // 零 alpha）；mask/clip 固定在可视区域上，滑动
                                            // 全程不越过上下渐隐约束。
                                            viewModifier = pillMask.lyricsLayer {
                                                page == Lyric && (isBottomHeaderLyricLayout ||
                                                    portraitLayeredMotion.progressOf(PlayerControlMotionTier.FloatingPills) > 0.5f)
                                            }.graphicsLayer {
                                                translationY = size.height * lyricSlide.value
                                            },
                                            contentSlideFraction = { lyricSlide.value },
                                            // 竖屏控件层压在底部：末句固定上抬到控件之上，不随控件显隐移动。
                                            lastLineObstructionFraction =
                                                lyricObstructionFraction,
                                            controlOcclusion = if (usePortraitOcclusionMask) portraitControlOcclusion else null,
                                            controlVisibility = { portraitLayeredMotion.backdropProgress },
                                            active = !showMiniPlayer && page == Lyric,
                                            isPlaying = isPlayingStatusLambda
                                        )
                                    }
                                }
                    }

                    // 播放列表页：懒加载 + 保活常驻
                    KeepAliveSubPageHost(
                        isSelected = page == PlayingList,
                        isVisible = { page == PlayingList || listAlpha.value > 0.001f },
                        modifier = Modifier.graphicsLayer { alpha = listAlpha.value }
                    ) {
                                YosWrapper {
                                    if (isBottomHeaderLyricLayout) {
                                        // 底部信息栏模式：队列列表从状态栏下方开始，底部精确让出底部 PlayingBar + 控件带，
                                        // 与评论页和底部信息歌词页共享同一套常驻底部信息栏。
                                        BoxWithConstraints(Modifier.fillMaxSize()) {
                                            val navBottom = rawNavigationBarsBottomDp()
                                            val bandHeight =
                                                playerControlBandHeight(
                                                    (maxHeight - rawStatusBarsTopDp() - navBottom).coerceAtLeast(0.dp),
                                                    controlBandFraction
                                                )
                                            val shift =
                                                if (isPhonePortrait) PhonePortraitContentShift else 0.dp
                                            val progressTop = progressTopFromBottom.value
                                                ?: (navBottom + bandHeight - 52.dp - shift - volumeHiddenShift)
                                            val bottomReserve = (
                                                progressTop +
                                                    BottomPlayingBarGapAboveProgress +
                                                    BottomPlayingBarHeight +
                                                    8.dp
                                            ).coerceAtLeast(0.dp)
                                            Column(
                                                Modifier
                                                    .fillMaxSize()
                                                    .statusBarsPadding()
                                                    .padding(top = 8.dp)
                                                    .clickable(enabled = false, onClick = {})
                                            ) {
                                                Box(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .weight(1f)
                                                        .padding(bottom = bottomReserve)
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .fillMaxSize()
                                                            .slideEdgeFadeMask(slideProvider = { listSlide.value })
                                                            .graphicsLayer {
                                                                val s = 0.9f + 0.1f * listPresence.value
                                                                scaleX = s
                                                                scaleY = s
                                                                val slide = listSlide.value
                                                                translationY = size.height * slide
                                                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                                                alpha = (1f - slide).coerceIn(0f, 1f)
                                                            }
                                                    ) {
                                                        PlayingList(
                                                            shuffleModeEnabledLambda = { shuffleModeEnabled.value },
                                                            shuffleModeOnChanged = { shuffleModeSet ->
                                                                shuffleModeEnabled.value = shuffleModeSet
                                                            },
                                                            repeatModeLambda = { repeatMode.intValue },
                                                            repeatModeOnChanged = { repeatModeSet ->
                                                                repeatMode.intValue = repeatModeSet
                                                            },
                                                            thisMusicPlayingLambda = { thisMusicPlaying.value },
                                                            heightFraction = 1f,
                                                            active = !showMiniPlayer && page == PlayingList,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Column(
                                            Modifier
                                                .fillMaxSize()
                                                .statusBarsPadding()
                                                .padding(top = 22.dp)
                                                .clickable(enabled = false, onClick = {})
                                        ) {
                                            // 顶部 PlayingBar 已提升到页面宿主外常驻，此处只留等高占位
                                            Spacer(modifier = Modifier.height(70.dp))
                                            // 列表态下仅歌曲列表下移；顶部 PlayingBar 行（小封面/歌名/按钮）保持原位。
                                            // 内容块（列表头+歌曲列表）挂静止边缘渐隐遮罩 + ModulateAlpha 淡入淡出，
                                            // 消除滑入/滑出时被硬裁剪盒生硬切边的观感。
                                            YosWrapper {
                                                Box(
                                                    Modifier
                                                        .then(phonePortraitShift)
                                                        .slideEdgeFadeMask(slideProvider = { listSlide.value })
                                                        .graphicsLayer {
                                                            val s = 0.9f + 0.1f * listPresence.value
                                                            scaleX = s
                                                            scaleY = s
                                                            val slide = listSlide.value
                                                            translationY = size.height * slide
                                                            compositingStrategy = CompositingStrategy.ModulateAlpha
                                                            alpha = (1f - slide).coerceIn(0f, 1f)
                                                        }
                                                ) {
                                                    PlayingList(
                                                        shuffleModeEnabledLambda = { shuffleModeEnabled.value },
                                                        shuffleModeOnChanged = { shuffleModeSet ->
                                                            shuffleModeEnabled.value = shuffleModeSet
                                                        },
                                                        repeatModeLambda = { repeatMode.intValue },
                                                        repeatModeOnChanged = { repeatModeSet ->
                                                            repeatMode.intValue = repeatModeSet
                                                        },
                                                        thisMusicPlayingLambda = { thisMusicPlaying.value },
                                                        heightFraction = playingListFraction,
                                                        active = !showMiniPlayer && page == PlayingList,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                    }

                    // 评论页：懒加载 + 保活常驻
                    KeepAliveSubPageHost(
                        isSelected = page == Comment,
                        isVisible = { page == Comment || commentAlpha.value > 0.001f },
                        modifier = Modifier.graphicsLayer { alpha = commentAlpha.value }
                    ) {
                                YosWrapper {
                                    BoxWithConstraints(
                                        Modifier
                                            .fillMaxSize()
                                    ) {
                                        // 评论面板底边必须落在控件带顶边之上（底部信息栏模式下再额外让出底部 PlayingBar）。
                                        val navBottom = rawNavigationBarsBottomDp()
                                        val bandHeight =
                                            (maxHeight - rawStatusBarsTopDp() - navBottom)
                                                .coerceAtLeast(0.dp) * controlBandFraction
                                        val shift =
                                            if (isPhonePortrait) PhonePortraitContentShift else 0.dp
                                        val progressTop = progressTopFromBottom.value
                                            ?: (navBottom + bandHeight - 52.dp - shift - volumeHiddenShift)
                                        val bottomBarExtraReserve = if (isBottomHeaderLyricLayout) {
                                            BottomPlayingBarGapAboveProgress + BottomPlayingBarHeight
                                        } else {
                                            0.dp
                                        }
                                        val contentShiftForComment = if (isBottomHeaderLyricLayout) 0.dp else shift
                                        val reserve =
                                            (progressTop + bottomBarExtraReserve + 8.dp + contentShiftForComment)
                                                .coerceAtLeast(0.dp)
                                        Column(
                                            Modifier
                                                .fillMaxSize()
                                                .statusBarsPadding()
                                                .padding(top = if (isBottomHeaderLyricLayout) 8.dp else 22.dp)
                                        ) {
                                            if (!isBottomHeaderLyricLayout) {
                                                // 经典顶部模式下留出顶栏 PlayingBar 占位
                                                Spacer(modifier = Modifier.height(70.dp))
                                            }
                                            YosWrapper {
                                                Box(
                                                    Modifier
                                                        .then(
                                                            if (isBottomHeaderLyricLayout) Modifier else phonePortraitShift
                                                        )
                                                        .fillMaxWidth()
                                                        .weight(1f)
                                                        .padding(bottom = reserve)
                                                ) {
                                                    Box(
                                                        Modifier
                                                            .fillMaxSize()
                                                            .slideEdgeFadeMask(slideProvider = { commentSlide.value })
                                                            .graphicsLayer {
                                                                val s = 0.9f + 0.1f * commentPresence.value
                                                                scaleX = s
                                                                scaleY = s
                                                                val slide = commentSlide.value
                                                                translationY = size.height * slide
                                                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                                                alpha = (1f - slide).coerceIn(0f, 1f)
                                                            }
                                                    ) {
                                                        SongCommentsPanel(
                                                            hash = thisMusicPlaying.value?.kugouHash(),
                                                            onOpenLogin = onOpenLogin,
                                                            modifier = Modifier.fillMaxSize(),
                                                            active = !showMiniPlayer && page == Comment,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                    }

                    // 顶部 PlayingBar 与底部信息栏 PlayingBar 严格互斥（按 isBottomHeaderLyricLayout 择一挂载）：
                    // 省去常态下第二套整屏 BoxWithConstraints(SubcomposeLayout) + PlayingBar + MoreMenu 节点，
                    // 并把预热与 coverLayerActiveNow 收口到 derivedStateOf / 叶子驱动，杜绝展开首帧触发 PlayingBar 重组。
                    YosWrapper {
                        val coverLayerActiveNow = remember {
                            derivedStateOf { albumCoverSuppressed() }
                        }
                        val barWarm = remember(isBottomHeaderLyricLayout) { mutableStateOf(false) }
                        val barWarmed = remember(isBottomHeaderLyricLayout) { mutableStateOf(false) }
                        val isBarPage = isPlayingBarPage(page)
                        val isTopBarPage = isTopPlayingBarPage(page, isBottomHeaderLyricLayout)
                        val isBottomBarPage = isBottomPlayingBarPage(page, isBottomHeaderLyricLayout)
                        LaunchedEffect(isBarPage) {
                            if (isBarPage) {
                                barWarmed.value = true
                            }
                        }
                        PlayingBarWarmupDriver(
                            showMiniPlayer = showMiniPlayer,
                            coverLayerActiveNow = coverLayerActiveNow,
                            page = page,
                            barWarm = barWarm,
                            barWarmed = barWarmed,
                        )
                        if (!isBottomHeaderLyricLayout) {
                            val topBarVisible by remember(page, showMiniPlayer) {
                                derivedStateOf {
                                    resolveTopPlayingBarVisibility(
                                        page = page,
                                        bottomHeaderLyricLayout = false,
                                        barWarm = barWarm.value,
                                        showMiniPlayer = showMiniPlayer,
                                        coverLayerActive = coverLayerActiveNow.value,
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .zIndex(if (isTopBarPage) 2f else -1f)
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(top = 22.dp)
                                    .then(
                                        if (isTopBarPage) {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = {}
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                PlayingBar(
                                    modifier = Modifier,
                                    coverSuppressed = {
                                        coverLayerActiveNow.value || !isTopBarPage
                                    },
                                    coverInteractive = isTopBarPage,
                                    interactive = isTopBarPage,
                                    coverCoordsOnChanged = barCoverCoordsOnChanged,
                                    coverState = coverState,
                                    albumUrlLambda = {
                                        thisMusicPlaying.value?.thumb
                                    },
                                    musicPlayingLambda = { thisMusicPlaying.value },
                                    titleModifier = Modifier.sharedElementWithCallerManagedVisibility(
                                        sharedContentState = rememberSharedContentState(
                                            key = ShareTitleKey
                                        ),
                                        visible = topBarVisible,
                                        boundsTransform = MorphBoundsSpec
                                    ),
                                    actionsModifier = Modifier.sharedElementWithCallerManagedVisibility(
                                        sharedContentState = rememberSharedContentState(
                                            key = ShareActionsKey
                                        ),
                                        visible = topBarVisible,
                                        boundsTransform = MorphBoundsSpec
                                    ),
                                    titleScaleProvider = { (16.5f + 3f * titleFontProgress.value) / 16.5f },
                                    artistScaleProvider = { (15f + 3.5f * titleFontProgress.value) / 15f },
                                    marqueeEnabled = !showMiniPlayer && isTopBarPage,
                                    onAlbumClick = {
                                        nowPageOnChanged(Album)
                                    },
                                    onArtistClick = onOpenArtist,
                                    onOpenAlbum = onOpenAlbum
                                )
                            }
                        } else {
                            val bottomBarVisible by remember(page, showMiniPlayer) {
                                derivedStateOf {
                                    resolveBottomPlayingBarVisibility(
                                        page = page,
                                        bottomHeaderLyricLayout = true,
                                        barWarm = barWarm.value,
                                        showMiniPlayer = showMiniPlayer,
                                        coverLayerActive = coverLayerActiveNow.value,
                                    )
                                }
                            }
                            // 「底部信息栏」歌词页的 48dp 小封面信息栏：使用与控件带同源的
                            // BoxWithConstraints 定位，底边严格锚定在进度条顶边上方 16dp，
                            // 并随 phonePortraitShift 与 volumeHiddenShift 同步位移。
                            BoxWithConstraints(
                                Modifier
                                    .zIndex(if (isBottomBarPage) 2f else -1f)
                                    .fillMaxSize()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .then(phonePortraitShift)
                            ) {
                                val bottomBarBandHeight =
                                    playerControlBandHeight(maxHeight, controlBandFraction)
                                val bottomBarBottomPadding = (
                                    bottomBarBandHeight - 52.dp - volumeHiddenShift +
                                        BottomPlayingBarGapAboveProgress
                                ).coerceAtLeast(0.dp)
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(bottom = bottomBarBottomPadding)
                                        .then(
                                            if (isBottomBarPage) {
                                                Modifier.clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = {}
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    PlayingBar(
                                        modifier = Modifier,
                                        coverSize = BottomPlayingBarCoverSize,
                                        horizontalPadding = BottomPlayingBarHorizontalPadding,
                                        topPadding = 0.dp,
                                        rowHeight = BottomPlayingBarHeight,
                                        titleFontSize = 17.5.sp,
                                        artistFontSize = 15.sp,
                                        textEndPadding = 12.dp,
                                        coverSuppressed = {
                                            coverLayerActiveNow.value || !isBottomBarPage
                                        },
                                        coverInteractive = isBottomBarPage,
                                        interactive = isBottomBarPage,
                                        coverCoordsOnChanged = bottomBarCoverCoordsOnChanged,
                                        coverState = coverState,
                                        albumUrlLambda = {
                                            thisMusicPlaying.value?.thumb
                                        },
                                        musicPlayingLambda = { thisMusicPlaying.value },
                                        titleModifier = Modifier.sharedElementWithCallerManagedVisibility(
                                            sharedContentState = rememberSharedContentState(
                                                key = ShareTitleKey
                                            ),
                                            visible = bottomBarVisible,
                                            boundsTransform = MorphBoundsSpec
                                        ),
                                        actionsModifier = Modifier.sharedElementWithCallerManagedVisibility(
                                            sharedContentState = rememberSharedContentState(
                                                key = ShareActionsKey
                                            ),
                                            visible = bottomBarVisible,
                                            boundsTransform = MorphBoundsSpec
                                        ),
                                        titleScaleProvider = { (17.5f + 2f * titleFontProgress.value) / 17.5f },
                                        artistScaleProvider = { (15f + 3.5f * titleFontProgress.value) / 15f },
                                        marqueeEnabled = !showMiniPlayer && isBottomBarPage,
                                        onAlbumClick = {
                                            nowPageOnChanged(Album)
                                        },
                                        onArtistClick = onOpenArtist,
                                        onOpenAlbum = onOpenAlbum
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            // 音乐控制
            YosWrapper {
                // 用 BoxWithConstraints 量**真实**可用高度，而不是 screenHeightDp：
                // 小窗/分屏/自由窗口下配置值未必等于布局高度，一旦不一致，
                // 控件带与内容区的分配就会错位（表现为整排文字上下漂）。
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .then(phonePortraitShift)
                        // 退场首帧立即交出触摸命中权给下方歌词，但淡出动画仍在透明歌词背后平滑播完。
                        .zIndex(if (showControl.value) 1f else -1f)
                ) {
                    val measuredAvailableHeight = maxHeight
                    val measuredBandHeight =
                        playerControlBandHeight(measuredAvailableHeight, controlBandFraction)
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Bottom
                    ) {
                    // 控件带向上预留槽位高度：
                    // - 经典顶部排版：+52dp（容纳人声分离药丸展开时的 88dp 高度，底边与原控件带顶边对齐）；
                    // - 底部信息排版：药丸位于底部 PlayingBar（52dp + 16dp）再往上 10dp 处，
                    //   向上预留 120dp 即可完整包住展开态 88dp 药丸而不影响命中测试。
                    val outerExtraTop = if (isBottomHeaderLyricLayout) {
                        128.dp
                    } else {
                        VocalSeparationPillHeight - 36.dp
                    }
                    // 翻译按钮与人声分离药丸的底边目标纵坐标与左右外边距：
                    // 经典与底部信息排版统一左右对齐 26dp（与 PlayingBar / 进度条 / 底栏同轴）。
                    val pillsHorizontalMargin = BottomPlayingBarHorizontalPadding
                    // 翻译按钮与人声分离药丸的底边目标纵坐标（相对本外层 Box 顶边）：
                    // 进度条顶边在 outerExtraTop + 52.dp + volumeHiddenShift，
                    // 经典排版在进度条上方 16dp；底部信息排版在底部 PlayingBar 上方 10dp（共 78dp）。
                    val pillsBottomAboveProgress = if (isBottomHeaderLyricLayout) {
                        BottomPlayingBarGapAboveProgress + BottomPlayingBarHeight + BottomPlayingBarGapBelowPills
                    } else {
                        16.dp
                    }
                    val pillsBottomY =
                        outerExtraTop + 52.dp + volumeHiddenShift - pillsBottomAboveProgress
                    val vocalPillTopPadding =
                        (pillsBottomY - VocalSeparationPillHeight).coerceAtLeast(0.dp)
                    val translatePillTopPadding =
                        (pillsBottomY - PillButtonBoxSize).coerceAtLeast(0.dp)

                    Box(
                        Modifier
                            /*.fillMaxHeight(0.385f)*/
                            .height(measuredBandHeight + outerExtraTop)
                            .fillMaxWidth()
                    ) {

                        YosWrapper {
                            // 歌词页控件五层波浪级联显隐（保留 Sonify 常驻零重建与 ModulateAlpha 零发灰优化）：
                            // - 外层 playerControlKeepAliveHost 在五层全部退场完毕后跳过 place（零绘制、零幽灵命中）；
                            // - 内部 5 层（药丸 / 进度条 / 传输键 / 音量条 / 底部 4 图标）各自运行独立弹簧与景深缩放；
                            // - 显态稳态时每层（含顶部两颗药丸）自动撤掉 graphicsLayer，零静息图层开销、100% 保持 Plus 加性亮度。
                            val controlVisible = showControl.value
                            val controlMounted = portraitLayeredMotion.isAnyVisible
                            val controlKeepAlive = !showMiniPlayer || controlMounted || controlPrewarmed

                            // 人声分离药丸与翻译按钮均住在外层加高的控件带中，
                            // 按 pillsBottomY 精确对齐底边：
                            // - 经典顶部排版：位于进度条上方 16dp，并随关闭音量条同步下移；
                            // - 底部信息排版：位于底部 PlayingBar 上方 14dp，与底部信息栏一起随关闭音量条下移，
                            //   且不覆盖下方底部 PlayingBar 的命中区。
                            // 退出歌词页时必须保持组合直至 alphaAnim 归零，避免切页瞬间直接卸载导致退出零动画；
                            // 同时立即禁用交互（page == Lyric），防止淡出途中截走新页面点击。
                            val lyricPillsAlphaActive by remember {
                                derivedStateOf { alphaAnim.value > 0.001f }
                            }
                            val lyricPillsComposed =
                                (page == Lyric || lyricPillsAlphaActive) && controlKeepAlive
                            val pillLayeredMotion = if (isBottomHeaderLyricLayout) null else portraitLayeredMotion
                            if (lyricPillsComposed) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = vocalPillTopPadding, end = pillsHorizontalMargin)
                                        .height(VocalSeparationPillHeight)
                                        .playerControlPillMotion(
                                            motion = pillLayeredMotion,
                                            pageAlpha = { alphaAnim.value },
                                            directionSign = 1f,
                                            transformOrigin = TransformOrigin(0.5f, 0.78f),
                                        ),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    VocalSeparationPill(
                                        modifier = pillMask.vocalButton,
                                        enabled = controlVisible && page == Lyric
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(top = translatePillTopPadding, start = pillsHorizontalMargin)
                                        .playerControlPillMotion(
                                            motion = pillLayeredMotion,
                                            pageAlpha = { alphaAnim.value },
                                            directionSign = -1f,
                                            transformOrigin = TransformOrigin.Center,
                                        )
                                ) {
                                    YosWrapper {
                                        TranslationToggleButton(
                                            modifier = pillMask.translationButton,
                                            translation = translation,
                                            enabled = translationButtonEnabled.value
                                        ) {
                                            Vibrator.click(context)
                                            translation.value = !translation.value
                                            showControl.value = true
                                            lastClickTime.longValue =
                                                TimeUtils.getNowMills()
                                            SettingsLibrary.NowPlayingTranslation =
                                                translation.value
                                        }
                                    }
                                }
                            }
                            // 外层控件带为了容纳药丸（及底部信息栏）向上多留了 outerExtraTop，这里把它**钉回原尺寸
                            // 并贴底**：控件带内所有内容（传输键、进度条、底部 4 图标）几何基线不变。
                            // 遮罩边界与隐藏态点按唤醒区域挂在这层静止容器上：控件隐藏跳过 place 时坐标依然精确，
                            // 且开关音量条或窗口尺寸变化时能即时更新，重显首帧零错位。
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(measuredBandHeight)
                                    .playerControlBounds(
                                        occlusion = if (!isBottomHeaderLyricLayout) portraitControlOcclusion else null,
                                        topInset = 52.dp + volumeHiddenShift,
                                    )
                                    .onGloballyPositioned {
                                        val bounds = it.boundsInRoot()
                                        val topOffset = with(pageDensity) { (52.dp + volumeHiddenShift).toPx() }
                                        portraitHiddenTapRegion.bounds = bounds.copy(
                                            top = minOf(bounds.bottom, bounds.top + topOffset)
                                        )
                                    }
                            ) {
                                // 控件带上方的空点击层（吞掉落在留白上的点击，不让它穿透到下面的页面）。
                                // 顶边与 PlayerControl 的 52.dp + volumeHiddenShift 对齐，避免向上探出 12dp 死区
                                // 遮挡大封面页标题行或底部信息栏（BottomPlayingBar）的收藏/更多按钮下半部分。
                                YosWrapper {
                                    if (showControl.value && nowPageLambda() != Comment) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(top = 52.dp + volumeHiddenShift)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = {})
                                        )
                                    }
                                }

                                if (controlKeepAlive) Column(
                                    Modifier
                                        .fillMaxSize()
                                        .playerControlKeepAliveHost(
                                            visible = {
                                                isBottomHeaderLyricLayout || portraitLayeredMotion.isAnyVisible
                                            },
                                        ),
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    PlayerControl(
                                        isPlayingLambda = isPlayingStatusLambda,
                                        isPlayingOnChanged = isPlayingOnChanged,
                                        onPrevious = onPreviousAction,
                                        onStatus = onStatusAction,
                                        onNext = onNextAction,
                                        onSeek = onSeekAction,
                                        onLyrics = onLyricsAction,
                                        onPlaylist = onPlaylistAction,
                                        onComments = onCommentsAction,
                                        showCommentsEntry = showCommentsEntry,
                                        nowPage = {
                                            nowPageLambda()
                                        },
                                        onSlider = onSliderAction,
                                        onControlGesture = onControlGesture,
                                        onQualityMenuExpandedChanged = { qualityMenuOpen.value = it },
                                        onProgressTopChanged = { sliderCoords ->
                                            pageRootCoordsRef.sliderCoords = sliderCoords
                                            if (page == Comment || page == PlayingList) {
                                                refreshProgressTopFromBottom()
                                            }
                                        },
                                        layeredMotion = if (!isBottomHeaderLyricLayout) portraitLayeredMotion else null,
                                        modifier = Modifier
                                            .padding(top = 52.dp + volumeHiddenShift)
                                            .padding(bottom = portraitBottomCompensation),
                                        active = !showMiniPlayer && controlVisible,
                                        onWhile = onWhileAction)
                                }

                                // 风控拦截常驻胶囊：叠在控件带顶部，不参与纵向布局；
                                // 底部信息栏子页（歌词/队列/评论）抬到底部信息栏上方，其余页面跟随 volumeHiddenShift。
                                val blockChipTopPadding = if (isBottomHeaderSubPageActive) {
                                    0.dp
                                } else {
                                    8.dp + volumeHiddenShift
                                }
                                PlaybackBlockChip(
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = blockChipTopPadding)
                                        .offset(
                                            y = if (isBottomHeaderSubPageActive) {
                                                -(BottomPlayingBarHeight + BottomPlayingBarGapAboveProgress) + volumeHiddenShift
                                            } else {
                                                0.dp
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
    }
    LyricsShareHost(
        state = lyricsShareHostState,
        currentSongId = MediaController.musicPlaying.value?.mediaId,
    )
    }
    }
}

/**
 * 评论区 / 播放列表在和大封面切换（slide 0↔1）期间的静止底部边缘渐隐遮罩：
 * - 静止态（slide ≤ 0.001f）直接走零开销 `drawContent()`，不创建离屏层；
 * - 滑入/滑出期间在容器底部 64dp 处施加柔和的 DstIn 垂直渐变遮罩，
 *   配合内层 ModulateAlpha 淡入淡出，彻底消除内容被硬边界透明盒截断的观感。
 */
private fun Modifier.slideEdgeFadeMask(
    slideProvider: () -> Float,
    bottomFadeHeight: Dp = 64.dp,
): Modifier = this
    .clipToBounds()
    .drawWithCache {
        val fadeH = bottomFadeHeight.toPx().coerceAtMost(size.height * 0.35f)
        val layerPaint = androidx.compose.ui.graphics.Paint()
        val bottomStartY = (size.height - fadeH).coerceAtLeast(0f)
        val bottomRect = androidx.compose.ui.geometry.Rect(0f, bottomStartY, size.width, size.height)
        val bandSize = Size(size.width, fadeH)
        val bottomTopLeft = Offset(0f, bottomStartY)

        onDrawWithContent {
            val slide = slideProvider().coerceIn(0f, 1f)
            if (slide <= 0.001f || fadeH <= 0.5f) {
                drawContent()
                return@onDrawWithContent
            }
            val maskStrength = (slide * 20f).coerceIn(0f, 1f)
            val endAlpha = 1f - maskStrength
            clipRect(0f, 0f, size.width, bottomStartY) {
                this@onDrawWithContent.drawContent()
            }
            val canvas = drawContext.canvas
            canvas.saveLayer(bottomRect, layerPaint)
            clipRect(0f, bottomStartY, size.width, size.height) {
                this@onDrawWithContent.drawContent()
            }
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Black.copy(alpha = endAlpha)),
                    startY = bottomStartY,
                    endY = size.height,
                ),
                topLeft = bottomTopLeft,
                size = bandSize,
                blendMode = BlendMode.DstIn,
            )
            canvas.restore()
        }
    }

@Composable
private fun ColumnScope.Album(
    modifier: Modifier,
    albumUrl: () -> Uri?,
    isPlaying: () -> Boolean,
    // 手机竖屏专用：播放/暂停两态都在原内缩基础上再加的额外内缩（封面整体再小一点）。
    phonePortraitExtraInset: Dp = 0.dp,
    // 手机竖屏专用：缩放动画用欠阻尼弹簧（先冲过目标尺寸再回弹）；平板竖屏保持原动画。
    phonePortraitBouncyScale: Boolean = false,
    // 关闭音量条时随控件整体轻微下移的布局偏移（直接反映到 onGloballyPositioned，封面 morph 自动齐步）。
    verticalOffset: Dp = 0.dp,
    // 单击封面 = 开/关歌词（与左下歌词按钮同一套切换逻辑）。
    onCoverClick: () -> Unit = {},
    // 封面交互动效的共享状态：手势节点写，大封面与顶栏小封面两个渲染面读。
    coverState: CoverArtworkState,
    // 封面交互动效与点击的总闸门：小封面态（歌词/播放列表页的顶栏封面）与外壳封面
    // morph 期间必须为 false——那时封面要么不存在、要么是透明的，动效与点击都不该发生。
    // 传 lambda：闸门在按压/点击那一刻求值，不参与组合，也不怕调用点重组换实例。
    coverEnabled: () -> Boolean = { true },
    // 外壳封面 morph：本封面节点的坐标上报；suppressed 为 true 时不绘制，
    // 由外壳单封面层接管，避免两张图叠加。
    coordsOnChanged: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
    suppressed: () -> Boolean = { false },
    dynamicCoverActive: Boolean = true
) = Box(
    Modifier
        .weight(1f)
        .offset(y = verticalOffset)
        .padding(top = 20.dp)
        .padding(horizontal = 15.dp)
        .padding(bottom = 33.dp),
    contentAlignment = Alignment.BottomCenter
) {
    // 手机竖屏：仅"开始播放"（封面放大）方向用欠阻尼弹簧——轻微冲过额定尺寸一次再
    // 柔和落定（低刚度 + 接近临界阻尼，无多次晃动）；暂停缩回方向保持原 tween。
    // 平板竖屏保持原动画：播放向临界阻尼弹簧、暂停向 tween。
    val springSpec: AnimationSpec<Float> = remember("Album_springSpec") {
        SpringSpec(stiffness = 300f, dampingRatio = 1f, visibilityThreshold = 0.001f)
    }
    val bouncySpringSpec: AnimationSpec<Float> = remember("Album_bouncySpringSpec") {
        SpringSpec(stiffness = 200f, dampingRatio = 0.68f, visibilityThreshold = 0.001f)
    }
    val tweenSpec: AnimationSpec<Float> = remember("Album_tweenSpec") {
        TweenSpec(durationMillis = 350, easing = EaseOutQuart)
    }

    val scaleState = animateFloatAsState(
        targetValue = if (isPlaying()) 0f else 1f,
        animationSpec = when {
            phonePortraitBouncyScale && isPlaying() -> bouncySpringSpec
            isPlaying() -> springSpec
            else -> tweenSpec
        },
        visibilityThreshold = 0.001f
    )

    // 单击封面 = 开/关歌词：手势节点（外框）写共享状态，见调用点的 coverState。
    val context = LocalContext.current

    YosWrapper {
        // 平板竖屏适配：封面限宽居中（手机屏宽不足 460dp，no-op）
        Box(
            Modifier.fillMaxWidth(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                Modifier.widthIn(max = 460.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                // 播放/暂停呼吸缩放下沉到 layout 阶段读取 scaleState，并去掉多余 BoxWithConstraints：
                // 内层固定为 side × side 正方形并只上报该节点坐标。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val insetDp = (7f + 27f * scaleState.value).dp + phonePortraitExtraInset
                            val insetPx = insetDp.roundToPx().coerceAtLeast(0)
                            val availW = (constraints.maxWidth - insetPx * 2).coerceAtLeast(0)
                            val availH = if (constraints.hasBoundedHeight) {
                                (constraints.maxHeight - insetPx).coerceAtLeast(0)
                            } else {
                                availW
                            }
                            val side = minOf(availW, availH)
                            val placeable = measurable.measure(Constraints.fixed(side, side))
                            val layoutH = if (constraints.hasBoundedHeight) {
                                (side + insetPx).coerceIn(constraints.minHeight, constraints.maxHeight)
                            } else {
                                (side + insetPx).coerceAtLeast(constraints.minHeight)
                            }
                            val layoutW = if (constraints.hasBoundedWidth) {
                                constraints.maxWidth
                            } else {
                                (side + insetPx * 2).coerceIn(constraints.minWidth, constraints.maxWidth)
                            }
                            val x = ((layoutW - side) / 2).coerceAtLeast(0)
                            val y = (layoutH - insetPx - side).coerceAtLeast(0)
                            layout(layoutW, layoutH) {
                                placeable.placeRelative(x, y)
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coordsOnChanged(it) }
                            // 点击面严格等于封面正方形：歌名/歌手/收藏/四周留白都不受影响。
                            // 点击会等按下动效跑满再发（轻点也看得到完整动画），触感见下方 feedback。
                            .coverArtworkGesture(
                                state = coverState,
                                enabled = coverEnabled,
                                onClick = onCoverClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // 交互动效层（倾斜/缩放/涟漪/描边高光）必须套在**所有图层之外**：
                        // 交叉淡化期间有两张图，每张各画一份描边会叠出双倍亮度。
                        //
                        // 投影同理，也必须挂在**这一层**而不是每张图上：dropShadow 是原生
                        // Canvas + BlurMaskFilter 的绘制，依赖所在图层 alpha 为 1；而交叉淡化
                        // 期间每张封面自己的图层 alpha 在 0..1 之间、还要强制离屏合成，
                        // 阴影会被一并抹掉——表现就是"切歌时阴影消失、淡完才回来"。
                        // 阴影属于卡片，全程恒定，与封面的淡入淡出无关。
                        val vinylMode = SettingsLibrary.NowplayingVinylCover
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    // 外壳单封面层接管期间跳过整棵大封面绘制（省掉 1000×1000 的 24dp BlurMaskFilter DropShadow + 图片绘制）。
                                    if (!suppressed()) drawContent()
                                }
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    // 在外壳单封面层接管期间隐藏本节点：读 State 发生在
                                    // layer 阶段，只失效图层、不触发重组，也不改布局占位。
                                    alpha = if (suppressed()) 0f else 1f
                                }
                                .then(modifier)
                                .coverArtworkEffect(
                                    state = coverState,
                                    shape = if (vinylMode) CircleShape else null,
                                    rimHighlight = !vinylMode
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            // 阴影层：独立于封面图层，只按封面尺寸画一次。
                            // 参数必须与 ShadowImageWithCache 的默认投影逐项一致
                            // （0.23f / Large / overlay），否则交接瞬间阴影会跳。
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .dropShadow(
                                        shape = if (vinylMode) {
                                            CircleShape
                                        } else {
                                            remember("Album_shadowShape") {
                                                YosRoundedCornerShape(8.dp)
                                            }
                                        },
                                        shadowAlpha = 0.23f,
                                        shadowType = ShadowType.Large,
                                        overlay = true
                                    )
                            )
                            // 新旧封面双图层交叉淡化：图层表与进度都来自外壳那份唯一时间轴，
                            // 与背景同起同止。alpha/缩放只在 graphicsLayer 块里读，零重组。
                            ArtworkCrossfadeLayers(
                                transition = LocalTrackArtworkTransition.current,
                                artwork = albumUrl,
                                // 卡片与黑胶模式允许极轻微的缩放辅助：旧 1.0→0.97、新 1.025→1.0。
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
                                        // 大封面要 ≈1137 物理像素，数据层统一的 400 档被放大 2.8 倍会发虚；
                                        // 只在这一处升到 1080（列表行仍用 400，流量不变）。
                                        hiresCover = true,
                                        shadowOverlay = true,
                                        // 投影已由外层容器画过（见上方注释），逐图层再画会被
                                        // 图层 alpha 抹淡，还会叠成两份。
                                        drawShadow = false
                                    )
                                }
                            }
                            if (vinylMode) {
                                VinylCenterDynamicCover(
                                    videoUri = yos.music.player.data.objects.DynamicCoverState.videoUri,
                                    isPlaying = isPlaying,
                                    active = dynamicCoverActive,
                                    suppressed = suppressed
                                )
                            } else {
                                yos.music.player.ui.widgets.basic.DynamicCoverVideoOverlay(
                                    videoUri = yos.music.player.data.objects.DynamicCoverState.videoUri,
                                    isPlaying = isPlaying,
                                    active = dynamicCoverActive,
                                    suppressed = suppressed,
                                    modifier = Modifier.clip(
                                        remember("Album_dycoverShape") {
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


private val QueueRowShape = RoundedCornerShape(12.dp)
private val QueueCircleShape = RoundedCornerShape(50)
private val QueuePlayingRowHighlightColor = Color.White.copy(alpha = 0.12f)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun PlayingList(
    shuffleModeEnabledLambda: () -> Boolean,
    shuffleModeOnChanged: (Boolean) -> Unit,
    repeatModeLambda: () -> Int,
    repeatModeOnChanged: (Int) -> Unit,
    thisMusicPlayingLambda: () -> YosMediaItem?,
    heightFraction: Float = 0.545f,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    Spacer(modifier = Modifier.height(12.dp))

    val musicList = remember("PlayingList_musicList") {
        playingMusicList
    }
    val roomSession = ListenTogetherObject.activeSession?.takeIf { !it.closed }
    val inRoom = roomSession != null
    @Suppress("UNUSED_VARIABLE")
    val roomTick = if (inRoom) ListenTogetherObject.sessionTick else 0L
    val roomPlaylist = roomSession?.playlist.orEmpty()

    // 队列编辑模式：多选删除 / 拖拽重排 / 排序（长按行也可进入编辑；一起听房间内禁用一切编辑）
    var editMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateSetOf<String>() }
    var editControlsHold by remember { mutableStateOf(false) }
    var animateEditEnter by remember { mutableStateOf(false) }
    LaunchedEffect(editMode) {
        if (editMode) {
            editControlsHold = true
            animateEditEnter = true
            delay(460)
            animateEditEnter = false
        } else {
            animateEditEnter = false
            if (editControlsHold) {
                delay(240)
                editControlsHold = false
            }
        }
    }
    val editControlsMounted = !inRoom && (editMode || editControlsHold)
    var showSortMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sortScrollNonce by remember { mutableIntStateOf(0) }
    val queueScope = rememberCoroutineScope()

    var dragGeometry by remember { mutableStateOf<QueueDragGeometryState?>(null) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragActive by remember { mutableStateOf(false) }
    var dragLatched by remember { mutableStateOf(false) }
    val itemHeightPx = remember { mutableIntStateOf(0) }
    val currentPlayingForQueue = thisMusicPlayingLambda() ?: musicPlaying.value
    val rawQueueItems = musicList.value ?: emptyList()
    val queueItems = remember(inRoom, roomPlaylist, rawQueueItems, currentPlayingForQueue) {
        if (inRoom && roomPlaylist.isNotEmpty()) {
            val curRoom = currentPlayingForQueue?.toRoomSong()
            roomPlaylist.map { song ->
                val playable = song.toPlayableYosMediaItem()
                if (currentPlayingForQueue != null && curRoom != null && curRoom.hash.isNotEmpty() && song.sameAs(curRoom)) {
                    currentPlayingForQueue.copy(
                        title = currentPlayingForQueue.title?.takeIf { it.isNotBlank() } ?: playable.title,
                        artists = currentPlayingForQueue.artists?.takeIf { it.isNotBlank() } ?: playable.artists,
                        thumb = currentPlayingForQueue.thumb ?: playable.thumb,
                    )
                } else {
                    playable
                }
            }
        } else {
            rawQueueItems
        }
    }
    val queueKeys = remember(queueItems) {
        val occurrences = mutableMapOf<String, Int>()
        queueItems.mapIndexed { _, music ->
            val base = music.mediaId?.let { "media:$it" }
                ?: "object:${System.identityHashCode(music)}"
            val occurrence = occurrences.merge(base, 1, Int::plus)!! - 1
            "$base#$occurrence"
        }
    }
    // 落手到列表真正重排之间保留冻结几何；重排那一帧 fromIndex 处的 key 已换人，
    // displayGeometry 在同一组合内失效，让位位移与 animateItem 位移动画同帧抵消，
    // 避免"先弹回旧位、再跳到新位"的两次跳变
    val displayGeometry = dragGeometry
        ?.takeIf { dragKey != null && queueKeys.getOrNull(it.fromIndex) == dragKey }

    fun clearDrag() {
        dragActive = false
        dragLatched = false
        dragGeometry = null
        dragKey = null
    }

    LaunchedEffect(inRoom, active) {
        if (inRoom || !active) {
            editMode = false
            clearDrag()
            selectedIds.clear()
            showSortMenu = false
            confirmDelete = false
        }
    }

    fun commitDrag(viewportStartPx: Int, viewportEndPx: Int) {
        val geometry = dragGeometry ?: run {
            clearDrag()
            return
        }
        // 停掉自动滚动，但保留几何进入"落定"阶段，等列表重排同帧交接
        dragActive = false
        // 落点按浮层实际显示位置计算，手指伸出可视区外的部分不计入目标行数
        val displacement = QueueDragMath.displayedDisplacementPx(
            draggedTopPx = geometry.draggedTopPx,
            untransformedTopPx = geometry.untransformedTopPx,
            itemHeightPx = itemHeightPx.intValue,
            viewportStartPx = viewportStartPx,
            viewportEndPx = viewportEndPx
        )
        val target = QueueDragMath.targetIndex(
            fromIndex = geometry.fromIndex,
            logicalOffsetPx = displacement,
            itemHeightPx = itemHeightPx.intValue,
            itemCount = musicList.value?.size ?: 0
        )
        if (target != null && target != geometry.fromIndex) {
            queueScope.launch { MediaController.moveQueueItem(geometry.fromIndex, target) }
        } else {
            clearDrag()
        }
    }

    fun toggleSelect(index: Int, music: YosMediaItem) {
        val id = music.mediaId ?: "index:$index"
        if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
    }

    YosWrapper {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .fillMaxHeight(heightFraction),
        ) {
            val hide = remember("PlayingList_hide", inRoom, queueItems) {
                derivedStateOf {
                    if (inRoom) queueItems.isEmpty()
                    else (musicList.value.isNullOrEmpty() || shuffleModeEnabledLambda())
                }
            }

            // 标题栏交叉淡化动画（修复问题1：标题切换闪现）；
            // snap 瞬换：任何 alpha 交叉淡化都对本页半透明内容产生亮度脉冲
            AnimatedContent(
                targetState = editMode,
                transitionSpec = {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                },
                label = "titleBarCrossfade"
            ) { isEditMode ->
                PlayerPageHeaderRow {
                    if (isEditMode) {
                        // 编辑模式顶栏：✕ / 已选 N / 全选 / 删除（对齐上游 player_playlist_view）
                        Text(
                            text = "✕",
                            fontSize = 19.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        editMode = false
                                        clearDrag()
                                        selectedIds.clear()
                                    }

                                .padding(6.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = stringResource(id = R.string.queue_selected_count, selectedIds.size),
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(id = R.string.queue_select_all),
                            fontSize = 15.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val all = musicList.value ?: emptyList()
                                    if (selectedIds.size >= all.size) selectedIds.clear()
                                    else {
                                        selectedIds.clear()
                                        all.forEachIndexed { i, m -> selectedIds.add(m.mediaId ?: "index:$i") }
                                    }
                                }
                                .padding(6.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = stringResource(id = R.string.queue_delete),
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { if (selectedIds.isNotEmpty()) confirmDelete = true }
                                .padding(6.dp)
                        )
                    } else {
                        PlayerPageHeaderText(
                            title = if (inRoom) "房间歌单" else stringResource(id = R.string.page_library_playlists),
                            subtitle = stringResource(
                                id = R.string.page_library_playlists_music_total,
                                queueItems.size
                            )
                        )

                        if (!inRoom) Row(
                            modifier = Modifier
                                .overlayEffect()
                                .alpha(0.6f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 排序（破坏性重排，语义对齐上游 sortPlaylist）
                            // 走 1.6.5 玻璃弹窗引擎：与音质/「更多」菜单同材质同动画
                            val sortTrigger = rememberDropdownTriggerState(showSortMenu)
                            // 跟手滑选：图标与面板共享同一份状态（长按展开后不停手滑选）
                            val sortDragSelect = remember { DropdownPanelDragSelectState() }
                            val sortTriggerGesture = rememberDropdownTriggerGestureState(sortDragSelect)
                            val openSortMenu: () -> Unit = { showSortMenu = true }
                            Box(modifier = Modifier.dropdownTriggerMeasure(sortTrigger)) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_sort),
                                    contentDescription = stringResource(id = R.string.queue_sort),
                                    // 点按与长按由同一个手势仲裁；不再叠 clickable
                                    //（它会无条件消费 down，且长按抬手会二次触发点击）
                                    modifier = Modifier
                                        .size(26.dp)
                                        .dropdownTriggerAlpha(sortTrigger)
                                        .dropdownTriggerGesture(
                                            state = sortTriggerGesture,
                                            expanded = { showSortMenu },
                                            onTap = openSortMenu,
                                            onExpand = openSortMenu,
                                        )
                                        .semantics {
                                            role = Role.Button
                                            onSemanticsClick {
                                                openSortMenu()
                                                true
                                            }
                                        }
                                        .padding(3.dp)
                                )
                                LiquidOverlayDropdownPopup(
                                    show = showSortMenu,
                                    onDismissRequest = { showSortMenu = false },
                                    onDismissFinished = sortTrigger::onDismissFinished,
                                    glasmioBackdrop = LocalTitlePageGlasmioBackdrop.current,
                                    collapseSize = sortTrigger.size,
                                    dragSelectState = sortDragSelect,
                                    sourcePortal = sortTrigger.portal,
                                ) {
                                    val sortOptions = listOf(
                                        R.string.queue_sort_title_asc to { descending: Boolean ->
                                            queueScope.launch {
                                                MediaController.sortQueue(compareBy { it.title ?: "" }, descending = descending)
                                                sortScrollNonce++
                                            }
                                        },
                                        R.string.queue_sort_title_desc to { descending: Boolean ->
                                            queueScope.launch {
                                                MediaController.sortQueue(compareBy { it.title ?: "" }, descending = descending)
                                                sortScrollNonce++
                                            }
                                        },
                                        R.string.queue_sort_duration_asc to { descending: Boolean ->
                                            queueScope.launch {
                                                MediaController.sortQueue(compareBy { it.duration ?: 0L }, descending = descending)
                                                sortScrollNonce++
                                            }
                                        },
                                        R.string.queue_sort_duration_desc to { descending: Boolean ->
                                            queueScope.launch {
                                                MediaController.sortQueue(compareBy { it.duration ?: 0L }, descending = descending)
                                                sortScrollNonce++
                                            }
                                        },
                                    )
                                    sortOptions.forEachIndexed { index, (labelRes, action) ->
                                        LiquidDropdownRow(
                                            text = stringResource(id = labelRes),
                                            selected = false,
                                            showSelectedIcon = false,
                                            isFirst = index == 0,
                                            isLast = index == sortOptions.lastIndex,
                                            onClick = {
                                                showSortMenu = false
                                                action(index == 1 || index == 3)
                                            }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = stringResource(id = R.string.queue_edit),
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .padding(start = 2.dp, end = 8.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        animateEditEnter = true
                                        editControlsHold = true
                                        editMode = true
                                        selectedIds.clear()
                                    }
                                    .padding(6.dp)
                            )

                            ShuffleToggleButton(
                                shuffleModeEnabledLambda = shuffleModeEnabledLambda,
                                onShuffleChanged = shuffleModeOnChanged,
                                useOverlayEffect = false,
                            )
                            RepeatToggleButton(
                                repeatModeLambda = repeatModeLambda,
                                onRepeatChanged = repeatModeOnChanged,
                                startPadding = 10.dp,
                                useOverlayEffect = false,
                            )
                        }
                    }
                }
            }


            if (hide.value) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_uitabbar_library),
                        contentDescription = null,
                        modifier = Modifier
                            .overlayEffect()
                            .size(70.dp)
                            .alpha(0.6f)
                    )
                    Text(
                        text = stringResource(id = R.string.playlist_unavailable_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(top = 18.dp, bottom = 12.dp)
                    )
                    YosWrapper {
                        val msg = remember("PlayingList_msg") {
                            derivedStateOf {
                                if (musicList.value.isNullOrEmpty()) {
                                    R.string.playlist_unavailable_desc
                                } else {
                                    R.string.playlist_shuffle_desc
                                }
                            }
                        }
                        Text(
                            text = stringResource(id = msg.value),
                            fontSize = 16.sp,
                            color = Color.White,
                            modifier = Modifier
                                .overlayEffect()
                                .alpha(0.4f)
                        )
                    }
                }
            } else {
                val currentPlaying = thisMusicPlayingLambda() ?: musicPlaying.value
                val musicIndex = remember(queueItems, currentPlaying) {
                    // 当前歌不能直接 indexOf(equals)：冷启动恢复/媒体条目重建路径给出的
                    // musicPlaying 是重建实例（如 PlayStatus 存的 duration=0），与队列里
                    // 同一首的完整条目全字段不等，equals 必失配（酷狗在线歌单实测命中的
                    // 就是这条）——当前歌以 mediaId 为稳定身份优先按 mediaId 找。
                    if (queueItems.isEmpty() || currentPlaying == null) -1
                    else if (currentPlaying.mediaId != null) {
                        val idx = queueItems.indexOfFirst { it.mediaId == currentPlaying.mediaId }
                        if (idx >= 0) idx else queueItems.indexOf(currentPlaying)
                    } else {
                        queueItems.indexOf(currentPlaying)
                    }
                }
                val scope = rememberCoroutineScope()
                val state = rememberLazyListState(
                    initialFirstVisibleItemIndex = musicIndex.coerceAtLeast(0),
                    initialFirstVisibleItemScrollOffset = 0
                )
                // 每次打开列表都直接定位（把当前歌的上一项滚到视口顶部，当前歌落在第二行）；
                // 列表保持打开期间切换歌曲或对队列排序后，平滑滚动跟随当前曲，确保时刻看到当前歌曲。
                // 不在编辑/拖拽中触发，且仅删除其他歌曲时保持当前滚动位置不跳动。
                var hasPositionedInitial by remember { mutableStateOf(false) }
                var lastScrolledTrackKey by remember { mutableStateOf<Any?>(null) }
                var lastHandledSortNonce by remember { mutableIntStateOf(0) }
                val currentTrackKey = currentPlaying?.mediaId ?: currentPlaying?.uri?.toString() ?: currentPlaying
                LaunchedEffect(musicIndex, currentTrackKey, sortScrollNonce, editMode, active) {
                    if (musicIndex < 0) return@LaunchedEffect
                    if (!hasPositionedInitial) {
                        hasPositionedInitial = true
                        lastScrolledTrackKey = currentTrackKey
                        lastHandledSortNonce = sortScrollNonce
                        state.scrollToItem(index = musicIndex)
                        return@LaunchedEffect
                    }
                    val trackChanged = currentTrackKey != null && currentTrackKey != lastScrolledTrackKey
                    val sortTriggered = sortScrollNonce != lastHandledSortNonce
                    if ((trackChanged || sortTriggered) && !editMode && !dragActive && !dragLatched) {
                        lastScrolledTrackKey = currentTrackKey
                        lastHandledSortNonce = sortScrollNonce
                        if (active) {
                            state.animateScrollToItem(index = musicIndex)
                        } else {
                            // 后台切歌时静默对齐，下次切进播放列表时直接落在当前歌曲位置
                            state.scrollToItem(index = musicIndex)
                        }
                    }
                }
                val density = LocalDensity.current

                LaunchedEffect(queueKeys) {
                    if (dragActive && dragKey != null) {
                        val sourceIndex = queueKeys.indexOf(dragKey)
                        val geometry = dragGeometry
                        if (sourceIndex < 0 || geometry == null || sourceIndex != geometry.fromIndex) {
                            clearDrag()
                        }
                    }
                }

                // 落定阶段兜底：移动失败或列表迟迟未更新时，避免浮层和隐藏状态永久残留
                LaunchedEffect(dragActive) {
                    if (!dragActive && dragLatched) {
                        delay(800)
                        if (!dragActive) clearDrag()
                    }
                }

                LaunchedEffect(dragActive, itemHeightPx.intValue) {
                    if (dragActive && itemHeightPx.intValue > 0) {
                        val edgeThresholdPx = with(density) { 80.dp.toPx() }
                        val maxSpeedPxPerSecond = with(density) { 480.dp.toPx() }
                        var lastFrameNanos = 0L
                        while (dragActive) {
                            val geometry = dragGeometry ?: break
                            val layoutInfo = state.layoutInfo
                            val draggedCenter = geometry.draggedTopPx + itemHeightPx.intValue / 2f
                            val now = withFrameNanos { it }
                            val elapsedSeconds = if (lastFrameNanos == 0L) 0f
                            else ((now - lastFrameNanos).coerceIn(0L, 100_000_000L) / 1_000_000_000f)
                            lastFrameNanos = now
                            val delta = QueueDragMath.edgeScrollDelta(
                                draggedCenterPx = draggedCenter,
                                viewportStartPx = layoutInfo.viewportStartOffset.toFloat(),
                                viewportEndPx = layoutInfo.viewportEndOffset.toFloat(),
                                edgeThresholdPx = edgeThresholdPx,
                                maxDeltaPx = maxSpeedPxPerSecond * elapsedSeconds,
                                canScrollBackward = state.canScrollBackward,
                                canScrollForward = state.canScrollForward
                            )
                            if (delta != 0f) {
                                var consumed = 0f
                                state.scroll { consumed = scrollBy(delta) }
                                if (consumed != 0f && dragActive) {
                                    dragGeometry = dragGeometry?.afterScroll(consumed)
                                }
                            }
                        }
                    }
                }

                YosWrapper {
                    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                        var listWidthPx by remember { mutableIntStateOf(0) }
                        val dragLayoutTargetState = remember(queueKeys, musicList, itemHeightPx) {
                            derivedStateOf {
                                val g = if (dragLatched) {
                                    dragGeometry?.takeIf { dragKey != null && queueKeys.getOrNull(it.fromIndex) == dragKey }
                                } else {
                                    null
                                }
                                if (g == null || itemHeightPx.intValue <= 0) {
                                    null
                                } else {
                                    val info = state.layoutInfo
                                    val disp = QueueDragMath.displayedDisplacementPx(
                                        draggedTopPx = g.draggedTopPx,
                                        untransformedTopPx = g.untransformedTopPx,
                                        itemHeightPx = itemHeightPx.intValue,
                                        viewportStartPx = info.viewportStartOffset,
                                        viewportEndPx = info.viewportEndOffset
                                    )
                                    val target = QueueDragMath.targetIndex(
                                        fromIndex = g.fromIndex,
                                        logicalOffsetPx = disp,
                                        itemHeightPx = itemHeightPx.intValue,
                                        itemCount = musicList.value?.size ?: 0
                                    )
                                    Triple(g.fromIndex, disp, target)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { listWidthPx = it.width }
                                // queueKeys 必须作为 key：否则闭包固化的还是上一次顺序的映射，
                                // 重排一次后 dragKey 与当前队列对不上，拖拽全程无视觉反馈
                                .pointerInput(inRoom, editMode, queueKeys) {
                                    if (inRoom) return@pointerInput
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (!editMode || listWidthPx <= 0) return@awaitEachGesture

                                        val handleStart = listWidthPx - with(density) { 64.dp.toPx() }
                                        if (down.position.x < handleStart) return@awaitEachGesture

                                        val viewportTop = state.layoutInfo.viewportStartOffset
                                        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                            info.index > 0 &&
                                                down.position.y >= info.offset - viewportTop &&
                                                down.position.y < info.offset - viewportTop + info.size
                                        } ?: return@awaitEachGesture
                                        val liveIndex = item.index - 1
                                        if (liveIndex !in (musicList.value ?: emptyList()).indices) {
                                            return@awaitEachGesture
                                        }

                                        val longPress = awaitLongPressOrCancellation(down.id)
                                        if (longPress == null) return@awaitEachGesture

                                        dragGeometry = QueueDragGeometryState(
                                            fromIndex = liveIndex,
                                            originTopPx = item.offset.toFloat()
                                        )
                                        dragKey = queueKeys[liveIndex]
                                        val completed = drag(longPress.id) { change ->
                                            val geometry = dragGeometry?.afterFingerMove(
                                                change.position.y - change.previousPosition.y
                                            )
                                            dragGeometry = geometry
                                            if (!dragActive && geometry != null &&
                                                QueueDragMath.hasCrossedTouchSlop(
                                                    geometry.fingerOffsetPx,
                                                    viewConfiguration.touchSlop
                                                )
                                            ) {
                                                dragActive = true
                                                dragLatched = true
                                            }
                                            change.consume()
                                        }
                                        try {
                                            if (completed && dragActive) {
                                                commitDrag(
                                                    state.layoutInfo.viewportStartOffset,
                                                    state.layoutInfo.viewportEndOffset
                                                )
                                            } else clearDrag()
                                        } finally {
                                            dragActive = false
                                        }
                                    }
                                }
                        ) {
                            LazyColumn(
                                state = state,
                                modifier = Modifier
                                    .fillMaxSize()
                                    // 分区渐隐：中间 86.7% 清晰区直绘主帧缓冲（零离屏 FBO），
                                    // 仅上下各 1/15（约 6.7%）渐隐带建局部 saveLayer + DstIn 渐变，
                                    // 像素输出与原全视口 Offscreen + 16 段渐变逐像素等价，离屏填充量减少 ~87%。
                                    .drawWithCache {
                                        val fadeH = (size.height / 15f).roundToInt().toFloat()
                                        val bottomStartY = size.height - fadeH
                                        val layerPaint = androidx.compose.ui.graphics.Paint()
                                        val topRect = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, fadeH)
                                        val bottomRect = androidx.compose.ui.geometry.Rect(0f, bottomStartY, size.width, size.height)
                                        val topBrush = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color.Black),
                                            startY = 0f,
                                            endY = fadeH,
                                        )
                                        val bottomBrush = Brush.verticalGradient(
                                            colors = listOf(Color.Black, Color.Transparent),
                                            startY = bottomStartY,
                                            endY = size.height,
                                        )
                                        val bandSize = Size(size.width, fadeH)
                                        val bottomTopLeft = Offset(0f, bottomStartY)

                                        onDrawWithContent {
                                            if (fadeH <= 0.5f || size.height <= fadeH * 2f) {
                                                drawContent()
                                                return@onDrawWithContent
                                            }
                                            clipRect(0f, fadeH, size.width, bottomStartY) {
                                                this@onDrawWithContent.drawContent()
                                            }
                                            val canvas = drawContext.canvas
                                            canvas.saveLayer(topRect, layerPaint)
                                            clipRect(0f, 0f, size.width, fadeH) {
                                                this@onDrawWithContent.drawContent()
                                            }
                                            drawRect(
                                                brush = topBrush,
                                                topLeft = Offset.Zero,
                                                size = bandSize,
                                                blendMode = BlendMode.DstIn,
                                            )
                                            canvas.restore()

                                            canvas.saveLayer(bottomRect, layerPaint)
                                            clipRect(0f, bottomStartY, size.width, size.height) {
                                                this@onDrawWithContent.drawContent()
                                            }
                                            drawRect(
                                                brush = bottomBrush,
                                                topLeft = bottomTopLeft,
                                                size = bandSize,
                                                blendMode = BlendMode.DstIn,
                                            )
                                            canvas.restore()
                                        }
                                    }/*, contentPadding = PaddingValues(vertical = 12.dp)*/
                            ) {
                            item("blank_before", contentType = "queue_spacer") {
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                            itemsIndexed(
                                queueItems,
                                key = { index, _ -> queueKeys.getOrNull(index) ?: "index:$index" },
                                contentType = { _, _ -> "queue_item" }
                            ) { index, music ->
                                val dragInfo = dragLayoutTargetState.value
                                val currentDragIndex = dragInfo?.first
                                val targetDisplacement = if (dragInfo != null && itemHeightPx.intValue > 0) {
                                    val (fromIdx, displayedDisplacement, currentTarget) = dragInfo
                                    when {
                                        index == fromIdx -> displayedDisplacement
                                        currentTarget != null &&
                                            ((currentTarget > fromIdx && index > fromIdx && index <= currentTarget) ||
                                                (currentTarget < fromIdx && index >= currentTarget && index < fromIdx)) ->
                                            if (currentTarget > fromIdx) -itemHeightPx.intValue.toFloat()
                                            else itemHeightPx.intValue.toFloat()
                                        else -> 0f
                                    }
                                } else {
                                    0f
                                }

                                val swipeContext = LocalContext.current
                                val swipeToast = LocalMochiToast.current
                                SongSwipeActionsRow(
                                    enableSwipeRight = false,
                                    enableSwipeLeft = !inRoom && !editMode && !dragLatched,
                                    onRemove = {
                                        val removedIndex = index
                                        val removedSong = music
                                        val songTitle = music.title ?: defaultTitle
                                        queueScope.launch { MediaController.removeQueueItems(listOf(removedIndex)) }
                                        swipeToast?.show(
                                            title = swipeContext.getString(R.string.swipe_toast_removed_queue),
                                            subtitle = songTitle,
                                            icon = { _ ->
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_song_menu_trash),
                                                    contentDescription = null,
                                                    tint = Color(0xFFFF453A),
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            },
                                            durationMillis = 3600L,
                                            actionLabel = swipeContext.getString(R.string.swipe_action_undo),
                                            onAction = {
                                                queueScope.launch {
                                                    MediaController.insertQueueItem(removedIndex, removedSong)
                                                }
                                                swipeToast.show(
                                                    title = swipeContext.getString(R.string.swipe_toast_restored),
                                                    subtitle = songTitle,
                                                )
                                            },
                                        )
                                    },
                                    // 仅在编辑态（拖拽落定 / 批量删除）挂载 animateItem：
                                    // 常规态切歌自动滚动若同时挂载 placementSpec，Compose 在快速滚动+重组时
                                    // 会给已可见行叠上一帧错位偏移，导致首行空出、末两行短暂重叠。
                                    modifier = if (editControlsMounted) {
                                        Modifier.animateItem(
                                            fadeInSpec = tween(durationMillis = 120),
                                            placementSpec = tween(durationMillis = 120)
                                        )
                                    } else {
                                        Modifier
                                    },
                                ) {
                                    SmallMusicListItem(
                                        music = music,
                                        index = index,
                                        totalCount = queueItems.size,
                                        editMode = editMode && !inRoom,
                                        editControlsMounted = editControlsMounted,
                                        animateEditEnter = animateEditEnter,
                                        isPlaying = index == musicIndex && index != currentDragIndex,
                                        showPlayingWaveform = inRoom,
                                        isSelected = { (music.mediaId ?: "index:$index") in selectedIds },
                                        dragging = index == currentDragIndex,
                                        hideWhenDragging = true,
                                        displacementPx = targetDisplacement,
                                        density = density,
                                        onRowMeasured = { if (itemHeightPx.intValue == 0) itemHeightPx.intValue = it },
                                        itemClick = {
                                            if (inRoom) {
                                                if (roomSession != null && roomSession.isOwner) {
                                                    roomPlaylist.getOrNull(index)?.let { roomSession.ownerSwitchSong(it) }
                                                }
                                            } else if (editMode) {
                                                toggleSelect(index, music)
                                            } else {
                                                scope.launch(Dispatchers.IO) {
                                                    MediaController.prepare(
                                                        music,
                                                        musicList.value ?: emptyList()
                                                    )
                                                }
                                            }
                                        },
                                        onLongClick = {
                                            if (inRoom) return@SmallMusicListItem
                                            if (!editMode) {
                                                animateEditEnter = true
                                                editControlsHold = true
                                                editMode = true
                                                selectedIds.clear()
                                            }
                                            toggleSelect(index, music)
                                        }
                                    )
                                }
                            }
                            item("blank_after", contentType = "queue_spacer") {
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }

                        val floatingDrag = displayGeometry?.takeIf { dragLatched }
                        val floatingIndex = floatingDrag?.fromIndex
                        val floatingMusic = floatingIndex?.let { queueItems.getOrNull(it) }
                        if (floatingDrag != null && floatingMusic != null && itemHeightPx.intValue > 0) {
                            SmallMusicListItem(
                                music = floatingMusic,
                                index = floatingIndex,
                                totalCount = queueItems.size,
                                editMode = editMode,
                                editControlsMounted = editControlsMounted,
                                animateEditEnter = animateEditEnter,
                                isSelected = { (floatingMusic.mediaId ?: "index:$floatingIndex") in selectedIds },
                                dragging = true,
                                hideWhenDragging = false,
                                displacementPx = 0f,
                                density = density,
                                onRowMeasured = {},
                                itemClick = {},
                                onLongClick = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset {
                                        val info = state.layoutInfo
                                        val top = QueueDragMath.clampDraggedTop(
                                            floatingDrag.draggedTopPx,
                                            itemHeightPx.intValue,
                                            info.viewportStartOffset,
                                            info.viewportEndOffset
                                        )
                                        IntOffset(0, top.roundToInt())
                                    }
                                    .zIndex(10f)
                            )
                        }
                    }
                }
            }

            // 多选删除二次确认
            if (confirmDelete) {
                OptionDialog(
                    icon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_trash),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(52.dp)
                        )
                    },
                    title = stringResource(id = R.string.queue_delete_confirm, selectedIds.size),
                    content = null,
                    positiveContent = stringResource(id = R.string.queue_delete),
                    destructive = true,
                    negativeContent = stringResource(id = R.string.common_cancel),
                    onPositive = {
                        confirmDelete = false
                        val list = musicList.value ?: emptyList()
                        val indices = list.indices.filter { i ->
                            (list[i].mediaId ?: "index:$i") in selectedIds
                        }
                        selectedIds.clear()
                        editMode = false
                        queueScope.launch { MediaController.removeQueueItems(indices) }
                    },
                    onNegative = { confirmDelete = false },
                    onDismissRequest = { confirmDelete = false }
                )
            }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)

@Composable
private fun SmallMusicListItem(
    music: YosMediaItem,
    index: Int,
    totalCount: Int,
    editMode: Boolean = false,
    editControlsMounted: Boolean = editMode,
    animateEditEnter: Boolean = false,
    isPlaying: Boolean = false,
    showPlayingWaveform: Boolean = false,
    isSelected: () -> Boolean = { false },
    dragging: Boolean = false,
    hideWhenDragging: Boolean = false,
    displacementPx: Float = 0f,
    density: androidx.compose.ui.unit.Density = LocalDensity.current,
    onRowMeasured: (Int) -> Unit = {},
    itemClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val floating = dragging && !hideWhenDragging
    val primaryColor = MaterialTheme.colorScheme.primary
    val selectionBgColor = primaryColor.copy(alpha = 0.16f)

    // 仅在编辑态或拖拽偏移期间激活让位/缩放动画，常规滚动零动画节点分配。
    val dragAnimationActive = editControlsMounted || dragging || displacementPx != 0f
    val displacementState = if (dragAnimationActive) {
        animateFloatAsState(
            targetValue = displacementPx,
            animationSpec = if (dragging) snap() else tween(durationMillis = 120),
            label = "itemDisplacement_$index"
        )
    } else null
    val dragScaleState = if (editControlsMounted || dragging) {
        animateFloatAsState(
            targetValue = if (dragging) 1.015f else 1f,
            animationSpec = tween(durationMillis = 100),
            label = "dragScale"
        )
    } else null

    // 修复问题2：逐行延迟出现，上限240ms
    val itemDelay = minOf(index * 20, 240)

    Row(
        modifier = modifier
            .height(64.dp)
            .fillMaxWidth()
            .onSizeChanged { onRowMeasured(it.height) }
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                alpha = if (dragging && hideWhenDragging) 0f else 1f
                translationY = displacementState?.value ?: displacementPx
                val scale = dragScaleState?.value ?: 1f
                scaleX = scale
                scaleY = scale
                shape = QueueRowShape
                clip = false
            }
            .drawBehind {
                if (isSelected()) {
                    val radiusPx = 12.dp.toPx()
                    drawRoundRect(
                        color = selectionBgColor,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                } else if (isPlaying) {
                    drawRect(color = QueuePlayingRowHighlightColor)
                }
            }
            .combinedClickable(
                onClick = itemClick,
                onLongClick = if (editMode) null else onLongClick
            )
            .padding(horizontal = BottomPlayingBarHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧选择区：仅在编辑态或退出过渡期间挂载，常规滚动零动画节点分配
        if (editControlsMounted) {
            val checkboxVisibility = remember {
                androidx.compose.animation.core.MutableTransitionState(if (animateEditEnter) false else editMode)
            }.apply { targetState = editMode }
            AnimatedVisibility(
                visibleState = checkboxVisibility,
                enter = fadeIn(tween(200, delayMillis = itemDelay)) +
                        expandHorizontally(tween(220, delayMillis = itemDelay, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180)) +
                        shrinkHorizontally(tween(200, easing = FastOutSlowInEasing))
            ) {
                Row {
                    // 选择圆点从封面位置出现（修复问题3：从封面右侧24dp处开始）
                    val checkboxOffsetX by animateFloatAsState(
                        targetValue = if (editMode) 0f else 24f,
                        animationSpec = tween(durationMillis = 220, delayMillis = itemDelay, easing = FastOutSlowInEasing),
                        label = "checkboxOffset_$index"
                    )
                    val checkboxScale by animateFloatAsState(
                        targetValue = if (editMode) 1f else 0.86f,
                        animationSpec = tween(durationMillis = 220, delayMillis = itemDelay, easing = FastOutSlowInEasing),
                        label = "checkboxScale_$index"
                    )
                    val checkboxBlurPx by transition.animateFloat(
                        transitionSpec = { tween(220, delayMillis = if (targetState == EnterExitState.Visible) itemDelay else 0) },
                        label = "checkboxBlur"
                    ) { state ->
                        if (state == EnterExitState.Visible) 0f else with(density) { 6.dp.toPx() }
                    }
                    val checkboxBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkboxBlurPx > 0.01f) {
                        AndroidRenderEffect.createBlurEffect(checkboxBlurPx, checkboxBlurPx, android.graphics.Shader.TileMode.DECAL)
                            .asComposeRenderEffect()
                    } else null

                    val rowSelected = isSelected()
                    Box(
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                translationX = checkboxOffsetX
                                scaleX = checkboxScale
                                scaleY = checkboxScale
                                if (checkboxBlur != null) {
                                    renderEffect = checkboxBlur
                                }
                            }
                            .clip(QueueCircleShape)
                            .background(
                                color = if (rowSelected) primaryColor else Color.Transparent,
                                shape = QueueCircleShape
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (rowSelected) primaryColor
                                else Color.White.copy(alpha = 0.4f),
                                shape = QueueCircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (rowSelected) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_checkmark),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                }
            }
        }

        // 封面 + 歌曲信息：整体向右让位（修复问题6：文本省略）
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShadowImageWithCache(
                dataLambda = { music.thumb },
                contentDescription = null,
                modifier = Modifier
                    .size(48.dp)
                    .then(if (dragging && floating) Modifier.shadow(4.dp, RoundedCornerShape(4.dp)) else Modifier),
                cornerRadius = 4.dp,
                shadowAlpha = 0f,
                imageQuality = ImageQuality.LOW
            )

            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 8.dp)
            ) {
                Text(
                    text = music.title ?: defaultTitle,
                    modifier = Modifier.padding(bottom = 1.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 16.sp,
                    lineHeight = 16.sp,
                    style = if (dragging && floating) TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 3f)) else LocalTextStyle.current,
                )

                Text(
                    text = music.artistsName ?: defaultArtistsName,
                    modifier = Modifier.alpha(0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 11.5.sp,
                    lineHeight = 11.5.sp,
                    style = if (dragging && floating) TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 2f)) else LocalTextStyle.current,
                )
            }
        }

        // 右侧声纹动画（一起听当前正在播放的歌曲）
        if (showPlayingWaveform && isPlaying && !editControlsMounted) {
            AnimatedWaveformBars(
                color = Color.White.copy(alpha = 0.88f),
                active = true,
                modifier = Modifier.padding(end = 6.dp),
            )
        }

        // 右侧拖拽区：仅在编辑态或退出过渡期间挂载
        if (editControlsMounted) {
            val handleVisibility = remember {
                androidx.compose.animation.core.MutableTransitionState(if (animateEditEnter) false else editMode)
            }.apply { targetState = editMode }
            AnimatedVisibility(
                visibleState = handleVisibility,
                enter = fadeIn(tween(200, delayMillis = 80)) +
                        expandHorizontally(tween(220, delayMillis = 80, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180)) +
                        shrinkHorizontally(tween(200, easing = FastOutSlowInEasing))
            ) {
                // 修复问题10：把手从屏幕右侧32dp外进入
                val handleOffsetX by animateFloatAsState(
                    targetValue = if (editMode) 0f else 32f,
                    animationSpec = tween(durationMillis = 220, delayMillis = 80, easing = FastOutSlowInEasing),
                    label = "handleOffset_$index"
                )
                val handleBlurPx = if (editMode) 0f else with(density) { 5.dp.toPx() }
                val handleBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && handleBlurPx > 0f) {
                    AndroidRenderEffect.createBlurEffect(handleBlurPx, handleBlurPx, android.graphics.Shader.TileMode.DECAL)
                        .asComposeRenderEffect()
                } else null

                Text(
                    text = "≡",
                    fontSize = 26.sp,
                    lineHeight = 26.sp,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = handleOffsetX
                            if (handleBlur != null) {
                                renderEffect = handleBlur
                            }
                        }
                        .alpha(0.45f)
                        .padding(4.dp)
                )
            }
        }
    }
}

@Composable
internal fun Lyric(
    lyricState: YosLyricScrollState,
    lrcEntries: () -> List<LyricEntry>,
    weightLambda: () -> Boolean,
    translationLambda: () -> Boolean,
    mainViewModel: MainViewModel,
    mediaViewModel: MediaViewModel,
    onBackClick: () -> Unit,
    onScrollDown: () -> Unit = onBackClick,
    topSpacerHeight: Dp = 110.dp,
    topSpacerWithStatusBar: Boolean = true,
    // 应用侧左右留白（默认 16dp：竖屏与封面两侧齐平）。平板横屏歌词栏贴着屏幕右缘，
    // 没有需要对齐的对象，调用方收紧右侧留白即可把宽度让给歌词行。
    startInset: Dp = 16.dp,
    endInset: Dp = 16.dp,
    modifier: Modifier = Modifier,
    // 歌词内容的入出场滑动机（调用方传 animateEnterExit）。挂在 mask/clip **之内**：
    // 渐隐渐显与裁剪固定在静止后的可视区域坐标上，滑动全程歌词只出现在该区域内。
    viewModifier: Modifier = Modifier,
    lastLineObstructionFraction: Float = 0f,
    activeAnchorFraction: Float = LYRIC_ACTIVE_ANCHOR_FRACTION,
    customBottomFadeEndFraction: Float? = null,
    controlOcclusion: PlayerControlOcclusion? = null,
    controlVisibility: () -> Float = { 0f },
    active: Boolean = true,
    isPlaying: () -> Boolean = { true },
    contentSlideFraction: () -> Float = { 0f },
) = YosWrapper {

    val context = LocalContext.current
    val placeholderGeometry = remember { PlayerLyricsPlaceholderGeometry() }


    Column(
        modifier
            .fillMaxSize()
            .then(
                if (controlOcclusion != null) {
                    Modifier.onGloballyPositioned { placeholderGeometry.page = it.boundsInRoot() }
                } else {
                    Modifier
                }
            )
    ) {
        YosWrapper {
            Spacer(
                modifier = if (topSpacerWithStatusBar) {
                    Modifier.statusBarsHeight(topSpacerHeight)
                } else {
                    Modifier.height(topSpacerHeight)
                }
            )

            // 经典竖屏模式改由外层 playerLyricsControlMask 与控件同频平滑羽化（零 1 帧硬切）；
            // 底部信息栏模式（customBottomFadeEndFraction != null）保留原有几何 clipRect。
            val lyricViewModifier = Modifier
                .then(
                    if (controlOcclusion != null) {
                        Modifier.onGloballyPositioned { placeholderGeometry.viewport = it.boundsInRoot() }
                    } else if (customBottomFadeEndFraction != null) {
                        Modifier.drawWithContent {
                            val clipBottom = if (!weightLambda()) {
                                size.height
                            } else {
                                size.height * customBottomFadeEndFraction.coerceIn(0.35f, 0.90f)
                            }
                            clipRect(0f, 0f, size.width, clipBottom) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .clipToBounds()
                .then(viewModifier)

            val noLrcText = stringResource(id = R.string.tip_no_lyrics)
            val lyricUiConfig = remember(noLrcText) {
                YosUIConfig(noLrcText = noLrcText)
            }
            val lyricMediaEvent = remember {
                object : YosMediaEvent {
                    override fun onSeek(position: Int) {
                        val session = ListenTogetherObject.activeSession
                        if (session != null && !session.closed && !session.isOwner) {
                            return
                        }
                        YosDiagnostics.log("SEEK_SRC", "fn" to "lyric_line", "to" to position)
                        mediaControl?.seekTo(position.toLong())
                    }
                }
            }
            YosLyricViewLib(
                //mediaViewModel = mediaViewModel,
                lyricState = lyricState,
                lrcEntriesLambda = lrcEntries,
                liveTimeLambda = {
                    // 拖动进度条时用拖动位置驱动歌词（扫色 + 跟随滚动）；
                    // 一起听听众个人暂停或恢复对齐窗内，继续沿房间实时时钟推进。
                    val scrub = MainViewModelObject.scrubPositionMs.value
                    if (scrub != null) {
                        scrub
                    } else {
                        val rawPos = mediaControl?.currentPosition ?: 0L
                        val dur = mediaControl?.duration?.takeIf { it > 0L }
                            ?: musicPlaying.value?.duration?.takeIf { it > 0L }
                            ?: Long.MAX_VALUE
                        val roomPos = ListenTogetherObject.activeSession?.liveGuestRoomPositionMs(
                            nowMs = System.currentTimeMillis(),
                            maxDurationMs = dur,
                            currentLocalPositionMs = rawPos,
                        )
                        (roomPos ?: rawPos).toInt()
                    }
                },
                mediaEvent = lyricMediaEvent,
                translationLambda = translationLambda,
                blurLambda = {
                    SettingsLibrary.LyricBlurEffect
                },
                uiConfig = lyricUiConfig,
                weightLambda = weightLambda,
                modifier = lyricViewModifier,
                onBackClick = onBackClick,
                onScrollDown = onScrollDown,
                startInset = startInset,
                endInset = endInset,
                lastLineObstructionFraction = lastLineObstructionFraction,
                activeAnchorFraction = activeAnchorFraction,
                customBottomFadeEndFraction = customBottomFadeEndFraction,
                useOcclusionMask = controlOcclusion != null,
                placeholderModifier = if (controlOcclusion == null) {
                    Modifier
                } else {
                    Modifier.graphicsLayer {
                        translationY = placeholderGeometry.offsetY(controlOcclusion, controlVisibility())
                    }
                },
                active = active,
                isPlaying = {
                    val readyAndPlaying =
                        isPlaying() && MediaViewModelObject.playbackState.intValue == Player.STATE_READY
                    readyAndPlaying || (ListenTogetherObject.activeSession?.isGuestRoomClockRunning() == true)
                },
                playbackSpeed = {
                    if (ListenTogetherObject.activeSession?.isGuestRoomClockRunning() == true) {
                        1f
                    } else {
                        SettingsLibrary.PlaybackSpeed.toFloat()
                    }
                },
                contentSlideFraction = contentSlideFraction,
            )
        }
    }
}

@Composable
internal fun ActionButtonsRow(
    musicPlayingLambda: () -> YosMediaItem?,
    // 外部可传共享元素 modifier：页面切换时按钮行随封面/文字一起 morph
    modifier: Modifier = Modifier,
    // 隐藏中的 PlayingBar 必须关闭命中交互，防止位于底部的隐藏栏截走封面页按钮点击。
    interactive: Boolean = true,
    onOpenArtist: (String) -> Unit = {},
    // 更多菜单「前往该歌曲专辑」：目标曲由外壳回调自己从 MediaController 读，故无参。
    onOpenAlbum: () -> Unit = {},
) {
    var moreMenuOpen by remember { mutableStateOf(false) }
    // 「更多」按钮本体的窗口系边界，供玻璃弹层定位与展开方向判定。
    // 必须是按钮本体（28dp）而不是整行：弹层按锚点右缘内收 27dp 对齐、缩放原点取
    // 最近锚点角，锚点给整行会把菜单甩到行尾（音质胶囊同一个教训）
    var moreAnchorBounds by remember { mutableStateOf(IntRect.Zero) }
    val moreAnchorCoordsRef = remember {
        object {
            var coords: LayoutCoordinates? = null
        }
    }
    fun updateMoreAnchorBounds(coords: LayoutCoordinates?) {
        if (coords == null || !coords.isAttached) return
        val pos = coords.positionInWindow()
        val size = coords.size
        val next = IntRect(
            left = pos.x.toInt(),
            top = pos.y.toInt(),
            right = pos.x.toInt() + size.width,
            bottom = pos.y.toInt() + size.height
        )
        if (next != moreAnchorBounds) {
            moreAnchorBounds = next
        }
    }
    // 按钮本体随面板揭示进度的联动（弹层可见顶边压在锚点上方 7dp，按钮就住在玻璃底下）：
    // 面板向下长时按钮跟着同向下沉一点、缩一点、淡掉，收起后回原位。
    // 联动变换挂在**内层**的 AnimatedContent 上，外层节点的 onGloballyPositioned 报的才是
    // 未被变换的锚点——锚点若被联动带走，弹层会跟着锚点重定位，形成逐帧放大的抖动回环。
    // 旧写法是一个跟 moreMenuOpen 的 animateFloatAsState：点击那一帧就把图标淡掉（面板还没
    // 长到位，玻璃底下先露一个洞），而且只有透明度、没有位移与缩放。
    val moreFollow = rememberLiquidDropdownFollowState()

    // 跟手滑选：一级面板与触发区共享同一份状态 —— 长按「更多」展开后不停手就能直接滑选
    val moreDragSelect = remember { DropdownPanelDragSelectState() }
    val moreTriggerGesture = rememberDropdownTriggerGestureState(moreDragSelect)

    Row(
        modifier = modifier
            .overlayEffect(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val dp = 28.dp

        val context = LocalContext.current
        // 点按/长按共用同一入口（Context 在上面才取到，故声明在此）
        val openMoreMenu: () -> Unit = {
            Vibrator.click(context)
            updateMoreAnchorBounds(moreAnchorCoordsRef.coords)
            moreMenuOpen = true
        }
        val scope = rememberCoroutineScope()

        // 纵向扩展命中槽位至 44dp（视觉图标仍保持 28dp，水平宽度与右缘 26dp 对齐不变），
        // 且非活跃 PlayingBar 不挂 clickable 指针节点——Compose 中 clickable(enabled = false)
        // 仍会参与 HitTest 截走下方大封面页按钮点击。
        val hitHeight = 44.dp

        Box(
            modifier = Modifier
                .then(
                    if (interactive) {
                        Modifier.clickable(
                            onClick = {
                                //println("收藏 开始")
                                val musicPlaying = musicPlayingLambda()
                                //println("收藏 $musicPlaying")
                                if (musicPlaying != null) {
                                    Vibrator.click(context)
                                    //println("收藏 切换状态
                                    // 统一收藏门面：本地 → FavPlayListLibrary；在线 → 酷狗「我喜欢」（乐观更新，失败回滚）
                                    val nowFavorite = FavoriteRepository.isFavorite(musicPlaying)
                                    scope.launch {
                                        val result = if (nowFavorite) {
                                            FavoriteRepository.removeFavorite(musicPlaying)
                                        } else {
                                            FavoriteRepository.addFavorite(musicPlaying)
                                        }
                                        result.onFailure { e ->
                                            // 非阻塞提示（未登录/同步失败等），收藏状态已回滚，播放不受影响
                                            Toast.makeText(
                                                context,
                                                e.message ?: "收藏操作失败",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    //println("收藏 完毕")
                                }
                            },
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        )
                    } else {
                        Modifier
                    }
                )
                .width(dp)
                .height(hitHeight),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = musicPlayingLambda()?.let { FavoriteRepository.isFavorite(it) }
                    ?: false,
                transitionSpec = {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                }) {
                if (it) {
                    Icon(
                        painterResource(id = R.drawable.ic_nowplaying_favorited),
                        contentDescription = null,
                        modifier = Modifier
                            .size(dp)
                    )
                } else {
                    Icon(
                        painterResource(id = R.drawable.ic_nowplaying_favorite),
                        contentDescription = null,
                        modifier = Modifier
                            .size(dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Box(
            modifier = Modifier
                // 点按与长按由同一个手势仲裁（长按 0.5s 展开后可不停手直接滑选）。
                // 非活跃 PlayingBar 不挂指针节点，防止隐藏槽位截走下方大封面页按钮点击。
                .then(
                    if (interactive) {
                        Modifier.dropdownTriggerGesture(
                            state = moreTriggerGesture,
                            expanded = { moreMenuOpen },
                            onTap = openMoreMenu,
                            onExpand = openMoreMenu,
                        )
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (interactive) {
                        Modifier.semantics {
                            role = Role.Button
                            onSemanticsClick {
                                openMoreMenu()
                                true
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .width(dp)
                .height(hitHeight),
            contentAlignment = Alignment.Center
        ) {
            // 锚点测量仍严格挂在 28dp 图标本体上，确保更多菜单的右缘对齐与缩放原点不变。
            Box(
                modifier = Modifier
                    .size(dp)
                    .onGloballyPositioned { coords ->
                        moreAnchorCoordsRef.coords = coords
                        if (moreMenuOpen) {
                            updateMoreAnchorBounds(coords)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
            // 图标原本是竖排三点，旋转写在 drawable 里（ic_nowplaying_more*）。
            // 真机逐点探测曾发现：图标中心 ~60x60px 不吃点击（只有外圈能触发），
            // 而结构完全相同的收藏★中心正常；换过三种写法（graphicsLayer 在容器上 /
            // 在图标上 / 点击层改成最上层 Spacer）死区形状一模一样——拦截发生在本
            // 子树之外。根因是控制带顶部铺着一个指针节点，而控制带（0.437f）与
            // 封面页标题行（0.595f）本就重叠 ≈80px，于是它压住了本按钮下半部分。
            // 已把该指针节点上移到 Surface 根（见 NowPlaying 顶部注释）；若死区再现，
            // 先查是否有新的指针/覆盖节点又落回控制带顶部这条重叠带。
            AnimatedContent(
                targetState = moreMenuOpen,
                transitionSpec = {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                },
                modifier = Modifier.liquidDropdownAnchorFollow(moreFollow)
            ) {
                if (it) {
                    Icon(
                        painterResource(id = R.drawable.ic_nowplaying_more_fill),
                        contentDescription = null,
                        modifier = Modifier
                            .size(dp)
                    )
                } else {
                    Icon(
                        painterResource(id = R.drawable.ic_nowplaying_more),
                        contentDescription = null,
                        modifier = Modifier
                            .size(dp)
                    )
                }
            }
            }
        }
    }

    // 首次点击「更多」前不挂载二级级联弹层子树（省掉多组 Animatable / LaunchedEffect 与歌词行扫描）；
    // 使用普通非快照标志位记录首次展开状态，避免组合期写 MutableState 引发额外重组，打开后保持挂载播完退场。
    val moreMenuEverOpened = remember { booleanArrayOf(false) }
    if (moreMenuOpen) moreMenuEverOpened[0] = true
    if (moreMenuEverOpened[0]) {
        NowPlayingMoreMenu(
            visible = moreMenuOpen,
            anchorBounds = moreAnchorBounds,
            onAnchorProgress = moreFollow::onProgress,
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            dragSelectState = moreDragSelect,
            onDismiss = { moreMenuOpen = false }
        )
    }
}

/** 更多菜单的二级级联子段落。 */
private enum class MoreSection { Speed, Sleep, Playlists }

/** 倍速候选（与改造前底部弹层的取值逐值一致）。*/
private val MoreSpeedOptions = listOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 3.0, 4.0)

/** 定时关闭候选分钟数（与改造前底部弹层的取值逐值一致）。*/
private val MoreSleepOptions = listOf(5, 10, 15, 30, 60, 90)

/**
 * 更多菜单两块面板的宽度（父子必须一致才对得齐）。钉死而不靠内容量：
 * 列宽取前 8 个子项的最大固有宽度，不钉会随展开跳一帧。Miuix 的合法区间是 200~288dp。
 */
private val MoreMenuPanelWidth = 216.dp

/**
 * 播放页「更多」菜单（ActionButtonsRow 的更多按钮点亮）：玻璃下拉，与音质徽标
 * 点开的面板同材质同动画，**两级堆叠**（Miuix CascadingListPopup 的形态）。
 *
 * 一级是两行入口（倍速播放 / 定时关闭）；点一行后：
 * - 父面板退让——缩到 0.95 并盖一层压暗遮罩（Miuix CascadingPrimaryContent 的
 *   primaryScale + maskAlpha 语义），读得出"它在后面"；
 * - 子面板是**第二块玻璃表面**，堆叠在触发行下缘，靠 zIndex 抬到父面板之上；
 *   它自带全屏点外层，所以点父面板任意处＝收回二级。
 *
 * 与 Miuix 的一处偏离：它把子面板顶边对齐触发行**顶边**（行本身变成子面板的标题行），
 * 本菜单只有两行入口，那样父面板会被整个盖掉、堆叠层次读不出来，所以改成贴行**下缘**。
 *
 * 这里**不再**有音质相关的任何东西：选档只住在进度条下方的音质徽标里，两处各一套
 * 档位列表必然漂移（历史上就是两处各自读写全局偏好才乱掉的）；而"恢复本首跟随设置"
 * 也按产品决定去掉——它的全局出口是设置页：改一次偏好会一并清掉所有本曲覆盖。
 *
 * [onAnchorProgress] 只接给**父面板**：二级堆叠面板长在触发行下方，与按钮本体无关。
 */
@Composable
private fun NowPlayingMoreMenu(
    visible: Boolean,
    anchorBounds: IntRect,
    onAnchorProgress: (LiquidDropdownProgress) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: () -> Unit,
    /** 与触发区共享的滑选状态：一级面板直接复用它（长按展开后不停手滑选） */
    dragSelectState: DropdownPanelDragSelectState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val currentSpeed = SettingsLibrary.PlaybackSpeed
    val speedTitle = stringResource(id = R.string.nowplaying_menu_speed)
    val sleepTitle = stringResource(id = R.string.nowplaying_menu_sleep_timer)
    // 当前曲：前往艺人 / 前往专辑 / 添加至歌单 的目标（切歌时跟随重组）
    val currentSong = MediaController.musicPlaying.value
    val artistName = currentSong?.artistsName?.trim().orEmpty()
    val showArtist = artistName.isNotEmpty() && artistName != defaultArtistsName
    // 专辑标识：在线曲靠 hash（身份表在播放链解析时已登记 albumId），本地曲靠专辑名。
    // 组合期不做任何查询，两条线索任一非空就放行——具体解析与失败提示由外壳回调负责。
    val showAlbum = currentSong != null &&
            (currentSong.album?.isNotBlank() == true || currentSong.kugouHash() != null)
    val showPlaylistPicker = currentSong != null
    val lyricsShareHost = LocalLyricsShareHost.current
    val currentLrcEntries = MediaViewModelObject.lrcEntries.value
    val currentSyncedLyrics = MediaViewModelObject.syncedLyrics.value
    val showShareLyrics = lyricsShareHost != null && (
        currentLrcEntries.isNotEmpty() ||
            currentSyncedLyrics?.lines?.any { it.shareText().isNotBlank() } == true
    )

    val cascading = rememberSonifyCascadingState<MoreSection>(parentVisible = visible)
    val playlistsTitle = stringResource(R.string.add_to_playlist_menu_entry)

    // 跟手滑选：一级入口行保持跟手滑选；二级级联卡在同层 overlayContent 内展开
    val dragSelect = dragSelectState

    // ---------- 一级 + 1:1 Glasmio 级联二级 ----------
    // 不能 if (!visible) return：弹层靠常驻组合播退出动画（同 MusicQualityIndicator 的用法）
    LiquidDropdownLayout(
        expanded = visible,
        anchorBounds = anchorBounds,
        onDismissRequest = onDismiss,
        glasmioBackdrop = LocalTitlePageGlasmioBackdrop.current,
        recedeFraction = { cascading.geometry },
        backEnabled = !cascading.isSubmenuExpanded,
        // 逐帧进度回传给按钮本体：图标随面板的揭示方向下沉/收缩/淡出（与音质胶囊同一套联动）
        onFractionProgress = onAnchorProgress,
        dragSelectState = dragSelect,
        overlayContent = { overlayScope ->
            SonifyCascadingSubmenuOverlay(
                overlayScope = overlayScope,
                state = cascading,
                onDismissAll = onDismiss,
                maxHeight = 340.dp,
                // 睡眠面板内含横向自定义时长滑块与开关，不拦截横向拖选；倍速与歌单启用 1:1 滑动矩形
                enableDragSelect = { sectionKey -> sectionKey != MoreSection.Sleep },
                header = { sectionKey, headerState ->
                    when (sectionKey) {
                        MoreSection.Playlists -> SonifyCascadingSubmenuHeader(
                            title = playlistsTitle,
                            headerState = headerState,
                            leadingIcon = painterResource(R.drawable.ic_song_menu_playlist),
                        )
                        MoreSection.Speed -> SonifyCascadingSubmenuHeader(
                            title = speedTitle,
                            headerState = headerState,
                            value = "${currentSpeed}x",
                        )
                        MoreSection.Sleep -> MoreSleepCascadingHeader(
                            visible = visible,
                            title = sleepTitle,
                            headerState = headerState,
                        )
                    }
                },
                body = { sectionKey ->
                    when (sectionKey) {
                        MoreSection.Playlists -> {
                            currentSong?.let { song ->
                                AddToPlaylistPickerPanel(
                                    song = song,
                                    heightCap = 400.dp,
                                    onBack = { cascading.close() },
                                    onDismiss = onDismiss,
                                    embeddedInCascadingSubmenu = true,
                                )
                            }
                        }
                        MoreSection.Speed -> {
                            MoreSpeedOptions.forEachIndexed { index, speed ->
                                LiquidDropdownRow(
                                    text = "${speed}x",
                                    selected = speed == currentSpeed,
                                    isFirst = index == 0,
                                    isLast = index == MoreSpeedOptions.lastIndex,
                                    onClick = {
                                        Vibrator.click(context)
                                        MediaController.applyPlaybackSpeed(speed)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                        MoreSection.Sleep -> {
                            MoreSleepSectionContent(
                                visible = visible,
                                isSleepOpen = cascading.displayedKey == MoreSection.Sleep,
                                onDismiss = onDismiss,
                            )
                        }
                    }
                },
            )
        },
    ) {
        // 宽度钉死让父子两块面板对齐（列宽取前 8 个子项固有宽度，不钉会随内容跳）；
        // 高度按锚点到屏底余量封顶，超出部分走列自带的 verticalScroll 内滚。
        LiquidDropdownColumn(
            modifier = Modifier
                .width(MoreMenuPanelWidth)
                .heightIn(max = liquidDropdownHeightCap(anchorBounds)),
            onFitsOnScreen = { fits -> dragSelect.fitsOnScreen = fits }
        ) {
            if (showArtist) {
                LiquidDropdownRow(
                    text = stringResource(R.string.song_menu_go_artist),
                    selected = false,
                    isFirst = true,
                    showSelectedIcon = false,
                    leadingIcon = painterResource(R.drawable.ic_song_recognition),
                    modifier = Modifier.graphicsLayer { alpha = cascading.parentContentAlpha() },
                    onClick = {
                        Vibrator.click(context)
                        onOpenArtist(artistName)
                        onDismiss()
                    }
                )
            }
            if (showAlbum) {
                LiquidDropdownRow(
                    text = stringResource(R.string.song_menu_go_album),
                    selected = false,
                    isFirst = !showArtist,
                    showSelectedIcon = false,
                    leadingIcon = painterResource(R.drawable.ic_song_menu_album),
                    modifier = Modifier.graphicsLayer { alpha = cascading.parentContentAlpha() },
                    onClick = {
                        Vibrator.click(context)
                        onOpenAlbum()
                        onDismiss()
                    }
                )
            }
            if (showPlaylistPicker) {
                val isFirstPlaylist = !showArtist && !showAlbum
                CompositionLocalProvider(LocalMenuEntryAutoNavigateDelayMillis provides 500L) {
                    MoreEntryRow(
                        title = playlistsTitle,
                        value = null,
                        leadingIcon = painterResource(R.drawable.ic_song_menu_playlist),
                        isFirst = isFirstPlaylist,
                        modifier = Modifier
                            .cascadingSourceRowBounds(
                                state = cascading,
                                key = MoreSection.Playlists,
                                isFirst = isFirstPlaylist,
                            )
                            .graphicsLayer { alpha = cascading.parentRowAlpha(MoreSection.Playlists) },
                        onClick = {
                            Vibrator.click(context)
                            cascading.toggle(MoreSection.Playlists)
                        }
                    )
                }
            }
            if (showShareLyrics) {
                LiquidDropdownRow(
                    text = stringResource(R.string.nowplaying_menu_share_lyrics),
                    selected = false,
                    isFirst = !showArtist && !showAlbum && !showPlaylistPicker,
                    showSelectedIcon = false,
                    leadingIcon = painterResource(R.drawable.ic_share),
                    modifier = Modifier.graphicsLayer { alpha = cascading.parentContentAlpha() },
                    onClick = {
                        Vibrator.click(context)
                        val resolved = resolveSyncedLyrics(
                            entries = currentLrcEntries,
                            otherSideForLines = MediaViewModelObject.otherSideForLines,
                            syncedLyrics = currentSyncedLyrics,
                            duetAlignment = SettingsLibrary.LyricDuetAlignment,
                            showPhonetic = SettingsLibrary.LyricShowPhonetic,
                        )
                        val posMs = (mediaControl?.currentPosition ?: 0L).toInt()
                        lyricsShareHost.openAtPosition(
                            lyrics = resolved,
                            positionMs = posMs,
                            song = currentSong,
                            artworkUri = MediaViewModelObject.bitmap.value,
                        )
                        onDismiss()
                    }
                )
            }
            val isFirstSpeed = !showArtist && !showAlbum && !showPlaylistPicker && !showShareLyrics
            CompositionLocalProvider(LocalMenuEntryAutoNavigateDelayMillis provides 500L) {
                MoreEntryRow(
                    title = speedTitle,
                    value = "${currentSpeed}x",
                    isFirst = isFirstSpeed,
                    modifier = Modifier
                        .cascadingSourceRowBounds(
                            state = cascading,
                            key = MoreSection.Speed,
                            isFirst = isFirstSpeed,
                        )
                        .graphicsLayer { alpha = cascading.parentRowAlpha(MoreSection.Speed) },
                    onClick = {
                        Vibrator.click(context)
                        cascading.toggle(MoreSection.Speed)
                    }
                )
                MoreSleepEntryRow(
                    visible = visible,
                    title = sleepTitle,
                    modifier = Modifier
                        .cascadingSourceRowBounds(
                            state = cascading,
                            key = MoreSection.Sleep,
                            isLast = true,
                        )
                        .graphicsLayer { alpha = cascading.parentRowAlpha(MoreSection.Sleep) },
                    onClick = {
                        Vibrator.click(context)
                        cascading.toggle(MoreSection.Sleep)
                    }
                )
            }
        }
    }
}

@Composable
private fun MoreSleepCascadingHeader(
    visible: Boolean,
    title: String,
    headerState: SonifyCascadingHeaderState,
) {
    val cachedRemaining = remember { mutableIntStateOf(0) }
    val sleepRemaining = if (visible) {
        MediaController.sleepTimerRemainingSeconds.intValue.also {
            cachedRemaining.intValue = it
        }
    } else {
        cachedRemaining.intValue
    }
    SonifyCascadingSubmenuHeader(
        title = title,
        headerState = headerState,
        value = if (sleepRemaining > 0)
            stringResource(id = R.string.sleep_timer_remaining, formatSleepRemaining(sleepRemaining))
        else stringResource(id = R.string.sleep_timer_off),
    )
}

@Composable
private fun MoreSleepEntryRow(
    visible: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // 收起期间不订阅 1Hz 定时倒计时；保留关闭瞬间的值避免退场淡出时闪回“关闭”。
    val cachedRemaining = remember { mutableIntStateOf(0) }
    val sleepRemaining = if (visible) {
        MediaController.sleepTimerRemainingSeconds.intValue.also {
            cachedRemaining.intValue = it
        }
    } else {
        cachedRemaining.intValue
    }
    MoreEntryRow(
        title = title,
        value = if (sleepRemaining > 0)
            stringResource(id = R.string.sleep_timer_remaining, formatSleepRemaining(sleepRemaining))
        else stringResource(id = R.string.sleep_timer_off),
        isLast = true,
        modifier = modifier,
        onClick = onClick,
    )
}

@Composable
private fun MoreSleepSectionContent(
    visible: Boolean,
    isSleepOpen: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cachedRemaining = remember { mutableIntStateOf(0) }
    val sleepRemaining = if (visible) {
        MediaController.sleepTimerRemainingSeconds.intValue.also {
            cachedRemaining.intValue = it
        }
    } else {
        cachedRemaining.intValue
    }
    val sleepPanelMinutes = remember(isSleepOpen, sleepRemaining) {
        if (sleepRemaining > 0) {
            ((sleepRemaining + 59) / 60).coerceIn(SleepCustomMinMinutes, SleepCustomMaxMinutes)
        } else {
            SleepCustomMinMinutes
        }
    }
    LiquidDropdownRow(
        text = stringResource(id = R.string.sleep_timer_off),
        selected = sleepRemaining <= 0,
        isFirst = true,
        onClick = {
            Vibrator.click(context)
            MediaController.cancelSleepTimer()
            onDismiss()
        }
    )
    MoreSleepOptions.forEach { minutes ->
        LiquidDropdownRow(
            text = stringResource(id = R.string.sleep_timer_minutes, minutes),
            selected = false,
            onClick = {
                Vibrator.click(context)
                MediaController.startSleepTimer(minutes)
                onDismiss()
            }
        )
    }
    SleepTimerSliderRow(
        initialMinutes = sleepPanelMinutes,
        onCommit = { minutes ->
            MediaController.startSleepTimer(minutes)
            onDismiss()
        }
    )
    SleepTimerFinishRow()
}

/** “播完当前歌曲后暂停”受控 Toggle 行。 */
@Composable
private fun SleepTimerFinishRow() {
    val context = LocalContext.current
    val checked = SettingsLibrary.EnableFinishCurrentSongBeforePause
    LiquidDropdownRow(
        text = stringResource(id = R.string.sleep_timer_finish_current),
        selected = false,
        isLast = true,
        showSelectedIcon = false,
        trailing = {
            YosSwitch(
                checked = checked,
                onCheckedChange = { value ->
                    Vibrator.click(context)
                    SettingsLibrary.EnableFinishCurrentSongBeforePause = value
                },
                modifier = Modifier.height(24.dp),
                switchHeight = 24.dp,
                checkedState = { SettingsLibrary.EnableFinishCurrentSongBeforePause },
                // 玻璃采样源对齐面板本体：与 LiquidDropdown 弹层同一块播放页主背景层
                // （LocalTitlePageGlasmioBackdrop），拇指玻璃采页面内容而非固定深色画板；
                // 弹层槽在记录层之外，不构成循环引用。
                glasmioBackdrop = LocalTitlePageGlasmioBackdrop.current
            )
        },
        // 状态只由 Toggle 控件改变；父行保留点击语义但不再重复翻转，避免一次点击被处理两次。
        onClick = {}
    )
}

/** 剩余秒数 → h:mm:ss / mm:ss。 */
private fun formatSleepRemaining(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%02d:%02d", m, s)
}

/**
 * 一级入口行：标题 + 当前值摘要 + 展开尖角。
 *
 * [onBounds] 把本行的窗口系边界回传给调用方——它就是二级堆叠面板的锚点（Miuix
 * CascadingPrimaryRow 同一手法：行 Box 的 onGloballyPositioned 喂 anchorBoundsByItem）。
 * 尖角走比面板更快的弹簧（Miuix 的错峰：展开时箭头先到位）：收起朝右、展开朝上
 * （点它收回）。
 *
 * 当前值走 [LiquidDropdownRow] 的 trailing 槽而不是拼进 text（项目 UI 规范：状态标注
 * 必须是独立控件，拼进文本会让这一行比别的行长一截）；入口行没有"选中"语义，
 * 勾选位关掉。
 */
@Composable
private fun MoreEntryRow(
    title: String,
    value: String?,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    leadingIcon: Painter? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // 与 LiquidDropdownRow 同一种单色：深色白、浅色黑
    val rowTextColor = Color.Black withNight Color.White
    LiquidDropdownRow(
        text = title,
        selected = false,
        isFirst = isFirst,
        isLast = isLast,
        showSelectedIcon = false,
        leadingIcon = leadingIcon,
        modifier = modifier,
        onClick = onClick,
        trailing = {
            if (value != null) {
                Text(text = value, fontSize = 13.sp, color = rowTextColor)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_action_next),
                contentDescription = null,
                modifier = Modifier.height(9.dp),
                tint = rowTextColor.copy(alpha = 0.45f)
            )
        }
    )
}

/**
 * 定时关闭自定义滑块的档位：90 分钟起、15 分钟一档、上限 240 分钟（沿用旧输入框的 240 上限）。
 * 起点接在预设档（5/10/15/30/60/90）末尾，不重叠也不留空洞。
 */
private val SleepCustomMinMinutes = 90
private val SleepCustomStepMinutes = 15
private val SleepCustomMaxMinutes = 240

/**
 * 定时关闭的自定义时长滑块（替掉旧的"输入框 + 确定"行：那一行在 216dp 面板里装不下，
 * 而且弹层里的输入框依赖输入法焦点，路径很脆）。
 *
 * 规则：横向拖动、有档位（不是无级）、未走到的部分是灰色档位点、走到的部分是实心白条；
 * 白条与圆点随 [spring] 收敛到档位，拖动中轨道加粗——两者都是本文件里进度条/音量条已在用的
 * 语言（[handleSliderGesture]：过 slop 后相对拖动、没过的按落点绝对定位）。
 *
 * 颜色跟面板其余文字同一个单色（深色白、浅色黑）：纯白填充在浅色玻璃上会看不见。
 * 松手即提交（与预设档"选完即收"一致），不需要确定按钮。
 */
@Composable
private fun SleepTimerSliderRow(
    isLast: Boolean = false,
    initialMinutes: Int = SleepCustomMinMinutes,
    onCommit: (Int) -> Unit,
) {
    val context = LocalContext.current
    val steps = (SleepCustomMaxMinutes - SleepCustomMinMinutes) / SleepCustomStepMinutes
    val nearestStep = ((initialMinutes - SleepCustomMinMinutes) / SleepCustomStepMinutes.toFloat())
        .roundToInt().coerceIn(0, steps)
    var stepIndex by remember { mutableIntStateOf(nearestStep) }
    LaunchedEffect(initialMinutes) {
        stepIndex = ((initialMinutes - SleepCustomMinMinutes) / SleepCustomStepMinutes.toFloat())
            .roundToInt().coerceIn(0, steps)
    }
    var dragging by remember { mutableStateOf(false) }
    // 进度用弹簧收敛：跨档时不是瞬移，而是滑进下一格
    val progress by animateFloatAsState(
        targetValue = if (steps == 0) 0f else stepIndex.toFloat() / steps,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "sleepSliderProgress"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 9.dp else 6.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = 500f
        ),
        label = "sleepSliderTrack"
    )
    val textColor = Color.Black withNight Color.White
    val minutes = SleepCustomMinMinutes + stepIndex * SleepCustomStepMinutes
    val thumbRadius = 8.dp
    // 拇指半径的 px 值在组合期算好：pointerInput 作用域里的 density 是 Float（不是 Density），
    // 不能 with(density)；DrawScope 里的同名属性又才是 Density，两处共用一个预算值最稳
    val thumbPx = with(LocalDensity.current) { thumbRadius.toPx() }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    // 档位 i 的圆心 x（内缩一个拇指半径，不让它搭出轨道两端）
    fun xOf(fraction: Float, widthPx: Float): Float {
        val usable = (widthPx - 2f * thumbPx).coerceAtLeast(1f)
        return thumbPx + usable * fraction
    }

    val inCascadingChild = LocalCascadingSubmenuChild.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (inCascadingChild) {
                    Modifier.padding(horizontal = 12.dp, vertical = 10.5.dp)
                } else {
                    Modifier
                        .padding(
                            start = 8.dp,
                            end = 8.dp,
                            top = 0.dp,
                            // 与 LiquidDropdownRow 的 isLast 同规则：末行多给 8dp 呼吸
                            bottom = if (isLast) 8.dp else 0.dp
                        )
                        .padding(start = 14.dp, end = 14.dp, top = 10.5.dp, bottom = 10.5.dp)
                }
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(id = R.string.sleep_timer_custom),
                fontSize = 15.6.sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(id = R.string.sleep_timer_minutes, minutes),
                fontSize = 13.sp,
                color = textColor
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .drawBehind {
                    val h = with(density) { trackHeight.toPx() }
                    val y = (size.height - h) / 2f
                    val corner = CornerRadius(h / 2f)
                    // 未走到的部分：灰色档位点（一格一个，读得出不是无级）
                    for (i in (stepIndex + 1)..steps) {
                        drawCircle(
                            color = textColor.copy(alpha = 0.28f),
                            radius = with(density) { 2.2.dp.toPx() },
                            center = Offset(
                                xOf(i.toFloat() / steps, size.width),
                                size.height / 2f
                            )
                        )
                    }
                    // 已走到的部分：实心白条
                    val fillEnd = xOf(progress, size.width)
                    drawRoundRect(
                        color = textColor,
                        topLeft = Offset(0f, y),
                        size = Size(fillEnd, h),
                        cornerRadius = corner
                    )
                    drawCircle(
                        color = textColor,
                        radius = thumbPx,
                        center = Offset(fillEnd, size.height / 2f)
                    )
                }
                .pointerInput(steps) {
                    var downX = 0f
                    var startIndex = 0
                    awaitPointerEventScope {
                        while (true) {
                            handleSliderGesture(
                                relativeDragEnabled = true,
                                onDown = { p ->
                                    dragging = true
                                    downX = p.x
                                    startIndex = stepIndex
                                },
                                onDragDelta = { dx ->
                                    val usable = (trackWidthPx - 2f * thumbPx).coerceAtLeast(1f)
                                    val next = (startIndex + dx / usable * steps)
                                        .roundToInt().coerceIn(0, steps)
                                    if (next != stepIndex) {
                                        stepIndex = next
                                        Vibrator.click(context)
                                    }
                                },
                                onEnd = { wasRelative ->
                                    dragging = false
                                    val committedStep = if (!wasRelative) {
                                        // 没越过 slop：按落点绝对定位（同进度条/音量条的约定）
                                        val usable = (trackWidthPx - 2f * thumbPx).coerceAtLeast(1f)
                                        (((downX - thumbPx) / usable).coerceIn(0f, 1f) * steps)
                                            .roundToInt().coerceIn(0, steps)
                                    } else {
                                        stepIndex
                                    }
                                    stepIndex = committedStep
                                    onCommit(
                                        SleepCustomMinMinutes + committedStep * SleepCustomStepMinutes
                                    )
                                }
                            )
                        }
                    }
                }
        )
    }
}

@Composable
private fun PlayingBar(
    modifier: Modifier,
    // 顶部模式为 69dp；「底部信息栏」歌词排版缩小为 48dp，与两行标题及进度条比例贴合。
    coverSize: Dp = 69.dp,
    horizontalPadding: Dp = BottomPlayingBarHorizontalPadding,
    topPadding: Dp = 22.dp,
    rowHeight: Dp = 70.dp,
    titleFontSize: TextUnit = 16.5.sp,
    artistFontSize: TextUnit = 15.sp,
    textStartPadding: Dp = 12.dp,
    textEndPadding: Dp = 15.dp,
    // 外壳单封面层接管期间（过渡中）或当前页不是歌词/播放列表时为 true：
    // 本封面节点停止绘制（过渡期由外壳层绘制），并禁用点击（避免隐藏节点仍可命中）。
    // 静止态在歌词/播放列表页自行绘制。
    coverSuppressed: () -> Boolean = { false },
    coverInteractive: Boolean = true,
    // 整行是否允许歌手/收藏/更多按钮响应点击（非当前活跃 bar 关闭命中，避免重叠截走点击）。
    interactive: Boolean = true,
    // 封面节点坐标上报（外壳封面 morph 的 bar 端点）。
    coverCoordsOnChanged: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
    // 封面交互动效的共享状态：转场时被 morph 画的就是本条的封面层，
    // 大封面的按下动效要在这一层接着画完。
    coverState: CoverArtworkState,
    albumUrlLambda: () -> Uri?,
    musicPlayingLambda: () -> YosMediaItem?,
    onAlbumClick: () -> Unit,
    // 歌手名点击 → 艺人主页（ArtistsTapText 定位具体歌手，外壳回调内过滤无效名）
    onArtistClick: (String) -> Unit = {},
    // 更多菜单「前往该歌曲专辑」（外壳在当前 Tab 内导航并收回播放页）
    onOpenAlbum: () -> Unit = {},
    // 歌名/歌手列的共享元素 modifier（由调用方传 sharedElement），空则无 morph
    titleModifier: Modifier = Modifier,
    // 收藏/更多按钮行的共享元素 modifier，同上
    actionsModifier: Modifier = Modifier,
    // 文字缩放由调用方随 morph 进度驱动：只在 graphicsLayer 块里读状态，
    // 零重组零重排（逐帧改 fontSize 会触发整页每帧重测排版，是卡顿真凶）
    titleScaleProvider: () -> Float = { 1f },
    artistScaleProvider: () -> Float = { 1f },
    marqueeEnabled: Boolean = true
) = YosWrapper {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = topPadding)
            .height(rowHeight), verticalAlignment = Alignment.CenterVertically
    ) {
        // 小封面：同样走新旧封面交叉淡化（顶部 69dp 或底部信息栏 48dp）。
        // 交互动效套在图层之外（见 Album 的同款注释）。
        val staticFullScreenCover = SettingsLibrary.NowplayingStaticFullScreenAlbum
        val vinylMode = SettingsLibrary.NowplayingVinylCover
        Box(
            modifier = Modifier
                .size(coverSize)
                .onGloballyPositioned { coverCoordsOnChanged(it) }
                .drawWithContent {
                    // 非栏页或外壳单封面层接管期间完全跳过小封面绘制（省掉 24dp BlurMaskFilter DropShadow 与图片重绘）。
                    if (!coverSuppressed()) drawContent()
                }
                .graphicsLayer {
                    // 过渡期由外壳单封面层绘制本封面，本节点在图层面隐藏
                    // （读 State 只失效图层，不触发重组、不改布局占位）。
                    alpha = if (coverSuppressed()) 0f else 1f
                }
                .then(
                    if (coverInteractive) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = {
                                if (!coverSuppressed()) {
                                    onAlbumClick()
                                }
                            }
                        )
                    } else {
                        Modifier
                    }
                )
                // 转场飞行画的是这一层：大封面按下的倾斜/涟漪/描边在这里接着画完。
                // 圆角用本条自身的 5dp（映射后与飞行中的裁剪一致）；黑胶态使用正圆裁剪并关闭白边高光。
                // 开启全屏渐进模糊封面后由底层 GLES 统一绘制 69dp 卡片，此处仅保留空占位，不叠加高光/涟漪。
                .then(
                    if (!staticFullScreenCover) {
                        Modifier.coverArtworkEffect(
                            coverState,
                            cornerRadius = 5.dp,
                            shape = if (vinylMode) CircleShape else null,
                            rimHighlight = !vinylMode
                        )
                    } else {
                        Modifier
                    }
                )
                // 调用方给的 modifier（sharedElement 等）只挂在**包裹层一次**：
                // 铺到每个图层会变成两份共享元素、两份坐标上报。
                .then(modifier)
        ) {
            // 投影层与封面图层：开启全屏渐进模糊封面后由 PlayerShell 底层 GLES 统一绘制 69dp 卡片
            // （此处仍保留外层 69dp Box 的坐标上报与点击返回 Album）。
            if (!staticFullScreenCover) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .dropShadow(
                            shape = if (vinylMode) {
                                CircleShape
                            } else {
                                remember("PlayingBar_shadowShape") {
                                    YosRoundedCornerShape(5.dp)
                                }
                            },
                            shadowAlpha = 0.23f,
                            shadowType = ShadowType.Small,
                            overlay = true
                        )
                )
                ArtworkCrossfadeLayers(
                    transition = LocalTrackArtworkTransition.current,
                    artwork = albumUrlLambda,
                    // 69dp 小封面不做缩放：它本身就是"远处的小图"，微缩放会被压缩成抖动。
                    scaleOnTransition = false
                ) { layerArtwork, layerModifier ->
                    if (vinylMode) {
                        VinylDiscArtwork(
                            data = layerArtwork,
                            highRes = false,
                            modifier = layerModifier.fillMaxSize()
                        )
                    } else {
                        ShadowImageWithCache(
                            dataLambda = { layerArtwork }, contentDescription = null,
                            modifier = layerModifier.fillMaxSize(),
                            cornerRadius = 5.dp,
                            // 这一层本身就是飞行图层：LOW(128px) 被拉到全屏封面(≈928px) 是 7 倍放大，
                            // 转场中会有肉眼可见的分辨率断层；取 HIGH(400px)，静止时的 69dp 也更清晰。
                            imageQuality = ImageQuality.HIGH,
                            shadowType = ShadowType.Small,
                            shadowOverlay = true,
                            // 投影由外层容器画过，逐图层再画会被图层 alpha 抹淡。
                            drawShadow = false
                        )
                    }
                }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = textStartPadding, end = textEndPadding)
                // 共享元素边界严格紧贴文字内容列，不含封面与外边距，避免切换飞行中横向错位或边缘裁切。
                .then(titleModifier)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            FadingMarqueeText(
                text = musicPlayingLambda()?.title ?: defaultTitle,
                fontSize = titleFontSize,
                modifier = Modifier.graphicsLayer {
                    val s = titleScaleProvider()
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    clip = false
                },
                fontWeight = FontWeight.Medium,
                marqueeEnabled = marqueeEnabled,
                leftFadeWidth = 10.dp,
                rightFadeWidth = 16.dp
            )
            ArtistsTapText(
                artistsName = musicPlayingLambda()?.artistsName,
                placeholder = defaultArtistsName,
                fontSize = artistFontSize,
                modifier = Modifier
                    .graphicsLayer {
                        val s = artistScaleProvider()
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        clip = false
                    },
                marqueeEnabled = marqueeEnabled,
                leftFadeWidth = 10.dp,
                rightFadeWidth = 16.dp,
                enabled = interactive,
                onArtistClick = onArtistClick
            )
        }

        YosWrapper {
            ActionButtonsRow(
                musicPlayingLambda = musicPlayingLambda,
                modifier = actionsModifier,
                interactive = interactive,
                onOpenArtist = onArtistClick,
                onOpenAlbum = onOpenAlbum
            )
        }
    }

}

private data class AirPlayBluetoothSnapshot(
    val showName: Boolean = false,
    val deviceName: String = "",
)

private val BluetoothIsConnectedMethod by lazy {
    runCatching {
        BluetoothDevice::class.java.getMethod("isConnected").apply { isAccessible = true }
    }.getOrNull()
}

private suspend fun resolveConnectedAudioDeviceName(
    context: Context,
    bluetoothAdapter: BluetoothAdapter?,
): String? = withContext(Dispatchers.IO) {
    if (bluetoothAdapter == null) return@withContext null
    if (ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        return@withContext null
    }
    val bonded = runCatching { bluetoothAdapter.bondedDevices?.toList() }.getOrNull()
        ?: return@withContext null
    val active = bonded.firstOrNull { device ->
        device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO &&
            device.isConnected()
    } ?: return@withContext null
    val rawName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        active.alias ?: active.name
    } else {
        active.name
    }
    rawName?.trim()?.takeIf { it.isNotEmpty() }
}

@Composable
fun RowScope.AirPlay(fill: Boolean = true, useWeight: Boolean = fill) {
    val contextCompose = LocalContext.current
    val appContext = remember(contextCompose) { contextCompose.applicationContext }
    val bluetoothAdapter: BluetoothAdapter? = remember { BluetoothAdapter.getDefaultAdapter() }
    val systemMediaControlResolver = remember(contextCompose) {
        SystemMediaControlResolver(contextCompose)
    }
    var btSnapshot by remember("AirPlay_btSnapshot") {
        mutableStateOf(AirPlayBluetoothSnapshot())
    }
    val refreshTrigger = remember("AirPlay_refreshTrigger") { mutableIntStateOf(0) }

    YosWrapper {
        DisposableEffect(appContext) {
            val filter = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED).apply {
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction("yos.music.player.BLUETOOTH_STATUS_REFRESH")
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val action = intent?.action
                    if (action == BluetoothDevice.ACTION_ACL_CONNECTED ||
                        action == BluetoothDevice.ACTION_ACL_DISCONNECTED ||
                        action == "yos.music.player.BLUETOOTH_STATUS_REFRESH"
                    ) {
                        refreshTrigger.intValue += 1
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, filter)
            }
            onDispose {
                runCatching {
                    appContext.unregisterReceiver(receiver)
                }
            }
        }

        LaunchedEffect(bluetoothAdapter, refreshTrigger.intValue) {
            val resolvedName = resolveConnectedAudioDeviceName(appContext, bluetoothAdapter)
            btSnapshot = if (resolvedName != null) {
                AirPlayBluetoothSnapshot(showName = true, deviceName = resolvedName)
            } else {
                AirPlayBluetoothSnapshot(showName = false, deviceName = btSnapshot.deviceName)
            }
        }
    }

    YosWrapper {
        val showName = btSnapshot.showName
        val showDeviceName = showName && SettingsLibrary.NowPlayingShowBluetoothDeviceName
        val audioDeviceName = btSnapshot.deviceName
        var openOutputMenu by remember { mutableStateOf<(() -> Unit)?>(null) }

        val clickModifier = Modifier
            .combinedClickable(
                onClick = {
                    val opener = openOutputMenu
                    if (opener != null) {
                        opener()
                    } else {
                        systemMediaControlResolver.intentSystemMediaDialog()
                    }
                },
                onLongClick = {
                    systemMediaControlResolver.intentSystemMediaDialog()
                },
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            )

        if (fill) {
            // 竖屏：图标在上、设备名在下（原样式）
            // 列高 = 导航条 inset + 48dp，与旧 accompanist navigationBarsHeight 的意图一致。
            // 不用 accompanist/foundation 的派发 insets（HyperOS 下恒 0），用 raw 读数。
            // inset ≥ 5dp 时高度与旧版完全相同，小白条用户的观感不变。
            val navBarBottomPadding = rawNavigationBarsBottomDp()
            Column(
                modifier = Modifier
                    .heightIn(min = 53.dp)
                    .height(48.dp + navBarBottomPadding)
                    .then(if (useWeight) Modifier.weight(1f) else Modifier)
                    .then(clickModifier),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.height(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AudioOutputButtonTrigger(
                        modifier = Modifier.size(28.dp),
                        callerContentKey = showName,
                    ) { open ->
                        SideEffect { openOutputMenu = open }
                        AnimatedContent(targetState = showName, transitionSpec = {
                            (scaleIn(initialScale = 0.3f) + fadeIn()).togetherWith(
                                scaleOut(
                                    targetScale = 0.3f
                                ) + fadeOut()
                            )
                        }, contentAlignment = Alignment.Center) {
                            if (it) {
                                Icon(
                                    painterResource(id = R.drawable.ic_earphone),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(27.dp)
                                )
                            } else {
                                Icon(
                                    painterResource(id = R.drawable.ic_nowplaying_airplay),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(21.5.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(showDeviceName, enter = scaleIn(initialScale = 0.3f) + fadeIn(), exit = scaleOut(
                    targetScale = 0.3f
                ) + fadeOut()) {
                    Text(
                        text = audioDeviceName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        lineHeight = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            // 横屏：图标 + 设备名横向排列，贴左下角
            Row(
                modifier = Modifier
                    .widthIn(max = 240.dp)
                    .then(clickModifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.height(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AudioOutputButtonTrigger(
                        modifier = Modifier.size(28.dp),
                        callerContentKey = showName,
                    ) { open ->
                        SideEffect { openOutputMenu = open }
                        AnimatedContent(targetState = showName, transitionSpec = {
                            (scaleIn(initialScale = 0.3f) + fadeIn()).togetherWith(
                                scaleOut(
                                    targetScale = 0.3f
                                ) + fadeOut()
                            )
                        }, contentAlignment = Alignment.Center) {
                            if (it) {
                                Icon(
                                    painterResource(id = R.drawable.ic_earphone),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(27.dp)
                                )
                            } else {
                                Icon(
                                    painterResource(id = R.drawable.ic_nowplaying_airplay),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(21.5.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(showDeviceName, enter = scaleIn(initialScale = 0.3f) + fadeIn(), exit = scaleOut(
                    targetScale = 0.3f
                ) + fadeOut()) {
                    Text(
                        text = audioDeviceName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        lineHeight = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}

private fun BluetoothDevice.isConnected(): Boolean {
    return runCatching {
        BluetoothIsConnectedMethod?.invoke(this) as? Boolean ?: false
    }.getOrDefault(false)
}

// 顶部小把手（横竖屏共用）；topOverride 非空时不再吃状态栏 padding，
// 直接距屏顶该距离（手机横屏状态栏在侧边，沿用竖屏的 top 基准会把把手压低）。
// 竖屏基准：状态栏下 21dp、墨迹 60×4.5dp（长度 40→60dp ×1.5，位置较 26dp 上抬 5dp）。
@Composable
private fun NowPlayingHandle(
    topOverride: Dp? = null,
    alphaProvider: () -> Float = { 1f },
) {
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (topOverride != null) Modifier.padding(top = topOverride)
                    else Modifier.statusBarsPadding().padding(top = 21.dp)
                ), contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .overlayEffect()
                    .graphicsLayer {
                        alpha = alphaProvider().coerceIn(0f, 1f)
                    }
                    .size(
                        width = 60.dp,
                        height = 4.5.dp
                    )
                    .background(Color(0x4DFFFFFF), RoundedCornerShape(2.25.dp))
                    .clip(RoundedCornerShape(2.25.dp))
            )
        }
    }
}

// 翻译切换按钮（竖屏控制层顶部 & 横屏右上角共用）
//
// ## 架构：Compose 盒子 + 独立字形图标
// 与人声分离药丸（VocalSeparationPanel）同一套结构：盒子负责背景，Icon 只管字形。
//
// 旧实现把「24% 白圆角底」烘在 drawable 里（ic_nowplaying_translate.xml 的 path0），
// 于是背景尺寸恒等于图标尺寸——改 Icon 的 .size() 会连背景一起缩放，想让两个按钮的
// 底衬对齐时根本无从下手。那时反复调 30→32dp 在真机上看不出任何变化，根因就在这里。
//
// 现在五个维度都与药丸对齐：
//   盒子 36dp = PillWidth / PillHeightOff
//   图标 30dp = PillIconSize
//   圆角 9dp  = PillRadiusIdle（且同用 YosRoundedCornerShape 超椭圆）
//   底衬 24%  = ScrimAlphaCollapsed
//   整体 alpha 0.4 = PillContentAlphaCollapsed
private val PillButtonBoxSize = 36.dp
private val PillButtonIconSize = 30.dp
private val PillButtonCornerRadius = 9.dp

/**
 * 底衬白色浓度：关闭 24% → 开启 90%。
 *
 * **关闭态必须等于改动前的样子**：旧版把底衬烘在 drawable 里（`fillAlpha="0.24"`），
 * 所以这里取 24% 与旧版逐像素一致。调整这个值之前先想清楚——关闭态的用户观感
 * 不该因为「开启态要更白」而被顺带改动（用户实测反馈过）。
 *
 * 开启态提到 90%：整体 alpha 固定 0.4（同旧版），白色浓度只剩这一个可调量，
 * 想要明显更白就得把它拉高。实际有效浓度 ≈ 0.4 × 0.9 = 0.36。
 * 不取 100%：留一点余量透出背景，避免变成纯白实心块。
 */
private const val PillButtonScrimOff = 0.24f
private const val PillButtonScrimOn = 0.90f

/**
 * 整体不透明度。
 *
 * 两个状态都是 0.4，与改动前完全一致。开启态的「更白」只靠
 * [PillButtonScrimOn] 提浓度实现，不动这一层——否则关闭态也会跟着变亮。
 */
private const val TranslateContentAlpha = 0.4f

/** 已开启态的字形颜色：压在白色底衬上，必须是深色（白字会看不见）。 */
private val PillButtonGlyphOnColor = Color(0xFF1A1A1A)

/**
 * 播放页圆角药丸开关按钮（翻译、歌词、评论、队列共用）：
 * 与人声分离药丸对齐的 36dp × 36dp 超椭圆（9dp 圆角），
 * 24% → 90% 白色底衬，30dp 居中字形。
 */
@Composable
private fun NowPlayingPillBox(
    isOn: Boolean,
    @androidx.annotation.DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    scrimOffAlpha: Float = PillButtonScrimOff
) {
    // 底衬浓度跟着开关态过渡。120ms 的 tween 是"即点即变"的手感，又保留一点点过渡避免生硬跳变。
    val scrimAlphaState = animateFloatAsState(
        targetValue = if (isOn) PillButtonScrimOn else scrimOffAlpha,
        animationSpec = tween(durationMillis = 120),
        label = "pillButtonScrimAlpha"
    )
    Box(
        modifier = modifier
            .size(PillButtonBoxSize)
            .clip(YosRoundedCornerShape(PillButtonCornerRadius))
            .drawBehind {
                if (scrimAlphaState.value > 0f) {
                    drawRect(Color.White.copy(alpha = scrimAlphaState.value))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier.size(PillButtonIconSize),
            tint = if (isOn) PillButtonGlyphOnColor else Color.White
        )
    }
}

@Composable
internal fun TranslationToggleButton(
    translation: MutableState<Boolean>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onPress: () -> Unit
) {
    NowPlayingPillBox(
        isOn = translation.value,
        iconRes = R.drawable.ic_translate_glyph,
        modifier = modifier
            // overlayEffect 在最外层：它的 saveLayer 包住后面全部绘制（含底衬），
            // 与旧实现把底衬烘在 drawable 里时的加性提亮范围一致。
            .overlayEffect()
            .alpha(TranslateContentAlpha)
            .clickable(
                enabled = enabled,
                onClick = onPress,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            )
    )
}

@Composable
private fun NowPlayingEntryPillButton(
    modifier: Modifier,
    isOn: Boolean,
    @androidx.annotation.DrawableRes iconRes: Int,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(PillButtonBoxSize)
            .clickable(
                onClick = onClick,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ),
        contentAlignment = Alignment.Center
    ) {
        NowPlayingPillBox(
            isOn = isOn,
            iconRes = iconRes,
            scrimOffAlpha = 0f
        )
    }
}

// 歌词入口按钮（竖屏控制层底部 & 横屏底部悬浮行共用）
@Composable
internal fun LyricsEntryButton(
    modifier: Modifier,
    onLyrics: () -> Unit,
    nowPage: () -> String
) {
    NowPlayingEntryPillButton(
        modifier = modifier,
        isOn = nowPage() == Lyric,
        iconRes = R.drawable.ic_nowplaying_lyrics,
        onClick = onLyrics
    )
}

// 队列入口按钮（竖屏控制层底部 & 横屏底部悬浮行共用）
@Composable
internal fun QueueEntryButton(
    modifier: Modifier,
    onPlaylist: () -> Unit,
    nowPage: () -> String
) {
    NowPlayingEntryPillButton(
        modifier = modifier,
        isOn = nowPage() == PlayingList,
        iconRes = R.drawable.ic_nowplaying_queue,
        onClick = onPlaylist
    )
}

// 评论入口按钮（竖屏控制层底部 & 横屏底部悬浮行共用）
@Composable
internal fun CommentEntryButton(
    modifier: Modifier,
    onComments: () -> Unit,
    nowPage: () -> String
) {
    NowPlayingEntryPillButton(
        modifier = modifier,
        isOn = nowPage() == Comment,
        iconRes = R.drawable.ic_nowplaying_comment,
        onClick = onComments
    )
}

// 传输键通用外壳（统一点击震动反馈）
@Composable
private fun TransportButton(
    size: Dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false),
                onClick = {
                    Vibrator.click(context)
                    onClick()
                }),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun PlayPauseIcon(isPlayingLambda: () -> Boolean) {
    // 缩放保留，但透明度用 snap 直接到位：白色图标经父级淡入（graphicsLayer alpha）时
    // 会被渲染进离屏层，overlayEffect 的 Plus 提亮在离屏层里会失效→动画途中偏暗、
    // 结束才变亮。让 alpha 不经过中间态，就不会再出现这个“先暗后亮”的过渡。
    AnimatedContent(targetState = isPlayingLambda(), transitionSpec = {
        (scaleIn(initialScale = 0.3f) + fadeIn(snap())).togetherWith(
            scaleOut(
                targetScale = 0.3f
            ) + fadeOut(snap())
        )
    }) {
        if (it) {
            Icon(
                painterResource(id = R.drawable.ic_nowplaying_pause),
                contentDescription = "Pause",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
            )
        } else {
            Icon(
                painterResource(id = R.drawable.ic_nowplaying_play),
                contentDescription = "Play",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(9.dp)
            )
        }
    }
}

// 播放模式开关共享壳（随机播放 / 循环模式共用）。
// adaptiveMiniBar = false 时保留全屏播放页与队列头的透明玻璃材质（overlayEffect + 0.4 alpha + 白底黑字）；
// adaptiveMiniBar = true 时面向浅/深色玻璃迷你条使用常规 SrcOver 合成与主题自适应高对比配色，
// 避免 BlendMode.Plus + 0.4 alpha 在浅色或高饱和背景下发虚、泛白或图标镂空看不清。
@Composable
private fun ModeToggleButtonShell(
    active: Boolean,
    buttonSize: Dp,
    iconSize: Dp,
    startPadding: Dp,
    enabled: Boolean,
    useOverlayEffect: Boolean,
    adaptiveMiniBar: Boolean,
    onClick: () -> Unit,
    content: @Composable (iconModifier: Modifier, iconTint: Color) -> Unit,
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val pillShape = remember { YosRoundedCornerShape(10.dp) }

    val containerColor: Color
    val contentTint: Color
    if (adaptiveMiniBar) {
        val glassContentColor = LocalGlassContentColor.current
        val isLightSurface = glassContentColor?.let { it.luminance() < 0.5f } ?: !isFlamingoInDarkMode()
        val baseInk = glassContentColor ?: (Color.Black withNight Color.White)
        val targetContainer = when {
            !active -> Color.Transparent
            isLightSurface -> Color(0xFF1C1C1E)
            else -> Color.White.copy(alpha = 0.92f)
        }
        val targetTint = when {
            !active -> baseInk.copy(alpha = 0.68f)
            isLightSurface -> Color.White
            else -> Color(0xFF1A1A1A)
        }
        containerColor = animateColorAsState(
            targetValue = targetContainer,
            animationSpec = tween(durationMillis = 150),
            label = "miniModeToggleContainer"
        ).value
        contentTint = animateColorAsState(
            targetValue = targetTint,
            animationSpec = tween(durationMillis = 150),
            label = "miniModeToggleTint"
        ).value
    } else {
        containerColor = if (active) Color.White else Color.Transparent
        contentTint = if (active) Color.Black else Color.White
    }

    val iconModifier = if (iconSize == buttonSize) {
        Modifier.size(buttonSize)
    } else {
        Modifier.requiredSize(iconSize)
    }

    YosWrapper {
        Box(
            modifier = Modifier
                .then(if (!adaptiveMiniBar && useOverlayEffect) Modifier.overlayEffect() else Modifier)
                .then(if (!adaptiveMiniBar) Modifier.alpha(0.4f) else Modifier)
                .padding(start = startPadding)
                .size(buttonSize)
                .clickable(
                    enabled = enabled,
                    onClick = {
                        Vibrator.click(context)
                        onClick()
                    },
                    indication = if (adaptiveMiniBar) ripple(bounded = false) else null,
                    interactionSource = interactionSource
                ),
            contentAlignment = Alignment.Center
        ) {
            if (containerColor.alpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .size(buttonSize)
                        .background(
                            color = containerColor,
                            shape = pillShape
                        )
                )
            }
            content(iconModifier, contentTint)
        }
    }
}

// 随机播放切换（队列页头部、横屏传输行 & 横屏迷你条共用）。
// 全屏播放页与队列头保持透明玻璃图标材质（overlayEffect + 0.4 alpha）；
// 横屏迷你条传入 adaptiveMiniBar = true 以走常规高对比主题适配配色。
@Composable
internal fun ShuffleToggleButton(
    shuffleModeEnabledLambda: () -> Boolean,
    onShuffleChanged: (Boolean) -> Unit,
    buttonSize: Dp = 36.dp,
    iconSize: Dp = buttonSize,
    enabled: Boolean = true,
    useOverlayEffect: Boolean = true,
    adaptiveMiniBar: Boolean = false,
) {
    val active = shuffleModeEnabledLambda()
    ModeToggleButtonShell(
        active = active,
        buttonSize = buttonSize,
        iconSize = iconSize,
        startPadding = 0.dp,
        enabled = enabled,
        useOverlayEffect = useOverlayEffect,
        adaptiveMiniBar = adaptiveMiniBar,
        onClick = {
            val next = !shuffleModeEnabledLambda()
            mediaControl?.shuffleModeEnabled = next
            mediaControl?.let { YosPlaybackService().setCustomButtons(it) }
            onShuffleChanged(next)
        }
    ) { iconModifier, iconTint ->
        Icon(
            painterResource(id = R.drawable.ic_nowplaying_shuffle),
            contentDescription = "Shuffle",
            modifier = iconModifier,
            tint = iconTint
        )
    }
}

// 循环模式切换（队列页头部、横屏传输行 & 横屏迷你条共用）。
@Composable
internal fun RepeatToggleButton(
    repeatModeLambda: () -> Int,
    onRepeatChanged: (Int) -> Unit,
    startPadding: Dp = 0.dp,
    buttonSize: Dp = 36.dp,
    iconSize: Dp = buttonSize,
    enabled: Boolean = true,
    useOverlayEffect: Boolean = true,
    adaptiveMiniBar: Boolean = false,
) {
    val repeatMode = repeatModeLambda()
    val active = repeatMode == REPEAT_MODE_ALL || repeatMode == REPEAT_MODE_ONE
    ModeToggleButtonShell(
        active = active,
        buttonSize = buttonSize,
        iconSize = iconSize,
        startPadding = startPadding,
        enabled = enabled,
        useOverlayEffect = useOverlayEffect,
        adaptiveMiniBar = adaptiveMiniBar,
        onClick = {
            val targetMode = when (repeatModeLambda()) {
                REPEAT_MODE_OFF -> REPEAT_MODE_ALL
                REPEAT_MODE_ALL -> REPEAT_MODE_ONE
                else -> REPEAT_MODE_OFF
            }
            mediaControl?.repeatMode = targetMode
            mediaControl?.let { YosPlaybackService().setCustomButtons(it) }
            onRepeatChanged(targetMode)
        }
    ) { iconModifier, iconTint ->
        AnimatedContent(
            targetState = repeatMode,
            transitionSpec = { fadeIn(snap()) togetherWith fadeOut(snap()) },
            label = "repeatModeIcon"
        ) { mode ->
            Icon(
                painter = painterResource(
                    id = if (mode == REPEAT_MODE_ONE) R.drawable.ic_nowplaying_repeatone
                    else R.drawable.ic_nowplaying_repeat
                ),
                contentDescription = if (mode == REPEAT_MODE_ONE) "Repeat One" else "Repeat",
                modifier = iconModifier,
                tint = iconTint
            )
        }
    }
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerControl(
    isPlayingLambda: () -> Boolean,
    isPlayingOnChanged: (Boolean) -> Unit,
    onPrevious: () -> Unit,
    onStatus: (Boolean) -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onLyrics: () -> Unit = {},
    onPlaylist: () -> Unit = {},
    onComments: () -> Unit = {},
    // 本地歌曲没有评论资源：底部行不出现评论入口
    showCommentsEntry: Boolean = true,
    nowPage: () -> String = { Album },
    onSlider: () -> Unit,
    onWhile: suspend () -> Unit = {},
    // 控件按下/抬起上报，供外层 shell 判定是否让出竖直收起手势
    onControlGesture: (Boolean) -> Unit = {},
    // 音质下拉展开态上报：宿主据此暂停竖屏"2.5s 自动隐藏控件"
    onQualityMenuExpandedChanged: (Boolean) -> Unit = {},
    shuffleModeEnabledLambda: () -> Boolean = { false },
    onShuffleChanged: (Boolean) -> Unit = {},
    repeatModeLambda: () -> Int = { REPEAT_MODE_OFF },
    onRepeatChanged: (Int) -> Unit = {},
    transportExpands: Boolean = true,
    showShuffleRepeat: Boolean = false,
    showBottomRow: Boolean = true,
    // 传输键额定尺寸与间距：竖屏保持原值，横屏由 NowPlayingLandscape 按参考图收一档。
    // 做成入参而不是直接改常量，是为了不让平板横屏的比例调整牵动竖屏。
    transportButtonSize: Dp = 61.dp,
    playButtonSize: Dp = 58.5.dp,
    transportSpacing: Dp = 43.dp,
    // 进度条节点坐标：评论页据此让出控件带。上报坐标本身而不是换算好的
    // 「到窗口底距离」——换算需要页面基准，只有调用方（NowPlaying 根节点）知道；
    // 用窗口坐标会在播放页整体下移时把位移算成两倍（见调用点注释）。
    onProgressTopChanged: ((LayoutCoordinates) -> Unit)? = null,
    active: Boolean = true,
    layeredMotion: PlayerControlLayeredMotion? = null,
    modifier: Modifier = Modifier
) {
    val playingDuration = rememberSaveable(key = "PlayerControl_playingDuration") {
        mutableLongStateOf(0L)
    }
    val context = LocalContext.current
    val rootView = LocalView.current
    val density = LocalDensity.current

    // ===== 拖动进度条 → 歌词跟随 =====
    // 拖动期间把位置写进全局 scrub 状态：歌词扫色用该位置，列表滚动用由它算出的行索引。
    // 松手后延迟 260ms 再交还播放器位置，避免 seek 尚未生效时歌词先弹回旧位置。
    val scrubScope = rememberCoroutineScope()
    var scrubClearJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val beginScrub: (Float) -> Unit = { value ->
        scrubClearJob?.cancel()
        scrubClearJob = null
        val posMs = value.toInt().coerceAtLeast(0)
        MainViewModelObject.scrubPositionMs.value = posMs
        val entries = MediaViewModelObject.lrcEntries.value
        MainViewModelObject.syncLyricIndex.intValue =
            entries.indexOfLast { it.startTime <= posMs }
    }
    val endScrub: () -> Unit = {
        scrubClearJob?.cancel()
        scrubClearJob = scrubScope.launch {
            delay(260)
            MainViewModelObject.scrubPositionMs.value = null
        }
    }

    val playedTime = rememberSaveable(key = "PlayerControl_playedTime") { mutableStateOf("0:00") }
    val remainingTime =
        rememberSaveable(key = "PlayerControl_remainingTime") { mutableStateOf("-0:00") }
    val sliderPosition = remember("PlayerControl_sliderPosition") { mutableFloatStateOf(0f) }
    val isSliding = remember("PlayerControl_isSliding") {
        mutableStateOf(false)
    }
    val sliderInteraction = remember("PlayerControl_sliderInteraction") {
        MutableInteractionSource()
    }
    val sliderPressed by sliderInteraction.collectIsPressedAsState()
    val sliderDragged by sliderInteraction.collectIsDraggedAsState()
    val sliderTouched = remember("PlayerControl_sliderTouched") { mutableStateOf(false) }
    // 进度条相对拖动：轨道像素宽度 + 按下时的位置基准
    val sliderWidthPx = remember("PlayerControl_sliderWidthPx") { mutableFloatStateOf(0f) }
    val sliderRelativeBase = remember("PlayerControl_sliderRelBase") { mutableFloatStateOf(0f) }
    val sliderRelDragged = remember("PlayerControl_sliderRelDragged") { mutableStateOf(false) }
    // 按下期间由本控件独占数值：忽略 M3 内建的绝对拖拽/点按写入
    val sliderPressActive = remember("PlayerControl_sliderPressActive") { mutableStateOf(false) }
    val sliderPressX = remember("PlayerControl_sliderPressX") { mutableFloatStateOf(0f) }
    // 拖动期间换算用的宽度：按下时进度条高度/时间字号会动画变化，
    // 轨道宽度随之轻微改变，故在本次手势开始时冻结一次。
    val sliderDragWidthPx = remember("PlayerControl_sliderDragWidthPx") { mutableFloatStateOf(0f) }
    // sliderTouched 直接监视 pointer down/up，覆盖"按下但未拖动"的场景
    val sliderActive = sliderPressed || sliderDragged || sliderTouched.value
    val sliderPressedSpringDp = spring<Dp>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = 500f
    )
    val sliderPressedSpringFloat = spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = 500f
    )
    val sliderTrackHeightState = animateDpAsState(
        targetValue = if (sliderActive) 10.5.dp else 7.dp,
        animationSpec = sliderPressedSpringDp,
        label = "sliderTrackHeight"
    )
    val sliderTimeScaleState = animateFloatAsState(
        targetValue = if (sliderActive) 15f / 12f else 1f,
        animationSpec = sliderPressedSpringFloat,
        label = "sliderTimeFontSize"
    )
    val sliderTimeAlphaState = animateFloatAsState(
        targetValue = if (sliderActive) 1f else 0.3f,
        animationSpec = tween(durationMillis = 160),
        label = "sliderTimeAlpha"
    )
    val sliderControlAlphaState = animateFloatAsState(
        targetValue = if (sliderActive) 0.7f else 0.45f,
        animationSpec = tween(durationMillis = 160),
        label = "sliderControlAlpha"
    )

    YosWrapper {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 25.dp)
                .padding(bottom = 15.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            YosWrapper {
                // 启动作用：仅在播放页可见（active）且宿主前台 RESUMED 时轮询；激活/恢复时立即同步一次。
                YosWrapper {
                    val lifecycleOwner = LocalLifecycleOwner.current

                    LaunchedEffect(active, lifecycleOwner) {
                        if (!active) return@LaunchedEffect
                        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                            var lastDurationMs = Long.MIN_VALUE
                            var lastPositionSecond = Long.MIN_VALUE
                            while (isActive) {
                                val rawDuration = mediaControl?.duration ?: 0L
                                val duration = if (rawDuration > 0L) {
                                    rawDuration
                                } else {
                                    musicPlaying.value?.duration?.takeIf { it > 0L } ?: 0L
                                }
                                val rawPosition = mediaControl?.currentPosition ?: 0L
                                val roomProjected = ListenTogetherObject.activeSession?.liveGuestRoomPositionMs(
                                    nowMs = System.currentTimeMillis(),
                                    maxDurationMs = if (duration > 0L) duration else Long.MAX_VALUE,
                                    currentLocalPositionMs = rawPosition,
                                )
                                val position = roomProjected ?: rawPosition
                                if (duration != lastDurationMs) {
                                    playingDuration.longValue = duration
                                    lastDurationMs = duration
                                }
                                if (!isSliding.value && duration > 0L) {
                                    val totalSeconds = position.coerceAtLeast(0) / 1000
                                    if (totalSeconds != lastPositionSecond) {
                                        playedTime.value = formatTime(totalSeconds)
                                        sliderPosition.floatValue = position.coerceAtLeast(0).toFloat()
                                        val remainingSeconds =
                                            (duration.coerceAtLeast(0) / 1000 - totalSeconds).coerceAtLeast(0L)
                                        remainingTime.value = "-${formatTime(remainingSeconds)}"
                                        lastPositionSecond = totalSeconds
                                    }
                                }
                                delay(if (roomProjected != null) 450L else 700L)
                            }
                        }
                    }
                }

                // 进度条（一起听听众模式：进度始终跟随房间实时推进，禁止点击与拖动）
                val isGuestSeekLocked = ListenTogetherObject.activeSession?.let { !it.closed && !it.isOwner } == true
                val sliderColors = SliderDefaults.colors(
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color(0x0DFFFFFF)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .playerControlMotionTier(layeredMotion, PlayerControlMotionTier.Progress),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                YosWrapper {
                    //println("重组：控制区域内部 - 进度条")
                    Slider(
                        // 与音量条同一条防线：NaN 进 ProgressBarRangeInfo 就是进程级崩溃。
                        // 这里的 value 来自播放器位置，正常不会 NaN，但 seek 前后偶有脏值。
                        value = sliderPosition.floatValue.let { if (it.isFinite()) it else 0f },
                        enabled = !isGuestSeekLocked,
                        onValueChange = { newValue ->
                            // 按下期间数值由本控件独占，忽略 M3 内建绝对拖拽的写入
                            if (!isGuestSeekLocked && !sliderPressActive.value) {
                                isSliding.value = true

                                sliderPosition.floatValue = if (newValue.isFinite()) newValue else 0f
                                beginScrub(newValue)
                                val newTotalSeconds = newValue.toLong() / 1000
                                playedTime.value = formatTime(newTotalSeconds)

                                val newRemainingSeconds =
                                    playingDuration.longValue / 1000 - newTotalSeconds
                                remainingTime.value = "-${formatTime(newRemainingSeconds)}"

                                onSlider()
                            }
                        },
                        onValueChangeFinished = {
                            // 按下期间统一由 pointerInput 的 onEnd 收尾，避免重复震动/重复 seek
                            if (!isGuestSeekLocked && !sliderPressActive.value) {
                                Vibrator.longClick(context)
                                onSeek(sliderPosition.floatValue)
                                isSliding.value = false
                                sliderPressActive.value = false
                                endScrub()
                            }
                        },
                        valueRange = 0f..playingDuration.longValue.toFloat().coerceAtLeast(0f),
                        colors = sliderColors,
                        interactionSource = sliderInteraction,
                        modifier = Modifier
                            .onSizeChanged { sliderWidthPx.floatValue = it.width.toFloat() }
                            // 上报进度条节点坐标，由调用方相对播放页根节点换算让位量。
                            .onGloballyPositioned { coords ->
                                onProgressTopChanged?.invoke(coords)
                            }
                            .pointerInput(isGuestSeekLocked) {
                                if (isGuestSeekLocked) return@pointerInput
                                // finally 保证节点在手势中途被销毁时也会归还手势，
                                // 否则外层会永久认为控件占用中，收起手势失效。
                                try {
                                    awaitPointerEventScope {
                                        while (true) {
                                            handleSliderGesture(
                                                relativeDragEnabled = sliderWidthPx.floatValue > 0f,
                                                // 等真正拿到 down 再置"占用"，理由同音量条
                                                onDown = { p ->
                                                    sliderTouched.value = true
                                                    // 基准/宽度在按下瞬间冻结，并开始独占数值
                                                    sliderRelativeBase.floatValue =
                                                        sliderPosition.floatValue
                                                    sliderDragWidthPx.floatValue =
                                                        sliderWidthPx.floatValue
                                                    sliderPressX.floatValue = p.x
                                                    sliderRelDragged.value = false
                                                    sliderPressActive.value = true
                                                    onControlGesture(true)
                                                },
                                                onDragDelta = { totalDx ->
                                                    isSliding.value = true
                                                    sliderRelDragged.value = true
                                                    val newValue =
                                                        (sliderRelativeBase.floatValue +
                                                                totalDx / sliderDragWidthPx.floatValue *
                                                                playingDuration.longValue)
                                                            .coerceIn(
                                                                0f,
                                                                playingDuration.longValue.toFloat()
                                                                    .coerceAtLeast(0f)
                                                            )
                                                    sliderPosition.floatValue = newValue
                                                    beginScrub(newValue)
                                                    val newTotalSeconds =
                                                        newValue.toLong() / 1000
                                                    playedTime.value =
                                                        formatTime(newTotalSeconds)
                                                    remainingTime.value =
                                                        "-${formatTime(playingDuration.longValue / 1000 - newTotalSeconds)}"
                                                    onSlider()
                                                },
                                                onEnd = { wasRelativeDrag ->
                                                    val target = if (wasRelativeDrag) {
                                                        sliderPosition.floatValue
                                                    } else {
                                                        // 纯点按：按落点绝对定位
                                                        val w = sliderWidthPx.floatValue
                                                        if (w > 0f) {
                                                            (sliderPressX.floatValue / w).coerceIn(0f, 1f) *
                                                                    playingDuration.longValue
                                                        } else {
                                                            sliderPosition.floatValue
                                                        }
                                                    }
                                                    Vibrator.longClick(context)
                                                    onSeek(target)
                                                    isSliding.value = false
                                                    sliderPressActive.value = false
                                                    endScrub()
                                                },
                                            )
                                            sliderTouched.value = false
                                            onControlGesture(false)
                                        }
                                    }
                                } finally {
                                    sliderTouched.value = false
                                    sliderPressActive.value = false
                                    // 手势被销毁/取消时立刻交还播放器位置，避免歌词卡在拖动位置
                                    MainViewModelObject.scrubPositionMs.value = null
                                    onControlGesture(false)
                                }
                            }
                            // 合并 overlayEffect 与 sliderControlAlpha 为单层 Offscreen graphicsLayer，避免双层嵌套 FBO。
                            .overlayEffect { sliderControlAlphaState.value }
                            .layout { measurable, constraints ->
                                val hPx = (sliderTrackHeightState.value + 6.dp).roundToPx()
                                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                                val placeable = measurable.measure(
                                    constraints.copy(minHeight = hPx, maxHeight = hPx)
                                )
                                layout(placeable.width, hPx) {
                                    placeable.placeRelative(0, 0)
                                }
                            },
                        thumb = {
                        },
                        track = {
                            Track(
                                progressProvider = {
                                    val duration = playingDuration.longValue
                                    if (duration > 0L) {
                                        (sliderPosition.floatValue / duration).coerceIn(0f, 1f)
                                    } else 0f
                                },
                                heightProvider = { sliderTrackHeightState.value },
                                // 高潮起点标记：仅在 Draw 阶段读取进度，零 SliderPositions/groupBy 分配
                                climaxFractionProvider = {
                                    if (SettingsLibrary.NowPlayingShowClimaxMark) {
                                        climaxMarkFraction(
                                            SongClimaxState.startMs,
                                            playingDuration.longValue
                                        )
                                    } else null
                                }
                            )
                        }
                    )
                }

                // 控制按钮&进度文本
                // 将每秒更新的 playedTime/remainingTime 隔离在独立 YosWrapper 内，
                // 避免每秒进度跳动触发 MusicQualityIndicator、BoxWithConstraints 与传输键整块重组。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp, horizontal = 7.dp)
                        .height(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    YosWrapper {
                        val sliderTimeExpanded by remember {
                            derivedStateOf { sliderTimeScaleState.value > 1.001f }
                        }
                        val timeOverlayExpand = if (sliderTimeExpanded) 28.dp else 0.dp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // 仅拖动放大态启用扩边 28dp 的 saveLayer 防止字形裁切；
                            // 静止态（99.9% 帧）走 expand=0dp 硬件缓存 RenderNode，避免每帧未缓存 saveLayer。
                            Text(
                                text = playedTime.value,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.3.sp,
                                color = Color.White,
                                modifier = Modifier
                                    .overlayEffect(expand = timeOverlayExpand) { sliderTimeAlphaState.value }
                                    .graphicsLayer {
                                        val s = sliderTimeScaleState.value
                                        scaleX = s
                                        scaleY = s
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                    }
                            )
                            Text(
                                text = remainingTime.value,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.3.sp,
                                color = Color.White,
                                modifier = Modifier
                                    .overlayEffect(expand = timeOverlayExpand) { sliderTimeAlphaState.value }
                                    .graphicsLayer {
                                        val s = sliderTimeScaleState.value
                                        scaleX = s
                                        scaleY = s
                                        transformOrigin = TransformOrigin(1f, 0.5f)
                                    }
                            )
                        }
                    }

                    YosWrapper {
                        MusicQualityIndicator(
                            onExpandedChanged = onQualityMenuExpandedChanged
                        )
                    }
                }
                }

                YosWrapper {


                    // 传输键：竖屏 weight 撑满剩余空间（平板三等分 / 手机紧凑）；横屏定高五键
                    val showVolumeBar = SettingsLibrary.NowPlayingShowVolumeBar
                    val inlineRoomCapsuleWithTransport =
                        transportExpands && ListenTogetherObject.inRoom && !showVolumeBar
                    if (transportExpands) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // 视觉对称配平：
                            // - 开启音量条时：时间/音质矩形底边留白 5dp，音量条轨道上方留白 10.5dp，
                            //   取上 1.10 / 下 0.90 使「音质矩形底边→播放键」与「播放键→音量条」视觉间距相等；
                            // - 关闭音量条时：取上 0.90 / 下 1.10 让播放键下方与底部 4 图标之间留出更舒展的呼吸空间。
                            Spacer(
                                modifier = Modifier.weight(
                                    when {
                                        inlineRoomCapsuleWithTransport -> 1.05f
                                        showVolumeBar -> 1.10f
                                        else -> 0.90f
                                    }
                                )
                            )
                            BoxWithConstraints(
                                Modifier
                                    .fillMaxWidth()
                                    .playerControlMotionTier(layeredMotion, PlayerControlMotionTier.Transport),
                                contentAlignment = Alignment.Center
                            ) {
                                if (maxWidth >= 600.dp) {
                                    // 平板竖屏：三键三等分大间距
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                            TransportButton(transportButtonSize, onPrevious) {
                                                Icon(
                                                    painterResource(id = R.drawable.ic_nowplaying_rewind),
                                                    contentDescription = "Previous",
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(10.dp)
                                                )
                                            }
                                        }
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                            TransportButton(playButtonSize, {
                                                // 不在这里预写播放态：fadePlay/fadePause 内部已同步写，
                                                // 而这里先写会在命令失败时留下永久错误状态。
                                                onStatus(!isPlayingLambda())
                                            }) {
                                                PlayPauseIcon(isPlayingLambda)
                                            }
                                        }
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                            TransportButton(transportButtonSize, onNext) {
                                                Icon(
                                                    painterResource(id = R.drawable.ic_nowplaying_fforward),
                                                    contentDescription = "Next",
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(10.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TransportButton(transportButtonSize, onPrevious) {
                                            Icon(
                                                painterResource(id = R.drawable.ic_nowplaying_rewind),
                                                contentDescription = "Previous",
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(10.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(transportSpacing))

                                        TransportButton(playButtonSize, {
                                            onStatus(!isPlayingLambda())
                                        }) {
                                            PlayPauseIcon(isPlayingLambda)
                                        }
                                        Spacer(modifier = Modifier.width(transportSpacing))
                                        TransportButton(transportButtonSize, onNext) {
                                            Icon(
                                                painterResource(id = R.drawable.ic_nowplaying_fforward),
                                                contentDescription = "Next",
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (inlineRoomCapsuleWithTransport) {
                                Spacer(modifier = Modifier.weight(1f))
                                NowPlayingListenTogetherCapsule(
                                    onOpenHub = { ListenTogetherObject.openRoomHub() },
                                    modifier = Modifier.playerControlMotionTier(
                                        layeredMotion,
                                        PlayerControlMotionTier.Volume,
                                    ),
                                )
                                // 底部图标行自带约 6dp 顶内边距，略微收紧下权重让上下视觉间距完全居中相等
                                Spacer(modifier = Modifier.weight(0.82f))
                            } else {
                                Spacer(
                                    modifier = Modifier.weight(
                                        if (showVolumeBar) 0.90f else 1.10f
                                    )
                                )
                            }
                        }
                    } else {
                        // 横屏：一起听房间内隐藏随机/循环键，居中展示传输键；常规态五键均布
                        val landscapeInRoom = ListenTogetherObject.inRoom
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = playButtonSize + 20.dp)
                                .padding(vertical = 10.dp),
                            horizontalArrangement = if (landscapeInRoom) Arrangement.Center else Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!landscapeInRoom) {
                                ShuffleToggleButton(shuffleModeEnabledLambda, onShuffleChanged)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TransportButton(transportButtonSize, onPrevious) {
                                    Icon(
                                        painterResource(id = R.drawable.ic_nowplaying_rewind),
                                        contentDescription = "Previous",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(transportSpacing))

                                TransportButton(playButtonSize, {
                                    onStatus(!isPlayingLambda())
                                }) {
                                    PlayPauseIcon(isPlayingLambda)
                                }
                                Spacer(modifier = Modifier.width(transportSpacing))
                                TransportButton(transportButtonSize, onNext) {
                                    Icon(
                                        painterResource(id = R.drawable.ic_nowplaying_fforward),
                                        contentDescription = "Next",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp)
                                    )
                                }
                            }
                            if (!landscapeInRoom) {
                                RepeatToggleButton(repeatModeLambda, onRepeatChanged)
                            }
                        }
                    }
                }
            }

            // 音量调节
            YosWrapper {
                if (SettingsLibrary.NowPlayingShowVolumeBar) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .playerControlMotionTier(layeredMotion, PlayerControlMotionTier.Volume),
                    ) {
                        VolumeSlider(context = context, onSlider, onControlGesture)
                    }
                }
            }

            // 一起听状态胶囊（开启音量条或横屏时放在此处）：
            // 以「音量条轨道底边」为上基准（Slider 48dp 内 7dp 轨道底边距底 20.5dp + Row 底留白 2.5dp = 23.0dp），
            // 以「底部图标顶边」为下基准（bottom 12dp + 图标盒 36dp 内顶部留白 6.5dp = 18.5dp），
            // 向上微移 2.25dp 让上下视觉间隙同为 20.75dp，严格居中对称。
            if (ListenTogetherObject.inRoom && (!transportExpands || SettingsLibrary.NowPlayingShowVolumeBar)) {
                YosWrapper {
                    NowPlayingListenTogetherCapsule(
                        onOpenHub = { ListenTogetherObject.openRoomHub() },
                        modifier = Modifier
                            .playerControlMotionTier(layeredMotion, PlayerControlMotionTier.Volume)
                            .padding(
                                top = if (SettingsLibrary.NowPlayingShowVolumeBar) 0.dp else 6.dp,
                                bottom = if (showBottomRow) 12.dp else 4.dp,
                            )
                            .offset(
                                y = if (SettingsLibrary.NowPlayingShowVolumeBar && showBottomRow) (-2.25).dp else 0.dp
                            ),
                    )
                }
            }

            // 底部 歌词&播放列表（横屏由 NowPlayingLandscape 承担）
            // 首尾图标（36dp）左缘/右缘严格贴齐 26dp（外层 25dp + 内补 1dp），
            // 与进度条、音量条、PlayingBar 和评论/队列页对齐同一条左右网格线；
            // 中间按钮（评论、输出设备）按中心等距分布，同时给输出设备预留宽槽以完整显示蓝牙设备名。
            if (showBottomRow) {
                YosWrapper {
                    Layout(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 1.dp)
                            .playerControlMotionTier(layeredMotion, PlayerControlMotionTier.BottomDock)
                            .overlayEffect { 0.4f },
                        content = {
                            LyricsEntryButton(
                                modifier = Modifier.width(PillButtonBoxSize),
                                onLyrics = onLyrics,
                                nowPage = nowPage
                            )

                            if (showCommentsEntry) {
                                CommentEntryButton(
                                    modifier = Modifier.width(PillButtonBoxSize),
                                    onComments = onComments,
                                    nowPage = nowPage
                                )
                            }

                            Row {
                                AirPlay(fill = true, useWeight = false)
                            }

                            QueueEntryButton(
                                modifier = Modifier.width(PillButtonBoxSize),
                                onPlaylist = onPlaylist,
                                nowPage = nowPage
                            )
                        }
                    ) { measurables, constraints ->
                        val totalWidth = constraints.maxWidth
                        val pillPx = PillButtonBoxSize.roundToPx()
                        val airPlayMaxW = minOf(
                            140.dp.roundToPx(),
                            (totalWidth / 2).coerceAtLeast(pillPx)
                        )
                        val placeables = measurables.mapIndexed { index, measurable ->
                            val isAirPlay = index == measurables.size - 2
                            val childMaxW = if (isAirPlay) airPlayMaxW else totalWidth
                            measurable.measure(
                                constraints.copy(
                                    minWidth = 0,
                                    maxWidth = childMaxW,
                                    minHeight = 0
                                )
                            )
                        }
                        val height = placeables.maxOfOrNull { it.height } ?: 0
                        val n = placeables.size
                        val halfEdge = pillPx / 2f
                        val span = (totalWidth - pillPx).coerceAtLeast(0).toFloat()
                        layout(totalWidth, height) {
                            placeables.forEachIndexed { index, placeable ->
                                val center = if (n <= 1) {
                                    totalWidth / 2f
                                } else {
                                    halfEdge + span * index / (n - 1)
                                }
                                val x = (center - placeable.width / 2f)
                                    .roundToInt()
                                    .coerceIn(0, (totalWidth - placeable.width).coerceAtLeast(0))
                                placeable.placeRelative(x, 0)
                            }
                        }
                    }
                }
            }

            // 边距填充
            /*YosWrapper {
                Spacer(modifier = Modifier.navigationBarsHeight(5.dp))
            }*/
            // 为显示设备名称，迁移到 AirPlay 底部处理
        }
    }
}

/**
 * 音量条/进度条共用的指针处理：控件整体接管本次手势。
 *
 * M3 Slider 自带的拖拽是**绝对定位**，而且它用的是 material3 内部的 slop 检测
 * 副本，**不理会 change 是否已被消费**，所以在外面 consume 挡不住它：它会在
 * 越过 slop 时抢先写一次绝对数值，既把可见位置闪到手指处，又会污染我们
 * 记录的拖动基准。
 *
 * 因此这里的做法是"整个手势由控件独占"：
 * - 数据基准在**按下瞬间**（onDown）记录，之后不再读取会被 M3 改写的值；
 * - 调用方在按下期间用一个 pressed 标志忽略 M3 的 onValueChange，
 *   数值全部由本回调驱动；
 * - 没越过 slop 的按下按"点按"处理，由调用方在 [onEnd] 里按落点绝对定位，
 *   因此不依赖 M3 自身的点按语义。
 *
 * [onDragDelta] 收到的是**相对按下点的累计位移**（不是本帧增量），调用方用
 * "按下瞬间的数值 + 累计位移/宽度"算目标值。
 */
private suspend fun AwaitPointerEventScope.handleSliderGesture(
    relativeDragEnabled: Boolean,
    onDown: (androidx.compose.ui.geometry.Offset) -> Unit = {},
    onDragDelta: (deltaPx: Float) -> Unit,
    onEnd: (wasRelativeDrag: Boolean) -> Unit,
) {
    val down = awaitFirstDown(
        requireUnconsumed = false,
        pass = PointerEventPass.Initial
    )
    onDown(down.position)
    var relative = false
    var totalDx = 0f
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        if (event.changes.all { !it.pressed }) break
        val change = event.changes.firstOrNull { it.id == down.id } ?: continue
        if (!relative) {
            if (relativeDragEnabled &&
                abs(change.position.x - down.position.x) > viewConfiguration.touchSlop
            ) {
                relative = true
                totalDx = change.position.x - down.position.x
                onDragDelta(totalDx)
                change.consume()
            }
        } else {
            totalDx = change.position.x - down.position.x
            onDragDelta(totalDx)
            change.consume()
        }
    }
    onEnd(relative)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VolumeSlider(
    context: Context,
    onSlider: () -> Unit,
    onControlGesture: (Boolean) -> Unit = {}
) {
    val useAppVolume = SettingsLibrary.UseAppSoftwareVolume
    val appVolumeSetting = SettingsLibrary.AppSoftwareVolume
    val latestUseAppVolume = rememberUpdatedState(useAppVolume)

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    // 车机可能返回 0（音频 HAL 未就绪，或音量交由总线/功放管理）。
    // 初始值放进 Dispatchers.IO 异步读取，避免首帧重组同步阻塞主线程 Binder IPC；
    // 不可信时 maxVolumeKnown 保持 false、界面置 0 且禁用拖动，防止 NaN 进语义树。
    val maxVolumeState = remember("VolumeSlider_maxVolume") { mutableIntStateOf(15) }
    val maxVolumeKnownState = remember("VolumeSlider_maxVolumeKnown") { mutableStateOf(false) }
    val volumeInitialized = remember("VolumeSlider_initialized") { mutableStateOf(false) }
    val sliderPosition = remember("VolumeSlider_sliderPosition") { mutableFloatStateOf(0f) }
    val sliding = remember("VolumeSlider_sliding") {
        mutableStateOf(false)
    }
    val volumeInteraction = remember("VolumeSlider_interaction") {
        MutableInteractionSource()
    }
    val volumePressed by volumeInteraction.collectIsPressedAsState()
    val volumeDragged by volumeInteraction.collectIsDraggedAsState()
    val volumeTouched = remember("VolumeSlider_touched") { mutableStateOf(false) }
    // volumeTouched 直接监视 pointer down/up，覆盖"按下但未拖动"的场景
    val volumeActive = volumePressed || volumeDragged || volumeTouched.value
    val volumePressedSpringDp = spring<Dp>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = 500f
    )
    val volumeTrackHeightState = animateDpAsState(
        targetValue = if (volumeActive) 10.5.dp else 7.dp,
        animationSpec = volumePressedSpringDp,
        label = "volumeTrackHeight"
    )
    val volumeIconSizeState = animateDpAsState(
        targetValue = if (volumeActive) 28.dp else 20.dp,
        animationSpec = volumePressedSpringDp,
        label = "volumeIconSize"
    )
    val volumeAlphaState = animateFloatAsState(
        targetValue = if (volumeActive) 0.7f else 0.45f,
        animationSpec = tween(durationMillis = 160),
        label = "volumeAlpha"
    )

    LaunchedEffect(audioManager, useAppVolume) {
        if (useAppVolume) {
            if (!sliding.value) {
                sliderPosition.floatValue = AppVolumePolicy.sanitizeSliderVolume(SettingsLibrary.AppSoftwareVolume)
            }
            volumeInitialized.value = true
            return@LaunchedEffect
        }
        val (rawMax, currentVol) = withContext(Dispatchers.IO) {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) to
                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
        val known = rawMax > 0
        val maxVol = rawMax.coerceAtLeast(1)
        maxVolumeKnownState.value = known
        maxVolumeState.intValue = maxVol
        if (!sliding.value) {
            sliderPosition.floatValue =
                if (known) (currentVol.toFloat() / maxVol).coerceIn(0f, 1f) else 0f
        }
        volumeInitialized.value = true
    }

    LaunchedEffect(useAppVolume, appVolumeSetting) {
        if (useAppVolume && !sliding.value) {
            sliderPosition.floatValue = AppVolumePolicy.sanitizeSliderVolume(appVolumeSetting)
        }
    }

    val volumeChangeReceiver = remember("VolumeSlider_volumeChangeReceiver") {
        VolumeChangeReceiver { newVolume ->
            if (latestUseAppVolume.value) return@VolumeChangeReceiver
            // 系统广播给的是绝对索引，同样按「已知 max」归一化，避免脏值进 Slider
            val known = maxVolumeKnownState.value
            val maxVol = maxVolumeState.intValue
            sliderPosition.floatValue =
                if (known) (newVolume.toFloat() / maxVol).coerceIn(0f, 1f) else 0f
        }
    }
    val intentFilter = remember("VolumeSlider_intentFilter") {
        IntentFilter("android.media.VOLUME_CHANGED_ACTION")
    }

    // 轨道实际像素宽度，用于把拖动距离换算成音量增量；未测量到前回退为绝对定位
    val volumeSliderWidthPx = remember("VolumeSlider_widthPx") { mutableFloatStateOf(0f) }
    val volumeRelativeBase = remember("VolumeSlider_relBase") { mutableFloatStateOf(0f) }
    val volumeRelDragged = remember("VolumeSlider_relDragged") { mutableStateOf(false) }
    // 按下期间由本控件独占数值：忽略 M3 内建的绝对拖拽/点按写入，避免闪过手指坐标
    val volumePressActive = remember("VolumeSlider_pressActive") { mutableStateOf(false) }
    val volumePressX = remember("VolumeSlider_pressX") { mutableFloatStateOf(0f) }
    // 换算用的宽度在按下瞬间冻结：按下时图标/轨道有"变粗"动画，宽度会逐帧变化
    val volumeDragWidthPx = remember("VolumeSlider_dragWidthPx") { mutableFloatStateOf(0f) }
    val volumeSetter = remember("VolumeSlider_setter", audioManager) {
        { value: Float ->
            val safe = if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
            sliderPosition.floatValue = safe
            if (latestUseAppVolume.value) {
                AppVolumeController.setSliderVolume(safe)
            } else if (maxVolumeKnownState.value) {
                val maxVol = maxVolumeState.intValue
                audioManager.setStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    (safe * maxVol).toInt().coerceIn(0, maxVol),
                    0
                )
            }
        }
    }

    DisposableEffect(useAppVolume) {
        if (useAppVolume) {
            return@DisposableEffect onDispose { }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(
                volumeChangeReceiver,
                intentFilter,
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            context.registerReceiver(volumeChangeReceiver, intentFilter)
        }

        onDispose {
            runCatching { context.unregisterReceiver(volumeChangeReceiver) }
        }
    }
    // 整条「左图标 + 轨道 + 右图标」的外缘要与进度条轨道线的可见端点重合。
    // 进度条 Track 的端点内缩 capInset = 轨道高/2 + 1dp，而圆头半径 = 轨道高/2，
    // 圆头向外多画一个半径，所以线的可见墨迹边缘恒在 1dp 处（按下变粗时两个量
    // 同步变化，边缘不动）。这里取同样的 1dp，多留的 padding 会让整条比线短一截。
    val volumeSideInset = 1.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = volumeSideInset)
            .padding(bottom = 12.dp)
            // 合并 overlayEffect 与 volumeAlpha 为单层 Offscreen graphicsLayer，避免双层嵌套 FBO。
            .overlayEffect { volumeAlphaState.value }
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_nowplaying_volume),
            contentDescription = "Mute",
            modifier = Modifier.layout { measurable, _ ->
                val iconPx = volumeIconSizeState.value.roundToPx().coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(iconPx, iconPx))
                layout(iconPx, iconPx) {
                    placeable.place(0, 0)
                }
            }
        )

        YosWrapper {
            val animatedProgress = if (sliding.value || !volumeInitialized.value) {
                sliderPosition
            } else {
                animateFloatAsState(
                    targetValue = sliderPosition.floatValue,
                    animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
                    visibilityThreshold = 0.0001f
                )
            }

            val currentMaxVolume = maxVolumeState.intValue
            val currentMaxKnown = maxVolumeKnownState.value
            val sliderMax = if (useAppVolume) 1f else currentMaxVolume.toFloat()
            val sliderEnabled = if (useAppVolume) true else currentMaxKnown
            Slider(
                // 最后一道防线：任何路径漏进来的 NaN/Infinity 都在这里清成 0。
                // ProgressBarRangeInfo 对 current 做 require(!isNaN)，一旦放进去就是进程级崩溃。
                value = (animatedProgress.value * sliderMax).let { if (it.isFinite()) it else 0f },
                onValueChange = { newValue ->
                    // 按下期间数值由本控件独占（相对拖动/点按自算），
                    // 忽略 M3 内建绝对拖拽的写入，否则会闪到手指坐标并污染基准。
                    if (!volumePressActive.value) {
                        sliding.value = true
                        val fraction = (newValue / sliderMax).let {
                            if (it.isFinite()) it.coerceIn(0f, 1f) else 0f
                        }
                        sliderPosition.floatValue = fraction
                        if (useAppVolume) {
                            AppVolumeController.setSliderVolume(fraction)
                        } else if (currentMaxKnown) {
                            audioManager.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                newValue.toInt().coerceIn(0, currentMaxVolume),
                                0
                            )
                        }
                        onSlider()
                    }
                },
                valueRange = 0f..sliderMax,
                // 拿不到 max（车机返回 0）时不让人拖：拖动只会算出假的绝对位置，
                // 却完全无法改变真实音量，比禁用更误导。软件音量模式不受系统 HAL 限制。
                enabled = sliderEnabled,
                colors = SliderDefaults.colors(
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color(0x0DFFFFFF)
                ),
                interactionSource = volumeInteraction,
                modifier = Modifier
                    .onSizeChanged { volumeSliderWidthPx.floatValue = it.width.toFloat() }
                    .pointerInput(Unit) {
                        // finally 保证节点在手势中途被销毁时也会归还手势，
                        // 否则外层会永久认为控件占用中，收起手势失效。
                        try {
                            awaitPointerEventScope {
                                while (true) {
                                    handleSliderGesture(
                                        relativeDragEnabled = volumeSliderWidthPx.floatValue > 0f,
                                        // 必须等真正拿到 down 再置"占用"：放在 awaitFirstDown
                                        // 之前会在上一次手势结束后立刻重新置位并挂起等待，
                                        // 使外层收起手势被永久禁用。
                                        onDown = { p ->
                                            volumeTouched.value = true
                                            // 按下瞬间冻结基准/宽度，并开始独占数值。
                                            // 基准必须此刻记录：M3 内建拖拽可能随后写入
                                            // 绝对值，晚读就会把基准污染成手指坐标。
                                            volumeRelativeBase.floatValue =
                                                sliderPosition.floatValue
                                            volumeDragWidthPx.floatValue =
                                                volumeSliderWidthPx.floatValue
                                            volumePressX.floatValue = p.x
                                            volumeRelDragged.value = false
                                            volumePressActive.value = true
                                            onControlGesture(true)
                                        },
                                        onDragDelta = { totalDx ->
                                            sliding.value = true
                                            volumeRelDragged.value = true
                                            // 宽度在首帧/折叠/未测量时是 0，0f 作除数得到 Infinity 或 NaN
                                            val dragWidth = volumeDragWidthPx.floatValue
                                            if (dragWidth > 0f) {
                                                volumeSetter(
                                                    (volumeRelativeBase.floatValue +
                                                            totalDx / dragWidth)
                                                        .coerceIn(0f, 1f)
                                                )
                                            }
                                            onSlider()
                                        },
                                        onEnd = { wasRelativeDrag ->
                                            if (wasRelativeDrag) {
                                                Vibrator.longClick(context)
                                            } else {
                                                // 纯点按：按落点绝对定位（原先由 M3 点按语义承担）
                                                val w = volumeSliderWidthPx.floatValue
                                                if (w > 0f) {
                                                    volumeSetter(
                                                        (volumePressX.floatValue / w)
                                                            .coerceIn(0f, 1f)
                                                    )
                                                    Vibrator.longClick(context)
                                                }
                                            }
                                            sliding.value = false
                                            volumePressActive.value = false
                                        },
                                    )
                                    volumeTouched.value = false
                                    onControlGesture(false)
                                }
                            }
                        } finally {
                            volumeTouched.value = false
                            volumePressActive.value = false
                            onControlGesture(false)
                        }
                    }
                    .weight(1f)
                    .padding(horizontal = 2.dp)
                    // 收紧 M3 Slider 默认 48dp 占位至 28dp（可完整容纳按压放大态 28dp 图标），
                    // 消除音量条上方多余死区，让播放键上下视觉间距严格对称。
                    .layout { measurable, constraints ->
                        val hPx = 28.dp.roundToPx()
                            .coerceIn(constraints.minHeight, constraints.maxHeight)
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = hPx, maxHeight = hPx)
                        )
                        layout(placeable.width, hPx) {
                            placeable.placeRelative(0, 0)
                        }
                    },
                thumb = {
                },
                track = {
                    Track(
                        progressProvider = { animatedProgress.value },
                        heightProvider = { volumeTrackHeightState.value },
                    )
                },
                onValueChangeFinished = {
                    // 按下期间的结束（含震动）统一由 pointerInput 的 onEnd 处理，
                    // 这里只兜底 M3 自身结束手势的情况，避免双次震动。
                    if (!volumePressActive.value) {
                        Vibrator.longClick(context)
                        sliding.value = false
                    }
                }
            )
        }
        Icon(
            painter = painterResource(id = R.drawable.ic_nowplaying_volume_full),
            contentDescription = "Max Volume",
            modifier = Modifier.layout { measurable, _ ->
                val iconPx = volumeIconSizeState.value.roundToPx().coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(iconPx, iconPx))
                layout(iconPx, iconPx) {
                    placeable.place(0, 0)
                }
            }
        )
    }
}

/** 高潮起点标记的宽度。 */
private val ClimaxMarkWidth = 2.5.dp

/**
 * 标记高度相对轨道高度的比例：比轨道矮一档。
 *
 * 标记与已播放段同为纯白，若同高就会读成"已播放段的一部分"；矮一档才一眼是标记。
 */
private const val ClimaxMarkHeightRatio = 0.7f

/**
 * 播放头追近时的淡出长度：在这个距离内把标记淡到 0。
 *
 * 已播放段是纯白圆头，与纯白标记同色；两者的墨迹在中心距小于
 * 「圆头半径 + 标记半宽」时必然相碰，粘成一坨白块，越过之后标记又瞬间消失（跳变）。
 * 让它在被追上之前就淡干净，两段之间永远留得住间距，也没有跳变。
 */
private val ClimaxMarkFadeLength = 5.dp

private val InactiveTrackColor = Color.White.copy(alpha = 0.5f)
private val ActiveTrackColor = Color.White

@Composable
private fun Track(
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
    heightProvider: () -> Dp,
    // 高潮起点在轨道上的归一化位置（0..1）。null = 不画（本地曲/无数据/开关关闭）。
    climaxFractionProvider: () -> Float? = { null },
) {
    Box(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val heightPx = heightProvider().roundToPx()
                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                val placeable = measurable.measure(
                    constraints.copy(minHeight = heightPx, maxHeight = heightPx)
                )
                layout(placeable.width, heightPx) {
                    placeable.placeRelative(0, 0)
                }
            }
            .drawBehind {
                val trackStrokeWidth = heightProvider().toPx()
                val isRtl = layoutDirection == LayoutDirection.Rtl
                // 端点内缩一个圆头半径 + 1dp：墨迹完全落在轨道画布内部，
                // 不依赖外层裁剪行为（M3 Slider 会内缩轨道并可能裁掉越界绘制）
                val capInset = trackStrokeWidth / 2f + 1.dp.toPx()
                val sliderLeft = Offset(capInset, center.y)
                val sliderRight = Offset(size.width - capInset, center.y)
                val sliderStart = if (isRtl) sliderRight else sliderLeft
                val sliderEnd = if (isRtl) sliderLeft else sliderRight
                drawLine(
                    InactiveTrackColor,
                    sliderStart,
                    sliderEnd,
                    trackStrokeWidth,
                    StrokeCap.Round
                )
                val progress = progressProvider().coerceIn(0f, 1f)
                val sliderValueEnd = Offset(
                    sliderStart.x + (sliderEnd.x - sliderStart.x) * progress,
                    center.y
                )
                drawLine(
                    ActiveTrackColor,
                    sliderStart,
                    sliderValueEnd,
                    trackStrokeWidth,
                    StrokeCap.Round
                )
                // 高潮起点标记：只在播放头**之后**（未播放段）出现，并在被追上之前淡出。
                val climaxFraction = climaxFractionProvider()
                if (climaxFraction != null) {
                    val markX = lerp(sliderStart, sliderEnd, climaxFraction).x
                    // RTL 下"播放头之后"是 x 更小的一侧
                    val gapPx = if (isRtl) sliderValueEnd.x - markX else markX - sliderValueEnd.x
                    if (gapPx > 0f) {
                        val fade = (gapPx / ClimaxMarkFadeLength.toPx()).coerceIn(0f, 1f)
                        if (fade > 0f) {
                            val markHalf = ClimaxMarkWidth.toPx() / 2f
                            // 矮一档：同高会被读成已播放段的延伸，矮一档才一眼是标记
                            val markHalfHeight = trackStrokeWidth * ClimaxMarkHeightRatio / 2f
                            drawRoundRect(
                                color = Color.White.copy(alpha = fade),
                                topLeft = Offset(markX - markHalf, center.y - markHalfHeight),
                                size = Size(ClimaxMarkWidth.toPx(), markHalfHeight * 2f),
                                cornerRadius = CornerRadius(markHalf)
                            )
                        }
                    }
                }
            }
    )
}

fun formatTime(seconds: Long): String {
    val minutes = seconds / 60
    val secs = seconds % 60
    return "$minutes:${if (secs < 10) "0$secs" else secs.toString()}"
}