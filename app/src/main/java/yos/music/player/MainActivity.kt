@file:OptIn(ExperimentalSharedTransitionApi::class)

package yos.music.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ripple
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.TitleOverlayHost
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import coil.compose.AsyncImage
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import yos.music.player.ui.widgets.basic.ProvideRawWindowInsets
import yos.music.player.ui.widgets.basic.navigationBarsPadding
import yos.music.player.ui.widgets.basic.rawNavigationBarsBottomPx
import yos.music.player.ui.widgets.basic.kugouHash
import yos.music.player.data.repositories.KugouRepository
import androidx.navigation.compose.NavHost
import com.google.accompanist.systemuicontroller.rememberSystemUiController
import com.kyant.shapes.RoundedRectangle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.rememberSharedGlassBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop as GlasmioLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import uk.akane.libphonograph.hasScopedStorageWithMediaTypes
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_ONE
import yos.music.player.code.MediaController
import yos.music.player.code.MediaController.mediaControl
import android.view.MotionEvent
import yos.music.player.code.hdr.LyricHdrWindowGate
import yos.music.player.code.systemui.LyricIdleFrameRateScope
import yos.music.player.code.systemui.LyricIdleRefreshRateWindowGate
import yos.music.player.code.systemui.StatusBarAutoHideWindowGate
import yos.music.player.code.systemui.WindowRefreshRateTouchTracker
import yos.music.player.code.YosPlaybackService
import yos.music.player.code.utils.others.GlassDiagnostics
import yos.music.player.code.utils.others.GlassProbe
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.code.utils.player.FadeExo.fadePause
import yos.music.player.code.utils.player.FadeExo.fadePlay
import yos.music.player.data.libraries.BottomBarLayoutStore
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.artistsList
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.data.libraries.toMultipleArtists
import yos.music.player.data.models.ImageViewModel
import yos.music.player.data.models.MainViewModel
import yos.music.player.data.models.MediaViewModel
import yos.music.player.data.objects.KugouSyncCoordinator
import yos.music.player.data.objects.LibraryObject
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.data.objects.OnlineAlbumObject
import yos.music.player.data.objects.SearchDisplayMode
import yos.music.player.data.objects.SearchObject
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.ui.UI
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.boundsInWindow
import io.github.neoruaa.glasmio.ui.GlasmioTabBar
import io.github.neoruaa.glasmio.ui.NavigationBarSurfaceHeight
import yos.music.player.ui.navigation.AppNavigator
import yos.music.player.ui.navigation.ArtistPageAppearance
import yos.music.player.ui.navigation.NavGuard
import yos.music.player.ui.navigation.AppTabsShell
import yos.music.player.ui.navigation.HouseId
import yos.music.player.ui.navigation.resolveLaunchHouse
import yos.music.player.ui.navigation.visibleHouses
import yos.music.player.ui.navigation.SharedNavHost
import yos.music.player.ui.pages.settings.performance.userinterface.LayoutCustomizationTabState
import yos.music.player.ui.pages.Home
import yos.music.player.ui.pages.discovery.Discovery
import yos.music.player.ui.pages.search.SearchPage
import yos.music.player.ui.pages.NowPlaying
import yos.music.player.ui.pages.NowPlayingPage.Album
import yos.music.player.ui.pages.RepeatToggleButton
import yos.music.player.ui.pages.ShuffleToggleButton
import yos.music.player.ui.pages.library.Library
import yos.music.player.ui.pages.library.NormalMusic
import yos.music.player.ui.pages.library.albums.AlbumInfo
import yos.music.player.ui.pages.library.albums.LocalAlbums
import yos.music.player.ui.pages.library.artists.LocalArtists
import yos.music.player.ui.pages.library.playlists.PlayLists
import yos.music.player.ui.pages.library.playlists.OnlinePlaylists
import yos.music.player.ui.pages.settings.Settings
import yos.music.player.ui.pages.settings.account.KugouLogin
import yos.music.player.ui.pages.settings.audio.exoPlayer.ExoPlayerSettings
import yos.music.player.ui.pages.settings.audio.exoPlayer.MediaCodec
import yos.music.player.ui.pages.settings.extend.statusBarLyric.LyricGetter
import yos.music.player.ui.pages.settings.library.LibraryOverview
import yos.music.player.ui.pages.settings.others.About
import yos.music.player.ui.pages.settings.performance.LyricSetting
import yos.music.player.ui.pages.settings.performance.NotificationSetting
import yos.music.player.ui.pages.settings.performance.userinterface.ScreenCornerSetDialog
import yos.music.player.ui.pages.settings.performance.userinterface.UserInterfaceSetting
import yos.music.player.ui.theme.YosMusicTheme
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.placeholderMusicArtworkRes
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.BottomNavigator
import yos.music.player.ui.widgets.basic.CompactBottomNavigation
import yos.music.player.ui.widgets.basic.LocalBottomOverlayHeight
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.NavItem
import yos.music.player.ui.widgets.basic.SearchMorphSpec
import yos.music.player.ui.widgets.basic.ShadowImageWithCache
import yos.music.player.ui.widgets.basic.SonifyAdaptiveSidebarHost
import yos.music.player.ui.widgets.basic.SonifyDemoBottomBar
import yos.music.player.ui.widgets.basic.SonifyTabletSidebarContent
import yos.music.player.ui.widgets.basic.coverCacheKey
import yos.music.player.ui.widgets.basic.houseGlasmioTabItem
import yos.music.player.ui.widgets.basic.rememberHouseNavItems
import yos.music.player.ui.widgets.player.MiniPlayerMarqueeTitleLines
import yos.music.player.ui.widgets.player.MiniPlayerTrackSwipe
import yos.music.player.ui.widgets.basic.rememberSonifyAdaptiveSidebarState
import yos.music.player.ui.widgets.effects.CoverArtworkCameraDistance
import yos.music.player.ui.widgets.effects.CoverArtworkPressScaleDrop
import yos.music.player.ui.widgets.effects.CoverArtworkState
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.effects.drawCoverArtworkOverlays
import yos.music.player.ui.widgets.effects.rememberCoverArtworkState
import yos.music.player.ui.widgets.effects.LocalTrackArtworkTransition
import yos.music.player.ui.widgets.effects.rememberTrackArtworkTransition
import yos.music.player.data.objects.DynamicCoverState
import yos.music.player.ui.pages.demo.ProgressiveBlurDemoPrefs
import yos.music.player.ui.widgets.effects.warmUpFloatingLightArtwork
import yos.music.player.ui.widgets.effects.warmUpMeshArtwork
import yos.music.player.ui.widgets.basic.warmUpPlaybackCover
import yos.music.player.ui.widgets.effects.YosFloatingLight
import yos.music.player.ui.widgets.effects.progressiveblur.ProgressiveBlurConfig
import yos.music.player.ui.widgets.effects.progressiveblur.ProgressiveBlurMath
import yos.music.player.ui.widgets.effects.progressiveblur.ProgressiveVideoBlurBackground
import androidx.compose.foundation.shape.CircleShape
import yos.music.player.ui.widgets.effects.progressiveblur.warmUpProgressiveBlurCover
import yos.music.player.ui.widgets.basic.YosWrapper
import yos.music.player.ui.widgets.vinyl.LocalPlayerVinylState
import yos.music.player.ui.widgets.vinyl.PlayerVinylArtworkState
import yos.music.player.ui.widgets.vinyl.PreparePlayerVinylArtwork
import yos.music.player.ui.widgets.vinyl.VinylDiscArtwork
import yos.music.player.ui.widgets.vinyl.drawVinylPainterInRect
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/*//MediaPlayer全局控制器
var mediaController = yos.music.player.code.MediaController*/

class MainActivity : BaseActivity() {
    private val updateViewModel: yos.music.player.update.UpdateViewModel by viewModels()
    private var updateStartupReady by mutableStateOf(false)
    private val mediaViewModel: MediaViewModel by viewModels()
    private val mainViewModel: MainViewModel by viewModels()

    private val imageViewModel: ImageViewModel by viewModels()

    /** 歌词页无操作降 60Hz 门禁的窗口级触摸/焦点跟踪器。 */
    private val lyricIdleTouchTracker = WindowRefreshRateTouchTracker()

    /**
     * 开屏交接标志：Compose 的启动幕布已经画出第一帧。
     * 系统闪屏一直保持到它为 true，避免"闪屏撤场 → 首帧"之间露出 windowBackground，
     * 也就是用户看到的那种硬切/白闪。
     */
    private var launchCurtainReady by mutableStateOf(false)

    /**
     * 本次启动是否播放开幕动画。
     *
     * 只在**冷启动**播放：从后台回来、旋转、进程内重建都不该再演一遍。
     * 必须在 onCreate 里取，超时后 savedInstanceState 会被系统填上。
     */
    private var playLaunchCurtain = false

    /** 本次冷启动是否待在 onStart 中触发自动续播（由 ColdStartAutoPlayCoordinator 进程级防重）。 */
    private var pendingColdStartAutoPlay = false

    /** 首次启动已拉起引导页，等待用户走完引导返回时再播放主页板块浮现动画。 */
    private var waitingOnboardingReveal by mutableStateOf(false)

    /** 已从引导页返回并开始播放纯主页板块浮现动画（跳过红 Logo 幕布）。 */
    private var onboardingRevealStarted by mutableStateOf(false)

    /** 标记是否确实已离开前台进入引导页，避免 onCreate 后的首轮 onResume 误清等待态。 */
    private var hasLeftForOnboarding = false

    /**
     * 系统闪屏是否已经彻底撤场。
     *
     * 幕布动画以它为起点，不以"首帧"为起点：系统闪屏撤场带淡出动画，
     * 而 Compose 幕布此刻已经画好同一张底色的第一帧 + 同一个 Logo。
     * 两者交叉淡化本身看不出问题，但闪屏的淡出会在屏幕上叠出一层半透明，
     * 让"Logo 淡入"的起始变得不干净。所以接管退出动画：撤销淡出、立即移除闪屏，
     * 再放行动画。
     */
    private var splashDismissed by mutableStateOf(false)

    /**
     * 系统闪屏 Logo 的实测几何（尺寸 px + 垂直中心 px）。
     *
     * 由 [measureSplashLogo] 在闪屏撤场时写入，Compose 幕布读它对齐位置与大小，
     * 让"系统闪屏 → Compose 幕布"的交接看不出是两段。
     */
    private val launchStartMetrics = yos.music.player.ui.launch.LaunchStartMetrics()

    /**
     * 量出系统闪屏图标容器的真实尺寸。
     *
     * 只取尺寸：两段的**大小**由"容器宽 × 字形在 viewport 中的占比"推出（见
     * LaunchCurtain.kt 的 SplashViewport），因此任何容器 dp / 屏幕密度都自动对齐。
     * 位置不取这里的值 —— 两段一律以屏幕正中为准，否则系统把图标抬高后，
     * 进入后的动画 Logo 会跟着偏离中心。
     */
    private fun measureSplashLogo(provider: androidx.core.splashscreen.SplashScreenViewProvider) {
        runCatching {
            val icon = provider.iconView ?: return
            if (icon.width <= 0 || icon.height <= 0) return
            launchStartMetrics.update(containerPx = minOf(icon.width, icon.height).toFloat())
        }
    }

    /**
     * 按应用自身主题设置，把状态栏/导航栏图标外观写一次。
     *
     * 只在闪屏退场时用：那一刻 core-splashscreen 刚按开屏主题覆盖过一次，
     * 这里把值断言回用户真正选择的深浅。之后的运行期外观由 Compose 侧负责
     * （Theme.kt 的 SideEffect 与播放壳里的系统栏效果），不在这里重复写。
     */
    private fun applySystemBarAppearanceForCurrentSetting() {
        runCatching {
            // 这里不能用 isFlamingoInDarkMode()：它是 @Composable（"Auto" 档要读
            // isSystemInDarkTheme）。非组合上下文按同样的规则手算：
            // 强制档看设置，"Auto" 看系统配置——那种情况下两者本来就相等。
            val setting = yos.music.player.data.libraries.SettingsLibrary.CustomTheme
            val dark = when (setting) {
                "Dark" -> true
                "Light" -> false
                else -> (resources.configuration.uiMode and
                        android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                        android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
            val controller =
                androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    /**
     * 按应用自身主题设置挑开屏主题。
     *
     * 闪屏底色就是"首页底色"：浅色主题下是白，深色是黑；Logo 两种主题下都是品牌红。
     * 系统闪屏只会读 res 主题，因此必须在这里按用户设置显式覆盖，否则"应用内强制深色 +
     * 系统浅色"的组合会让开屏底色白↔黑跳一下。
     *
     * 强制深浅两档必须走 [R.style.SplashTheme_Light] / [R.style.SplashTheme_Dark] 这两个
     * **显式副本**，不能用带 values-night 变体的 [R.style.SplashTheme]：
     * 资源限定符只认系统 uiMode，不看应用内设置，用带变体的样式等于"强制"没生效。
     *
     * 这还牵出状态栏图标：core-splashscreen 在闪屏退场时会重读当前主题的
     * `windowLightStatusBar` 并 setSystemBarsAppearance 写回窗口（时序在 Compose 首帧
     * 之后）。所以开屏主题里这一位写错，冷启动后状态栏图标就会一直是反的，
     * 直到某次 Compose 重组把它改回来——表现为"切一下主题设置就正常，重启又变回去"。
     */
    private fun applySplashThemeForCurrentSetting() {
        when (yos.music.player.data.libraries.SettingsLibrary.CustomTheme) {
            "Dark" -> setTheme(R.style.SplashTheme_Dark)
            "Light" -> setTheme(R.style.SplashTheme_Light)
            // Auto：跟随系统 → 用带 values-night 变体的默认样式，让系统配置自己选
            else -> setTheme(R.style.SplashTheme)
        }
    }

    @Suppress("DEPRECATION")
    @OptIn(
        ExperimentalAnimationApi::class,
        ExperimentalSharedTransitionApi::class
    )
    override fun onCreate(savedInstanceState: Bundle?) {
        // 开屏必须跟随**应用自身**的主题设置，不能只靠 values-night：
        // 应用内可以手动强制深色，而系统仍是浅色，那样闪屏 Logo 会白↔黑跳一下
        // （浅色首页的洞是白的、深色首页的洞是黑的）。
        // 必须在 super.onCreate 之前换主题：窗口/闪屏在 super.onCreate 里就已按主题建好了。
        // MMKV 在 Application.onCreate 已初始化，这里读设置是安全的。
        applySplashThemeForCurrentSetting()
        // 建窗前同步一次已保存的 HDR 偏好，避免首帧闪一下 SDR 再切 HDR。
        // 运行期的开/关与余量调节由根组合的 LyricHdrWindowGate 实时同步。
        if (SettingsLibrary.LyricHdrEffect && Build.VERSION.SDK_INT >= 34) {
            window.colorMode = android.content.pm.ActivityInfo.COLOR_MODE_HDR
            yos.music.player.code.hdr.LyricHdr.markWindowColorModeHdr(true)
            if (Build.VERSION.SDK_INT >= 35) {
                val desired = yos.music.player.code.hdr.LyricHdr.targetBoostFor(
                    SettingsLibrary.LyricHdrStrength
                )
                window.setDesiredHdrHeadroom(desired)
                yos.music.player.code.hdr.LyricHdr.markRequestedHeadroom(desired)
            }
        }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIncomingAudioIntent(intent)
        }
        val needOnboarding = savedInstanceState == null &&
            !yos.music.player.ui.onboarding.OnboardingPrefs.startedThisProcess &&
            !yos.music.player.ui.onboarding.OnboardingPrefs.completed
        playLaunchCurtain = savedInstanceState == null && !needOnboarding
        if (needOnboarding) {
            waitingOnboardingReveal = true
            yos.music.player.ui.onboarding.OnboardingPrefs.markStarted()
            yos.music.player.ui.onboarding.OnboardingLauncher.open(
                this,
                forceLogin = false,
                fadeEnter = true
            )
        }
        val hasExternalAudioIntent =
            yos.music.player.code.ExternalAudioIntentHandler.extractAudioViewRequest(intent) != null
        if (yos.music.player.code.evaluateLaunchGate(
                isFreshActivityCreate = savedInstanceState == null,
                hasExternalAudioIntent = hasExternalAudioIntent,
                isOnboarding = needOnboarding,
            )
        ) {
            pendingColdStartAutoPlay = true
        } else if (savedInstanceState == null) {
            yos.music.player.code.ColdStartAutoPlayCoordinator.consumeWithoutPlaying(
                reason = if (hasExternalAudioIntent) "external_audio_intent" else "onboarding"
            )
        }
        val splashStartUptime = android.os.SystemClock.uptimeMillis()
        val splash = installSplashScreen()
        splash.setOnExitAnimationListener { provider ->
            // 系统闪屏退场前，量一次它 Logo 的真实几何交给 Compose 幕布。
            // 两个阶段画的是同一张 path，但系统会把同一张 vector 渲染成不同尺寸、
            // 还常把它抬到屏幕中心之上。不量的话交接瞬间 Logo 会"突然变大 + 跳一下"。
            measureSplashLogo(provider)
            // 立即移除，不做淡出：闪屏与幕布此刻是同一张底色 + 同一个 Logo，硬切看不见，
            // 而淡出会凭空叠出一层半透明，让 Logo 淡入的起始不干净。
            provider.view.animate().setDuration(0L).withEndAction {
                provider.remove()
            }.start()
            splashDismissed = true
            // 必须在这之后补写一次状态栏/导航栏图标外观。
            // core-splashscreen 在本监听器被调用**之前**刚执行过 applyAppSystemUiTheme()：
            // 它按开屏主题的 windowLightStatusBar 调 setSystemBarsAppearance 写回窗口。
            // 那一步的时序晚于 Compose 首帧的 SideEffect（Theme.kt），所以只要开屏主题里
            // 那一位和用户设置不一致，就会把正确值盖掉、一直保持到下次重组——
            // 正是"冷启动后状态栏不反色、切一下主题设置就恢复"的成因。
            // 主题 XML 已按深浅写对（正常路径下库写的值就是对的），这里再断言一次，
            // 覆盖"系统配置与应用内设置相反"这类资源限定符判断不了的组合。
            applySystemBarAppearanceForCurrentSetting()
        }
        splash.setKeepOnScreenCondition {
            // 兜底 2s：万一首帧因为异常迟迟画不出来，也不能把用户永久卡在闪屏上。
            !launchCurtainReady &&
                    android.os.SystemClock.uptimeMillis() - splashStartUptime < 2000L
        }
        enableEdgeToEdge()
        // debug 验收钩子：adb shell am start ... --es debug_block edt|eventid|none
        // 直接拉起"被风控"说明框，用来截图核对文案与按钮（release 包不编译这段）。
        if (BuildConfig.DEBUG) {
            intent?.getStringExtra("debug_block")?.let { mode ->
                val challenge = when (mode) {
                    "eventid" -> yos.music.player.data.objects.PlaybackBlockState.Challenge.EventId
                    "edt" -> yos.music.player.data.objects.PlaybackBlockState.Challenge.EdtFallback
                    else -> yos.music.player.data.objects.PlaybackBlockState.Challenge.None
                }
                yos.music.player.data.objects.PlaybackBlockState.raise(
                    // 归属未知：启动时播放器还在恢复队列，这里给真实 mediaId 会被
                    // 那次 PLAYLIST_CHANGED 立刻清掉，演示就看不到弹窗了。
                    mediaId = null,
                    title = "Debug",
                    challenge = challenge,
                    eventId = if (mode == "eventid") "debug_event_id" else null,
                    edt = if (mode == "edt") "debug_edt" else null,
                    now = android.os.SystemClock.elapsedRealtime()
                )
            }
        }
        setContent {
            YosMusicTheme {
                ProvideRawWindowInsets {
                    val mochiToastState = yos.music.player.ui.widgets.mochi.rememberMochiToastState()
                    val playerVinylState = remember { PlayerVinylArtworkState() }
                    PlayerVinylHost(state = playerVinylState)
                    CompositionLocalProvider(
                        yos.music.player.ui.widgets.mochi.LocalMochiToast provides mochiToastState,
                        LocalPlayerVinylState provides playerVinylState,
                    ) {
                        yos.music.player.ui.widgets.mochi.MochiToastHost(state = mochiToastState)
                        val ltToast = yos.music.player.data.listentogether.ListenTogetherObject.toastEvent
                        LaunchedEffect(ltToast?.first) {
                            val msg = ltToast?.second ?: return@LaunchedEffect
                            mochiToastState.show(msg)
                        }
                        yos.music.player.ui.pages.listentogether.GuestPlayConfirmSheet(
                            request = yos.music.player.data.listentogether.ListenTogetherObject.pendingGuestPlayPrompt,
                            onDismiss = {
                                yos.music.player.data.listentogether.ListenTogetherObject.consumeGuestPlayPrompt()
                            },
                        )
                        yos.music.player.ui.pages.listentogether.RoomHubSheet(
                            visible = yos.music.player.data.listentogether.ListenTogetherObject.showRoomHubSheet,
                            session = yos.music.player.data.listentogether.ListenTogetherObject.activeSession,
                            onDismiss = {
                                yos.music.player.data.listentogether.ListenTogetherObject.closeRoomHub()
                            },
                        )
                        yos.music.player.ui.pages.listentogether.RoomPreviewSheet(
                            targetBrief = yos.music.player.data.listentogether.ListenTogetherObject.pendingPreviewRoom,
                            onDismiss = {
                                yos.music.player.data.listentogether.ListenTogetherObject.dismissRoomPreview()
                            },
                            onEnterConfirmed = { _, _ ->
                                yos.music.player.data.listentogether.ListenTogetherObject.requestOpenPlayer(openHub = false)
                            },
                        )
                        yos.music.player.ui.pages.listentogether.CreateRoomSheet(
                            visible = yos.music.player.data.listentogether.ListenTogetherObject.showCreateRoomSheet,
                            onDismiss = {
                                yos.music.player.data.listentogether.ListenTogetherObject.closeCreateRoomSheet()
                            },
                            onCreated = { _ ->
                                yos.music.player.data.listentogether.ListenTogetherObject.requestOpenPlayer(openHub = false)
                            },
                        )
                        yos.music.player.ui.pages.listentogether.JoinRoomSheet(
                            visible = yos.music.player.data.listentogether.ListenTogetherObject.showJoinRoomSheet,
                            onDismiss = {
                                yos.music.player.data.listentogether.ListenTogetherObject.closeJoinRoomSheet()
                            },
                            onSubmitRoomId = { roomId ->
                                yos.music.player.data.listentogether.ListenTogetherObject.requestRoomPreview(
                                    yos.music.player.data.listentogether.MusicRoomBrief.byRoomId(roomId)
                                )
                            },
                        )
                    // 开屏幕布：整屏页面底色 + 正中品牌红 Logo，纯淡入淡出（不缩放、不挖洞）。
                    // 放在这里是为了让整棵树（含首页板块、底栏、播放壳）都能读到
                    // LocalLaunchReveal；幕布本体在最后作为最上层兄弟节点绘制。
                    val launchCurtainState = yos.music.player.ui.launch.rememberLaunchCurtainState(
                        // 等系统闪屏彻底撤场再起跑：两者是同一张底 + 同一个 Logo，
                        // 闪屏的淡出会在其上叠出一层半透明，让 Logo 淡入的起始不干净。
                        play = playLaunchCurtain || waitingOnboardingReveal || onboardingRevealStarted,
                        ready = splashDismissed,
                        startAtContent = onboardingRevealStarted,
                        holdBeforeStart = waitingOnboardingReveal,
                        onFinish = { }
                    )
                    var launchCurtainAlive by remember("MainActivity_launchCurtainAlive") {
                        mutableStateOf(playLaunchCurtain || waitingOnboardingReveal || onboardingRevealStarted)
                    }
                    LaunchedEffect(Unit) {
                        // 幕布已经参与组合并即将绘制首帧：放行系统闪屏。
                        withFrameNanos { }
                        launchCurtainReady = true
                    }
                    LaunchedEffect(launchCurtainState.finished) {
                        // 状态落定后移出组合，运行期零成本。
                        if (launchCurtainState.finished) launchCurtainAlive = false
                    }
                    LaunchedEffect(waitingOnboardingReveal) {
                        if (waitingOnboardingReveal) return@LaunchedEffect
                        // 看门狗：幕布是不透明遮挡层，任何原因没退场都会表现为"整屏白"。
                        // 这里给一个远大于总时长的硬截止，超时强制撤场——宁可少一段动画，
                        // 也绝不能让用户对着一屏底色。
                        kotlinx.coroutines.delay(yos.music.player.ui.launch.LaunchTotalMs.toLong() + 700L)
                        if (launchCurtainAlive) {
                            launchCurtainState.forceFinish()
                            launchCurtainAlive = false
                        }
                    }
                    // 首页各块的浮现进度。
                    //
                    // **必须是一个函数而不是数值**：各块在绘制期调用它读取时间轴，
                    // 这样动画每帧只让绘制失效、不会让整棵首页重组。
                    // （本工程已多次踩到"组合期读动画值 → 整页重组"的坑。）
                    // remember(launchCurtainAlive)：动画结束后换成 active=false 的新实例，
                    // 所有浮现修饰符随之摘掉，运行期零残留。
                    val launchReveal = remember(launchCurtainAlive, launchCurtainState) {
                        yos.music.player.ui.launch.LaunchRevealScope(launchCurtainAlive) { index ->
                            launchCurtainState.revealAt(index)
                        }
                    }
                    yos.music.player.update.UpdateHost(
                        updateViewModel,
                        updateStartupReady,
                        suppressed = false
                    )
                    // 20028 二次验证弹窗：挂在根组合，播放链路触发时也能弹（Dialog 自带独立窗口，
                    // 不参与下面这棵树的布局与测量）。显示与否只看 pendingCaptcha。
                    yos.music.player.data.objects.KugouVipState.pendingCaptcha?.let { pending ->
                        yos.music.player.ui.widgets.basic.KugouVerifyCaptchaDialog(pending)
                    }
                    val context = LocalContext.current
                    val density = LocalDensity.current
                    // 播放壳玻璃的消融探针。默认值就是"修好后该有的样子"，开关只做消融，
                    // 所以同一个包能自己 A/B（settings put global flamingo_probe keepdecor）。
                    // 只读一次：Settings.Global 是跨进程查询，放进这个每帧重组的作用域里会让
                    // 探针自己变成掉帧原因。
                    val glassProbe = remember("MainActivity_glassProbe") {
                        // install 而不是 read：底栏与封面图组件在另一个文件里，需要一个进程级入口。
                        GlassProbe.install(context).also { probe ->
                            GlassDiagnostics.event(
                                "probe_install",
                                "flags=" + probe.toString()
                            )
                        }
                    }
                    GlassDiagnostics.state(
                        "settings_bar_blur",
                        "value=${SettingsLibrary.BarBlurEffect}"
                    )
                    // offsetY 是播放器唯一的连续状态：拖拽、点击和系统返回都只驱动它
                    val offsetY = remember("MainActivity_offsetY") { Animatable(0f) }
                    val parentHeight =
                        remember("MainActivity_parentHeight") { mutableIntStateOf(0) }
                    val parentWidth =
                        remember("MainActivity_parentWidth") { mutableIntStateOf(0) }
                    val navBarBottomInsetPx =
                        rawNavigationBarsBottomPx()
                    val effectiveScreenCorner = yos.music.player.ui.theme.rememberScreenCornerRadius()
                    val screenCorner = rememberUpdatedState(effectiveScreenCorner)
                    val screenCornerPx = rememberUpdatedState(with(density) { effectiveScreenCorner.toPx() })
                    val bottomBarWidthPx = remember("MainActivity_bottomBarWidthPx") { mutableIntStateOf(0) }
                    val height = remember("MainActivity_height") { mutableIntStateOf(0) }
                    // progress 的分母：offsetY 实际被写入过的上界（即 offsetY.updateBounds
                    // 时使用的那个锚点）。动画与拖拽都用它作边界，因此 offsetY 永远不会超过它，
                    // 用它作分母时展开完成 p 精确等于 1。
                    val expandedAnchorPxSnapshot = remember("MainActivity_progressDenom") {
                        mutableFloatStateOf(0f)
                    }
                    val dragActive = remember("MainActivity_dragActive") {
                        mutableStateOf(false)
                    }
                    val dragOffsetY = remember("MainActivity_dragOffsetY") {
                        mutableFloatStateOf(0f)
                    }
                    // 拖拽起步时要丢掉的第一段 delta。
                    //
                    // Compose 的 draggable 在触摸 slop 被越过的那一刻才回调 onDragStarted，
                    // 并把"越过 slop 的那一截过冲量"（overSlop）当作**第一段 delta** 递进来。
                    // 那一段是手指在 slop 内已经走过的距离，壳此时还没开始跟手——把它算进
                    // 壳位移，壳就在第一帧凭空跳 5–10dp。
                    //
                    // 为什么这个跳变在播放页特别刺眼：全屏静态封面的顶边**贴着屏幕顶边**
                    // （静止态 coverTop=0，MorphGeo 实测），壳顶一帧下移多少，封面顶边就
                    // 和屏幕上沿脱开多少，肉眼看到的就是"封面突然向下闪现"（两个方向都是
                    // 同一个起步过冲，真机复现）。
                    //
                    // 修法：onDragStarted 置位，下一段 delta **只扣掉触摸 slop 那么多**（其余照常
                    // 跟手）——过冲量不再驱动壳，壳与手指的固定偏差 = slop，不可见。
                    // 注意不能整段丢弃：真机日志里单事件快速拖拽的首段可达 98px（30dp），
                    // 整段丢掉会让壳在该手势里纹丝不动（已踩过）。
                    val dragSkipFirstDelta = remember("MainActivity_dragSkipFirstDelta") {
                        mutableStateOf(false)
                    }
                    // 本次拖拽手势中壳是否发生过**真实位移**。dragActive 只代表手势
                    // 被接管：按住不动、或朝已顶死的方向拉（如收起态向下拉）时它也是
                    // true，但壳纹丝不动——材质过渡层若以它为判据，会在壳没有任何
                    // 位移时闪现动画期半透明材质。置位见 playerDragState（coerce 前后
                    // 有差值才算动过），清除见 onDragStopped。
                    val shellDragDisplaced = remember("MainActivity_shellDragDisplaced") {
                        mutableStateOf(false)
                    }
                    // 音量条/进度条等控件按下即占用本次手势：shell 的竖直收起拖拽必须让位。
                    // 否则手指先上下移动（触发收起判定）再左右移动时，
                    // 调音量与关闭播放器会同时生效。
                    val controlGestureActive = remember("MainActivity_controlGestureActive") {
                        mutableStateOf(false)
                    }
                    // 选择播放设备弹窗展开期间：禁止整页下拉收起，必须先关闭弹窗。
                    val audioOutputPopupOpen = remember("MainActivity_audioOutputPopupOpen") {
                        mutableStateOf(false)
                    }
                    // 迷你播放器歌名/歌手横向滑动切歌进行中：阻止外壳竖直拖拽抢占斜向手势。
                    val miniTrackSwipeActive = remember("MainActivity_miniTrackSwipeActive") {
                        mutableStateOf(false)
                    }
                    // 迷你条高度 = 收起态壳高度，是壳几何的源头（collapsedTopPx / 胶囊圆角 /
                    // shellHeight 下限 / 迷你内容宿主都读它），所以按屏宽分档而不是在分支里局部改：
                    // 宽屏（平板、手机横屏 split）保持 62dp，窄屏（手机竖屏）按参考图实测定为 43dp。
                    // 取 screenWidthDp 而不是父容器实测宽：后者首帧为 0，会让平板闪一帧 43dp 的条；
                    // Configuration 在首次组合就是确定值。同一个判据也用来选迷你内容分支（见 isWideMiniBar），
                    // 保证“壳高度”与“内容分支”永不错位。
                    val miniBarConfiguration = LocalConfiguration.current
                    val isPhoneBottomChrome =
                        supportsCompactBottomChrome(miniBarConfiguration.smallestScreenWidthDp)
                    val isTabletMode = isTabletNavigationMode(miniBarConfiguration.smallestScreenWidthDp)
                    val isLandscapeWindow =
                        miniBarConfiguration.screenWidthDp > miniBarConfiguration.screenHeightDp
                    val isPhonePortrait = isPhoneBottomChrome && !isLandscapeWindow
                    val isPhoneLandscape = isPhoneBottomChrome && isLandscapeWindow
                    // 按 D9：仅平板使用 62dp 宽屏迷你条；手机竖屏与横屏统一使用 43dp 紧凑迷你条，
                    // 避免横屏 393dp 高度下迷你条 + 底栏双层过高，且与收缩圆钮等高对齐。
                    val isWideMiniBar = isTabletMode
                    val miniPlayerHeight = if (isWideMiniBar) 62.dp else 43.dp
                    val miniPlayerHeightPx = with(density) { miniPlayerHeight.toPx() }
                    val compactMiniHeight = bottomChromeCompactHeight(
                        expanded = miniPlayerHeight,
                        phone = isPhoneBottomChrome,
                        landscape = isLandscapeWindow,
                    )
                    val compactMiniHeightPx = with(density) { compactMiniHeight.toPx() }
                    val compactEdgeInsetPx = if (isPhonePortrait) {
                        with(density) {
                            ((NavigationBarSurfaceHeight - compactMiniHeight).coerceAtLeast(0.dp) / 2f).toPx()
                        }
                    } else {
                        0f
                    }
                    val tabletMiniMaxWidthPx = if (isTabletMode) {
                        with(density) { 680.dp.toPx() }
                    } else {
                        Float.POSITIVE_INFINITY
                    }
                    // 封面 morph 的几何来源：迷你封面节点与全屏 Album 封面节点的
                    // 窗口矩形，以及 morph 层自身的窗口原点。存的是不可变值而非
                    // LayoutCoordinates——后者每次回调都是同一实例，写进 MutableState
                    // 会被判定"没变"而不失效，端点被冻结在首帧（详见 CoverMorphGeometry）。
                    val coverGeometry = remember("MainActivity_coverGeometry") {
                        CoverMorphGeometry()
                    }
                    // 封面按压动效状态（3D 倾斜 / 缩放 / 涟漪 / 描边高光）：
                    // **必须建在外壳这一层**，因为切页后画封面的人会换。
                    //
                    // 单击封面 = 立即切页（Album → Lyric/PlayingList/Comment），切页当帧
                    // coverLayerActive 就翻 true，大封面节点被 alpha=0 隐藏，改由本层下方
                    // 的 CoverMorphLayer 绘制。若状态建在 NowPlaying 内部（旧写法），
                    // 外壳读不到它——于是松手那一下倾角被一帧抹平，看不出任何回弹，
                    // 表现就是"按下去有动画、松手直接复位"。
                    //
                    // 状态放在这里，驱动（CoverArtworkDriver）也在这里跑，三个 Compose
                    // 渲染面（大封面 / 全屏静态封面 / 顶栏 69dp 小封面）与外壳的 Canvas
                    // 渲染面读的都是同一份，交接那一刻数值连续，不存在跳变。
                    val coverArtworkState = rememberCoverArtworkState(
                        feedback = { Vibrator.click(context) }
                    )
                    // 按 D9 取消旧版左右分栏（手机横屏改为居中上下叠放，平板改为顶部 TabBar + 左侧 Sidebar）
                    val isSplitMode = false

                        val scope = rememberCoroutineScope()
                        val playerMotionJob = remember("MainActivity_playerMotionJob") {
                            mutableStateOf<Job?>(null)
                        }
                        // 动画已到端点但真实 Album 还在提交最后布局帧时，
                        // 暂时锁住 morph 的进度，避免 0.999… 的尾差参与最后一帧。
                        val morphProgressOverride = remember("MainActivity_morphProgressOverride") {
                            mutableStateOf<Float?>(null)
                        }
                        val morphHandoffRect = remember("MainActivity_morphHandoffRect") {
                            mutableStateOf<Rect?>(null)
                        }

                    /*val parentHeightDp = remember(parentHeight.intValue) {
                        with(density) {
                            parentHeight.intValue.toDp()
                        }
                    }*/


                    /*Surface(
                        modifier = Modifier
                            .fillMaxSize(),
                        color = Color.Transparent,
                        contentColor = Color.Black withNight Color.White
                    ) {*/

                        val navHeight = remember("MainActivity_navHeight") {
                            with(density) {
                                height.intValue.toDp().plus(miniPlayerHeight)
                            }
                        }
                        // 导航控制器：根共享层 + 各个独立标签栈。
                        val rootNavController = rememberNavController()
                        val homeNavController = rememberNavController()
                        val libraryNavController = rememberNavController()
                        val searchNavController = rememberNavController()
                        val favoritesNavController = rememberNavController()
                        val galleryNavController = rememberNavController()
                        val selectedHouse = rememberSaveable(key = "MainActivity_selectedHouse") {
                            mutableStateOf(BottomBarLayoutStore.resolveLaunchHouse())
                        }
                        val bottomChrome = rememberBottomChromeState(remember { selectedHouse.value })
                        val sidebarState = rememberSonifyAdaptiveSidebarState()
                        val scrollChromeEnabled =
                            SettingsLibrary.AutoCollapseBottomBar && isPhoneBottomChrome
                        val scrollChromeEnabledState = rememberUpdatedState(scrollChromeEnabled)
                        // 保持引用稳定：切开关时只改变读取到的布尔值，不重建 State<Float> 实例，
                        // 避免触发隐藏态 GlasmioNavigationBar 的 indicatorBackdrop / tabsBackdrop 缓存失配。
                        val bottomChromeProgress = remember(bottomChrome) {
                            { if (scrollChromeEnabledState.value) bottomChrome.progress else 0f }
                        }
                        val bottomChromeProgressState = remember(bottomChrome) {
                            derivedStateOf { if (scrollChromeEnabledState.value) bottomChrome.progress else 0f }
                        }
                        val miniSecondaryControlsEnabled = remember(bottomChromeProgress) {
                            derivedStateOf { bottomChromeProgress() < 0.5f }
                        }
                        val chromeWindowOrigin = remember { mutableStateOf(Offset.Zero) }
                        val expandedNavigationBounds = remember { mutableStateOf<Rect?>(null) }
                        val activeHouseController = when (selectedHouse.value) {
                            HouseId.Home -> homeNavController
                            HouseId.Library -> libraryNavController
                            HouseId.Search -> searchNavController
                            HouseId.Favorites -> favoritesNavController
                            HouseId.Gallery -> galleryNavController
                        }
                        // Key the observation to its controller and seed from currentBackStackEntry
                        // so a tab switch synchronously sees the retained house's top entry on frame 0
                        // without a transient null frame.
                        val activeEntry = key(activeHouseController) {
                            activeHouseController.currentBackStackEntryFlow.collectAsState(
                                initial = activeHouseController.currentBackStackEntry
                            )
                        }
                        val rootEntry = rootNavController.currentBackStackEntryAsState()
                        // 画廊自带播放控件。仅隐藏迷你条，保留手机底栏与平板导航。
                        val activeRoute = activeEntry.value?.destination?.route
                        val galleryVisible = activeRoute == UI.MusicGallery ||
                            (activeRoute == null && selectedHouse.value == HouseId.Gallery)
                        val hideAppChrome = activeRoute == UI.Settings.ProgressiveBlurDemo
                        val bottomBarTabs = BottomBarLayoutStore.tabs.value
                        val visibleHouses = remember(bottomBarTabs) {
                            BottomBarLayoutStore.visibleHouses()
                        }
                        // 若用户在「自定义底栏」中隐藏了当前所在 Tab，编辑期间保留设置栈不打断；
                        // 退出设置并回到已隐藏 Tab 的根页时，自动切到启动默认页 / 首个可见页。
                        LaunchedEffect(selectedHouse.value, activeEntry.value?.destination?.route, visibleHouses) {
                            if (selectedHouse.value !in visibleHouses &&
                                activeEntry.value?.destination?.route == selectedHouse.value.rootRoute
                            ) {
                                selectedHouse.value = BottomBarLayoutStore.resolveLaunchHouse()
                            }
                        }
                        // 进入「自定义底栏」页时：真实底栏向下淡出退场，迷你播放器同步平稳下移到
                        // 手势栏安全区上方（仍保持可见与可展开），避免与顶部实时预览产生双底栏干扰或误触。
                        val resolvedActiveEntryId = ArtistPageAppearance.resolveEntryId(activeEntry.value?.id)
                        val hideBottomBarOnly = LayoutCustomizationTabState.shouldHideBottomBar(
                            route = activeEntry.value?.destination?.route,
                            entryId = resolvedActiveEntryId,
                        )
                        val hideBottomBarOnlyState = rememberUpdatedState(hideBottomBarOnly)
                        val bottomBarVisibilityState = animateFloatAsState(
                            targetValue = if (hideBottomBarOnly) 0f else 1f,
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f),
                            label = "MainActivity_bottomBarVisibility"
                        )
                        val bottomBarVisibilitySettled by remember(bottomBarVisibilityState) {
                            derivedStateOf {
                                bottomBarVisibilityState.value == (if (hideBottomBarOnlyState.value) 0f else 1f)
                            }
                        }
                        // 搜索输入态（底部搜索框）：平滑隐藏底栏、迷你播放器与底部渐变遮罩，直至退出搜索输入态。
                        // 独立于 hideAppChrome（不把搜索页浅色状态栏强改白色），也独立于 hideBottomBarOnly
                        // （不触发迷你播放器下沉重算 expandedAnchorPx）。
                        // 用 derivedStateOf 折叠 BROWSE↔RESULTS 等非 INPUT 态切换，避免触发 MainActivity 顶层重组。
                        val hideChromeForSearchInput by remember(activeEntry) {
                            derivedStateOf {
                                activeEntry.value?.destination?.route == UI.Search &&
                                    SearchObject.displayMode.value == SearchDisplayMode.INPUT
                            }
                        }
                        val hideChromeForSearchInputState = rememberUpdatedState(hideChromeForSearchInput)
                        val searchChromeVisibilityState = animateFloatAsState(
                            targetValue = if (hideChromeForSearchInput) 0f else 1f,
                            animationSpec = SearchMorphSpec,
                            label = "MainActivity_searchChromeVisibility"
                        )
                        // 所有依赖 120Hz 动画值的门禁一律经 derivedStateOf 折叠为边界阈值，
                        // 确保退场/进场中间帧不触发 MainActivity 顶层、NavPageVisual、NavBottomVisual 与 PlayerShell 重组。
                        val searchChromeHiddenSettled by remember(searchChromeVisibilityState) {
                            derivedStateOf {
                                hideChromeForSearchInputState.value && searchChromeVisibilityState.value <= 0.01f
                            }
                        }
                        // 搜索和画廊共用迷你条的可见度，两个隐藏场景互切时不会闪出。
                        // 底栏仍只跟随搜索，画廊中可随时切换标签。
                        val hideMiniPlayer = galleryVisible || hideChromeForSearchInput
                        val miniVisibility = animateFloatAsState(
                            targetValue = if (hideMiniPlayer) 0f else 1f,
                            animationSpec = SearchMorphSpec,
                            label = "MainActivity_miniVisibility"
                        )
                        val miniHiddenSettled by remember(miniVisibility) {
                            derivedStateOf { miniVisibility.value <= 0.01f }
                        }
                        val searchChromeGlassFrozen = remember("MainActivity_searchChromeGlassFrozen") {
                            {
                                hideChromeForSearchInputState.value ||
                                    yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning
                            }
                        }
                        val hideBottomBarFullyByAnim by remember(bottomBarVisibilityState, searchChromeVisibilityState) {
                            derivedStateOf {
                                (hideBottomBarOnlyState.value || hideChromeForSearchInputState.value) &&
                                    (bottomBarVisibilityState.value * searchChromeVisibilityState.value) <= 0.01f
                            }
                        }
                        GlassDiagnostics.state(
                            "navigation",
                            "house=${selectedHouse.value} active=${activeEntry.value?.destination?.route} root=${rootEntry.value?.destination?.route}"
                        )
                        val navigationKey = "${selectedHouse.value}:${activeEntry.value?.id}:${activeEntry.value?.destination?.route}"
                        val navigationSettling = remember("MainActivity_navigationSettling") {
                            mutableStateOf(false)
                        }
                        val previousNavigationKey = remember("MainActivity_previousNavigationKey") {
                            mutableStateOf<String?>(null)
                        }
                        // 酷狗在线状态同步：回到前台强制刷新收藏/关注，并在前台期间定时差分轮询；
                        // 退到后台即停（不常驻耗电）。
                        val onlineSyncLifecycleOwner = LocalLifecycleOwner.current
                        LaunchedEffect(Unit) {
                            onlineSyncLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                                KugouSyncCoordinator.refreshAll()
                                KugouSyncCoordinator.startPolling()
                                try {
                                    awaitCancellation()
                                } finally {
                                    KugouSyncCoordinator.stopPolling()
                                }
                            }
                        }
                        LaunchedEffect(navigationKey) {
                            if (previousNavigationKey.value == null) {
                                previousNavigationKey.value = navigationKey
                                navigationSettling.value = false
                            } else if (previousNavigationKey.value != navigationKey) {
                                previousNavigationKey.value = navigationKey
                                navigationSettling.value = true
                                delay(450L)
                                navigationSettling.value = false
                            }
                        }
                        GlassDiagnostics.state(
                            "page_transitioning",
                            "artist=${ArtistPageAppearance.hasTransitioningRegistration()} nav=${navigationSettling.value}"
                        )
                        androidx.compose.runtime.SideEffect {
                            bottomChrome.recordHouse(selectedHouse.value, visibleHouses)
                            bottomChrome.sanitizeOrigin(visibleHouses)
                            if (!scrollChromeEnabled || hideAppChrome || galleryVisible) {
                                bottomChrome.setCollapsed(false)
                            }
                            ArtistPageAppearance.activeEntryId.value = if (rootEntry.value?.destination?.route == "shared_empty") {
                                resolvedActiveEntryId
                            } else null
                        }
                        LaunchedEffect(bottomBarVisibilitySettled, hideBottomBarOnly) {
                            if (bottomBarVisibilitySettled && hideBottomBarOnly) {
                                bottomChrome.setCollapsed(false)
                            }
                        }
                        LaunchedEffect(searchChromeHiddenSettled) {
                            if (searchChromeHiddenSettled) {
                                bottomChrome.setCollapsed(false)
                            }
                        }
                        val activeRouteEntryId = activeEntry.value?.id
                        LaunchedEffect(activeRouteEntryId) {
                            bottomChrome.setCollapsed(false)
                        }
                        val defaultScrimColor = rememberUpdatedState(Color.White withNight Color.Black)
                        // tint 通道与遮罩同源同进度（见 ArtistPageAppearance.blendedTintColor）：
                        // 注册色即各页已提取的调色板 State，绘制期整形为玻璃着色。
                        // 封面取色渐变：外壳算一次，三个 Tab 根页共用同一份
                        // （各自再算会得到独立推进的交叉淡化，颜色对不上）。
                        // 底栏遮罩色不在这里读它——渐变页会把自己的底部色注册进
                        // ArtistPageAppearance，由页面自己的进出场进度驱动换色，
                        // 从而与页面淡入淡出同帧同曲线。
                        // 按 D8/D9：底栏与迷你播放器彻底移除详情页取色染色，保持中性 iOS 27 原生玻璃。
                        val trackGradient = yos.music.player.ui.navigation.TrackBackdrop
                            .rememberBlendedGradient()
                        val scrimColorProvider: () -> Color = remember(
                            activeEntry, rootEntry, defaultScrimColor
                        ) {
                            {
                                // 底栏 65% 遮罩色由**页面自己注册**（见 PageGradientRoot /
                                // ArtistChildBackground），按该页进出场进度混入默认色，
                                // 与页面淡入淡出同帧同曲线。
                                //
                                // ★这里不能再按「当前路由是不是染色页」直接翻转成渐变色：
                                // 那是瞬跳，与页面的 spring 淡入淡出节奏完全对不上
                                // （实测观感是"页面还在慢慢淡、底栏已经跳完了"）。
                                // 渐变页把自己的底部色注册进同一张表，于是换色自然与
                                // 页面过渡同速率、同时机。
                                if (rootEntry.value?.destination?.route == "shared_empty") {
                                    // 不再只取当前 entry 的注册色：把每个生效的注册页按其
                                    // 进出场过渡进度混入默认色——进度与页面淡入淡出同帧同曲线，
                                    // 遮罩换色因此与页面进退场共享同一时机（详见 ArtistPageAppearance）。
                                    ArtistPageAppearance.blendedScrimColor(
                                        default = defaultScrimColor.value,
                                        activeId = activeEntry.value?.id
                                    )
                                } else {
                                    defaultScrimColor.value
                                }
                            }
                        }
                        val appNavigator = remember {
                            AppNavigator(
                                switchHouseAction = { house ->
                                    bottomChrome.recordHouse(house, BottomBarLayoutStore.visibleHouses())
                                    bottomChrome.setCollapsed(false)
                                    rootNavController.popBackStack("shared_empty", false)
                                    selectedHouse.value = house
                                    when (house) {
                                        // 从其他一级页切回主页不触发刷新；仅在主页根页再次点击主页图标或下拉时才全量更新。
                                        HouseId.Home -> Unit
                                        HouseId.Favorites -> KugouSyncCoordinator.notifyFavoritesChanged()
                                        HouseId.Library -> {
                                            KugouSyncCoordinator.notifyPlaylistsChanged()
                                            KugouSyncCoordinator.notifyArtistsChanged()
                                        }
                                        HouseId.Gallery, HouseId.Search -> Unit
                                    }
                                },
                                openGalleryAction = {
                                    bottomChrome.setCollapsed(false)
                                    rootNavController.popBackStack("shared_empty", false)
                                    if (galleryNavController.currentDestination != null) {
                                        galleryNavController.popBackStack(UI.MusicGallery, false)
                                    }
                                    selectedHouse.value = HouseId.Gallery
                                },
                                openSettingsAction = { house ->
                                    val target = when (house) {
                                        HouseId.Home -> homeNavController
                                        HouseId.Library -> libraryNavController
                                        HouseId.Search -> searchNavController
                                        HouseId.Favorites -> favoritesNavController
                                        HouseId.Gallery -> galleryNavController
                                    }
                                    target.navigate(UI.Settings.Main)
                                },
                                openLibrarySongsAction = { folderPath, folderName ->
                                    rootNavController.popBackStack("shared_empty", false)
                                    selectedHouse.value = HouseId.Library
                                    val route = if (!folderPath.isNullOrEmpty() || !folderName.isNullOrEmpty()) {
                                        UI.localFolderSongsRoute(folderPath.orEmpty(), folderName.orEmpty())
                                    } else {
                                        UI.NormalMusic
                                    }
                                    libraryNavController.navigate(route)
                                }
                            )
                        }
                        // 展开/收起主曲线。stiffness/dampingRatio 与 Flamingo 最新版一致
                        // （反编译确认 SpringSpec(1.0, 400)）；差别在收尾阈值——
                        // 原先 0.001f：按临界阻尼弹簧(ω=√400=20) 估算，行程 2300px 要约 880ms
                        // 才判定停止；改用 1f 后约 520ms，消掉末尾约 360ms 的"龟速爬行"
                        // （那段每帧只动零点几像素，观感是"快到了却迟迟不落定"）。
                        // 实测展开动画出帧持续 915.8ms → 541.0ms。1px 内停下肉眼不可辨。
                        val navSpec = spring(
                            stiffness = 400f,
                            dampingRatio = 1f,
                            visibilityThreshold = 1f
                        )

                        // 显示控制区域：miniRectState 作为收起态四边与高度的唯一几何来源
                        val miniRectState = remember(
                            bottomChromeProgress,
                            density,
                            navBarBottomInsetPx,
                            miniPlayerHeightPx,
                            compactMiniHeightPx,
                            compactEdgeInsetPx,
                            tabletMiniMaxWidthPx,
                            isTabletMode,
                            isSplitMode,
                            bottomBarVisibilityState,
                            sidebarState,
                        ) {
                            derivedStateOf {
                                bottomChromeMiniRect(
                                    width = parentWidth.intValue.toFloat(),
                                    height = parentHeight.intValue.toFloat(),
                                    expandedNavigationWidth = if (isTabletMode) 0f else bottomBarWidthPx.intValue.toFloat(),
                                    expandedNavigationHeight = if (isTabletMode) 0f else height.intValue.toFloat(),
                                    navigationInset = navBarBottomInsetPx.toFloat(),
                                    miniHeight = miniPlayerHeightPx,
                                    split = isSplitMode,
                                    gap = with(density) { 5.dp.toPx() },
                                    compactGap = with(density) { 8.dp.toPx() },
                                    progress = bottomChromeProgress(),
                                    compactHeight = compactMiniHeightPx,
                                    splitBarFraction = 0.30f,
                                    bottomBarVisibility = if (isTabletMode) 0f else bottomBarVisibilityState.value,
                                    compactEdgeInset = compactEdgeInsetPx,
                                    contentStartInset = if (isTabletMode) sidebarState.contentInsetPx.toFloat() else 0f,
                                    miniMaxWidth = tabletMiniMaxWidthPx,
                                )
                            }
                        }
                        val yosBottomSheetConfig = object : PlayerShellLayoutConfig {
                            val miniRect: Rect get() = miniRectState.value
                            // 收起态壳底边（手机/竖屏）= parentHeight - bottomBar - inset - 5dp（与底栏顶 5dp 间隙对齐）
                            // 收起态壳底边（split 模式）= parentHeight - navBarBottomInset（与底栏底边对齐，迷你条与底栏共用底边）
                            // 收起态壳顶边 = collapsedBottomPx - 迷你条高度（宽屏 62dp / 窄屏 43dp）
                            // split 模式：迷你条在左 70%，底栏在右 30%；水平 5dp 间距在 shellRightInsetPx；
                            // 竖向不再扣除底栏自身高度。
                            val collapsedBottomPx: Float
                                get() = if (parentHeight.intValue == 0) 0f else miniRect.bottom
                            val collapsedTopPx: Float
                                get() = if (parentHeight.intValue == 0) 0f else miniRect.top.coerceAtLeast(0f)
                            // 展开态：底边从 collapsedBottomPx 插值到 parentHeight，
                            // 顶边同步从 collapsedTopPx 移动到屏幕顶端。
                            // 这就是"当前几何下"的理论锚点，会随底栏高度/手势栏 inset
                            // 变化；它只用于绘制插值，不用于 progress（见 progress 注释）。
                            val expandedAnchorPx: Float
                                get() = collapsedTopPx
                            override val progress: Float
                                get() {
                                    val currentOffset = if (dragActive.value) {
                                        dragOffsetY.floatValue
                                    } else {
                                        offsetY.value
                                    }
                                    // 分母用"offsetY 实际能达到的最大值"，即展开完成时
                                    // 记录下的锚点，而不是实时的 expandedAnchorPx。
                                    //
                                    // 原因（真机实测的根因）：底栏高度在展开完成后才稳定，
                                    // expandedAnchorPx 会从 2281 跳到 2346。而 offsetY 是
                                    // 按旧锚点 2281 收敛的，于是 offsetY/实时锚点 永远停在
                                    // 0.9723——播放器差 65px 没铺满、封面也差一点没落位，
                                    // 交回静态封面时往上跳一下。
                                    // offsetY 的上界与记录下来的锚点始终一致，用它作分母，
                                    // 展开完成时 p 恒等于 1，收起时恒等于 0。
                                    val denom = expandedAnchorPxSnapshot.floatValue
                                    return if (denom <= 0f) 0f
                                    else (currentOffset / denom).coerceIn(0f, 1f)
                                }
                            val currentBottomPx: Float
                                get() {
                                    // 底边与顶边用同一条 progress 直通，不再叠加二次平滑：
                                    // smoothStep 两端速度为 0，会让底边在起步/收尾时"冻住"。
                                    return collapsedBottomPx +
                                            (parentHeight.intValue.toFloat() - collapsedBottomPx) * progress
                                }
                            // 迷你内容与播放页互补（恒和为 1），两者都走完整段行程。
                            // 参考 Flamingo 源码：迷你条是整块幕布按 1-progress 淡出，
                            // 提前在前 1/10 行程归零会让前段像"已经做完"，中段只剩边缘在爬。
                            val miniAlpha: Float
                                get() = 1f - progress
                            // 播放页随行程连续显现，与 miniAlpha 互补，不留"内容先落地"的空档。
                            val playerAlpha: Float
                                get() = progress
                            // 左右边与上下边共享同一条 progress：四边在 progress=1 同时抵达屏幕边缘。
                            val insetProgress: Float
                                get() = progress
                            // 毛玻璃随行程线性收敛，不再在 70% 就把模糊化完。
                            val opticFade: Float
                                get() = progress
                            // 描边在 progress 0.5 之前淡到 0：0.5 处 backdrop 会按性能门禁
                            // 硬切 highlight，若那时描边仍接近满不透明度会产生可见跳变。
                            val edgeFade: Float
                                get() = smoothStep(0.30f, 0.50f, progress)

                            // 主页面缩放直接复用播放器 progress 时间线
                            val mainContainerCardScale
                                get() = 1f - 0.07f * progress
                            val pageScale
                                get() = mainContainerCardScale

                            // 顶边驱动，按当前底部 inset 反推壳高度
                            val shellTopPx: Float
                                get() = lerp(collapsedTopPx, 0f, progress)
                            override val shellBottomInset: Float
                                get() = parentHeight.intValue.toFloat() - currentBottomPx
                            override val shellHeightPx: Float
                                get() = (parentHeight.intValue.toFloat() - shellTopPx - shellBottomInset)
                                    .coerceAtLeast(miniRect.height)

                            val shellWidthPx: Float
                                get() = parentWidth.intValue.toFloat() - shellLeftInsetPx - shellRightInsetPx
                            override val shellLeftInsetPx: Float
                                get() = if (parentWidth.intValue <= 0) 0f
                                    else miniRect.left * (1f - insetProgress)
                            override val shellRightInsetPx: Float
                                get() = if (parentWidth.intValue <= 0) 0f
                                    else (parentWidth.intValue - miniRect.right) * (1f - insetProgress)
                            val shellHorizontalInsetPx: Float
                                get() = shellLeftInsetPx + shellRightInsetPx

                            // shellRadius：动画全程从胶囊半径长到"屏幕圆角"，动画结束落位后才切
                            // 直角（真全屏）。落位判据见 shellRadiusPx：不能只押"动画结束"信号，
                            // 否则信号一卡住，全屏就永久停在屏幕圆角上（真机截图：四角白色楔形 150px）。
                            override val shellRadius: Float
                                get() = with(density) {
                                    val target = shellRadiusPx(
                                        progress = progress,
                                        collapsedRadiusPx = miniRect.height / 2f - 0.5f.dp.toPx(),
                                        screenCornerPx = screenCornerPx.value,
                                        dragActive = dragActive.value,
                                        motionJobActive = playerMotionJob.value != null,
                                        offsetPx = offsetY.value,
                                        anchorPx = expandedAnchorPxSnapshot.floatValue,
                                    )
                                    // 壳很矮（收起态）时半径不能超过一半高度/宽度，否则圆角退化。
                                    val heightClamp = shellHeightPx / 2f - 0.5f.dp.toPx()
                                    val widthClamp = shellWidthPx / 2f - 0.5f.dp.toPx()
                                    minOf(target, heightClamp, widthClamp).coerceAtLeast(0f)
                                }
                        }
                        val bottomSheetConfigState = rememberUpdatedState(yosBottomSheetConfig)

                        fun syncBottomChromePlayerBusy() {
                            bottomChrome.setPlayerBusy(
                                dragActive.value || playerMotionJob.value != null || offsetY.value > 0.5f
                            )
                        }
                        LaunchedEffect(bottomChrome) {
                            snapshotFlow {
                                dragActive.value || playerMotionJob.value != null || offsetY.value > 0.5f
                            }.collect { bottomChrome.setPlayerBusy(it) }
                        }
                        LaunchedEffect(bottomChrome) {
                            snapshotFlow {
                                val cfg = bottomSheetConfigState.value
                                cfg.progress >= 0.99f && !dragActive.value && playerMotionJob.value == null
                            }.distinctUntilChanged().collect { fullyExpanded ->
                                if (fullyExpanded && bottomChrome.settleToTargetIfBusy()) {
                                    // 等一帧让 miniRectState 按落定后的 bottomChromeProgress 重算新锚点，
                                    // 再无跳变地重锚 offsetY 与 expandedAnchorPxSnapshot，确保后续下拉/点关从精确 1.0 起步。
                                    withFrameNanos { }
                                    val settledAnchor = yosBottomSheetConfig.expandedAnchorPx
                                    if (settledAnchor > 0f && !dragActive.value && playerMotionJob.value == null) {
                                        expandedAnchorPxSnapshot.floatValue = settledAnchor
                                        offsetY.updateBounds(0f, settledAnchor)
                                        offsetY.snapTo(settledAnchor)
                                    }
                                }
                            }
                        }

                        suspend fun waitForMorphHandoff(target: Float) {
                            var previousRect: Rect? = null
                            var previousAnchor = yosBottomSheetConfig.expandedAnchorPx
                            var stableFrames = 0
                            val endpointRect = {
                                if (target >= 0.5f) {
                                    // 展开落点 = 当前页的真实封面。Album 页的大封面节点可用；
                                    // 歌词/播放列表/评论页它随页面离开组合而不可用，按当前排版退化为
                                    // 底部 48dp 小封面（bottomBar）或顶栏 69dp 小封面（bar）。
                                    val activeBarCoords = if (
                                        SettingsLibrary.nowPlayingLyricLayoutStyle ==
                                            yos.music.player.data.libraries.NowPlayingLyricLayoutStyle.BottomHeader
                                    ) {
                                        coverGeometry.bottomBar ?: coverGeometry.bar
                                    } else {
                                        coverGeometry.bar
                                    }
                                    localRect(coverGeometry.hero, coverGeometry.album)
                                        ?: localRect(coverGeometry.hero, activeBarCoords)
                                } else {
                                    localRect(coverGeometry.hero, coverGeometry.mini)
                                }
                            }
                            morphHandoffRect.value = endpointRect()
                            repeat(8) {
                                withFrameNanos { }
                                val anchorNow = yosBottomSheetConfig.expandedAnchorPx
                                val rectNow = endpointRect()
                                val anchorStable = abs(anchorNow - previousAnchor) <= 0.5f
                                val rectStable = previousRect != null && rectNow != null &&
                                        abs(rectNow.left - previousRect!!.left) <= 0.5f &&
                                        abs(rectNow.top - previousRect!!.top) <= 0.5f &&
                                        abs(rectNow.width - previousRect!!.width) <= 0.5f &&
                                        abs(rectNow.height - previousRect!!.height) <= 0.5f
                                morphHandoffRect.value = rectNow
                                if (!anchorStable) {
                                    offsetY.updateBounds(0f, anchorNow)
                                    expandedAnchorPxSnapshot.floatValue = anchorNow
                                    offsetY.snapTo(target * anchorNow)
                                    stableFrames = 0
                                } else if (rectStable) {
                                    stableFrames++
                                } else {
                                    stableFrames = 0
                                }
                                previousAnchor = anchorNow
                                previousRect = rectNow
                                if (stableFrames >= 2) return
                            }
                        }

                        fun animatePlayerTo(
                            targetProgress: Float,
                            initialVelocity: Float = 0f,
                            startOffset: Float? = null
                        ) {
                            bottomChrome.setPlayerBusy(true)
                            playerMotionJob.value?.cancel()
                            morphProgressOverride.value = null
                            morphHandoffRect.value = null
                            playerMotionJob.value = scope.launch {
                                val target = targetProgress.coerceIn(0f, 1f)
                                try {
                                    val anchor = yosBottomSheetConfig.expandedAnchorPx
                                    if (anchor <= 0f) return@launch
                                    // TEMP 诊断：区分"拖拽起步"与"点按/返回键落位"两条路径。
                                    if (BuildConfig.DEBUG) {
                                        android.util.Log.d(
                                            "MorphGeo",
                                            "ANIMATE_TO target=%.2f from=%.3f v=%.0f".format(
                                                target,
                                                (offsetY.value / anchor).coerceIn(0f, 1f),
                                                initialVelocity
                                            )
                                        )
                                    }
                                    offsetY.updateBounds(0f, anchor)
                                    expandedAnchorPxSnapshot.floatValue = anchor
                                    if (startOffset != null) {
                                        offsetY.snapTo(startOffset.coerceIn(0f, anchor))
                                    }
                                    offsetY.animateTo(
                                        targetValue = target * anchor,
                                        initialVelocity = initialVelocity,
                                        animationSpec = navSpec
                                    )

                                    // 运动期间 anchor 可能因底栏/inset 变化。先把最终位置
                                    // 收敛到最新端点，再等一帧让 Album 的布局坐标提交完成；
                                    // 这一帧内 morph 仍保持接管，避免真实封面抢先向上补跳。
                                    val anchorNow = yosBottomSheetConfig.expandedAnchorPx
                                    if (anchorNow > 0f) {
                                        offsetY.updateBounds(0f, anchorNow)
                                        expandedAnchorPxSnapshot.floatValue = anchorNow
                                        offsetY.snapTo(target * anchorNow)
                                        // 端点阶段不再读取 0.999… 的实时进度：先锁住
                                        // morph 的最终几何，再等待布局/变换提交完成。
                                        morphProgressOverride.value = target
                                        waitForMorphHandoff(target)
                                    }
                                } finally {
                                    if (playerMotionJob.value === coroutineContext[Job]) {
                                        morphProgressOverride.value = null
                                        morphHandoffRect.value = null
                                        playerMotionJob.value = null
                                        syncBottomChromePlayerBusy()
                                    }
                                }
                            }
                        }


                        // 播放页歌手名 → 艺人主页：在**用户当前所在的房子**（Tab）内
                        // push ArtistDetail，再收回播放页——收回动画揭示的正是艺人页，
                        // 且系统返回自然逐层回退到打开播放页前的停留位置。
                        // 播放页侧 ArtistsTapText 已按点击位置定位具体歌手（点谁传谁）；
                        // 此处 toMultipleArtists().firstOrNull() 仅作兜底：ArtistDetail 按单个
                        // 歌手名精确解析。防抖按单层原则放在最外层导航发起方；栈顶已是同名艺人页则只收回不重复入栈。
                        val openArtistFromPlayer: (String) -> Unit = { rawName ->
                            val name = rawName.toMultipleArtists().firstOrNull()?.trim().orEmpty()
                            if (name.isNotEmpty() && name != defaultArtistsName) {
                                val topEntry = activeEntry.value
                                val alreadyThere =
                                    topEntry?.destination?.route == UI.ArtistDetailPattern &&
                                        topEntry.arguments?.getString(UI.ArtistDetailNameArg) == name
                                if (!alreadyThere) NavGuard.run {
                                    // 优先用歌曲自带的 singerid 直达艺人页（歌曲解析时已登记 hash→歌手表）。
                                    // 只传歌手名会让 ArtistDetail 退化成按名搜索，而酷狗歌手搜索不做
                                    // 繁简/译名归一化（「高橋洋子」搜不到、「高桥洋子」才命中），
                                    // 于是「歌手明明在却报未找到」。查不到 id 时才回落按名搜索（原行为）。
                                    val hash = MediaController.musicPlaying.value?.kugouHash()
                                    val performerId = hash?.let {
                                        KugouRepository.performerIdFor(it, name)
                                    }
                                    activeHouseController.navigate(
                                        UI.artistDetailRoute(
                                            artistId = performerId?.toString(),
                                            artistName = name
                                        )
                                    )
                                }
                                animatePlayerTo(0f)
                            }
                        }

                        val ltOpenPlayer = yos.music.player.data.listentogether.ListenTogetherObject.openPlayerEvent
                        LaunchedEffect(ltOpenPlayer?.first) {
                            val req = ltOpenPlayer ?: return@LaunchedEffect
                            animatePlayerTo(1f)
                            if (req.second) {
                                yos.music.player.data.listentogether.ListenTogetherObject.openRoomHub()
                            }
                        }


                        // 播放页「更多」→ 前往该歌曲专辑：与 openArtistFromPlayer 同一套收尾
                        // （在当前房子内 push，再 animatePlayerTo(0f) 收回播放页，收回动画
                        // 揭示的正是专辑页）。两条路径按曲目来源分：
                        // - 在线曲（mediaId=kugou-online-<hash>）→ 在线专辑详情页。albumId 走
                        //   歌曲身份表（解析歌曲时已登记，内存 miss 回源 MMKV，同步零网络）；
                        //   查不到才退化成按专辑名搜索一次（那一路要发网络请求，故挂 scope）。
                        // - 本地曲（无 hash）→ 本地专辑页 AlbumInfo（按 album 名索引）。
                        // 目标无从解析时只提示、**不收播放页**——否则用户被丢回列表却什么都没打开。
                        val openAlbumFromPlayer: () -> Unit = openAlbum@{
                            val music = MediaController.musicPlaying.value ?: return@openAlbum
                            val albumName = music.album?.trim().orEmpty()
                            val hash = music.kugouHash()
                            fun toastOpenFailed() {
                                Toast.makeText(context, R.string.album_open_failed, Toast.LENGTH_SHORT)
                                    .show()
                            }
                            // 栈顶已是同一张专辑时只收回，不重复入栈（与艺人入口同判据）
                            fun topIsOnlineAlbum(id: String): Boolean {
                                val top = activeEntry.value ?: return false
                                return top.destination.route == UI.OnlineAlbumDetailPattern &&
                                        top.arguments?.getString(UI.OnlineAlbumIdArg) == id
                            }
                            fun topIsLocalAlbum(name: String): Boolean {
                                val top = activeEntry.value ?: return false
                                return top.destination.route == UI.AlbumInfo &&
                                        LibraryObject.getTargetAlbumName() == name
                            }

                            // 在线专辑：先把首屏快照塞进 holder（详情页取不到就渲染「未选中专辑」）
                            fun navigateOnlineAlbum(albumId: String, name: String, cover: String) {
                                if (topIsOnlineAlbum(albumId)) {
                                    animatePlayerTo(0f)
                                    return
                                }
                                OnlineAlbumObject.setSelected(
                                    KugouNewAlbum(
                                        albumId = albumId,
                                        name = name,
                                        singerName = music.artistsName
                                            ?.trim()
                                            ?.takeIf { it != defaultArtistsName }
                                            .orEmpty(),
                                        coverUrl = cover,
                                        // 首屏未知，交给详情页/歌曲列表回填
                                        songCount = 0,
                                        publishTime = null
                                    )
                                )
                                // 来源歌手：让详情页背景从该歌手色起渐（与艺人入口一致）
                                val sourceArtistId = hash?.let { h ->
                                    music.artistsList?.firstOrNull()?.trim()?.let { n ->
                                        KugouRepository.performerIdFor(h, n)?.toString()
                                    }
                                }
                                NavGuard.run {
                                    activeHouseController.navigate(
                                        UI.onlineAlbumRoute(albumId, sourceArtistId)
                                    )
                                }
                                animatePlayerTo(0f)
                            }

                            if (hash == null) {
                                // ---------- 本地曲 ----------
                                // 空专辑名 / 索引里查不到该专辑都会让 AlbumInfo 落到提示页或
                                // songs.first() 越界，直接就地提示。
                                if (albumName.isEmpty() || MusicLibrary.Album[albumName].isEmpty()) {
                                    toastOpenFailed()
                                    return@openAlbum
                                }
                                if (!topIsLocalAlbum(albumName)) {
                                    LibraryObject.setTargetAlbumName(albumName)
                                    NavGuard.run { activeHouseController.navigate(UI.AlbumInfo) }
                                }
                                animatePlayerTo(0f)
                            } else {
                                // ---------- 在线曲 ----------
                                val cover = music.thumb?.toString().orEmpty()
                                val knownId = KugouRepository.songIdentityFor(hash)
                                    ?.albumId
                                    ?.takeIf { it > 0 }
                                    ?.toString()
                                if (knownId != null) {
                                    if (albumName.isNotEmpty()) {
                                        navigateOnlineAlbum(knownId, albumName, cover)
                                    } else {
                                        // 搜索来源的曲目没有专辑名：先补一次详情，
                                        // 否则详情页首帧标题是空白的
                                        scope.launch {
                                            val detail = KugouRepository
                                                .getAlbumDetail(knownId)
                                                .getOrNull()
                                            navigateOnlineAlbum(
                                                albumId = knownId,
                                                name = detail?.name?.takeIf { it.isNotBlank() }
                                                    .orEmpty(),
                                                cover = detail?.coverUrl
                                                    ?.takeIf { it.isNotBlank() }
                                                    ?: cover
                                            )
                                        }
                                    }
                                } else if (albumName.isEmpty()) {
                                    toastOpenFailed()
                                } else {
                                    // 身份表没登记（老版本解析的歌）：按专辑名搜索一次
                                    scope.launch {
                                        val resolved = KugouRepository
                                            .searchAlbumIdByName(albumName)
                                            .getOrNull()
                                        if (resolved.isNullOrBlank()) {
                                            toastOpenFailed()
                                        } else {
                                            navigateOnlineAlbum(resolved, albumName, cover)
                                        }
                                    }
                                }
                            }
                        }


                        // 均衡器属于当前 Tab 的共享设置图；收回播放页后仍能原地试听。
                        val openEqualizerFromPlayer: () -> Unit = {
                            NavGuard.run {
                                activeHouseController.navigate(UI.Settings.Equalizer) {
                                    launchSingleTop = true
                                }
                            }
                            animatePlayerTo(0f)
                        }
                        // 评论「去登录」同样在当前房子里导航，再收回播放页。
                        val openLoginFromPlayer: () -> Unit = {
                            NavGuard.run {
                                activeHouseController.navigate(UI.Settings.KugouLogin)
                            }
                            animatePlayerTo(0f)
                        }

                        // 风控（20028）说明框：状态驱动，单点挂载。真正的滑块由根组合的
                        // KugouVerifyCaptchaDialog 负责（pendingCaptcha 驱动），这里只发起。
                        yos.music.player.ui.widgets.basic.PlaybackBlockPrompt(
                            onOpenLogin = openLoginFromPlayer,
                            onRetry = {
                                yos.music.player.code.MediaController.retryCurrentPlayback("block_retry")
                            },
                            onVerified = {
                                yos.music.player.code.MediaController.resumeAfterVerified()
                            }
                        )

                        val showNowPlaying = remember("MainActivity_showNowPlaying") {
                            derivedStateOf {
                                // 对齐参考 Flamingo 源码的 menuAlpha < 0.3（即 progress > 0.7）：
                                // 系统栏配色/常亮切换移到行程后段，前段仍在形变中不做硬切换。
                                yosBottomSheetConfig.progress > 0.70f
                            }
                        }
                        val miniPlayerVisible = remember("MainActivity_miniPlayerVisible") {
                            derivedStateOf { yosBottomSheetConfig.progress < 0.16f }
                        }
                        // HDR 窗口只随播放壳展开：歌词页之外没有 HDR 内容，全应用常开只会
                        // 白白提背光耗电。门禁带滞回且自成小节点，避免整块外壳跟着重组。
                        LyricHdrWindowGate(progress = { yosBottomSheetConfig.progress })
                        // 播放页自动隐藏状态栏（设置项开关）。与 HDR 同一范式的窗口属性门禁：
                        // 阈值带滞回且自成小节点，避免整块外壳跟着重组。隐藏期间顶部 inset
                        // 由 RawWindowInsets 钉住，播放页内容位置一个像素都不动。
                        StatusBarAutoHideWindowGate(progress = { yosBottomSheetConfig.progress })

                        // hideAppChrome 是组合期的普通 Boolean；derivedStateOf 的闭包只捕获
                        // 创建时的值，必须经 rememberUpdatedState 转成 State 才能在 lambda 内
                        // 读到最新值（否则切页后门禁永远停在首次组合的结果）。
                        val hideAppChromeState = rememberUpdatedState(hideAppChrome)
                        val galleryVisibleState = rememberUpdatedState(galleryVisible)
                        val miniContentInteractive = remember("MainActivity_miniContentInteractive") {
                            // 全屏沉浸页（音乐画廊）或搜索输入态隐藏了迷你条：即使 progress 恰好在收起区间，
                            // 也不能让不可见的迷你条继续吃掉点击。
                            derivedStateOf {
                                yosBottomSheetConfig.progress < 0.10f &&
                                    !hideAppChromeState.value &&
                                    !galleryVisibleState.value &&
                                    !miniHiddenSettled &&
                                    !hideChromeForSearchInputState.value
                            }
                        }
                        val compactNavigationInteractive = remember("MainActivity_compactNavigationInteractive") {
                            derivedStateOf {
                                !dragActive.value &&
                                    playerMotionJob.value == null &&
                                    bottomSheetConfigState.value.progress <= 0.001f &&
                                    !hideAppChromeState.value &&
                                    !hideBottomBarOnlyState.value &&
                                    !hideChromeForSearchInputState.value
                            }
                        }
                        val pageScale = remember("MainActivity_pageScale") {
                            derivedStateOf { yosBottomSheetConfig.pageScale }
                        }
                        // 页面卡片圆角生命周期：只在播放壳**形变进行中**（拖拽占用或运动 Job
                        // 存活）启用"屏幕圆角"设定值，配合推远缩放做卡片后退；两端静止态（收起、
                        // 全屏落位）一律直角——全屏播放页四周不再被圆角裁掉（截图验证的就是这条）。
                        // 展开落位时页面被壳完全盖住，切回直角不产生可见跳变；收起落位时页面已
                        // 回到 scale=1 铺满，与直角一致。信号全部来自动画生命周期，无 delay。
                        val pageCorner = remember("MainActivity_pageCorner") {
                            derivedStateOf {
                                if (dragActive.value || playerMotionJob.value != null) {
                                    screenCorner.value
                                } else {
                                    0.dp
                                }
                            }
                        }

                        val nowPageNowPlaying =
                            rememberSaveable(key = "MainActivity_nowPageNowPlaying") {
                                mutableStateOf(Album)
                            }
                        // 歌词页无操作 3 秒自动降 60Hz（设置项默认开启）。与 HDR / 自动隐藏状态栏
                        // 同范式的 Activity 级窗口属性门禁，触摸按下时在 dispatchTouchEvent 内同步恢复高刷。
                        LyricIdleRefreshRateWindowGate(
                            progress = { yosBottomSheetConfig.progress },
                            currentPage = { nowPageNowPlaying.value },
                            shellTransitionActive = { dragActive.value || playerMotionJob.value != null },
                            touchTracker = lyricIdleTouchTracker,
                        )

                        // 封面单层接管绘制（唯一封面权威）。
                        //
                        // 关键：本状态是"隐藏所有真实封面节点"与"封面层绘制"的**唯一**依据。
                        // 所有消费点（大封面 alpha、顶栏 69dp 封面 alpha、迷你封面 alpha、
                        // 封面层 active）读的都是这一个值，因此不可能出现"原封面已隐藏、
                        // 封面层又没画"的空窗，也不可能同帧画两张。
                        //
                        // 判据取**过渡生命周期**：外壳拖拽/展开收起运动 Job 存活，
                        // 或页面封面进度 q 正在动画（大封面 ↔ 顶栏 69dp 小封面切换）。
                        //   · 运动 Job 在 finally 里清空（与 pageCorner 用的是同一个信号，
                        //     那个已经在真机验证过），所以落位后一定翻回 false，
                        //     封面随即交回真实的静态节点。
                        //
                        // 绝不能再叠加 progress 区间判断（曾经的写法）：
                        // progress 落位后停在 0.9999911（anchor 会漂），永远进不了
                        // "progress < 0.98" 这个退出条件，于是布尔值永久卡在 true——
                        // 大封面被永久隐藏、封面层永久在上层画，表现就是
                        // 封面停在运动态、播放/暂停时下方真实封面缩放看不见（手机实测）。
                        // 这也印证了项目既有经验：落位判断不能用 progress==1 这类数值阈值。
                        //
                        // 竖屏不再限制当前页：歌词/队列页的封面端点就是顶栏 69dp 小封面
                        // （geometry.bar），由同一层按 q 在 bar↔album 间插值；横屏左列封面
                        // 在所有子页面均常驻，几何端点相同，故横屏不限制当前页。
                        // 几何已就绪，避免首帧用错落点。

                        // 页面封面进度 q：0=小封面栏（顶部 69dp 或底部 48dp），
                        // 1=大封面（Album 页）。与标题/按钮共享元素同款 spring，保证封面
                        // 与文字同拍。由 nowPageNowPlaying 驱动，纯绘制期读取。
                        val coverPageProgress = remember("MainActivity_coverPageProgress") {
                            Animatable(if (nowPageNowPlaying.value == Album) 1f else 0f)
                        }
                        LaunchedEffect(nowPageNowPlaying.value) {
                            coverPageProgress.animateTo(
                                targetValue = if (nowPageNowPlaying.value == Album) 1f else 0f,
                                animationSpec = coverMorphSpring
                            )
                        }

                        // 小封面栏位置进度：0=顶部 69dp（经典顶部排版），
                        // 1=底部 48dp（「底部信息栏」排版：歌词、播放列表、评论区统一常驻底部）。
                        val useBottomHeaderLayout =
                            SettingsLibrary.nowPlayingLyricLayoutStyle ==
                                yos.music.player.data.libraries.NowPlayingLyricLayoutStyle.BottomHeader
                        val barStyleProgress = remember("MainActivity_barStyleProgress") {
                            Animatable(if (useBottomHeaderLayout) 1f else 0f)
                        }
                        LaunchedEffect(useBottomHeaderLayout) {
                            barStyleProgress.snapTo(if (useBottomHeaderLayout) 1f else 0f)
                        }

                        val coverLayerActive = remember("MainActivity_coverLayerActive") {
                            derivedStateOf {
                                if (SettingsLibrary.NowplayingStaticFullScreenAlbum) {
                                    return@derivedStateOf false
                                }
                                val shellBusy = dragActive.value || playerMotionJob.value != null
                                // 页面切换：动画在跑，或 q 尚未落到目标值。后者专门覆盖
                                // LaunchedEffect 启动前的那一帧——此时 isRunning 还没翻 true，
                                // 若不接管，真实封面节点会闪出一帧（切到歌词时小封面
                                // 直接冒出，下一帧又被封面层拉到 Album 位，表现为"抽动/闪现"）。
                                val pageTarget = if (nowPageNowPlaying.value == Album) 1f else 0f
                                val pageBusy = coverPageProgress.isRunning ||
                                        kotlin.math.abs(coverPageProgress.value - pageTarget) > 0.001f
                                (shellBusy || pageBusy) &&
                                        coverGeometry.ready.value
                            }
                        }

                        val navBackdropBackground = MaterialTheme.colorScheme.background
                        // 页面底衬色：NavHost 交叉淡化时两页都半透明，底衬会以 p(1-p) 的
                        // 权重透出（p=进场页进度）。艺人域两页底色是提取色，底衬若仍是主题色
                        // 就会被「闪一下」（浅色泛白、深色泛黑）。故仅当转场两端都是艺人域页面
                        // 时，底衬才铺提取色（见 ArtistPageAppearance.transitioningBackdropColor）；
                        // 只要有一端是普通页就回退主题底——普通页自身不铺底色、直接透出底衬，
                        // 染色会让普通页整块变成提取色（艺人页 pop 回列表页时可见）。
                        // activeId 取当前 house 的活跃 entry（与底栏遮罩同源）。绘制期读取
                        // （drawBehind），转场每帧只重绘不重组。
                        val defaultPageBackground = rememberUpdatedState(navBackdropBackground)
                        val pageBackgroundActiveId = rememberUpdatedState(activeEntry.value?.id)
                        val pageBackgroundProvider: () -> Color = remember {
                            {
                                // 底衬色维持原逻辑：渐变页会把自己的底色注册进
                                // ArtistPageAppearance（见 PageGradientRoot），因此
                                // 两个渐变页互转时这里已能取到按进度混合的渐变色；
                                // 与普通页互转时回退主题底（普通页自身不铺底色）。
                                // 不要再按路由白名单直接塞渐变色——那是瞬跳。
                                ArtistPageAppearance.transitioningBackdropColor(
                                    activeId = pageBackgroundActiveId.value
                                ) ?: defaultPageBackground.value
                            }
                        }
                        val navBackdropRecorded = remember {
                            object {
                                var recorded = false
                                var epoch = 0
                            }
                        }
                        val navBackdropRecordEpoch: () -> Int = remember(navBackdropRecorded) {
                            { navBackdropRecorded.epoch }
                        }
                        // 默认 DefaultOnDraw 使 Glasmio LayerBackdrop.recordsContent == true，
                        // 配合 NavPageVisual 的 conditionalLayerBackdrop(..., reuseContent = true) 实现全屏单遍录制并直绘上屏，
                        // 避免每帧滚动把整棵 AppTabsShell 与嵌套顶栏 backdrop 重复绘制两遍。
                        val navBackdrop = rememberLayerBackdrop()
                        val cleanBackdropHost = remember("MainActivity_cleanBackdropHost") {
                            yos.music.player.ui.widgets.basic.SonifyActiveContentBackdropHost()
                        }
                        val navigationHeaderHost = yos.music.player.ui.widgets.basic.rememberSonifyHeaderHostState()
                        val anyHouseTransitioning = remember("MainActivity_anyHouseTransitioning") {
                            mutableStateOf(false)
                        }
                        // 追踪上次已落定的 Tab，避免点击切换 Tab 的第 0 帧（AppTabsShell SideEffect 尚未跑完前）
                        // 提前命中新 Tab 的纯净层引发 1 帧闪烁。
                        val lastSettledHouse = remember("MainActivity_lastSettledHouse") {
                            mutableStateOf(selectedHouse.value)
                        }
                        LaunchedEffect(selectedHouse.value, anyHouseTransitioning.value) {
                            if (!anyHouseTransitioning.value && lastSettledHouse.value != selectedHouse.value) {
                                lastSettledHouse.value = selectedHouse.value
                            }
                        }
                        val activeCleanBackdrop by remember(
                            cleanBackdropHost,
                            anyHouseTransitioning,
                            lastSettledHouse,
                            selectedHouse,
                            rootEntry,
                            activeEntry,
                        ) {
                            derivedStateOf {
                                val houseSwitchingFirstFrame = lastSettledHouse.value != selectedHouse.value
                                val steadyState = !hideAppChromeState.value &&
                                    !hideChromeForSearchInputState.value &&
                                    !dragActive.value &&
                                    playerMotionJob.value == null &&
                                    bottomSheetConfigState.value.progress <= 0.001f &&
                                    !yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning &&
                                    !yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isAnyTransitioning &&
                                    !anyHouseTransitioning.value &&
                                    !houseSwitchingFirstFrame
                                if (!steadyState) {
                                    null
                                } else {
                                    val rootRoute = rootEntry.value?.destination?.route
                                    val inRootRoute = rootRoute != null && rootRoute != "shared_empty"
                                    val expectedEntryId = if (inRootRoute) {
                                        rootEntry.value?.id
                                    } else {
                                        activeEntry.value?.id
                                    }
                                    cleanBackdropHost.resolve(
                                        inRootRoute = inRootRoute,
                                        expectedEntryId = expectedEntryId,
                                    )
                                }
                            }
                        }
                        // 稳态期（含平板侧栏展开/形变）从当前可见页的纯净 titleBackdrop 切片 0.5x 栅格，
                        // 将 HWUI prepareTree 从 20x 降为 ~6-7x；任意路由切换/Tab 交叉淡化/播放器展开的首帧即切回实时 navBackdrop，
                        // 配合 navBackdropRecordEpoch 杜绝旧页闪烁与采样滞后。
                        val sharedNavBackdrop = yos.music.player.ui.widgets.basic.rememberSonifyDynamicSharedBackdrop(
                            fallback = navBackdrop,
                            activeCleanSource = activeCleanBackdrop,
                            fallbackRecordEpoch = navBackdropRecordEpoch,
                        )
                        GlassDiagnostics.state(
                            "nav_backdrop",
                            "instance=${System.identityHashCode(navBackdrop)} producerAlways=${glassProbe.producerAlwaysMounted}"
                        )
                        val mvLaunchState = remember("MainActivity_mvLaunchState") {
                            yos.music.player.ui.widgets.mochi.MochiMvLaunchState()
                        }
                        val navigationContentVisible = remember("MainActivity_navigationContentVisible") {
                            derivedStateOf {
                                (bottomSheetConfigState.value.progress < 0.99f ||
                                    dragActive.value ||
                                    playerMotionJob.value != null) &&
                                    !mvLaunchState.isFullyCovered
                            }
                        }
                        YosWrapper {
                            val isNight = isFlamingoInDarkMode()
                            val mvPlayerOpen = mvLaunchState.canPop
                            val systemUiController = rememberSystemUiController()
                            LaunchedEffect(showNowPlaying.value, isNight, hideAppChrome, galleryVisible, mvPlayerOpen) {
                                if (hideAppChrome || galleryVisible || mvPlayerOpen) {
                                    // 全屏沉浸页（音乐画廊）：无论主题深浅，状态栏/导航栏图标一律纯白。
                                    // 画廊背景是深色/彩色封面糊图，深色图标（isNight=false 时的
                                    // darkIcons=true）在其上几乎不可见。
                                    systemUiController.setNavigationBarColor(
                                        Color.Transparent,
                                        darkIcons = false,
                                        navigationBarContrastEnforced = false
                                    )
                                    systemUiController.setStatusBarColor(
                                        Color.Transparent,
                                        darkIcons = false
                                    )
                                } else if (showNowPlaying.value) {
                                    systemUiController.setNavigationBarColor(
                                        Color.Transparent,
                                        darkIcons = false,
                                        navigationBarContrastEnforced = false
                                    )
                                    systemUiController.setStatusBarColor(
                                        Color.Transparent,
                                        darkIcons = false
                                    )
                                } else {
                                    systemUiController.setNavigationBarColor(
                                        color = Color.Transparent,
                                        darkIcons = !isNight,
                                        navigationBarContrastEnforced = false
                                    )
                                    systemUiController.setStatusBarColor(
                                        Color.Transparent,
                                        darkIcons = !isNight
                                    )
                                }
                            }
                            val activity = LocalContext.current as? Activity
                            val keepScreenOn = showNowPlaying.value
                            DisposableEffect(keepScreenOn) {
                                if (keepScreenOn) {
                                    activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                                }
                                onDispose {
                                    if (keepScreenOn) {
                                        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                                    }
                                }
                            }
                        }

                        // 导航区域
                        val houseItems = rememberHouseNavItems()
                        val themeGlass = LocalGlassColors.current
                        val navigationGlass = remember(galleryVisible, themeGlass) {
                            if (galleryVisible) defaultGlassColors(isDark = true, accent = themeGlass.accent)
                            else themeGlass
                        }
                        val defaultSearch = houseItems.getValue(HouseId.Search).label
                        val onHouseReselected: (HouseId) -> Unit = { house ->
                            val atHomeRoot = house == HouseId.Home &&
                                rootNavController.currentBackStackEntry?.destination?.route == "shared_empty" &&
                                homeNavController.currentBackStackEntry?.destination?.route == UI.HomePage
                            when (house) {
                                HouseId.Home -> homeNavController.popBackStack(UI.HomePage, false)
                                HouseId.Library -> libraryNavController.popBackStack(UI.Library, false)
                                HouseId.Search -> searchNavController.popBackStack(UI.Search, false)
                                HouseId.Favorites -> favoritesNavController.popBackStack(UI.Favorites, false)
                                HouseId.Gallery -> galleryNavController.popBackStack(UI.MusicGallery, false)
                            }
                            when (house) {
                                // 仅当已在主页根页时再次点击主页图标才触发全量更新；从主页子页返回根页不刷新。
                                HouseId.Home -> if (atHomeRoot) KugouSyncCoordinator.notifyDiscoveryChanged()
                                HouseId.Favorites -> KugouSyncCoordinator.notifyFavoritesChanged()
                                HouseId.Library -> {
                                    KugouSyncCoordinator.notifyPlaylistsChanged()
                                    KugouSyncCoordinator.notifyArtistsChanged()
                                }
                                HouseId.Gallery, HouseId.Search -> Unit
                            }
                        }

                        // 以下为实际显示

                        // 主界面与全屏 MV 影院的 Mochi 容器变形宿主（未打开 MV 时零组合开销）
                        yos.music.player.ui.widgets.mochi.MochiMvLaunchHost(
                            state = mvLaunchState,
                            modifier = Modifier.fillMaxSize(),
                            underContent = {
                        YosWrapper {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = Color.Black,
                                contentColor = MaterialTheme.colorScheme.onBackground
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .onSizeChanged {
                                            parentHeight.intValue = it.height
                                            parentWidth.intValue = it.width
                                        }
                                        .onGloballyPositioned { chromeWindowOrigin.value = it.localToWindow(Offset.Zero) },
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                // 底栏渐隐遮罩：下边界是屏幕底，上边界是迷你条顶边。
                                // 非 split：迷你条高 + 5dp 间隙 + 底栏高 + 手势栏 inset；
                                // split：迷你条与底栏共用底边，只算迷你条高 + 手势栏 inset。
                                // 底栏尚未测得（height==0）时先不画，避免首帧出现一块空渐变。
                                // 画廊背景铺到底，单独给控件留出实测导航高度。
                                // 遮罩高度保持不变，透明度与迷你条一起在绘制期更新，
                                // 否则 120Hz 每帧修改 bottomScrimHeight 会连带触发 MainActivity / NavPageVisual /
                                // LocalBottomOverlayHeight 整树重组。遮罩的渐隐由 NavPageVisual 在 drawBehind 绘制期直读。
                                val bottomScrimHeight = with(density) {
                                    when {
                                        hideAppChrome -> 0.dp
                                        isTabletMode -> (miniPlayerHeightPx + navBarBottomInsetPx).toDp()
                                        height.intValue <= 0 -> 0.dp
                                        else -> (
                                            miniPlayerHeightPx +
                                                (5.dp.toPx() + height.intValue) * bottomBarVisibilityState.value +
                                                navBarBottomInsetPx
                                            ).toDp()
                                    }
                                }
                                val bottomOverlayHeight = when {
                                    hideChromeForSearchInput -> 0.dp
                                    galleryVisible -> with(density) {
                                        val bar = when {
                                            isTabletMode -> 0.dp
                                            height.intValue > 0 -> height.intValue.toDp()
                                            else -> NavigationBarSurfaceHeight
                                        }
                                        navBarBottomInsetPx.toDp() + bar
                                    }
                                    else -> bottomScrimHeight
                                }
                                val playerFullyCoversScreen = remember("MainActivity_playerFullyCoversScreen") {
                                    {
                                        val cfg = bottomSheetConfigState.value
                                        val nowPlayingCovers = cfg.progress >= 0.99f &&
                                            !dragActive.value &&
                                            playerMotionJob.value == null
                                        nowPlayingCovers || mvLaunchState.isFullyCovered
                                    }
                                }
                                // 仅在 MV 剧场或搜索输入态隐藏底部/顶栏 chrome 时冻结 navBackdrop 录制；
                                // 卡片转场期（CirroTransitionTracker）不再关掉 captureEnabled：否则 NavPageVisual 退回直接 drawContent，
                                // 而旧 navBackdrop DisplayList 仍持有活 CirroNavHost 引用，反而引发全屏 2800x2000 额外绘制（2800=3）。
                                // 保持 reuseContent=true 单遍录制 + sharedNavBackdrop 0.5x 共享栅格层即可同时兼顾实时折射与零重放。
                                val mvBackdropRecordFrozen = remember("MainActivity_mvBackdropRecordFrozen") {
                                    {
                                        (mvLaunchState.isTransitioning ||
                                            hideChromeForSearchInputState.value) &&
                                            navBackdropRecorded.recorded
                                    }
                                }
                                val bottomChromeScrollHost = remember(bottomChrome) {
                                    BottomChromeScrollHost(bottomChrome) {
                                        scrollChromeEnabledState.value &&
                                            !hideAppChromeState.value &&
                                            !hideBottomBarOnlyState.value &&
                                            !galleryVisibleState.value &&
                                            !hideChromeForSearchInputState.value &&
                                            !mvLaunchState.canPop &&
                                            !dragActive.value &&
                                            playerMotionJob.value == null &&
                                            bottomSheetConfigState.value.progress <= 0.001f
                                    }
                                }
                                CompositionLocalProvider(
                                    yos.music.player.ui.widgets.basic.LocalOccludedByFullscreenPlayer provides playerFullyCoversScreen
                                ) {
                                SonifyAdaptiveSidebarHost(
                                    state = sidebarState,
                                    enabled = isTabletMode,
                                    contentBackdrop = navBackdrop,
                                    tabsBackdrop = sharedNavBackdrop,
                                    activeCleanBackdrop = activeCleanBackdrop,
                                    pageBackground = pageBackgroundProvider,
                                    fallbackRecordEpoch = navBackdropRecordEpoch,
                                    freezeExtensionBackdrop = {
                                        bottomSheetConfigState.value.progress > 0.001f ||
                                            yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isCallerTransitioning ||
                                            yos.music.player.ui.navigation.cirro.CirroTransitionTracker.isAnyTransitioning
                                    },
                                    showTopBar = !hideAppChrome && !hideChromeForSearchInput && !hideBottomBarOnly,
                                    hideSidebar = hideAppChrome,
                                    occluded = playerFullyCoversScreen,
                                    topBar = { availableWidth ->
                                        val topBarItems = remember(visibleHouses, houseItems) {
                                            val nonSearch = visibleHouses.filter { it != HouseId.Search }
                                            val resolved = nonSearch.ifEmpty { listOf(HouseId.Home) }
                                            resolved.map { house ->
                                                houseItems.houseGlasmioTabItem(house)
                                            }
                                        }
                                        CompositionLocalProvider(LocalGlassColors provides navigationGlass) {
                                            yos.music.player.ui.widgets.basic.SonifyGlasmioTabBar(
                                                items = topBarItems,
                                                selectedKey = selectedHouse.value,
                                                onSelected = { house ->
                                                    appNavigator.switchHouse(house)
                                                },
                                                onReselect = { house -> onHouseReselected(house) },
                                                onSearchClick = {
                                                    if (selectedHouse.value == HouseId.Search) {
                                                        onHouseReselected(HouseId.Search)
                                                    } else {
                                                        appNavigator.switchHouse(HouseId.Search)
                                                    }
                                                },
                                                searchKey = HouseId.Search,
                                                searchLabel = defaultSearch,
                                                onSidebarToggle = sidebarState::toggleSidebar,
                                                sidebarToggleLabel = if (sidebarState.sidebarExpanded) {
                                                    "Hide Sidebar"
                                                } else {
                                                    "Show Sidebar"
                                                },
                                                // 复用 SonifyAdaptiveSidebarHost 通过 GlasmioBackdropProvider 注入的顶部条带 0.5x 栅格 backdrop
                                                // （仅栅格化顶部 180dp，避免静止/滚动期每帧触发全屏 1400x1000 SharedGlassBackdrop.full 重绘）。
                                                modifier = Modifier
                                                    .widthIn(max = minOf(560.dp, availableWidth))
                                                    .onGloballyPositioned {
                                                        sidebarState.tabBarBounds.value = it.boundsInWindow()
                                                    },
                                            )
                                        }
                                    },
                                    sidebar = {
                                        val sidebarTabs = remember(visibleHouses, houseItems) {
                                            visibleHouses.map { house ->
                                                houseItems.houseGlasmioTabItem(house)
                                            }
                                        }
                                        SonifyTabletSidebarContent(
                                            state = sidebarState,
                                            tabs = sidebarTabs,
                                            selectedHouse = selectedHouse.value,
                                            activeRoute = activeEntry.value?.destination?.route,
                                            onSelectHouse = { house ->
                                                appNavigator.switchHouse(house)
                                            },
                                            onReselectHouse = { house -> onHouseReselected(house) },
                                            onOpenLibraryRoute = { route ->
                                                rootNavController.popBackStack("shared_empty", false)
                                                selectedHouse.value = HouseId.Library
                                                if (libraryNavController.currentDestination?.route != route) {
                                                    libraryNavController.navigate(route) {
                                                        launchSingleTop = true
                                                    }
                                                }
                                            },
                                            onOpenSettings = { appNavigator.openSettings(selectedHouse.value) },
                                            onOpenSearch = {
                                                appNavigator.switchHouse(HouseId.Search)
                                            },
                                        )
                                    },
                                ) {
                                NavPageVisual(
                                    navBackdrop = navBackdrop,
                                    pageScale = pageScale,
                                    pageCorner = pageCorner,
                                    pageBackground = pageBackgroundProvider,
                                    scrimColorProvider = scrimColorProvider,
                                    bottomScrimHeight = bottomScrimHeight,
                                    // 渐隐段 = 迷你条自身高度：屏幕底到迷你条底边是
                                    // 纯 65% 不透明，再在迷你条高度内渐隐到顶边为 0。
                                    bottomScrimFadeHeight = miniPlayerHeight,
                                    chromeProgress = bottomChromeProgress,
                                    compactScrimHeight = with(density) { (compactMiniHeightPx + navBarBottomInsetPx).toDp() },
                                    searchChromeVisibility = searchChromeVisibilityState,
                                    scrimVisibility = miniVisibility,
                                    scrimPointerEnabled = !hideMiniPlayer,
                                    backdropSuppressed = playerFullyCoversScreen,
                                    backdropRecordFrozen = mvBackdropRecordFrozen,
                                    backdropBypassed = { activeCleanBackdrop != null },
                                    headerGlassVisible = {
                                        !hideAppChromeState.value &&
                                            searchChromeVisibilityState.value > 0.01f &&
                                            bottomSheetConfigState.value.progress < 0.99f
                                    },
                                    supportsSidebar = isTabletMode,
                                    onNavBackdropRecorded = {
                                        navBackdropRecorded.recorded = true
                                        navBackdropRecorded.epoch++
                                    },
                                    contentStartInsetPx = if (isTabletMode) {
                                        { sidebarState.contentInsetPx }
                                    } else {
                                        { 0 }
                                    },
                                    pageProgress = { bottomSheetConfigState.value.progress },
                                ) {
                                    // 下拉的定位/高度上限要避开迷你条 + 底栏：把实测的底部
                                    // 遮罩高度传给房子内的所有 LiquidDropdown。
                                    CompositionLocalProvider(
                                        LocalBottomOverlayHeight provides bottomOverlayHeight,
                                        LocalBottomChromeScrollHost provides bottomChromeScrollHost,
                                        yos.music.player.ui.launch.LocalLaunchReveal provides launchReveal,
                                        yos.music.player.ui.widgets.basic.LocalSonifyActiveContentBackdropHost provides cleanBackdropHost,
                                        yos.music.player.ui.widgets.basic.LocalSonifyHeaderHost provides navigationHeaderHost,
                                    ) {
                                        Box(Modifier.fillMaxSize()) {
                                            AppTabsShell(
                                                selectedHouse = selectedHouse.value,
                                                homeController = homeNavController,
                                                libraryController = libraryNavController,
                                                searchController = searchNavController,
                                                favoritesController = favoritesNavController,
                                                galleryController = galleryNavController,
                                                navigator = appNavigator,
                                                modifier = Modifier.fillMaxSize(),
                                                probe = glassProbe,
                                                trackGradient = trackGradient,
                                                sidebarMorphing = if (isTabletMode) {
                                                    { sidebarState.isMorphing }
                                                } else {
                                                    { false }
                                                },
                                                houseTransitioningState = anyHouseTransitioning,
                                            )
                                            CompositionLocalProvider(
                                                yos.music.player.ui.widgets.basic.LocalInRootSharedNav provides true,
                                            ) {
                                                SharedNavHost(
                                                    navController = rootNavController,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                                }
                                }

                                // Navigation controls live outside the page/caller transform and its
                                // Glasmio content recording. The player and modal layers stay above them.
                                yos.music.player.ui.widgets.basic.SonifyNavigationHeader(
                                    host = navigationHeaderHost,
                                    activeHostIds = listOf(activeHouseController),
                                    backdrop = sharedNavBackdrop,
                                    modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                                        val inset = if (isTabletMode) sidebarState.contentInsetPx
                                            .coerceIn(0, (constraints.maxWidth - 1).coerceAtLeast(0)) else 0
                                        val paneWidth = (constraints.maxWidth - inset).coerceAtLeast(1)
                                        val placeable = measurable.measure(constraints.copy(
                                            minWidth = constraints.minWidth.coerceAtMost(paneWidth),
                                            maxWidth = paneWidth,
                                        ))
                                        layout(constraints.maxWidth, placeable.height) {
                                            placeable.placeRelative(inset, 0)
                                        }
                                    },
                                    visible = {
                                        !hideAppChromeState.value &&
                                            !hideChromeForSearchInputState.value &&
                                            !mvLaunchState.canPop &&
                                            bottomSheetConfigState.value.progress < 0.99f
                                    },
                                    alpha = {
                                        searchChromeVisibilityState.value *
                                            (1f - bottomSheetConfigState.value.progress).coerceIn(0f, 1f)
                                    },
                                    enabled = {
                                        bottomSheetConfigState.value.progress <= 0.001f &&
                                            !dragActive.value && !mvLaunchState.canPop
                                    },
                                )

                                // 播放壳门禁与独立阴影层：置于 NavBottomVisual / CompactBottomNavigation 之前，
                                // 确保底栏层级高于阴影、不被迷你播放器投影压暗上半部分。
                                val playerCollapsed by remember {
                                    derivedStateOf { bottomSheetConfigState.value.progress < 0.01f }
                                }
                                val suppressMiniTouch = (hideMiniPlayer || miniHiddenSettled) && playerCollapsed
                                val hidePlayerChromeFully = hideAppChrome || (playerCollapsed && miniHiddenSettled)
                                // 壳与独立投影在绘制期读取同一条曲线，不让逐帧动画触发页面重组。
                                val miniAlpha = remember(miniVisibility, bottomSheetConfigState) {
                                    {
                                        val visibility = miniVisibility.value
                                        if (visibility >= 1f) 1f
                                        else miniPlayerLayerAlpha(visibility, bottomSheetConfigState.value.progress)
                                    }
                                }
                                val miniTranslationY = remember(
                                    miniAlpha, searchChromeVisibilityState, miniPlayerHeightPx, density
                                ) {
                                    val travel = with(density) { 12.dp.toPx() }
                                    return@remember {
                                        val alpha = miniAlpha()
                                        if (alpha >= 1f) 0f else miniPlayerExitOffset(
                                            alpha = alpha,
                                            searchVisibility = searchChromeVisibilityState.value,
                                            travel = travel,
                                            searchExtra = miniPlayerHeightPx + bottomSheetConfigState.value.shellBottomInset,
                                        )
                                    }
                                }
                                val shellHasRadius = remember("MainActivity_shellHasRadius") {
                                    derivedStateOf { bottomSheetConfigState.value.shellRadius > 0f }
                                }
                                val shellShapeCache = remember(density) {
                                    object {
                                        var lastRadius = Float.NaN
                                        var lastCollapsedPill = false
                                        var shape: Shape = RectangleShape
                                        fun get(): Shape {
                                            val cfg = bottomSheetConfigState.value
                                            val r = cfg.shellRadius
                                            // 收起态迷你播放器为完整半圆胶囊（r ≈ height/2），标准 RoundedCornerShape 与超椭圆胶囊几何完全一致，
                                            // 同时返回硬件解析 Outline.Rounded，彻底消除全屏滚动/侧栏形变/歌单转场期间每帧
                                            // 1700x155 CPU SW Mask 上传与 1940x405 PlayerShellShadow 60px CPU 模糊重绘。
                                            val isCollapsedPill = cfg.progress <= 0.01f
                                            if (r != lastRadius || isCollapsedPill != lastCollapsedPill) {
                                                lastRadius = r
                                                lastCollapsedPill = isCollapsedPill
                                                shape = if (r <= 0f) {
                                                    RectangleShape
                                                } else if (isCollapsedPill) {
                                                    RoundedCornerShape(with(density) { r.toDp() })
                                                } else {
                                                    RoundedRectangle(with(density) { r.toDp() })
                                                }
                                            }
                                            return shape
                                        }
                                    }
                                }
                                val shellShapeProvider: () -> Shape = remember(shellShapeCache) {
                                    { shellShapeCache.get() }
                                }
                                // 运动期装饰层门禁的绘制期副本：在 draw 阶段读取，不新增逐帧重组。
                                val shellDecorOffForDraw by rememberUpdatedState(
                                    shellDecorationsOff(
                                        glassProbe,
                                        shellDragDisplaced.value,
                                        playerMotionJob.value != null
                                    )
                                )
                                PlayerShellShadow(
                                    configState = bottomSheetConfigState,
                                    shapeProvider = shellShapeProvider,
                                    enabled = { glassProbe.shellShadow },
                                    hasRadius = { shellHasRadius.value },
                                    motionActive = { shellDecorOffForDraw },
                                    bottomChromeProgress = bottomChromeProgress,
                                    miniAlpha = miniAlpha,
                                    miniTranslationY = miniTranslationY,
                                    miniPlayerHeightPx = miniPlayerHeightPx,
                                    modifier = Modifier
                                        .zIndex(if (hidePlayerChromeFully) -1f else 0f)
                                        .appChromeGate(hidePlayerChromeFully),
                                )

                                CompositionLocalProvider(
                                    yos.music.player.ui.launch.LocalLaunchReveal provides launchReveal,
                                    LocalGlassColors provides navigationGlass,
                                    LocalGlassContentColor provides if (galleryVisible) Color.White else LocalGlassContentColor.current,
                                ) {
                                val hideBottomBarFully = hideAppChrome || hideBottomBarFullyByAnim
                                val playerBlocksBottomBarTouch by remember {
                                    derivedStateOf {
                                        dragActive.value ||
                                            playerMotionJob.value != null ||
                                            bottomSheetConfigState.value.progress > 0.001f
                                    }
                                }
                                if (!isTabletMode) {
                                    NavBottomVisual(
                                        bottomChrome = bottomChrome,
                                        chromeProgress = bottomChromeProgress,
                                        chromeProgressState = bottomChromeProgressState,
                                        expandedNavigationBounds = expandedNavigationBounds,
                                        compactTargetBounds = {
                                            bottomChromeMiniRect(
                                                width = parentWidth.intValue.toFloat(),
                                                height = parentHeight.intValue.toFloat(),
                                                expandedNavigationWidth = bottomBarWidthPx.intValue.toFloat(),
                                                expandedNavigationHeight = height.intValue.toFloat(),
                                                navigationInset = navBarBottomInsetPx.toFloat(),
                                                miniHeight = miniPlayerHeightPx,
                                                split = false,
                                                gap = with(density) { 5.dp.toPx() },
                                                compactGap = with(density) { 8.dp.toPx() },
                                                progress = 1f,
                                                compactHeight = compactMiniHeightPx,
                                                splitBarFraction = 0.30f,
                                                bottomBarVisibility = 1f,
                                                compactEdgeInset = compactEdgeInsetPx,
                                            ).translate(chromeWindowOrigin.value)
                                        },
                                        chromeGate = Modifier
                                            .zIndex(if (hideBottomBarFully) -1f else 0f)
                                            .appChromeGate(hideBottomBarFully),
                                        chromePointerGate = Modifier.appChromePointerGate(
                                            hideAppChrome ||
                                                hideBottomBarOnly ||
                                                hideChromeForSearchInput ||
                                                playerBlocksBottomBarTouch
                                        ),
                                        navBackdrop = sharedNavBackdrop,
                                        visibleHouses = visibleHouses,
                                        bottomBarVisibility = bottomBarVisibilityState,
                                        searchChromeVisibility = searchChromeVisibilityState,
                                        hideBottomBarOnly = hideBottomBarOnly || hideChromeForSearchInput,
                                        navBarBottomInsetPx = navBarBottomInsetPx.toFloat(),
                                        selectedHouse = { selectedHouse.value },
                                        onHouseSelected = { house -> appNavigator.switchHouse(house) },
                                        onHouseReselected = onHouseReselected,
                                        houseItems = houseItems,
                                        bottomBarWidthPx = bottomBarWidthPx,
                                        height = height,
                                        isPhonePortrait = isPhonePortrait,
                                        compactButtonSize = compactMiniHeight,
                                        glassProbe = glassProbe,
                                        playerProgress = { bottomSheetConfigState.value.progress },
                                        occluded = playerFullyCoversScreen,
                                        freezeSample = searchChromeGlassFrozen,
                                    )
                                }
                                }

                        // 播放条&播放界面
                        YosWrapper {
                            // 底栏经 navigationBarsPadding 抬离手势栏，播放条的上移量
                            // 必须同样包含手势栏高度，否则会盖住底栏顶部
                            val navBarBottomInset = rawNavigationBarsBottomPx()

                                YosWrapper {
                                    // 迷你条高度直读外层 miniPlayerHeightPx（MainActivity.kt:342）：
                                    // 它随 screenWidthDp 分档（宽屏 62dp / 手机竖屏 43dp），横竖屏切换时
                                    // 由 LocalConfiguration 重组更新。此处曾用 remember("…") 常量键再存一份，
                                    // 在 configChanges 不重建 Activity 的前提下会把首次组合的值（横屏 62dp）
                                    // 永久钉死，导致切回竖屏后壳高度下限仍按横屏取值、迷你条厚度不回落。
                                    val color = Color.White withNight Color(0xFF1C1C1E)
                                    val hazeSurfaceAlpha = if (isFlamingoInDarkMode()) 0.55f else 0.85f


                                    LaunchedEffect(
                                        parentHeight.intValue,
                                        height.intValue,
                                        navBarBottomInsetPx,
                                        miniPlayerHeightPx,
                                        compactMiniHeightPx,
                                        isTabletMode,
                                        isPhonePortrait,
                                        bottomBarVisibilitySettled
                                    ) {
                                        if (!bottomBarVisibilitySettled) return@LaunchedEffect
                                        val newAnchor = yosBottomSheetConfig.expandedAnchorPx
                                        if (newAnchor <= 0f) return@LaunchedEffect
                                        val committed = expandedAnchorPxSnapshot.floatValue
                                        val currentProgress = when {
                                            offsetY.value <= 0.5f || committed <= 0f -> 0f
                                            offsetY.value >= committed - 0.5f -> 1f
                                            else -> (offsetY.value / committed).coerceIn(0f, 1f)
                                        }
                                        // 运动进行中绝不能 snap：snapTo 会取消正在跑的
                                        // animateTo，把动画直接钉死在半途。真机实测：
                                        // 展开途中 anchor 因底栏高度变化被重算，本 effect
                                        // 触发 snapTo → 动画被取消 → progress 永久停在
                                        // 0.9723（offsetY=2281.25 / anchor=2346.25），
                                        // 播放器差 65px 没铺满，封面交回静态节点时往上跳一下。
                                        // 运动期间只更新 bounds，位移由 animatePlayerTo / settleFromDrag
                                        // 结尾的落位校正用当前 anchor 统一收敛到精确端点。
                                        if (dragActive.value || playerMotionJob.value != null) {
                                            offsetY.updateBounds(0f, newAnchor)
                                            return@LaunchedEffect
                                        }
                                        expandedAnchorPxSnapshot.floatValue = newAnchor
                                        offsetY.updateBounds(0f, newAnchor)
                                        offsetY.snapTo(currentProgress * newAnchor)
                                    }

                                    val shellNestedScroll = remember {
                                        object : NestedScrollConnection {
                                            override fun onPreScroll(
                                                available: Offset,
                                                source: NestedScrollSource
                                            ): Offset {
                                                // PlayerShell 的 pointerInput 是唯一拖拽写入入口。
                                                // nested scroll 不再异步修改 offsetY，避免双路径竞争。
                                                return Offset.Zero
                                            }

                                            override fun onPostScroll(
                                                consumed: Offset,
                                                available: Offset,
                                                source: NestedScrollSource
                                            ): Offset {
                                                return Offset.Zero
                                            }

                                            override suspend fun onPostFling(
                                                consumed: Velocity,
                                                available: Velocity
                                            ): Velocity {
                                                // 子歌词/播放列表到达边界后的剩余 fling 仍属于子列表。
                                                // 不把它误判成 PlayerShell 的收起/展开手势，否则快速甩到顶部
                                                // 会把全屏播放器错误收缩成迷你播放器；由子列表自行回弹。
                                                return Velocity.Zero
                                            }
                                        }
                                    }

                                    /*.graphicsLayer {
                                        if (yosBottomSheetConfig.barShowCorner) {
                                            shadowElevation = 7.5.dp.toPx()
                                            spotShadowColor = Color.Black.copy(alpha = 0.2f)

                                            *//*compositingStrategy =
                                                        CompositingStrategy.Offscreen*//*
                                                }
                                            }*/
                                    /*.drawWithContent {
                                        drawContent()
                                        drawOutline(
                                            outline = navShape.createOutline(size, layoutDirection, this),
                                            color = color.copy(alpha = yosBottomSheetConfig.menuAlpha),
                                            style = Stroke(width = 0.3.dp.toPx())
                                        )
                                    }*/

                                                                        // 直读全局单例，不能用 rememberSaveable 包：状态恢复时它会用
                                        // "上次保存的布尔值"新建局部副本，与真身永久脱钩——服务端
                                        // onIsPlayingChanged 只写全局，播放页按钮就会停在旧值
                                        // （队末自然停止后"播放页显示在播、迷你条显示暂停"的根因）。
                                        val isPlaying = MediaViewModelObject.isPlaying

                                    // 全屏播放器宿主：尺寸与父容器一致，并随 Shell 顶边连续展开。
                                    // 展开/关闭动画期间，外壳表面统一为纯色过渡层，液态玻璃与
                                    // Haze 两种材质都采用；动画期不做模糊采样，静止后恢复各自材质。
                                    // "动画中" = 壳真实位移中：拖拽发生过位移（shellDragDisplaced）
                                    // 或落位动画在跑（playerMotionJob）。不能用 dragActive——它
                                    // 在手指一接管就置 true，按住不动/朝顶死方向拉时壳没有位移，
                                    // 材质不该切换。
                                    // 过渡层颜色与不透明度均跟随迷你条区域的底栏渐隐遮罩
                                    // （scrimColorProvider + bottomScrimAlpha）：默认主题下仍是
                                    // 白/黑 + 0.65，艺人页会随页面取色混合，动画覆盖层与迷你条
                                    // 周围环境观感一致（取值见下方 drawBehind）。
                                    val shellAnimating = shellDragDisplaced.value ||
                                        playerMotionJob.value != null
                                    // 盖层 alpha：进入动画期**直切打满**（绘制期读 1，与表面/背景停画门禁同帧生效）；
                                    // 退回静止时保留 0.2s 淡出（Animatable 从 1 渐到 0，露出原材质）。
                                    val shellFillAnim = remember("MainActivity_shellFillAnim") {
                                        Animatable(0f)
                                    }
                                    LaunchedEffect(shellAnimating) {
                                        if (shellAnimating) {
                                            shellFillAnim.snapTo(1f)
                                        } else {
                                            shellFillAnim.animateTo(0f, tween(durationMillis = 200))
                                        }
                                    }
                                    val shellAnimatingForDraw by rememberUpdatedState(shellAnimating)
                                    val shellFillAnimForDraw = remember(shellFillAnim) { shellFillAnim }
                                    val showAnimFill = remember("MainActivity_showAnimFill") {
                                        derivedStateOf {
                                            shellAnimatingForDraw || shellFillAnim.value > 0.001f
                                        }
                                    }
                                    val velocityThreshold = with(density) { 300.dp.toPx() }

                                    fun settleFromDrag(releaseVelocity: Float?) {
                                        val anchor = bottomSheetConfigState.value.expandedAnchorPx
                                        if (anchor <= 0f) {
                                            // 几何未就绪时也必须交还拖拽占用：dragActive 只在
                                            // 本函数的两条路径里清零，这里早退不清就会永久卡在
                                            // true，而 shellRadius 的落位判据把 !dragActive 当作
                                            // 必要条件——卡住就等于全屏永远不切直角。
                                            dragActive.value = false
                                            syncBottomChromePlayerBusy()
                                            return
                                        }
                                        val finalOffset = dragOffsetY.floatValue.coerceIn(0f, anchor)
                                        val plan = resolvePlayerDragSettlePlan(
                                            finalOffsetPx = finalOffset,
                                            currentOffsetPx = offsetY.value,
                                            anchorPx = anchor,
                                            committedAnchorPx = expandedAnchorPxSnapshot.floatValue,
                                            releaseVelocity = releaseVelocity,
                                            velocityThreshold = velocityThreshold,
                                        )
                                        val target = plan.targetProgress

                                        // 只有"拖拽终点与 offsetY 当前值都已停在目标端点"时才允许空转短路
                                        // （例如收起态向下拉、展开态向上拉，或拖出后又原路拖回起点的端点）。
                                        // 若用户是从展开态一路拉到底（dragOffsetY 顶到 0，小窗拖出底边极易触发），
                                        // 拖拽期间只写 dragOffsetY、未改 offsetY，此时 offsetY 仍停在展开锚点；
                                        // 直接把 dragActive 置 false 会让 progress 立刻回读旧 offsetY，导致播放页闪现回来。
                                        if (plan.shortCircuitIdle) {
                                            dragActive.value = false
                                            syncBottomChromePlayerBusy()
                                            return
                                        }

                                        playerMotionJob.value?.cancel()
                                        playerMotionJob.value = scope.launch {
                                            offsetY.updateBounds(0f, anchor)
                                            expandedAnchorPxSnapshot.floatValue = anchor
                                            offsetY.snapTo(
                                                if (plan.skipSpringAnimation) target * anchor else finalOffset
                                            )
                                            dragActive.value = false
                                            try {
                                                if (!plan.skipSpringAnimation) {
                                                    offsetY.animateTo(
                                                        targetValue = target * anchor,
                                                        initialVelocity = releaseVelocity ?: 0f,
                                                        animationSpec = navSpec
                                                    )
                                                }
                                                val anchorNow = yosBottomSheetConfig.expandedAnchorPx
                                                if (anchorNow > 0f) {
                                                    offsetY.updateBounds(0f, anchorNow)
                                                    expandedAnchorPxSnapshot.floatValue = anchorNow
                                                    offsetY.snapTo(target * anchorNow)
                                                    morphProgressOverride.value = target
                                                    waitForMorphHandoff(target)
                                                }
                                            } finally {
                                                if (playerMotionJob.value === coroutineContext[Job]) {
                                                    morphProgressOverride.value = null
                                                    morphHandoffRect.value = null
                                                }
                                                // 正常结束、取消、协程异常都必须清空运动 Job：
                                                // 它是"动画已结束"的唯一生命周期信号，残留非 null
                                                // 会让落位直角判断永远失效。快速重复拖拽时旧协程
                                                // 的 finally 会发现 value 已换成新 Job 而跳过清理。
                                                if (playerMotionJob.value === coroutineContext[Job]) {
                                                    playerMotionJob.value = null
                                                    syncBottomChromePlayerBusy()
                                                }
                                            }
                                        }
                                    }

                                    // 本次手势是否已由控件接管：接管后 shell 全程不位移，也不进入 dragActive
                                    val gestureVetoed = remember("MainActivity_gestureVetoed") {
                                        mutableStateOf(false)
                                    }

                                    // 触摸 slop（px）：壳起步时要先"等"过这一段才开始跟手。
                                    val touchSlopPx = LocalViewConfiguration.current.touchSlop
                                    val playerDragState = rememberDraggableState { delta ->
                                        if (gestureVetoed.value || controlGestureActive.value || audioOutputPopupOpen.value) {
                                            dragSkipFirstDelta.value = false
                                            return@rememberDraggableState
                                        }
                                        // 起步第一段 delta 里含"手指在 slop 内已经走过的距离"，
                                        // 那段不该驱动壳（见 dragSkipFirstDelta 注释）。
                                        // 只扣掉 slop 那么多、其余照常跟手——整段丢弃会把单事件
                                        // 快速拖拽（真机实测首段可达 98px）整段吞掉，壳纹丝不动。
                                        var applied = delta
                                        if (dragSkipFirstDelta.value) {
                                            dragSkipFirstDelta.value = false
                                            applied = if (delta > 0f) {
                                                (delta - touchSlopPx).coerceAtLeast(0f)
                                            } else {
                                                (delta + touchSlopPx).coerceAtMost(0f)
                                            }
                                            if (BuildConfig.DEBUG) {
                                                android.util.Log.d(
                                                    "MorphGeo",
                                                    "DRAG_FIRST delta=%.1f slop=%.1f apply=%.1f".format(
                                                        delta, touchSlopPx, applied
                                                    )
                                                )
                                            }
                                            if (applied == 0f) return@rememberDraggableState
                                        }
                                        val anchor = bottomSheetConfigState.value.expandedAnchorPx
                                        if (anchor > 0f) {
                                            val before = dragOffsetY.floatValue
                                            dragOffsetY.floatValue =
                                                (before + applied).coerceIn(0f, anchor)
                                            // coerce 后没有变化 = 壳已顶到边界、视觉上没动
                                            // （收起态向下拉 / 展开态向上拉），不置位，材质不变。
                                            if (dragOffsetY.floatValue != before) {
                                                shellDragDisplaced.value = true
                                            }
                                        }
                                    }

                                    // 播放页玻璃弹层基础设施：与 Title 脚手架对齐的 Glasmio LayerBackdrop + overlay host。
                                    // backdrop 采样全屏播放内容（conditionalLayerBackdrop 挂在下方内容层），
                                    // 宿主槽在壳 Box 之后（clip 外）通过 GlasmioBackdropProvider 下发，坐标同系且绝不自引用。
                                    val playerBackdrop = rememberLayerBackdrop {
                                        drawRect(color)
                                        drawContent()
                                    }
                                    val playerOverlayHost = remember { TitleOverlayHost() }
                                    // 切歌过渡的唯一时间轴：封面（大封面 / 全屏静态封面 / 顶栏
                                    // 69dp / 横屏左列）与背景都从这一份 progress 取值，同起同止。
                                    //
                                    // 必须建在外壳这一层而不是 NowPlaying 内部：背景层是
                                    // NowPlaying 的**兄弟**节点，两边唯一的共同祖先是这里。
                                    //
                                    // 就绪闸门并行预热新歌的高清封面与两种背景源图（都走 Coil 内存
                                    // 缓存，常规切歌是命中），保证过渡第一帧就有图、不先闪占位图。
                                    val trackArtworkTransition = rememberTrackArtworkTransition(
                                        source = { MediaViewModelObject.bitmap.value },
                                        prepare = { target ->
                                            val uri = target as? android.net.Uri
                                            if (uri != null) {
                                                val bgEffect = SettingsLibrary.NowplayingBackgroundEffect
                                                val useMesh = bgEffect &&
                                                        SettingsLibrary.NowplayingBackgroundMode ==
                                                        SettingsLibrary.BACKGROUND_MODE_MESH &&
                                                        yos.music.player.ui.widgets.effects.pearmesh.isPearMeshSupported(context)
                                                val needFloatingLight =
                                                    !useMesh && (bgEffect || !SettingsLibrary.NowplayingStaticFullScreenAlbum)
                                                coroutineScope {
                                                    if (SettingsLibrary.NowplayingStaticFullScreenAlbum) {
                                                        launch { warmUpProgressiveBlurCover(context, uri) }
                                                    } else {
                                                        launch { warmUpPlaybackCover(context, uri) }
                                                    }
                                                    if (needFloatingLight) {
                                                        launch { warmUpFloatingLightArtwork(context, uri) }
                                                    }
                                                    if (useMesh) {
                                                        launch { warmUpMeshArtwork(context, uri) }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    val shellColorForDraw by rememberUpdatedState(color)
                                    val shellSurfaceAlphaForDraw by rememberUpdatedState(hazeSurfaceAlpha)
                                    val shellMaterialContext = rememberGlassMaterialContext()
                                    val shellGlassAppearance = LocalGlassAppearance.current
                                    val shellInnerShadows = rememberNavigationInnerShadows(
                                        enabled = shellGlassAppearance.usesBackdrop &&
                                            SettingsLibrary.BarBlurEffect &&
                                            glassProbe.shellGlass,
                                        renderScale = 0.5f,
                                    )
                                    val shellGlassLive = !shellAnimating && shellHasRadius.value
                                    val shellGlassFractionProvider: () -> Float = remember {
                                        { (1f - bottomSheetConfigState.value.opticFade).coerceIn(0f, 1f) }
                                    }
                                    val shellOverlayColorProvider: () -> Color = remember {
                                        {
                                            val progress = bottomSheetConfigState.value.progress
                                            val underlay = smoothStep(0.35f, 0.55f, progress)
                                            if (underlay > 0.005f) {
                                                shellColorForDraw.copy(alpha = underlay)
                                            } else {
                                                Color.Transparent
                                            }
                                        }
                                    }
                                    CompositionLocalProvider(
                                        LocalTitlePageGlasmioBackdrop provides playerBackdrop,
                                        LocalTitleOverlayHost provides playerOverlayHost,
                                        LocalTrackArtworkTransition provides trackArtworkTransition,
                                    ) {
                                    // 手机竖屏已由 SonifyDemoBottomBar（BottomNavigationContact）原生承担液态分离圆钮，
                                    // 仅手机横屏保留独立 CompactBottomNavigation 浮层。
                                    if (scrollChromeEnabled && isPhoneLandscape) {
                                        val compactAlignModifier = Modifier.align(Alignment.BottomCenter)
                                        YosWrapper {
                                            val compactNavItems = remember(visibleHouses, houseItems) {
                                                visibleHouses.map { house ->
                                                    houseItems.getValue(house)
                                                }
                                            }
                                            CompactBottomNavigation(
                                                items = compactNavItems,
                                                backdrop = sharedNavBackdrop,
                                                chromeProgress = bottomChromeProgress,
                                                compactOriginIndex = {
                                                    visibleHouses.indexOf(bottomChrome.origin).coerceAtLeast(0)
                                                },
                                                compactRightIndex = {
                                                    val rightHouse = compactRightHouse(visibleHouses)
                                                    rightHouse?.let { visibleHouses.indexOf(it) }?.takeIf { it >= 0 }
                                                        ?: visibleHouses.lastIndex.coerceAtLeast(0)
                                                },
                                                selectedIndex = { visibleHouses.indexOf(selectedHouse.value) },
                                                onCompactSelected = { index ->
                                                    visibleHouses.getOrNull(index)?.let { house ->
                                                        bottomChrome.setCollapsed(false)
                                                        bottomChrome.recordHouse(house, visibleHouses)
                                                        if (house == selectedHouse.value) {
                                                            onHouseReselected(house)
                                                        } else {
                                                            appNavigator.switchHouse(house)
                                                        }
                                                    }
                                                },
                                                expandedNavigationBounds = { expandedNavigationBounds.value },
                                                compactButtonSize = compactMiniHeight,
                                                enabled = compactNavigationInteractive.value,
                                                containerGlassEnabled = glassProbe.navContainerGlass,
                                                freezeSample = searchChromeGlassFrozen,
                                                freezeBounds = { bottomSheetConfigState.value.progress > 0.001f },
                                                modifier = compactAlignModifier
                                                    .zIndex(if (hidePlayerChromeFully) -1f else 0f)
                                                    .appChromeGate(hidePlayerChromeFully)
                                                    .layout { measurable, constraints ->
                                                        val placeable = measurable.measure(constraints)
                                                        val extraClearancePx = 16.dp.toPx()
                                                        val detachClearancePx = 2.dp.roundToPx()
                                                        layout(placeable.width, placeable.height) {
                                                            val hidden = playerFullyCoversScreen() ||
                                                                !navigationContentVisible.value ||
                                                                hideBottomBarFullyByAnim
                                                            if (!hidden) {
                                                                val slidePx = bottomBarPlayerSinkOffsetPx(
                                                                    progress = bottomSheetConfigState.value.progress,
                                                                    barHeightPx = placeable.height.toFloat(),
                                                                    extraClearancePx = extraClearancePx,
                                                                ).roundToInt()
                                                                if (shouldPlaceSinkingBottomBar(
                                                                        slidePx = slidePx,
                                                                        barHeightPx = placeable.height,
                                                                        detachClearancePx = detachClearancePx,
                                                                        occluded = false,
                                                                    )
                                                                ) {
                                                                    placeable.place(0, slidePx)
                                                                }
                                                            }
                                                        }
                                                    }
                                                    .navigationBarsPadding()
                                                    .fillMaxWidth(0.93f)
                                                    .graphicsLayer {
                                                        val vis = bottomBarVisibilityState.value *
                                                            searchChromeVisibilityState.value
                                                        if (vis < 0.999f ||
                                                            hideBottomBarOnlyState.value ||
                                                            hideChromeForSearchInputState.value
                                                        ) {
                                                            alpha = vis
                                                            translationY = (1f - vis) * (
                                                                compactMiniHeightPx +
                                                                    navBarBottomInsetPx +
                                                                    12.dp.toPx()
                                                                )
                                                        } else {
                                                            alpha = 1f
                                                            translationY = 0f
                                                        }
                                                    }
                                                    .drawWithContent {
                                                        if (navigationContentVisible.value && !hideBottomBarFullyByAnim) {
                                                            drawContent()
                                                        }
                                                    }
                                            )
                                        }
                                    }

                                    // 单一 PlayerShell：唯一 bounds、shape、Backdrop 和裁剪边界。
                                    // 顶边由 progress 驱动，底边按底部 inset 保持与导航栏的间隙。
                                    Box(
                                        Modifier
                                            .zIndex(if (hidePlayerChromeFully) -1f else 0f)
                                            .appChromeGate(hidePlayerChromeFully)
                                            .playerShellPlacement(bottomSheetConfigState)
                                            .graphicsLayer {
                                                // 画廊与搜索输入态平滑退场/进场：仅承载 alpha/translationY，不在此处 clip，
                                                // 否则 drawBackdrop 内的 Shadow.Default 外投影会被提前裁掉（与底栏/收缩态圆钮不同步）。
                                                // 外形裁剪延后至 ios27GlassEdge 之后，既保留外投影，又完整裁剪壳内内容与全屏态 Ken Burns。
                                                // 必须位于 .layout 之后（边界严格贴合迷你条自身 innerWidth × heightPx），
                                                // 避免挂在 .layout 之前时 alpha < 1f 触发的离屏层把负偏移放置的迷你条整块裁掉。
                                                alpha = miniAlpha()
                                                translationY = miniTranslationY()
                                            }
                                            // 全屏沉浸页（音乐画廊）与搜索输入态：壳的命中测试门禁。
                                            // 位于 .layout 与退场 graphicsLayer 之后，命中区域严格贴合迷你条真实几何
                                            // 并随退场位移移出画面，避免在底部死区误拦截搜索框触控。
                                            .appChromePointerGate(hideAppChrome || suppressMiniTouch)
                                            .then(
                                                if (!shellHasRadius.value) Modifier.background(color, RectangleShape)
                                                else Modifier
                                            )
                                            // 动画期中性过渡底衬（无专辑色闪烁、无 65% 半透穿底、无旧版未裁切廉价白边）：
                                            // - 展开/收起运动期使用与静止玻璃及全屏底色同源的 shellColorForDraw：
                                            //   在 progress 0→0.25 间从接近玻璃观感的 restGlassMatchAlpha 平滑拉满至 1f 不透明，
                                            //   确保底栏与后台缩放页不穿透播放页，落位全屏（!shellHasRadius）像素级零跳变；
                                            // - 收起落定回迷你条后，仅在圆角态（shellHasRadius）经 200ms 平滑淡出露出实时 Glasmio 液态玻璃。
                                            .then(
                                                if (showAnimFill.value && shellHasRadius.value) {
                                                    Modifier.drawBehind {
                                                        val progress = bottomSheetConfigState.value.progress
                                                        val isDarkShell = shellColorForDraw.red < 0.5f
                                                        val restGlassMatchAlpha = if (isDarkShell) 0.88f else 0.92f
                                                        val fillAlpha = if (shellAnimatingForDraw) {
                                                            lerp(
                                                                restGlassMatchAlpha,
                                                                1f,
                                                                smoothStep(0f, 0.25f, progress)
                                                            )
                                                        } else {
                                                            restGlassMatchAlpha * shellFillAnimForDraw.value
                                                        }
                                                        if (fillAlpha > 0.001f) {
                                                            drawOutline(
                                                                outline = shellShapeProvider().createOutline(
                                                                    size,
                                                                    layoutDirection,
                                                                    this
                                                                ),
                                                                color = shellColorForDraw.copy(alpha = fillAlpha)
                                                            )
                                                        }
                                                    }
                                                } else Modifier
                                            )
                                            // 外壳内容坐标系：迷你封面与全屏封面都相对它换算。
                                            .onGloballyPositioned {
                                                coverGeometry.shell = it
                                                coverGeometry.refreshReady()
                                            }
                                            .nestedScroll(shellNestedScroll)
                                            .draggable(
                                                state = playerDragState,
                                                orientation = Orientation.Vertical,
                                                reverseDirection = true,
                                                // 手指按在音量条/进度条上时，本次手势归控件所有：
                                                // 收起手势直接不启动。否则先上下再左右移动会同时
                                                // 触发调音量与关闭播放器（竖直 slop 先被 shell 吃掉）。
                                                // 画廊里迷你条退场时连同拖拽一起关掉，
                                                // 否则它会先吃掉画廊的横向手势（竖直 slop 被 shell 认领后
                                                // 横向位移才到画廊，手感是"拖一下没反应"）。
                                                enabled = !controlGestureActive.value &&
                                                        !audioOutputPopupOpen.value &&
                                                        !miniTrackSwipeActive.value &&
                                                        !suppressMiniTouch &&
                                                        !hideAppChromeState.value,
                                                onDragStarted = {
                                                    if (BuildConfig.DEBUG) {
                                                        android.util.Log.d(
                                                            "MorphGeo",
                                                            "DRAG_START p=%.4f".format(
                                                                bottomSheetConfigState.value.progress
                                                            )
                                                        )
                                                    }
                                                    if (controlGestureActive.value || audioOutputPopupOpen.value) {
                                                        // 手势起点在控件上：本次由控件独占，
                                                        // shell 不位移，也不置 dragActive。
                                                        gestureVetoed.value = true
                                                        dragSkipFirstDelta.value = false
                                                    } else {
                                                        gestureVetoed.value = false
                                                        bottomChrome.setPlayerBusy(true)
                                                        val interrupted = playerMotionJob.value
                                                        playerMotionJob.value = null
                                                        interrupted?.cancel()
                                                        morphProgressOverride.value = null
                                                        morphHandoffRect.value = null
                                                        val currentOffset =
                                                            if (dragActive.value) dragOffsetY.floatValue else offsetY.value
                                                        if (currentOffset <= 0.5f) {
                                                            val liveAnchor = bottomSheetConfigState.value.expandedAnchorPx
                                                            if (liveAnchor > 0f) {
                                                                expandedAnchorPxSnapshot.floatValue = liveAnchor
                                                            }
                                                        }
                                                        dragOffsetY.floatValue = currentOffset
                                                        // 丢掉起步过冲量（见 dragSkipFirstDelta）
                                                        dragSkipFirstDelta.value = true
                                                        dragActive.value = true
                                                    }
                                                },
                                                onDragStopped = { velocity ->
                                                    dragSkipFirstDelta.value = false
                                                    if (BuildConfig.DEBUG) {
                                                        android.util.Log.d(
                                                            "MorphGeo",
                                                            "DRAG_STOP v=%.0f p=%.4f".format(
                                                                velocity,
                                                                bottomSheetConfigState.value.progress
                                                            )
                                                        )
                                                    }
                                                    if (gestureVetoed.value) {
                                                        gestureVetoed.value = false
                                                    } else {
                                                        // 先清位移标记再落位：settleFromDrag 会同步
                                                        // 启动落位动画 Job（playerMotionJob 立即非空），
                                                        // "动画中"判据无缝衔接，盖层不会中途淡出。
                                                        shellDragDisplaced.value = false
                                                        settleFromDrag(velocity)
                                                    }
                                                }
                                            )
                                    ) {
                                        // 独立兄弟玻璃底板（空内容）：与前景文字/图标彻底解耦，避免 DrawBackdropNode
                                        // 的 withForegroundClip(G2 Capsule Path) 包裹迷你播放器文本/图标，
                                        // 消除滚动期每帧 11 次 CPU 字形/图标 Texture upload（~1.0ms/帧）。
                                        if (shellGlassLive && (
                                                (SettingsLibrary.BarBlurEffect && glassProbe.shellGlass) ||
                                                    !SettingsLibrary.BarBlurEffect
                                                )
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .then(
                                                        if (SettingsLibrary.BarBlurEffect && glassProbe.shellGlass) {
                                                            Modifier.navigationGlassBackground(
                                                                backdrop = sharedNavBackdrop,
                                                                shape = shellShapeProvider,
                                                                containerColor = shellMaterialContext.colors.container,
                                                                navigationMaterial = shellGlassAppearance.usesBackdrop,
                                                                innerShadows = shellInnerShadows,
                                                                isDark = shellMaterialContext.isDark,
                                                                materialContext = shellMaterialContext,
                                                                appearance = shellGlassAppearance,
                                                                // 外投影已独立抽至底栏之下的 PlayerShellShadow，此处置 0 避免遮挡底栏。
                                                                shadowAlpha = 0f,
                                                                sampleBackdrop = glassProbe.shellBackdropDraw,
                                                                glassFractionProvider = shellGlassFractionProvider,
                                                                overlayColorProvider = shellOverlayColorProvider,
                                                            )
                                                        } else {
                                                            Modifier.drawBackdrop(
                                                                backdrop = sharedNavBackdrop,
                                                                shape = shellShapeProvider,
                                                                effects = {
                                                                    blur(12.dp.toPx() * yos.music.player.ui.widgets.liquid.frostedBlurScale)
                                                                },
                                                                highlight = null,
                                                                shadow = null,
                                                                innerShadow = null,
                                                                onDrawSurface = {
                                                                    drawRect(shellColorForDraw.copy(alpha = shellSurfaceAlphaForDraw))
                                                                },
                                                            )
                                                        }
                                                    )
                                            )
                                        }
                                        // 壳内"背景光效+全屏播放页"公共采样层：音质下拉的玻璃采样它——
                                        // 只采内容层会缺背景光效、配上固定黑种子就成了"黑色板"；
                                        // 种子色用壳面颜色（随深浅色），玻璃观感与设置页同源；
                                        // 静止迷你条态（progress <= 0.001f）改用硬件解析 CircleShape 裁切（与半圆胶囊等价），
                                        // 展开形变期仍走 shellShapeProvider() 连续超椭圆圆角。
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    shape = if (bottomSheetConfigState.value.progress <= 0.001f) {
                                                        CircleShape
                                                    } else {
                                                        shellShapeProvider()
                                                    }
                                                    clip = true
                                                }
                                                .then(
                                                    // 库内 LayerBackdropNode.draw() 每帧无条件 recordLayer
                                                    // 整个全屏内容，既不查脏也不管有没有人在采样。
                                                    // 展开/收起动画期间没有任何玻璃弹层挂着，这层就是
                                                    // 白付一份全屏 display list 重建，所以只在真有弹层
                                                    // 在册时才挂。slots 在本作用域读：它只在弹层开/关时变，
                                                    // 不会引入逐帧订阅。prodalways 复现改前行为供同包 A/B。
                                                    if (glassProbe.shellProducer) {
                                                        @SuppressLint("RestrictedApi")
                                                        val capture = Modifier
                                                            .conditionalLayerBackdrop(
                                                                backdrop = playerBackdrop,
                                                                captureEnabled = glassProbe.producerAlwaysMounted ||
                                                                    playerOverlayHost.slots.isNotEmpty(),
                                                            )
                                                            .trackBackdropPosition(playerBackdrop)
                                                        capture
                                                    } else Modifier
                                                )
                                        ) {
                                            // Background remains mounted while the shell morphs, so album changes never expose a transparent frame.
                                            val bgConfig = LocalConfiguration.current
                                            val bgConfigLandscape =
                                                bgConfig.screenWidthDp > bgConfig.screenHeightDp
                                            val rawBgW = parentWidth.intValue
                                            val rawBgH = parentHeight.intValue
                                            val cfgBgWPx = with(density) { bgConfig.screenWidthDp.dp.toPx() }
                                            val cfgBgHPx = with(density) { bgConfig.screenHeightDp.dp.toPx() }
                                            val swapBgDims = shouldSwapBackgroundDimensions(
                                                rawW = rawBgW,
                                                rawH = rawBgH,
                                                cfgWPx = cfgBgWPx,
                                                cfgHPx = cfgBgHPx,
                                                configLandscape = bgConfigLandscape,
                                            )
                                            val orientedBgW = if (swapBgDims) rawBgH else rawBgW
                                            val orientedBgH = if (swapBgDims) rawBgW else rawBgH
                                            Box(
                                                modifier = Modifier
                                                    // Keep the full-screen page top-aligned while centering it
                                                    // horizontally in the narrowing shell. The unbounded wrapper
                                                    // avoids Placeable's centering offset for oversized children.
                                                    // Keep unbounded=true and this modifier outside requiredSize.
                                                    .wrapContentSize(
                                                        Alignment.TopCenter,
                                                        unbounded = true
                                                    )
                                                    .requiredSize(
                                                        with(density) { orientedBgW.toDp() },
                                                        with(density) { orientedBgH.toDp() }
                                                    )
                                                    .graphicsLayer {
                                                        // 与全屏播放页 UI（smoothStep(0f, 0.45f, progress)）同拍显现，
                                                        // 避免浅色模式下白色播放控件在前段浮在未显色的浅底上显得发灰发虚。
                                                        alpha = smoothStep(0f, 0.55f, bottomSheetConfigState.value.progress)
                                                    }
                                                    // 收起态 alpha == 0：跳过子树绘制（同 AppTabsShell.HouseLayer），
                                                    // 避免 HWUI prepareTree 在浏览/滚动每帧遍历不可见的播放页背景。
                                                    .drawWithContent {
                                                        if (bottomSheetConfigState.value.progress > 0f) {
                                                            drawContent()
                                                        }
                                                    }
                                            ) {
                                                if (SettingsLibrary.NowplayingStaticFullScreenAlbum) {
                                                    ProgressivePlayerShellBackground(
                                                        parentWidthPx = orientedBgW,
                                                        parentHeightPx = orientedBgH,
                                                        nowPage = nowPageNowPlaying.value,
                                                        coverPageProgress = { coverPageProgress.value },
                                                        barStyleProgress = { barStyleProgress.value },
                                                        coverGeometry = coverGeometry,
                                                        artworkUri = { MediaViewModelObject.bitmap.value },
                                                        isAudioPlaying = { isPlaying.value },
                                                        showMiniPlayer = miniPlayerVisible.value,
                                                        shellBackgroundEffect = glassProbe.shellBackgroundEffect,
                                                        trackArtworkTransition = trackArtworkTransition,
                                                    )
                                                } else if (glassProbe.shellBackgroundEffect) {
                                                    YosFloatingLight(
                                                        modifier = Modifier.fillMaxSize(),
                                                        album = { MediaViewModelObject.bitmap.value },
                                                        isPlaying = { isPlaying.value },
                                                        nowPage = { nowPageNowPlaying.value },
                                                        showMiniPlayer = miniPlayerVisible.value,
                                                        // 只有播放外壳允许切到流体网格；画廊页的两份
                                                        // 背景实例保持经典漂移（跑两套 GL 线程不值当）
                                                        enableMesh = true,
                                                        // 与封面共用同一条切歌时间轴：背景淡完，
                                                        // 封面也正好淡完。
                                                        crossfade = trackArtworkTransition
                                                    )
                                                }
                                            }

                                            // 全屏播放器内容：双维固定测量 + 顶边对齐，常驻。
                                            Box(
                                                modifier = Modifier
                                                    // 与背景层同一套：顶边对齐壳顶（见上方注释）。
                                                    .wrapContentSize(
                                                        Alignment.TopCenter,
                                                        unbounded = true
                                                    )
                                                    .requiredSize(
                                                        with(density) { parentWidth.intValue.toDp() },
                                                        with(density) { parentHeight.intValue.toDp() }
                                                    )
                                                    .graphicsLayer {
                                                        compositingStrategy =
                                                            CompositingStrategy.ModulateAlpha
                                                        // 早饱和：内容在前 45% 行程即达到最终 alpha，
                                                        // 之后全程满不透明——切换大小封面时标题/歌手/
                                                        // 收藏/更多不再经历半透明发灰。与迷你条用同一
                                                        // 窗口互补（和恒为 1），不引入重叠。
                                                        alpha = smoothStep(0f, 0.45f, bottomSheetConfigState.value.progress)
                                                    }
                                                    // 收起态 alpha == 0：跳过全屏 NowPlaying 整树绘制（onGloballyPositioned 在布局阶段照常运行），
                                                    // 彻底消除浏览/滚动每帧对隐藏播放页数百 RenderNode 的 prepareTree 遍历。
                                                    .drawWithContent {
                                                        if (bottomSheetConfigState.value.progress > 0f) {
                                                            drawContent()
                                                        }
                                                    }
                                                    // 全屏播放页坐标系：Album 封面相对它换算。
                                                    // 页面内部布局与展开进度无关，所以这个偏移恒定；
                                                    // 页本身随外壳居中漂浮不影响它。
                                                    .onGloballyPositioned {
                                                        coverGeometry.page = it
                                                        coverGeometry.refreshReady()
                                                        coverGeometry.updateBarInPageRect()
                                                        coverGeometry.updateBottomBarInPageRect()
                                                    }
                                            ) {
                                            LyricIdleFrameRateScope(
                                                touchTracker = lyricIdleTouchTracker,
                                                modifier = Modifier.fillMaxSize(),
                                            ) {
                                            NowPlaying(
                                                modifier = Modifier.fillMaxSize(),
                                                mainViewModel = mainViewModel,
                                                mediaViewModel = mediaViewModel,
                                                navController = rootNavController,
                                                onOpenArtist = openArtistFromPlayer,
                                                onOpenAlbum = openAlbumFromPlayer,
                                                onOpenEqualizer = openEqualizerFromPlayer,
                                                isPlayingStatusLambda = { isPlaying.value },
                                                isPlayingOnChanged = {
                                                    isPlaying.value = it
                                                },
                                                nowPageLambda = { nowPageNowPlaying.value },
                                                showMiniPlayer = miniPlayerVisible.value,
                                                onControlGesture = {
                                                    controlGestureActive.value = it
                                                },
                                                onAudioOutputPopupExpandedChanged = {
                                                    audioOutputPopupOpen.value = it
                                                },
                                                nowPageOnChanged = {
                                                    nowPageNowPlaying.value = it
                                                },
                                                albumCoverCoordsOnChanged = { coords ->
                                                    coverGeometry.album = coords
                                                    coverGeometry.refreshReady()
                                                },
                                                barCoverCoordsOnChanged = { coords ->
                                                    coverGeometry.bar = coords
                                                    coverGeometry.refreshReady()
                                                    coverGeometry.updateBarInPageRect()
                                                },
                                                bottomBarCoverCoordsOnChanged = { coords ->
                                                    coverGeometry.bottomBar = coords
                                                    coverGeometry.refreshReady()
                                                    coverGeometry.updateBottomBarInPageRect()
                                                },
                                                albumCoverSuppressed = {
                                                    coverLayerActive.value
                                                },
                                                coverState = coverArtworkState,
                                                onOpenLogin = openLoginFromPlayer,
                                                onQueueHeaderStateChanged = { offsetPx, opacity ->
                                                    coverGeometry.queueHeaderOffsetPx.floatValue = offsetPx
                                                    coverGeometry.queueHeaderAlpha.floatValue = opacity
                                                },
                                            )
                                            }
                                        }
                                        }

                                        // 迷你内容：收起态的遮罩层；壳体扩张后由 Shell clip 自然遮盖，不再用作整页切换。
                                        // 迷你条不参与自适应亮度（底栏/迷你条已放弃适配），provide null
                                        // 让消费方回退主题色；保留 CompositionLocalProvider 结构最小化 diff。
                                        CompositionLocalProvider(
                                            LocalGlassContentColor provides null
                                        ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .layout { measurable, constraints ->
                                                    val miniHeight = miniRectState.value.height.roundToInt()
                                                        .coerceIn(constraints.minHeight, constraints.maxHeight)
                                                    val content = measurable.measure(
                                                        constraints.copy(minHeight = miniHeight, maxHeight = miniHeight)
                                                    )
                                                    layout(content.width, content.height) { content.place(0, 0) }
                                                }
                                                .align(Alignment.TopCenter)
                                                .graphicsLayer {
                                                    compositingStrategy =
                                                        CompositingStrategy.ModulateAlpha
                                                    // 与内容层同一窗口互补：1 - smoothStep(0,0.45,progress)，
                                                    // 保证两者之和恒为 1，交叉淡入淡出在前 45% 完成。
                                                    this.alpha = 1f - smoothStep(0f, 0.45f, bottomSheetConfigState.value.progress)
                                                }
                                                .drawWithContent {
                                                    if (bottomSheetConfigState.value.progress < 0.45f) {
                                                        drawContent()
                                                    }
                                                }
                                                .then(
                                                    if (miniContentInteractive.value) {
                                                        Modifier.clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null,
                                                            onClick = {
                                                                animatePlayerTo(1f)
                                                            }
                                                        )
                                                    } else Modifier
                                                )
                                        ) {
                                            // 分支判据与壳高度同一个变量：两者若分别取 maxWidth 与
                                            // screenWidthDp，边界机型会出现“62dp 的壳里装 31dp 内容”。
                                            if (isWideMiniBar) {
                                                // 平板扩展：Apple Music 风格扁平工具条（左侧 5 传输键 + 中部封面/标题/歌手 + 右侧歌词/队列入口）
                                                TabletMiniContent(
                                                    modifier = Modifier.fillMaxHeight(),
                                                    progressGate = miniContentInteractive.value,
                                                    animatePlayerTo = { animatePlayerTo(it) },
                                                    onLyrics = {
                                                        nowPageNowPlaying.value = yos.music.player.ui.pages.NowPlayingPage.Lyric
                                                        animatePlayerTo(1f)
                                                    },
                                                    onPlaylist = {
                                                        nowPageNowPlaying.value = yos.music.player.ui.pages.NowPlayingPage.PlayingList
                                                        animatePlayerTo(1f)
                                                    },
                                                    // 封面 morph：平板竖屏、手机竖屏、横屏 split 共用同一套
                                                    // 端点几何，只是迷你封面尺寸不同（平板/横屏 40dp，手机 26dp）。
                                                    // 横屏目标封面由 NowPlayingLandscape 主动上报，
                                                    // morph 三种模式均可接管。
                                                    coverCoordsOnChanged = { coords ->
                                                        coverGeometry.mini = coords
                                                        coverGeometry.refreshReady()
                                                    },
                                                    coverSuppressed = { coverLayerActive.value },
                                                    onSwipeActiveChanged = { miniTrackSwipeActive.value = it }
                                                )
                                            } else {
                                                // 手机/竖屏：紧凑迷你条（43dp），尺寸按参考图实测值定。
                                                Row(
                                                    Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth()
                                                        // 胶囊左边到封面左边：参考图 29/923 屏宽 = 12.4dp（原版 8dp）
                                                        .padding(
                                                            start = 12.dp,
                                                            end = 8.dp
                                                        )
                                                ) {
                                                    Row(
                                                        Modifier
                                                            .fillMaxHeight()
                                                            .weight(1f),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        // 封面 26dp：参考图实测 61/923 屏宽 = 26.0dp。
                                                        // 这里不再用“封面 = 两行行高之和”的等式：
                                                        // 参考图的封面本身就比标题+歌手的文字块
                                                        // （12+11=23dp）高出约 3dp。
                                                        val miniCoverSize = 26.dp
                                                        YosWrapper {
                                                            if (SettingsLibrary.NowplayingVinylCover) {
                                                                VinylDiscArtwork(
                                                                    data = MediaViewModelObject.bitmap.value,
                                                                    highRes = false,
                                                                    modifier = Modifier
                                                                        .size(miniCoverSize)
                                                                        .graphicsLayer {
                                                                            alpha =
                                                                                if (coverLayerActive.value) 0f else 1f
                                                                        }
                                                                        .onGloballyPositioned {
                                                                            coverGeometry.mini = it
                                                                            coverGeometry.refreshReady()
                                                                        },
                                                                )
                                                            } else {
                                                                ShadowImageWithCache(
                                                                    dataLambda = { MediaViewModelObject.bitmap.value },
                                                                    contentDescription = null,
                                                                    modifier = Modifier
                                                                        .size(miniCoverSize)
                                                                        .graphicsLayer {
                                                                            // morph 期间由外壳单封面层绘制，本节点在图层面隐藏；
                                                                            // 读 State 只失效图层，不触发重组、不改布局。
                                                                            alpha =
                                                                                if (coverLayerActive.value) 0f else 1f
                                                                        }
                                                                        .onGloballyPositioned {
                                                                            coverGeometry.mini = it
                                                                            coverGeometry.refreshReady()
                                                                        },
                                                                    cornerRadius = 4.dp,
                                                                    shadowAlpha = 0f,
                                                                    imageQuality = ImageQuality.LOW
                                                                )
                                                            }
                                                        }
                                                        val adaptiveMiniColor =
                                                            LocalGlassContentColor.current
                                                                ?: (Color.Black withNight Color.White)
                                                        val currentTrack = MediaController.musicPlaying.value
                                                        if (currentTrack != null) {
                                                            MiniPlayerTrackSwipe(
                                                                track = currentTrack,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    // 封面右缘到文字：参考图 19/923 屏宽 = 8.1dp（原版 10dp）
                                                                    .padding(start = 8.dp, end = 5.dp),
                                                                edgeInset = 8.dp,
                                                                enabled = miniContentInteractive.value,
                                                                onSwipeActiveChanged = { miniTrackSwipeActive.value = it },
                                                            ) { visibleTrack, allowMarquee ->
                                                                MiniPlayerMarqueeTitleLines(
                                                                    track = visibleTrack,
                                                                    defaultTitle = defaultTitle,
                                                                    titleFontSize = 12.sp,
                                                                    titleLineHeight = 12.sp,
                                                                    artistFontSize = 11.sp,
                                                                    artistLineHeight = 11.sp,
                                                                    titleColor = adaptiveMiniColor,
                                                                    artistColor = adaptiveMiniColor.copy(alpha = 0.6f),
                                                                    marqueeEnabled = miniContentInteractive.value,
                                                                    allowMarquee = allowMarquee,
                                                                    fadeWidth = 8.dp,
                                                                )
                                                            }
                                                        } else {
                                                            Column(
                                                                Modifier
                                                                    .weight(1f)
                                                                    .padding(start = 8.dp, end = 5.dp),
                                                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                                                            ) {
                                                                Text(
                                                                    text = defaultTitle,
                                                                    fontWeight = FontWeight.Medium,
                                                                    fontSize = 12.sp,
                                                                    lineHeight = 12.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    color = adaptiveMiniColor
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Row(
                                                        Modifier
                                                            .fillMaxHeight()
                                                            .padding(end = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        // 触摸盒 30dp + 图标 24dp：30+9+30 让两键中心距
                                                        // 正好 39dp（参考图实测）。图标单独收到 24dp 是因为
                                                        // 32 视口里 play 墨迹占 18/32，24dp 盒→13.5dp 墨迹，
                                                        // 对上参考图的 13.7dp；若墨迹填满 30dp 盒会明显偏大。
                                                        PlayPauseButton(
                                                            progressGate = miniContentInteractive.value,
                                                            boxSize = 30.dp,
                                                            iconSize = 24.dp
                                                        )
                                                        YosWrapper {
                                                            val secondaryEnabled = miniSecondaryControlsEnabled.value
                                                            Row(
                                                                Modifier
                                                                    .clipToBounds()
                                                                    .then(
                                                                        if (secondaryEnabled) Modifier
                                                                        else Modifier.clearAndSetSemantics {}
                                                                    )
                                                                    .layout { measurable, constraints ->
                                                                        val child = measurable.measure(constraints.copy(minWidth = 0))
                                                                        layout(
                                                                            (child.width * (1f - bottomChromeProgress())).roundToInt(),
                                                                            child.height
                                                                        ) {
                                                                            if (bottomChromeProgress() < 1f) child.place(0, 0)
                                                                        }
                                                                    }
                                                                    .graphicsLayer { alpha = 1f - bottomChromeProgress() }
                                                            ) {
                                                                Spacer(modifier = Modifier.width(9.dp))
                                                                TransportIconButton(
                                                                    iconRes = R.drawable.ic_nowplaying_mp_fforward,
                                                                    contentDescription = "Next",
                                                                    enabled = miniContentInteractive.value && secondaryEnabled,
                                                                    boxSize = 30.dp,
                                                                    iconSize = 24.dp,
                                                                    onClick = {
                                                                        MediaController.userSkipNext()
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        }

                                        // 外壳封面 morph：形变过程中由这一层单独绘制封面，
                                        // 使迷你封面与「当前页封面（大封面 / 顶栏 69dp 小封面）」
                                        // 成为同一条 progress 上的连续几何过渡，而不是两张图
                                        // 交叉淡入淡出。页面封面端点在 bar↔album 间按 q 插值。
                                        // 铺满外壳内容区（而非整屏）：这样它天然被壳裁剪，
                                        // 且局部坐标系与两个端点所在坐标系一致，
                                        // 变换量可直接使用，不必再做任何原点换算。
                                        // 逐帧只改 graphicsLayer，不重建布局/形状/阴影。
                                        CoverMorphLayer(
                                            progress = {
                                                morphProgressOverride.value
                                                    ?: bottomSheetConfigState.value.progress
                                            },
                                            pageProgress = { coverPageProgress.value },
                                            barStyleProgress = { barStyleProgress.value },
                                            active = { coverLayerActive.value },
                                            geometry = coverGeometry,
                                            bitmap = { MediaViewModelObject.bitmap.value },
                                            handoffRect = morphHandoffRect.value,
                                            // 按压动效：切页后本层是唯一的封面绘制者，
                                            // 必须接着画大封面按下的倾角/缩放（否则松手一帧抹平）。
                                            coverState = coverArtworkState,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    // 玻璃弹层宿主槽：必须在壳 Box 之外（壳有 clip(shellShape)）；
                                    // 本层与壳同处全屏未缩放坐标系，anchorBounds 与采样映射同系。
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (hidePlayerChromeFully) -1f else 0f)
                                            .appChromeGate(hidePlayerChromeFully)
                                    ) {
                                        GlasmioBackdropProvider(playerBackdrop) {
                                            playerOverlayHost.slots.forEach { (slotKey, slot) ->
                                                key(slotKey) { slot.content.value?.invoke() }
                                            }
                                        }
                                    }
                                    }
                                }
                            }

                            // 弹窗
                            YosWrapper {
                                val showCornerSetDialog =
                                    remember("MainActivity_showCornerSetDialog") {
                                        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !SettingsLibrary.ScreenCornerSet)
                                    }

                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && showCornerSetDialog.value) {
                                    ScreenCornerSetDialog {
                                        showCornerSetDialog.value = false
                                    }
                                } else {
                                    CheckAndRequestPermission()
                                }
                            }
                                }
                            }

                        // 注册在 NavHost 之后，使展开播放器优先处理系统返回；
                        // 仍置于动画 Shell 外，避免 alpha/clip/位移影响回调生命周期。
                        // 系统返回直接收起全屏播放器，不逐层退出歌词/播放列表页；
                        // 那两页回 Album 只由页内点击 PlayingBar 触发，与拖拽收起行为一致。
                        val playerBackEnabled = remember("MainActivity_playerBackEnabled") {
                            derivedStateOf { bottomSheetConfigState.value.progress > 0.01f }
                        }
                        BackHandler(enabled = playerBackEnabled.value) {
                            animatePlayerTo(0f)
                        }
                        }
                            },
                            detailContent = { item, isClosing, isBackActive, isSettled, onRequestClose ->
                                yos.music.player.ui.pages.mv.MvPlayerOverlayHost(
                                    activeItem = item,
                                    isClosing = isClosing,
                                    isBackActive = isBackActive,
                                    isSettled = isSettled,
                                    onRequestClose = onRequestClose
                                )
                            }
                        )

                        // 液态玻璃下拉管线静默预热（冷启首帧 600ms 后仅绘制 4 帧即移除，消除首点 ~100ms 编译掉帧）
                        yos.music.player.ui.widgets.dropdown.LiquidMenuPipelinePrewarm()

                        // 启动幕布：整屏页面底色 + 正中品牌红 Logo，压在所有内容之上
                        // （含底栏、迷你条、全屏播放页）。
                        // 整段结束后 launchCurtainAlive 变 false，本层离开组合，运行期零成本。
                        // 从首次引导返回时跳过红 Logo 幕布，只播主页板块浮现动画。
                        if (playLaunchCurtain && launchCurtainAlive) {
                            yos.music.player.ui.launch.LaunchCurtain(
                                state = launchCurtainState,
                                // 沿用系统闪屏 Logo 的实测几何：两段画的是同一张 path，
                                // 尺寸与位置对齐后，交接处看不出换人。
                                startMetrics = launchStartMetrics,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(100f)
                            )
                        }

                        // 实时帧率 HUD：只有这一个叶子节点订阅开关；关闭时零开销，开启时
                        // 采样与绘制都在主窗口之外（见 code/fps/FrameRateOverlay.kt）。
                        yos.music.player.code.fps.FrameRateOverlayEffect(window)

                        // 首次启动引导已移至独立页面 OnboardingActivity。
                    }
                    }
                }
            }
        }

    override fun onStart() {
        super.onStart()
        if (pendingColdStartAutoPlay) {
            pendingColdStartAutoPlay = false
            yos.music.player.code.ColdStartAutoPlayCoordinator.onColdStartForeground(
                context = this,
                isStillForeground = {
                    !isFinishing && !isDestroyed &&
                        lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                },
            )
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        lyricIdleTouchTracker.onTouchEvent(window, ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        lyricIdleTouchTracker.onGenericMotionEvent(window, ev)
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        lyricIdleTouchTracker.onWindowFocusChanged(window, hasFocus)
    }

    override fun onPause() {
        lyricIdleTouchTracker.onPause(window)
        super.onPause()
        if (waitingOnboardingReveal) {
            hasLeftForOnboarding = true
        }
    }

    override fun onResume() {
        super.onResume()
        if (yos.music.player.ui.onboarding.OnboardingPrefs.pendingHomeReveal) {
            yos.music.player.ui.onboarding.OnboardingPrefs.pendingHomeReveal = false
            hasLeftForOnboarding = false
            waitingOnboardingReveal = false
            onboardingRevealStarted = true
        } else if (hasLeftForOnboarding && waitingOnboardingReveal) {
            // 异常路径回到主页时解除阻塞，避免主页板块停留在 alpha = 0f。
            hasLeftForOnboarding = false
            waitingOnboardingReveal = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAudioIntent(intent)
    }

    private fun handleIncomingAudioIntent(intent: Intent?) {
        val request = yos.music.player.code.ExternalAudioIntentHandler.extractAudioViewRequest(intent)
            ?: return
        MediaController.playExternalAudio(this, request)
    }

    @SuppressLint("RestrictedApi")
    @Composable
    private fun NavPageVisual(
        modifier: Modifier = Modifier,
        navBackdrop: GlasmioLayerBackdrop,
        pageScale: State<Float>,
        pageCorner: State<androidx.compose.ui.unit.Dp>,
        pageBackground: () -> Color,
        scrimColorProvider: () -> Color,
        bottomScrimHeight: Dp,
        bottomScrimFadeHeight: Dp,
        chromeProgress: () -> Float = { 0f },
        compactScrimHeight: Dp = bottomScrimHeight,
        searchChromeVisibility: State<Float>,
        scrimVisibility: State<Float>,
        scrimPointerEnabled: Boolean = true,
        backdropSuppressed: () -> Boolean = { false },
        backdropRecordFrozen: () -> Boolean = { false },
        backdropBypassed: () -> Boolean = { false },
        headerGlassVisible: () -> Boolean = { false },
        supportsSidebar: Boolean,
        contentStartInsetPx: () -> Int = { 0 },
        pageProgress: () -> Float = { 0f },
        onNavBackdropRecorded: () -> Unit = {},
        content: @Composable () -> Unit
    ) {
        // This host remains in full-screen coordinates; scaling belongs to its child.
        // 生产者的 LayoutCoordinates 决定玻璃消费端（底栏/迷你条/侧栏延展）的采样映射，
        // 因此它必须留在全屏坐标系里；缩放与圆角裁剪作用于右侧主内容窗格自身。
        val isLtr = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Ltr
        val navBackdropCaptureEnabled by remember(
            bottomScrimHeight,
            backdropSuppressed,
            backdropRecordFrozen,
            backdropBypassed,
            headerGlassVisible,
            searchChromeVisibility
        ) {
            derivedStateOf {
                !backdropSuppressed() &&
                    !backdropRecordFrozen() &&
                    !backdropBypassed() &&
                    (headerGlassVisible() ||
                        (bottomScrimHeight > 0.dp && searchChromeVisibility.value > 0.01f))
            }
        }
        val cornerShapeCache = remember {
            object {
                var lastInner = Dp.Unspecified
                var lastOuter = Dp.Unspecified
                var shape: RoundedCornerShape = RoundedCornerShape(0.dp)
                fun get(inner: Dp, outer: Dp): RoundedCornerShape {
                    if (inner != lastInner || outer != lastOuter) {
                        lastInner = inner
                        lastOuter = outer
                        shape = RoundedCornerShape(
                            topStart = inner,
                            topEnd = outer,
                            bottomEnd = outer,
                            bottomStart = inner,
                        )
                    }
                    return shape
                }
            }
        }
        // 平板侧栏展开时把缩放与圆角裁剪严格约束在右侧窗格 [inset..W] 内：
        // - 缩放支点落在右侧窗格自身中心，不向左飘进侧栏下方；
        // - 贴近侧栏的内侧圆角随 pageProgress 0→0.35 从 0dp 平滑过渡到外侧屏幕圆角，
        //   既消除静止直边切动画圆角的硬跳，又保证退远时四角圆角对称完整。
        val paneLayoutModifier = remember(contentStartInsetPx, isLtr) {
            Modifier.layout { measurable, constraints ->
                val inset = contentStartInsetPx().coerceIn(0, (constraints.maxWidth - 1).coerceAtLeast(0))
                val paneWidth = (constraints.maxWidth - inset).coerceAtLeast(1)
                val placeable = measurable.measure(
                    constraints.copy(
                        minWidth = constraints.minWidth.coerceAtMost(paneWidth),
                        maxWidth = paneWidth,
                    )
                )
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place(if (isLtr) inset else 0, 0)
                }
            }
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .drawWithContent {
                    if (!backdropSuppressed()) {
                        drawContent()
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .conditionalLayerBackdrop(
                        backdrop = navBackdrop,
                        captureEnabled = navBackdropCaptureEnabled,
                        reuseContent = true,
                    )
                    .trackBackdropPosition(navBackdrop)
                    .drawBehind {
                        // 在录制内容内读取 scrimColorProvider 建立绘制期状态依赖（保持页面切色时自动刷新）；
                        // 1:1 对齐 Glasmio Demo（GlasmioAdaptiveNavigationScaffold）：
                        // - 常规浏览与平板侧栏展开/形变期（pageProgress == 0）全视口铺当前页面底色 pageBackground()；
                        // - 全屏播放器展开（pageProgress > 0）时，若平板侧栏已展开（inset > 0），左侧 [0..inset] 仍保持
                        //   pageBackground()，仅右侧内容窗格 [inset..W] 铺黑底衬，彻底杜绝打开迷你播放器时侧栏采样变黑闪烁。
                        scrimColorProvider()
                        val bg = pageBackground()
                        if (pageProgress() > 0.001f) {
                            val inset = contentStartInsetPx().coerceIn(0, size.width.toInt())
                            if (inset > 0) {
                                drawRect(bg)
                                val paneLeft = if (isLtr) inset.toFloat() else 0f
                                val paneWidth = (size.width - inset).coerceAtLeast(0f)
                                drawRect(
                                    color = Color.Black,
                                    topLeft = androidx.compose.ui.geometry.Offset(paneLeft, 0f),
                                    size = androidx.compose.ui.geometry.Size(paneWidth, size.height),
                                )
                            } else {
                                drawRect(Color.Black)
                            }
                        } else if (
                            supportsSidebar || pageScale.value != 1f ||
                            pageCorner.value > 0.dp || bg.alpha != 1f
                        ) {
                            drawRect(bg)
                        }
                        // 无侧栏的稳态不透明窗格已铺满视口。上屏与玻璃采样复用窗格内绘制的底色。
                        if (navBackdropCaptureEnabled) {
                            onNavBackdropRecorded()
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(paneLayoutModifier)
                        // 页面缩放必须走**绘制期 canvas 变换**，不能用 graphicsLayer：
                        // graphicsLayer 会引入离屏层，而 scale 每帧变化 → 该全屏离屏层每帧重建，
                        // 连带子树里的 backdrop 生产者每帧按全屏尺寸重录（实测提交阶段 8.3ms、
                        // 等待 RenderThread 5.6ms）。canvas 变换只改绘制矩阵，不建层。
                        // 实测展开动画满帧 77.5%→87.4%，且**模糊与页面后退效果都保留**。
                        .drawWithContent {
                            scale(pageScale.value, pivot = center) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .graphicsLayer {
                            val outer = pageCorner.value
                            if (outer > 0.dp) {
                                val inset = contentStartInsetPx()
                                val inner = if (inset > 0) {
                                    outer * smoothStep(0f, 0.35f, pageProgress())
                                } else {
                                    outer
                                }
                                shape = cornerShapeCache.get(inner, outer)
                                clip = true
                            } else {
                                clip = false
                            }
                        }
                        // 绘制期读取底衬色（等价于 .background(pageBackground)，但颜色随
                        // 艺人页进出场逐帧变化，不进组合、不触发重组）。位置与 .background
                        // 一致：在 clip 与 scale 之内、内容之下。
                        .drawBehind { drawRect(pageBackground()) }
                ) {
                    content()
                }
            }

            // 底栏渐隐遮罩：覆盖底栏与迷你条所占的整段底部区域（下边界=页面底，
            // 上边界=迷你条顶边）。屏幕底到迷你条底边之间是 65% 不透明的实心段
            // （即 35% 透明），再在迷你条高度内线性渐隐到顶边为 0。位置在页面
                            // 内容之上、底栏/迷你条之下。可见艺人页使用其背景色（且随其进出场
                            // 过渡同步混入/混出），其他页面回退主题白/黑。
            //
            // **刻意画在 layerBackdrop 录制子树之外**：65% 遮罩会把玻璃采样输入
            // 压成均匀色，blur/lens 无纹理可透，底栏呈现"纯色板"。玻璃改为采样
            // 未遮罩的页面内容（纹理保留），遮罩只负责底栏周边的视觉压暗；可读性
            // 由自适应内容色 + 自适应表面纱承担。遮罩仍复制页面的窗格位置 + scale + 圆角裁剪
            // 变换，展开/收起播放器时与页面同缩放、不越出右侧窗格边界。
            if (bottomScrimHeight > 0.dp) {
                // 渐隐段占整块遮罩的高度比例：0 在顶边，1 在页面底。实心段从
                // 这个比例一直延伸到底边。
                val fadeFraction =
                    (bottomScrimFadeHeight / bottomScrimHeight).coerceIn(0f, 1f)
                val scrimAlpha = bottomScrimAlpha
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(paneLayoutModifier)
                        .drawWithContent {
                            scale(pageScale.value, pivot = center) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .graphicsLayer {
                            val outer = pageCorner.value
                            if (outer > 0.dp) {
                                val inset = contentStartInsetPx()
                                val inner = if (inset > 0) {
                                    outer * smoothStep(0f, 0.35f, pageProgress())
                                } else {
                                    outer
                                }
                                shape = cornerShapeCache.get(inner, outer)
                                clip = true
                            } else {
                                clip = false
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(bottomScrimHeight)
                            .graphicsLayer {
                                translationY = (bottomScrimHeight - compactScrimHeight).toPx() *
                                    chromeProgress().coerceIn(0f, 1f)
                            }
                            .then(
                                if (scrimPointerEnabled) {
                                    Modifier.pointerInput(Unit) {
                                        // 拦截底栏/迷你条区域缝隙（左右边距、手势栏、胶囊间距等）的触摸事件，
                                        // 防止误触穿透到下方的页面内容产生点击反馈。
                                        // 注意：搜索输入态必须整段摘除 pointerInput 节点，不能仅跳过 consume()——
                                        // Compose 兄弟节点只要挂着 pointerInput 就会截断命中测试，导致下层搜索页收不到点击。
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .drawWithCache {
                                var cachedColor = Color.Unspecified
                                var cachedAlpha = Float.NaN
                                var cachedBrush: Brush? = null
                                onDrawBehind {
                                    // Read the registered animated State in draw, not composition:
                                    // the artist's existing color animation directly drives each frame.
                                    val effectiveAlpha = scrimAlpha *
                                        scrimVisibility.value *
                                        bottomScrimPlayerAlpha(pageProgress()) *
                                        yos.music.player.ui.navigation.ArtistPageAppearance.bottomScrimAlphaScale()
                                    if (effectiveAlpha > 0.002f) {
                                        val scrimColor = scrimColorProvider()
                                        val brush = if (cachedBrush != null &&
                                            scrimColor == cachedColor &&
                                            effectiveAlpha == cachedAlpha
                                        ) {
                                            cachedBrush!!
                                        } else {
                                            Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0f to scrimColor.copy(alpha = 0f),
                                                    fadeFraction to scrimColor.copy(alpha = effectiveAlpha),
                                                    1f to scrimColor.copy(alpha = effectiveAlpha)
                                                )
                                            ).also {
                                                cachedColor = scrimColor
                                                cachedAlpha = effectiveAlpha
                                                cachedBrush = it
                                            }
                                        }
                                        drawRect(brush = brush)
                                    }
                                }
                            }
                    )
                }
            }
        }
    }

    @Composable
    private fun NavBottomVisual(
        bottomChrome: BottomChromeState,
        chromeProgress: () -> Float,
        chromeProgressState: State<Float>,
        expandedNavigationBounds: androidx.compose.runtime.MutableState<Rect?>,
        compactTargetBounds: () -> Rect?,
        chromeGate: Modifier = Modifier,
        chromePointerGate: Modifier = Modifier,
        navBackdrop: GlasmioBackdrop,
        visibleHouses: List<HouseId>,
        bottomBarVisibility: State<Float>,
        searchChromeVisibility: State<Float>,
        hideBottomBarOnly: Boolean,
        navBarBottomInsetPx: Float,
        selectedHouse: () -> HouseId,
        onHouseSelected: (HouseId) -> Unit,
        onHouseReselected: (HouseId) -> Unit,
        houseItems: Map<HouseId, NavItem>,
        bottomBarWidthPx: androidx.compose.runtime.MutableIntState,
        height: androidx.compose.runtime.MutableIntState,
        isPhonePortrait: Boolean,
        compactButtonSize: Dp,
        glassProbe: yos.music.player.code.utils.others.GlassProbe,
        playerProgress: () -> Float = { 0f },
        occluded: () -> Boolean = { false },
        freezeSample: (() -> Boolean)? = null,
    ) {
        YosWrapper {
            val hideBottomBarOnlyState = rememberUpdatedState(hideBottomBarOnly)
            val applyExitLayer = remember(bottomBarVisibility, searchChromeVisibility) {
                derivedStateOf {
                    hideBottomBarOnlyState.value ||
                        (bottomBarVisibility.value * searchChromeVisibility.value) < 0.999f
                }
            }
            // 让实时玻璃采样只使底栏自己的绘制层失效，避免重录外层窗口。
            // 稳态 alpha 为 1，Auto 合成直接绘制。
            val barLayerModifier = Modifier.graphicsLayer {
                if (applyExitLayer.value) {
                    val vis = bottomBarVisibility.value * searchChromeVisibility.value
                    alpha = vis
                    translationY = (1f - vis) * (height.intValue + navBarBottomInsetPx + 12.dp.toPx())
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .then(chromeGate),
                contentAlignment = Alignment.BottomCenter,
            ) {
                // 对齐 MeiloX 底栏下沉：仅在 placement 阶段读取 playerProgress，零逐帧重组/重测量；
                // 底栏完全滑出屏幕底部（+2dp 余量）或被全屏播放器遮挡时跳过 place，立即脱离 HWUI prepareTree。
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val extraClearancePx = 16.dp.toPx()
                            val detachClearancePx = 2.dp.roundToPx()
                            layout(placeable.width, placeable.height) {
                                val slidePx = bottomBarPlayerSinkOffsetPx(
                                    progress = playerProgress(),
                                    barHeightPx = placeable.height.toFloat(),
                                    extraClearancePx = extraClearancePx,
                                ).roundToInt()
                                if (shouldPlaceSinkingBottomBar(
                                        slidePx = slidePx,
                                        barHeightPx = placeable.height,
                                        detachClearancePx = detachClearancePx,
                                        occluded = occluded(),
                                    )
                                ) {
                                    placeable.place(0, slidePx)
                                }
                            }
                        }
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                if (isPhonePortrait) {
                    val detachTrailing = SettingsLibrary.BottomBarDetachSearch
                    val trailingHouse = remember(visibleHouses, detachTrailing) {
                        if (visibleHouses.size >= 2) {
                            if (detachTrailing) compactRightHouse(visibleHouses) else visibleHouses.lastOrNull()
                        } else {
                            null
                        }
                    }
                    val mainHouses = remember(visibleHouses, trailingHouse) {
                        if (trailingHouse == null) visibleHouses else visibleHouses.filter { it != trailingHouse }
                    }
                    val demoMainItems = remember(mainHouses, houseItems) {
                        mainHouses.map { house ->
                            houseItems.houseGlasmioTabItem(house)
                        }
                    }
                    val demoTrailingItem = remember(trailingHouse, houseItems) {
                        trailingHouse?.let { house ->
                            houseItems.houseGlasmioTabItem(house)
                        }
                    }
                    val originHouse = bottomChrome.origin
                    val demoCompactItem = remember(originHouse, mainHouses, houseItems) {
                        if (originHouse in mainHouses) {
                            houseItems.houseGlasmioTabItem(originHouse)
                        } else {
                            null
                        }
                    }
                    val currentHouse = selectedHouse()
                    SonifyDemoBottomBar(
                        items = demoMainItems,
                        trailingItem = demoTrailingItem,
                        selectedKey = currentHouse,
                        onSelected = { house ->
                            bottomChrome.setCollapsed(false)
                            bottomChrome.recordHouse(house, visibleHouses)
                            if (house == selectedHouse()) {
                                onHouseReselected(house)
                            } else {
                                onHouseSelected(house)
                            }
                        },
                        onReselect = { house ->
                            bottomChrome.setCollapsed(false)
                            onHouseReselected(house)
                        },
                        onExpand = { bottomChrome.setCollapsed(false) },
                        compactProgress = chromeProgressState,
                        compactItem = demoCompactItem,
                        detachTrailingItem = detachTrailing,
                        compactSize = compactButtonSize,
                        backdrop = navBackdrop,
                        modifier = barLayerModifier
                            .fillMaxWidth(0.93f)
                            .onSizeChanged {
                                bottomBarWidthPx.intValue = it.width
                                height.intValue = it.height
                            }
                            .then(chromePointerGate)
                            .then(yos.music.player.ui.launch.launchRevealModifier(7)),
                    )
                } else {
                    val navItems = remember(visibleHouses, houseItems) {
                        visibleHouses.map { house ->
                            houseItems.getValue(house)
                        }
                    }
                    val externalIndex: () -> Int = {
                        visibleHouses.indexOf(selectedHouse())
                    }
                    BottomNavigator(
                        chromeProgress = chromeProgress,
                        compactTargetBounds = compactTargetBounds,
                        onExpandedNavigationBounds = { expandedNavigationBounds.value = it },
                        initialIndex = remember { externalIndex().coerceAtLeast(0) },
                        externalIndex = externalIndex,
                        onIndexChange = { index ->
                            bottomChrome.setCollapsed(false)
                            val house = visibleHouses.getOrNull(index) ?: return@BottomNavigator
                            if (house == selectedHouse()) {
                                onHouseReselected(house)
                            } else {
                                onHouseSelected(house)
                            }
                        },
                        onTabReselected = { index ->
                            bottomChrome.setCollapsed(false)
                            val house = visibleHouses.getOrNull(index) ?: return@BottomNavigator
                            if (house == selectedHouse()) {
                                onHouseReselected(house)
                            }
                        },
                        items = navItems,
                        containerGlassEnabled = glassProbe.navContainerGlass,
                        hiddenProducerEnabled = glassProbe.navHiddenProducer,
                        tabGlassEnabled = glassProbe.navTabGlass,
                        freezeSample = freezeSample,
                        horizontalTabLayout = true,
                        freezeBounds = { playerProgress() > 0.001f },
                        modifier = barLayerModifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth(0.93f)
                            .onSizeChanged {
                                bottomBarWidthPx.intValue = it.width
                                height.intValue = it.height
                            }
                            .then(chromePointerGate)
                            .then(yos.music.player.ui.launch.launchRevealModifier(7)),
                        backdrop = navBackdrop,
                    )
                }
                }
            }
        }
    }

    @Composable
    fun CheckAndRequestPermission() {
        val context = LocalContext.current
        val requestPermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            updateStartupReady = true
            val isGranted = permissions.entries.all { it.value }
            if (isGranted) {
                // Load music list here
                loadMusic(context, enforce = true)
                sendBroadcast(Intent("yos.music.player.BLUETOOTH_STATUS_REFRESH"))
            } else {
                // Set music list to empty if permission is denied
                // mainMusicList.value = mutableListOf()
            }
        }

        YosWrapper {
            LaunchedEffect(Unit) {

                var permissions = emptyArray<String>()

                if ((hasScopedStorageWithMediaTypes()
                            && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_MEDIA_AUDIO
                    ) != PackageManager.PERMISSION_GRANTED)
                    /*|| (!hasScopedStorageV2()
                            && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) != PackageManager.PERMISSION_GRANTED)*/
                    || (!hasScopedStorageWithMediaTypes()
                            && ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    ) != PackageManager.PERMISSION_GRANTED)
                ) {
                    permissions += arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

                    if (hasScopedStorageWithMediaTypes()) {
                        permissions += arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
                    }
                }

                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        permissions += Manifest.permission.BLUETOOTH_CONNECT
                }

                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissions += Manifest.permission.POST_NOTIFICATIONS
                }

                if (permissions.isNotEmpty()) {
                    requestPermissionLauncher.launch(permissions)
                }
                else {
                    loadMusic(context)
                    updateStartupReady = true
                }
            }
        }
    }


    /*LaunchedEffect(permissionState.value) {
            val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }

            if (hasPermission) {
                permissionState.value = PermissionState.DENIED
                loadMusic(context)
            }
        }

        val showDialog = remember("CheckPermission_showDialog") {
            derivedStateOf { permissionState.value != PermissionState.DENIED  }
        }

        if (showDialog.value) {
            val dialogProperties = ModalBottomSheetProperties(
                securePolicy = SecureFlagPolicy.Inherit,
                isFocusable = true,
                shouldDismissOnBackPress = false
            )

            val bottomSheetState = rememberModalBottomSheetState()
            val scope = rememberCoroutineScope()

            YosWrapper {
                OptionDialog(
                    title = stringResource(id = R.string.permission_grant_title),
                    subTitle = stringResource(id = R.string.permission_grant_subtitle),
                    content = {
                        Text(text = stringResource(id = R.string.permission_grant_desc))
                    },
                    positiveContent = stringResource(id = R.string.permission_grant_button_positive),
                    properties = dialogProperties,
                    bottomSheetState = bottomSheetState,
                    onPositive = {
                        scope.launch { bottomSheetState.hide() }.invokeOnCompletion {
                            if (!bottomSheetState.isVisible) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    requestPermissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
                                } else {
                                    requestPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                                }
                                permissionState.value = PermissionState.DENIED
                            }
                        }
                    },
                    negativeContent = stringResource(id = R.string.permission_grant_button_negative),
                    onNegative = {
                        scope.launch { bottomSheetState.hide() }.invokeOnCompletion {
                            if (!bottomSheetState.isVisible) {
                                mainMusicList.value = mutableListOf()
                                permissionState.value = PermissionState.DENIED
                            }
                        }
                    }
                ) {
                    mainMusicList.value = mutableListOf()
                    permissionState.value = PermissionState.DENIED
                }
            }
        }*/

    /*enum class PermissionState {
        UNKNOWN,
        GRANTED,
        DENIED
    }*/

    private fun loadMusic(context: Context, enforce: Boolean = false) {
        val needRefresh = SettingsLibrary.RefreshEveryTime
        if (needRefresh || enforce) {
            mediaViewModel.viewModelScope.launch(Dispatchers.IO) {
                // Application中已还原，这里算是后台扫描
                // mainMusicList.value = MusicScanner(context).getMusicList()
                MusicLibrary.scanMedia(context)
                println("刷新媒体库")
            }
        }
    }

}

fun readFile(path: String): String? {
    return try {
        File(path).readText()
    } catch (e: Exception) {
        //e.printStackTrace()
        null
    }
}

// 底栏渐隐遮罩的基础不透明度。播放器展开/收回动画覆盖层的颜色与透明度
// 都跟随同一来源（遮罩颜色取 scrimColorProvider，alpha 取本常量），
// 保证动画期外壳与迷你条周围环境观感一致。两处必须同源，改这里即同步。
private const val bottomScrimAlpha = 0.65f

/**
 * 全屏沉浸页的全局 chrome 门禁（底栏 / 迷你播放条 / 播放壳）。
 *
 * [hidden] 为 true 时整棵子树**不绘制**（不是 alpha=0）：alpha=0 仍会让玻璃 producer
 * 每帧录制全屏 display list，而画廊页面本身已经有两层背景糊图 + 6 张封面在跑。
 * 与 `HouseLayer` 的 `drawWhenHidden` 同一条思路——隐藏页一个绘制节点都不挂。
 *
 * 组合与布局保持不变：销毁子树会丢 NowPlaying 的滚动/页面状态，重新出现时还要
 * 重建 backdrop 节点（圆角蒙版按尺寸重录，会闪一帧）。
 */
private fun Modifier.appChromeGate(hidden: Boolean): Modifier =
    if (!hidden) this
    else this
        .drawWithContent { /* 隐藏：不绘制任何内容 */ }
        // 同时从无障碍树里摘掉：不可见的底栏 Tab 若还留在语义树里，读屏会念出
        // 「主页 / 喜爱 / 资料库 / 搜索」，等于把隐藏的 chrome 又暴露了一遍。
        .semantics { invisibleToUser() }

/**
 * 与 [appChromeGate] 配套的**命中测试**门禁。
 *
 * 只停绘制不够：子树里的 clickable/draggable 仍然参与命中测试，画廊页面底部
 * 会存在一条"看不见但会响应"的底栏——在那里点一下会直接跳 Tab。
 *
 * 在 [PointerEventPass.Initial] 阶段消费事件即可：本节点的子节点（底栏 Tab、
 * 迷你条按钮）收不到，而消费发生在自己边界内。
 * **边界假设已被实测推翻**：画廊底部药丸（距屏底 28dp、高 46dp）恰好落在壳底带
 * 与底栏的范围内——门禁在 Initial 阶段整段消费后药丸自己也收不到事件（实机
 * "点播放没反应/不能暂停"的根因之一）。因此画廊期由 SharedNavHost 的
 * zIndex 提升保证页面压在 chrome 之上、chrome 不进入命中路径，门禁退化为兜底。
 * 必须挂在**边界紧贴内容**的节点上（底栏 Column、播放壳 Box），不能挂在
 * fillMaxSize 的外层容器上，否则会吞掉整屏的横向翻页手势。
 */
private fun Modifier.appChromePointerGate(hidden: Boolean): Modifier =
    if (!hidden) this
    else this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            }
        }
    }

/**
 * 封面 morph 的几何来源。
 *
 * 保存四个节点的"活" LayoutCoordinates：外壳内容 Box、全屏播放页 Box、
 * 迷你封面、全屏 Album 封面。换算在**绘制阶段**进行，因此读到的都是当帧布局，
 * 不存在"写入时机不同步"的漂移。
 *
 * 为什么不用窗口绝对坐标（这是"封面顶边被壳裁掉"的根因）：
 * 外壳在展开时高度从 62dp 长到整屏，而 morph 层与全屏播放页都是
 * requiredSize(屏幕宽, 屏幕高) 的节点——**比外壳大**。Compose 对超出父容器的
 * 子节点会按对齐方式居中放置，于是它们的原点并不在外壳顶边，而是随外壳高度
 * 上下漂浮（实测 hero.y == 外壳顶 + (外壳高 − 屏幕高)/2，逐帧吻合）。
 * 用这个漂浮的原点去减封面坐标，插值出来的轨迹中段就会拱到壳顶之上被裁。
 *
 * 因此这里改成量取**相对各自稳定父容器的偏移**：
 *  - 迷你封面相对外壳内容（迷你条就贴在外壳内容顶边，偏移恒定）；
 *  - 全屏封面相对播放页（页面内部布局与展开进度无关，偏移恒定）。
 * 两个偏移在整段动画中都是常量，插值在"外壳内容坐标系"里就是一条直线，
 * 两端点都为正 → 封面始终落在壳内，且两端与真实封面逐像素重合。
 */
private class CoverMorphGeometry {
    var shell: LayoutCoordinates? = null
    var page: LayoutCoordinates? = null
    var mini: LayoutCoordinates? = null
    var album: LayoutCoordinates? = null
    // 顶栏 PlayingBar 69dp 小封面（经典歌词 / 播放列表 / 评论页）。它常驻组合（在 AnimatedContent
    // 之外），所以任何时候都能上报；页面封面端点按 q 在小封面栏与 album 之间插值。
    var bar: LayoutCoordinates? = null
    // 「底部信息栏」歌词页 48dp 小封面（紧贴进度条正上方）。同样常驻组合上报。
    var bottomBar: LayoutCoordinates? = null
    var hero: LayoutCoordinates? = null

    val ready = mutableStateOf(false)
    val barInPageRect = mutableStateOf<Rect?>(null)
    val bottomBarInPageRect = mutableStateOf<Rect?>(null)
    // 队列内联当前歌曲头滚动偏移（px）与可见度：全屏静态渐进模糊封面模式下用于同步位移 69dp 小封面卡片。
    val queueHeaderOffsetPx = mutableFloatStateOf(0f)
    val queueHeaderAlpha = mutableFloatStateOf(1f)

    fun refreshReady() {
        ready.value = shell != null && page != null && mini != null &&
                (album != null || bar != null || bottomBar != null)
    }

    fun updateBarInPageRect() {
        val computed = localRect(page, bar)
        if (computed != null && barInPageRect.value != computed) {
            barInPageRect.value = computed
        }
    }

    fun updateBottomBarInPageRect() {
        val computed = localRect(page, bottomBar)
        if (computed != null && bottomBarInPageRect.value != computed) {
            bottomBarInPageRect.value = computed
        }
    }

    // 迷你封面在外壳内容坐标系中的矩形（恒定：始终在壳顶下方 11dp）。
    fun miniInHero(hero: LayoutCoordinates?): Rect? = localRect(hero, mini)

    // 播放页在外壳内容坐标系中的矩形（页面比壳高，壳变矮时其上浮量 = (壳高−屏高)/2）。
    // 全屏端点模式下封面的纵向顶边下界锚定它，使封面与页面内容同步移动。
    fun pageInHero(hero: LayoutCoordinates?): Rect? = localRect(hero, page)

    // 顶栏 69dp 小封面在外壳内容坐标系中的矩形。
    fun barInHero(hero: LayoutCoordinates?): Rect? = localRect(hero, bar)

    // 底部信息栏 48dp 小封面在外壳内容坐标系中的矩形。
    fun bottomBarInHero(hero: LayoutCoordinates?): Rect? = localRect(hero, bottomBar)

    // 全屏 Album 封面在**外壳内容坐标系**中的矩形。
    //
    // 必须用"相对外壳"而不是"相对播放页"：播放页是 requiredSize(屏幕宽,屏幕高)
    // 的节点，比外壳高，会被 Compose 垂直居中，因此它相对外壳原点会上下漂浮
    // （真机实测：p=0.857 时 pageRelHero.top = -184，p=1.0 时回到 0）。
    // 用页内偏移当终点会丢掉这 184px 的漂浮量——动画途中封面被压低约 184px，
    // 落位时再猛地补上，表现就是"封面略低、结束时往上闪一下"。
    // 相对外壳测量则在落位时与真实封面逐像素一致（p=1 时 pageRelHero=0，两者等价），
    // 且随外壳同步平移、轨迹自然。
    fun albumInHero(hero: LayoutCoordinates?): Rect? = localRect(hero, album)
}

// 把 child 的布局矩形换算到 space 的坐标系。这里故意不读取
// localBoundingBoxOf：shared-element 的绘制变换属于另一条转场，不能污染
// PlayerShell morph 的稳定布局基准。child 本身是明确的正方形内容容器。
private fun localRect(space: LayoutCoordinates?, child: LayoutCoordinates?): Rect? {
    if (space == null || child == null || !space.isAttached || !child.isAttached) return null
    return try {
        val topLeft = space.localPositionOf(child, Offset.Zero)
        val size = child.size
        if (size.width <= 0 || size.height <= 0) return null
        Rect(
            left = topLeft.x,
            top = topLeft.y,
            right = topLeft.x + size.width,
            bottom = topLeft.y + size.height
        )
    } catch (e: IllegalStateException) {
        null
    }
}

// 视觉圆角：迷你封面 4dp → 顶栏 69dp 小封面 5dp → 全屏 Album 8dp，与
// ShadowImageWithCache 的入参保持一致。各处迷你/顶栏封面的 cornerRadius
// 必须与此同步，否则 morph 交接瞬间圆角会跳变。
// 例外：全屏静态封面端点模式（设置 NowplayingStaticFullScreenAlbum 且竖屏）下
// 大封面档圆角为 0（真实满屏出血封面无圆角），见 CoverMorphLayer 内 albumCornerDp。
private val morphCornerStartDp = 4f
private val morphCornerBarDp = 5f
private val morphCornerEndDp = 8f

// 页面封面进度 q 的动画规格：与 NowPlaying 的标题/按钮共享元素 morph 同款
// spring(1.2f, 800f, 0.001f)，保证封面与文字同曲线同拍。
private val coverMorphSpring = spring<Float>(
    dampingRatio = 0.96f,
    stiffness = 400f,
    visibilityThreshold = 0.0005f
)

internal fun shouldSwapBackgroundDimensions(
    rawW: Int,
    rawH: Int,
    cfgWPx: Float,
    cfgHPx: Float,
    configLandscape: Boolean,
): Boolean {
    if (rawW <= 0 || rawH <= 0 || cfgWPx <= 0f || cfgHPx <= 0f) return false
    if ((rawW > rawH) == configLandscape) return false
    return kotlin.math.abs(rawW - cfgWPx) > kotlin.math.abs(rawW - cfgHPx) &&
        kotlin.math.abs(rawH - cfgHPx) > kotlin.math.abs(rawH - cfgWPx)
}

@androidx.compose.runtime.Composable
private fun ProgressivePlayerShellBackground(
    parentWidthPx: Int,
    parentHeightPx: Int,
    nowPage: String,
    coverPageProgress: () -> Float,
    barStyleProgress: () -> Float,
    coverGeometry: CoverMorphGeometry,
    artworkUri: () -> android.net.Uri?,
    isAudioPlaying: () -> Boolean,
    showMiniPlayer: Boolean,
    shellBackgroundEffect: Boolean,
    trackArtworkTransition: yos.music.player.ui.widgets.effects.TrackArtworkTransition?,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val isTabletDevice = configuration.smallestScreenWidthDp >= 600
    val isLandscapeMode = configuration.screenWidthDp > configuration.screenHeightDp

    val (slotKey, defaultForSlot) = when {
        isLandscapeMode && isTabletDevice ->
            ProgressiveBlurDemoPrefs.SLOT_TABLET_LANDSCAPE to ProgressiveBlurConfig.defaultTabletLandscape()
        isLandscapeMode ->
            ProgressiveBlurDemoPrefs.SLOT_PHONE_LANDSCAPE to ProgressiveBlurConfig.defaultPhoneLandscape()
        isTabletDevice ->
            ProgressiveBlurDemoPrefs.SLOT_TABLET_PORTRAIT to ProgressiveBlurConfig.defaultTabletPortrait()
        else ->
            ProgressiveBlurDemoPrefs.SLOT_PHONE_PORTRAIT to ProgressiveBlurConfig.defaultPhonePortrait()
    }
    val prefsVersion = ProgressiveBlurDemoPrefs.configVersion
    val blurConfig = remember(slotKey, prefsVersion) {
        ProgressiveBlurDemoPrefs.load(slotKey, defaultForSlot)
    }

    val fallbackW = with(density) { configuration.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val fallbackH = with(density) { configuration.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    val (viewportW, viewportH) = if (parentWidthPx > 0 && parentHeightPx > 0) {
        if (
            shouldSwapBackgroundDimensions(
                rawW = parentWidthPx,
                rawH = parentHeightPx,
                cfgWPx = fallbackW,
                cfgHPx = fallbackH,
                configLandscape = isLandscapeMode,
            )
        ) {
            parentHeightPx.toFloat() to parentWidthPx.toFloat()
        } else {
            parentWidthPx.toFloat() to parentHeightPx.toFloat()
        }
    } else {
        fallbackW to fallbackH
    }
    val resolvedSplits = ProgressiveBlurMath.resolveMirrorSplits(
        viewportWidth = viewportW,
        viewportHeight = viewportH,
        config = blurConfig,
    )
    val tabletSplitTarget = if (isLandscapeMode && isTabletDevice && nowPage != Album) 1f else 0f
    val tabletSplitAnim = remember { Animatable(tabletSplitTarget) }
    val lastTabletLandscapeMode = remember { mutableStateOf(isLandscapeMode) }
    LaunchedEffect(isLandscapeMode, isTabletDevice, nowPage) {
        val target = if (isLandscapeMode && isTabletDevice && nowPage != Album) 1f else 0f
        if (lastTabletLandscapeMode.value != isLandscapeMode) {
            lastTabletLandscapeMode.value = isLandscapeMode
            tabletSplitAnim.snapTo(target)
        } else {
            tabletSplitAnim.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            )
        }
    }
    val latestIsLandscapeMode by rememberUpdatedState(isLandscapeMode)
    val latestIsTabletDevice by rememberUpdatedState(isTabletDevice)
    val latestSplitX by rememberUpdatedState(resolvedSplits.splitX)
    val latestSplitTarget by rememberUpdatedState(tabletSplitTarget)
    val latestCoverPageProgress by rememberUpdatedState(coverPageProgress)
    val coverOriginXProvider = remember {
        {
            if (latestIsLandscapeMode && latestIsTabletDevice) {
                val splitProgress = if (lastTabletLandscapeMode.value != latestIsLandscapeMode) {
                    latestSplitTarget
                } else {
                    tabletSplitAnim.value
                }
                ProgressiveBlurMath.centeredOriginX(latestSplitX, splitProgress)
            } else {
                0f
            }
        }
    }
    val pageBlurProgressProvider = remember {
        {
            if (!latestIsLandscapeMode) {
                (1f - latestCoverPageProgress()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
    }

    val bgEffectOn = SettingsLibrary.NowplayingBackgroundEffect
    if (bgEffectOn && shellBackgroundEffect) {
        YosFloatingLight(
            modifier = Modifier.fillMaxSize(),
            album = artworkUri,
            isPlaying = isAudioPlaying,
            nowPage = { nowPage },
            showMiniPlayer = showMiniPlayer,
            enableMesh = true,
            crossfade = trackArtworkTransition,
        )
    }

    val statusTopPx = yos.music.player.ui.widgets.basic.rawStatusBarsTopPx().toFloat()
    val barStyleT = barStyleProgress().coerceIn(0f, 1f)
    val morphTargetRect = if (!isLandscapeMode && parentWidthPx > 0 && parentHeightPx > 0) {
        val cachedTop = coverGeometry.barInPageRect.value
        val rawTop = localRect(coverGeometry.page, coverGeometry.bar) ?: cachedTop
        val cachedBottom = coverGeometry.bottomBarInPageRect.value
        val rawBottom = localRect(coverGeometry.page, coverGeometry.bottomBar) ?: cachedBottom
        val rawBar = when {
            rawTop != null && rawBottom != null -> lerpRect(rawTop, rawBottom, barStyleT)
            barStyleT > 0.5f && rawBottom != null -> rawBottom
            rawTop != null -> rawTop
            rawBottom != null -> rawBottom
            else -> null
        }
        if (rawBar != null && rawBar.width > 1f && rawBar.height > 1f) {
            val queueOff = if (nowPage == yos.music.player.ui.pages.NowPlayingPage.PlayingList && barStyleT < 0.5f) {
                coverGeometry.queueHeaderOffsetPx.floatValue
            } else 0f
            val shiftedTop = if (queueOff < 0f) {
                val exitSpan = (rawBar.top + rawBar.height).coerceAtLeast(rawBar.height)
                rawBar.top + queueOff * (exitSpan / rawBar.height.coerceAtLeast(1f))
            } else {
                rawBar.top + queueOff
            }
            val shiftedBottom = shiftedTop + rawBar.height
            Rect(
                left = (rawBar.left / viewportW).coerceIn(0f, 1f),
                top = shiftedTop / viewportH,
                right = (rawBar.right / viewportW).coerceIn(0f, 1f),
                bottom = shiftedBottom / viewportH,
            )
        } else {
            val leftPx = with(density) { 28.5.dp.toPx() }
            val topPx = statusTopPx + with(density) { 44.dp.toPx() }
            val sizePx = with(density) { 69.dp.toPx() }
            Rect(
                left = leftPx / viewportW,
                top = topPx / viewportH,
                right = (leftPx + sizePx) / viewportW,
                bottom = (topPx + sizePx) / viewportH,
            )
        }
    } else {
        null
    }

    val dynamicCoverEnabled = SettingsLibrary.NowPlayingDynamicCover
    ProgressiveVideoBlurBackground(
        videoUri = if (dynamicCoverEnabled) DynamicCoverState.videoUri else null,
        fallbackArtworkUrl = artworkUri(),
        config = blurConfig,
        isPlaying = isAudioPlaying() && !showMiniPlayer,
        forceStaticCover = !dynamicCoverEnabled,
        alphaFadeMode = bgEffectOn,
        morphTargetRect = morphTargetRect,
        morphCornerPx = with(density) { 5.dp.toPx() },
        renderingActive = !showMiniPlayer,
        coverOriginXProvider = coverOriginXProvider,
        pageBlurProgressProvider = pageBlurProgressProvider,
        artworkTransition = trackArtworkTransition,
        modifier = Modifier.fillMaxSize(),
    )
}

// 封面 morph 层的布局基准上限：与 NowPlaying 全屏封面的限宽一致。
// 基准取"不小于两个端点"的尺寸，于是整个 morph 只缩小、不放大，
// 图片始终以足够的分辨率绘制，不会出现先放大再缩小的糊边。
private val morphBaseMaxWidth = 460.dp

// 一次 morph 的解算结果：hero 层局部坐标下的目标矩形、相对基准的缩放，
// 以及**实际生效的页面封面档位** pageT（0=顶栏 69dp 小封面，1=大封面）——
// 用于圆角等样式的插值。横屏没有顶栏小封面（bar 不可用）时 pageT 恒为 1。
private class MorphFrame(
    val left: Float,
    val top: Float,
    val size: Float,
    val scale: Float,
    val pageT: Float
)

// 解算当前帧：两个端点都已在"外壳内容坐标系"中，直接按 progress 直线插值。
//
// 只在绘制阶段调用，因此读到的永远是当帧布局（不会像把 LayoutCoordinates 存进
// MutableState 那样被冻结在首帧），也不会产生逐帧重组与逐帧状态写入——
// 绘制块本来就要逐帧读 progress 才能跟手，这些几何读数只是顺带。
//
// 轨迹为什么是直线而不是抛物线：两个端点都锚在外壳内容顶边
// （迷你封面在顶边下 11dp，全屏封面在顶边下约 160dp），且外壳内容随壳顶边
// 同步上移，所以"封面粘在拉伸的壳上"这条物理直觉对应的正是直线——
// 封面跟着壳上移，同时相对壳缓慢下滑到自己的槽位。直线也保证两端点同为正、
// 轨迹不会拱出壳顶（抛物线/缓动在中段会顶到壳沿之上被裁，真机实测过）。
private fun resolveMorphFrame(
    geometry: CoverMorphGeometry,
    hero: LayoutCoordinates?,
    progress: Float,
    pageProgress: Float,
    barStyleProgress: Float,
    basePx: Float,
    handoffRect: Rect? = null,
    // 全屏静态封面端点模式：album 端点是 1.12×层宽的出血方图，本就合法超出壳宽，
    // 安全网钳制对它只会制造"接管瞬间突然缩小"的跳变，须跳过。
    fullScreen: Boolean = false
): MorphFrame? {
    val mini = geometry.miniInHero(hero) ?: return null
    // 页面小封面端点：按 barStyleProgress 在顶栏 69dp 与底部信息栏 48dp 之间插值；
    // 页面封面端点再按 pageProgress 在小封面端点与大封面之间插值。
    val topBar = geometry.barInHero(hero)
    val bottomBar = geometry.bottomBarInHero(hero)
    val barT = barStyleProgress.coerceIn(0f, 1f)
    val bar = when {
        topBar != null && bottomBar != null -> lerpRect(topBar, bottomBar, barT)
        barT > 0.5f && bottomBar != null -> bottomBar
        topBar != null -> topBar
        bottomBar != null -> bottomBar
        else -> null
    }
    val album = geometry.albumInHero(hero)
    val pageCover = handoffRect ?: when {
        album != null && bar != null -> lerpRect(bar, album, pageProgress.coerceIn(0f, 1f))
        album != null -> album
        bar != null -> bar
        else -> null
    } ?: return null
    // 实际生效的页面封面档位：两端都在时按 q 插值；只有一端时恒为那一端
    // （横屏没有 bar → 恒为大封面档）。
    val pageT = when {
        album != null && bar != null -> pageProgress.coerceIn(0f, 1f)
        album != null -> 1f
        else -> 0f
    }
    if (basePx <= 0f) return null
    val p = progress.coerceIn(0f, 1f)
    // 封面视觉上必须始终是正方形。真实图片节点由 fillMaxWidth()
    // + aspectRatio(1f) 决定尺寸，因此终点必须以 width 为准；不能取较小边，
    // 否则一个测量上的高度差会让 morph 最后一帧比静态封面小，交接时突然放大。
    // 高度只作为诊断意义上的布局信息，不参与正方形尺寸解算。
    val miniSize = mini.width
    val pageSize = pageCover.width
    if (miniSize <= 0f || pageSize <= 0f) return null
    var size = miniSize + (pageSize - miniSize) * p
    if (size <= 0f) return null
    val miniCenter = Offset(
        mini.left + miniSize / 2f,
        mini.top + miniSize / 2f
    )
    val pageCenter = Offset(
        pageCover.left + pageSize / 2f,
        pageCover.top + pageSize / 2f
    )
    val center = Offset(
        miniCenter.x + (pageCenter.x - miniCenter.x) * p,
        miniCenter.y + (pageCenter.y - miniCenter.y) * p
    )
    var left = center.x - size / 2f
    var top = center.y - size / 2f

    val heroW = if (hero != null && hero.isAttached) hero.size.width.toFloat() else 0f
    val heroH = if (hero != null && hero.isAttached) hero.size.height.toFloat() else 0f
    // 安全网：极端情况下（例如壳还没长开、而封面已按 progress 长大）
    // 把封面平移回壳内；平移放不下才收缩。
    // 全屏静态封面端点模式（fullScreen）只豁免**横向**钳制：它的 album 端点是
    // 1.12×层宽的出血方图，左右溢出壳是合法静止态，横向钳制会把端点改写成
    // "缩回壳宽"的卡片（接管第一帧表现为封面突然缩小）。**纵向钳制必须常开**：
    // 封面顶边一旦跑进负值就会伸出壳顶被壳 clip 硬切（真机："封面超出页面"）。
    if (heroW > 0f && heroH > 0f) {
        val maxScale = if (fullScreen) heroH / size else minOf(heroW / size, heroH / size)
        if (maxScale < 1f) size *= maxScale
        left = center.x - size / 2f
        top = center.y - size / 2f
        if (!fullScreen) {
            left = left.coerceIn(0f, (heroW - size).coerceAtLeast(0f))
        }
        top = top.coerceIn(0f, (heroH - size).coerceAtLeast(0f))
    }
    return MorphFrame(left, top, size, size / basePx, pageT)
}

// 两个矩形按 t 直线插值（逐分量）。
private fun lerpRect(a: Rect, b: Rect, t: Float): Rect = Rect(
    left = a.left + (b.left - a.left) * t,
    top = a.top + (b.top - a.top) * t,
    right = a.right + (b.right - a.right) * t,
    bottom = a.bottom + (b.bottom - a.bottom) * t
)

/**
 * 外壳单封面层：在迷你封面矩形与全屏 Album 封面矩形之间，按同一条 progress
 * 插值位置、尺寸、圆角与阴影。
 *
 * 实现要点（每条都对应一个踩过的坑）：
 *  - 节点**固定**在基准尺寸，只用 graphicsLayer 做平移/缩放，不逐帧改布局，
 *    避免每帧重新测量图片与重建离屏纹理；
 *  - 圆角、描边、阴影都在节点自身的绘制里完成，并按 1/scale 反向补偿本地值。
 *    补偿必须用**当前帧解算出的 scale**，不能用节点自身尺寸算——
 *    节点尺寸永远是基准值，那样算出来恒等于 1，补偿失效，
 *    圆角会被缩成直角、描边会被缩成 1px（真机实测过）；
 *  - 阴影按与全屏封面同一套参数（ShadowType.Large + Overlay）绘制，
 *    透明度从迷你态 0 渐显到 0.23，落位交回原节点时两端像素一致，
 *    不会出现"动画结束突然冒出一层阴影"；
 *  - 不挂 Offscreen / backdrop / blur：这些是展开掉帧的已知主因，
 *    圆角用 clipPath 完成，描边用极便宜的路径描边，阴影只做一次模糊；
 *  - active 为 false 时整层不绘制，静止端点交回原封面节点。
 *
 * 按压 3D 倾斜与高光涟漪（coverState）：统一在单张 Canvas 上通过图层阶段
 * `graphicsLayer` 施加绕当前封面中心点的 3D 倾斜与缩放（含阴影同步倾斜），并在
 * 绘制阶段调用 `drawCoverArtworkOverlays` 叠加白色描边高光与扩散涟漪——不再拆出
 * 独立的 Compose 倾斜接力节点，彻底消除两层切换的空窗、边框/高光截断与逐帧重排。
 */
@Composable
private fun PlayerVinylHost(state: PlayerVinylArtworkState) {
    PreparePlayerVinylArtwork(
        state = state,
        enabled = SettingsLibrary.NowplayingVinylCover,
        artworkData = MediaViewModelObject.bitmap.value,
        playing = MediaViewModelObject.isPlaying.value,
    )
}

@Composable
private fun CoverMorphLayer(
    progress: () -> Float,
    pageProgress: () -> Float,
    barStyleProgress: () -> Float,
    active: () -> Boolean,
    geometry: CoverMorphGeometry,
    bitmap: () -> Any?,
    handoffRect: Rect? = null,
    // 封面按压动效状态（外壳层建立）。切页那一刻画封面的人从"大封面 Compose 节点"
    // 换成"本层"，两者必须读同一份状态，否则松手时的倾角/缩放会在换人
    // 那一帧被抹平（真机表现：按下有动画、松手直接复位）。
    coverState: CoverArtworkState,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val url = bitmap()
    val vinylMode = SettingsLibrary.NowplayingVinylCover
    val vinylState = LocalPlayerVinylState.current
    // 全屏静态封面端点模式：设置开且竖屏时，Album 页的真实封面节点是
    // FullScreenStaticCover 的 1.12×层宽出血方图（顶边贴屏、圆角 0、无阴影、
    // 无描边）。morph 层的 album 端点必须按这套样式插值，否则接管/交回的
    // 第一帧会在"满屏出血"与"圆角卡片"之间跳变（真机表现：动画一开始封面
    // 突然缩小成正方形再位移）。竖屏判定与 NowPlaying 的 isLandscape 取反
    // 严格一致（screenWidthDp > screenHeightDp 即横屏）；横屏的 NowPlayingLandscape
    // 不渲染 FullScreenStaticCover，恒走卡片端点。
    val configuration = LocalConfiguration.current
    val fullScreenEndpoint = !vinylMode &&
            SettingsLibrary.NowplayingStaticFullScreenAlbum &&
            configuration.screenWidthDp <= configuration.screenHeightDp
    val baseWidth = morphBaseMaxWidth.coerceAtMost(
        with(density) { configuration.screenWidthDp.dp }
    )
    val basePx = with(density) { baseWidth.toPx() }
    // 阴影参数与全屏 Album 封面同源（ShadowType.Large、alpha 0.23、Overlay）。
    val shadowType = ShadowType.Large
    val shadowBlurPx = with(density) { shadowType.blur.toPx() }
    val shadowPaint = remember { Paint() }
    // 全屏端点底边淡出用的离屏图层 paint：saveLayer 只覆盖淡出带本身
    //（≈1.12×层宽 × 0.28×层宽），不是整层——离屏开销与真实节点的图层同级。
    val fadeLayerPaint = remember { Paint() }
    val clipPath = remember { Path() }
    val cornerShapeCache = remember {
        object {
            var lastRadiusDp = Float.NaN
            var shape: YosRoundedCornerShape = YosRoundedCornerShape(0.dp)
            fun get(radiusDp: Float): YosRoundedCornerShape {
                if (radiusDp != lastRadiusDp) {
                    lastRadiusDp = radiusDp
                    shape = YosRoundedCornerShape(radiusDp.dp)
                }
                return shape
            }
        }
    }
    // 阴影的 BlurMaskFilter 原先每帧 new 一个再写回 paint。模糊半径是常量，
    // 因此只建一次即可（每帧 new 会持续分配，且写 maskFilter 会脏化 paint）。
    val shadowMaskFilter = remember(shadowBlurPx) {
        if (shadowBlurPx > 0f) {
            android.graphics.BlurMaskFilter(
                shadowBlurPx,
                android.graphics.BlurMaskFilter.Blur.NORMAL
            )
        } else null
    }

    // 用 Painter 直接绘制，而不是放一个超大尺寸的 AsyncImage 节点。
    //
    // 为什么不放图片节点：本层铺满外壳，而外壳展开早期只有 62dp 高；图片节点
    // 要保持足够分辨率就得有封面那么大（约 460dp），于是"子节点比父容器大"。
    // Compose 对这种超出父容器的子节点会按对齐方式居中放置——实测该节点落在
    // 容器顶边上方 497px（=(155−1150)/2），缩到迷你尺寸后整块跑到壳外被裁，
    // 表现为展开起点封面完全消失。绘制在容器自身的画布上则完全没有这个问题：
    // 画布尺寸恒等于外壳，坐标就是外壳坐标，不存在任何对齐偏移。
    //
    // 唯一的例外是倾斜接力节点（见下方 tiltNodeActive）：它必须是个真实节点
    // 才能拿到 graphicsLayer 的 3D 能力，因此显式用 requiredSize + 手动偏移
    // 定位，绕开"超出父容器被居中"这条规则。
    val placeholderRes = placeholderMusicArtworkRes()
    val painter = coil.compose.rememberAsyncImagePainter(
        model = remember(url, placeholderRes) {
            coil.request.ImageRequest.Builder(context)
                .data(url)
                // morph 进度由手势驱动，crossfade 会与它叠加出二次淡入，故关闭。
                .crossfade(false)
                .error(placeholderRes)
                .fallback(placeholderRes)
                .placeholder(placeholderRes)
                // 与全屏 Album 封面同缓存槽（cover|RAW），命中同一份位图；
                // LOW 槽作占位，RAW 未就绪时先显示迷你条那张，不闪空图。
                .memoryCacheKey(coverCacheKey(url, ImageQuality.RAW))
                .placeholderMemoryCacheKey(coverCacheKey(url, ImageQuality.LOW))
                .allowHardware(true)
                // 与全屏 Album 封面完全同参数（EXACT + ORIGINAL）：Coil 会校验缓存
                // 位图与请求尺寸一致，参数不同会退化为重新解码，既掉帧又让 morph
                // 中途出现画质跳变。同参 → 命中同一份位图。
                .precision(coil.size.Precision.EXACT)
                .size(coil.size.Size.ORIGINAL)
                .build()
        }
    )

    // 单 Canvas 统一绘制封面、阴影、边框与交互高光/涟漪；3D 倾斜/缩放在图层阶段施加。
    // 外层 Box 保持未变换以稳定上报 geometry.hero 坐标。
    val effectActive = remember("CoverMorphLayer_effectActive") {
        derivedStateOf { coverState.hasActiveEffect }
    }
    Box(modifier = modifier.onGloballyPositioned { geometry.hero = it }) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!fullScreenEndpoint && active() && effectActive.value) {
                        val frame = resolveMorphFrame(
                            geometry,
                            geometry.hero,
                            progress(),
                            pageProgress(),
                            barStyleProgress(),
                            basePx,
                            handoffRect = handoffRect,
                            fullScreen = false
                        )
                        if (frame != null && size.width > 0f && size.height > 0f) {
                            val cx = frame.left + frame.size / 2f
                            val cy = frame.top + frame.size / 2f
                            val ref = coverState.size.value
                            val homothety = if (ref.width > 0) frame.size / ref.width.toFloat() else 1f
                            val pressedScale = 1f - CoverArtworkPressScaleDrop * coverState.press.value
                            transformOrigin = TransformOrigin(cx / size.width, cy / size.height)
                            rotationX = coverState.tiltX.value
                            rotationY = coverState.tiltY.value
                            scaleX = pressedScale
                            scaleY = pressedScale
                            cameraDistance = CoverArtworkCameraDistance * this.density * homothety
                        } else {
                            transformOrigin = TransformOrigin.Center
                            rotationX = 0f
                            rotationY = 0f
                            scaleX = 1f
                            scaleY = 1f
                        }
                    } else {
                        transformOrigin = TransformOrigin.Center
                        rotationX = 0f
                        rotationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                    }
                }
        ) {
            val frame = resolveMorphFrame(
                geometry,
                geometry.hero,
                progress(),
                pageProgress(),
                barStyleProgress(),
                basePx,
                handoffRect = handoffRect,
                fullScreen = fullScreenEndpoint
            )
            // 读 State 只触发重绘，不触发重组；解不出端点就什么都不画。
            if (!active() || frame == null) {
                return@Canvas
            }
            val scale = frame.scale
            if (scale <= 0f) return@Canvas
            val p = progress().coerceIn(0f, 1f)

            val side = frame.size
            if (side <= 0f) return@Canvas

            // 圆角用**和真实封面同一个形状类**（YosRoundedCornerShape，超椭圆连续圆角），
            // 不能图省事用 RoundRect：同为 6dp，超椭圆角与正圆弧角的观感不同，
            // 交接瞬间能看出角部形状跳变（真机实测）。
            // 页面封面档圆角随 frame.pageT 在「顶栏 69dp 5dp ↔ 大封面档」间插值，
            // 再与迷你档 4dp 按 p 插值，保证三个静止端点交接时圆角都逐像素一致。
            // 全屏端点模式下大封面档圆角为 0（真实满屏封面无圆角）。
            val drawVinylMode = SettingsLibrary.NowplayingVinylCover
            val albumCornerDp = if (fullScreenEndpoint) 0f else morphCornerEndDp
            val pageCornerDp = morphCornerBarDp + (albumCornerDp - morphCornerBarDp) * frame.pageT
            val radiusDp = morphCornerStartDp + (pageCornerDp - morphCornerStartDp) * p
            val shape: Shape = if (drawVinylMode) CircleShape else cornerShapeCache.get(radiusDp)
            val frameRect = Rect(Offset(frame.left, frame.top), Size(side, side))
            // createOutline 生成的轮廓永远位于坐标原点 (0,0)，而封面画在
            // frame.left / frame.top 处。非全屏分支在 translate(frame.left, frame.top) 内绘制，
            // 故 clipPath 留在本地 (0,0)；全屏分支在屏幕坐标裁剪，在分支内平移即可。
            val outline = shape.createOutline(Size(side, side), layoutDirection, this)
            clipPath.rewind()
            clipPath.addOutline(outline)

            // 阴影与描边都在**屏幕坐标**里按真实像素绘制，和真实封面节点完全同参：
            // 那些节点的坐标空间本来就是 1:1 屏幕空间，所以模糊半径和描边宽度
            // 都不需要任何换算。
            // 曾经把模糊按 1/scale 补偿是错的：BlurMaskFilter 的半径是设备像素、
            // 不随画布缩放走，除以 scale 后 p 越小模糊越大（起点约 276dp），
            // 阴影从"巨大弥散"渐变到正常，交接时就暴露成"阴影过渡有问题"。
            // 全屏端点模式下大封面档无阴影（真实满屏封面无阴影）：阴影只存在于
            // 迷你端点 → 顶栏 69dp 档之间，随 pageT 渐隐。卡片端点模式不变。
            val shadowAlpha = morphShadowAlpha * smoothStep(0.15f, 1f, p) *
                    (if (fullScreenEndpoint) 1f - frame.pageT else 1f)
            if (shadowAlpha > 0.001f) {
                drawCoverShadow(
                    paint = shadowPaint,
                    frameRect = frameRect,
                    shadowShape = shape,
                    alpha = shadowAlpha,
                    blurPx = shadowBlurPx,
                    shadowType = shadowType,
                    // 阴影垂直偏移随页面档位插值：pageT=0 对齐顶栏 69dp 封面的 Small(0.11)，
                    // pageT=1 对齐大封面的 Large(0.08)，交接瞬间阴影不跳。
                    offsetYOverride = morphShadowOffsetYBar +
                            (morphShadowOffsetYAlbum - morphShadowOffsetYBar) * frame.pageT,
                    density = this,
                    maskFilter = shadowMaskFilter
                )
            }

            // 与 ShadowImageWithCache 一致：先按圆角裁剪，再画内容与单道 12px 描边（Color.Gray 0.2f）。
            // 全屏端点模式下真实满屏封面无描边（rimHighlight=false）：描边随 p·pageT
            // 淡出——迷你端点（p=0）全量、全屏端点（p=1 且 pageT=1）归零，两端交接一致。
            val strokeFade = if (fullScreenEndpoint || drawVinylMode) 1f - p * frame.pageT else 1f
            // 全屏端点底边淡出的几何（屏幕坐标）：真实节点是一条 DstIn 线性渐变，
            // 长度 = FadeFraction×边长、终点在 side+延伸段（nodeHeight 含 10dp 延伸段）。
            // 按用户模型：这条渐变**盖在封面（含描边）之上、动画全程不消失**——
            // 封面移动时页面元素本来就在淡出，所以它透出的内容不会穿帮。
            val fadeLen = side * yos.music.player.ui.widgets.basic.FullScreenCoverCoverFadeFraction
            val extPx = with(density) {
                yos.music.player.ui.widgets.basic.FullScreenCoverBottomExtensionDp.dp.toPx()
            }
            val fadeEndY = frame.top + side + extPx
            val fadeStartY = fadeEndY - fadeLen
            if (drawVinylMode && vinylState != null) {
                // 黑胶端点（迷你 26/40dp ↔ 顶栏 69dp ↔ 居中大黑胶）：
                // 纹理与预裁中心圆标自带透明外圈，直接按屏幕坐标绘制，零嵌套 clipPath / inset。
                val vinylPainter = vinylState.painterFor(url, highRes = true)
                drawVinylPainterInRect(
                    painter = vinylPainter,
                    left = frame.left,
                    top = frame.top,
                    side = side,
                )
                if (effectActive.value) {
                    translate(frame.left, frame.top) {
                        clipPath(clipPath) {
                            drawCoverArtworkOverlays(
                                state = coverState,
                                faceSize = Size(side, side),
                                outline = outline,
                                rimHighlight = false
                            )
                        }
                    }
                }
            } else if (!fullScreenEndpoint) {
                // 卡片端点（迷你/顶栏/普通大封面）：整块不透明 + 单道 0.2f 灰描边 + 交互高光/涟漪。
                translate(frame.left, frame.top) {
                    clipPath(clipPath) {
                        withTransform({
                            scale(scale, scale, pivot = Offset.Zero)
                        }) {
                            drawPainterCropped(painter, Size(basePx, basePx))
                        }
                        if (strokeFade > 0.01f) {
                            drawOutline(
                                outline = outline,
                                color = Color.Gray.copy(alpha = 0.2f * strokeFade),
                                style = morphStroke
                            )
                        }
                        drawCoverArtworkOverlays(
                            state = coverState,
                            faceSize = Size(side, side),
                            outline = outline,
                            rimHighlight = true
                        )
                    }
                }
            }
            if (fullScreenEndpoint) {
                clipPath.translate(Offset(frame.left, frame.top))
                val path = clipPath
                // 1) 淡出带以上：封面 + 描边，全量不透明。
                clipPath(path) {
                    clipRect(frame.left, frame.top, frame.left + side, fadeStartY) {
                        withTransform({
                            translate(frame.left, frame.top)
                            scale(scale, scale, pivot = Offset.Zero)
                        }) {
                            drawPainterCropped(painter, Size(basePx, basePx))
                        }
                        if (strokeFade > 0.01f) {
                            drawPath(
                                path,
                                Color.Gray.copy(alpha = 0.2f * strokeFade),
                                style = morphStroke
                            )
                        }
                    }
                }
                // 2) 淡出带 + 底边延伸段：saveLayer 只圈这一块，带内画封面 + 描边
                //    + 延伸段，再用 DstIn 真渐变擦 alpha——与真实节点同一条曲线、
                //    逐像素平滑（条带近似会有硬横条，真机踩过）。
                //    延伸段必须画：真实节点在方图下方 10dp 铺"最底下一行像素的纵向
                //    拉伸"，落在渐变末端（alpha≈0.09→0）。morph 层不画它，接管/交回
                //    瞬间封面可见底边就短 10dp（真机：封面像被"顶出去/缩回"了 10dp）。
                val bandRect = Rect(
                    frame.left - morphFadeBandMargin,
                    fadeStartY - morphFadeBandMargin,
                    frame.left + side + morphFadeBandMargin,
                    frame.top + side + extPx + morphFadeBandMargin
                )
                drawContext.canvas.saveLayer(bandRect, fadeLayerPaint)
                clipPath(path) {
                    clipRect(frame.left, fadeStartY, frame.left + side, frame.top + side) {
                        withTransform({
                            translate(frame.left, frame.top)
                            scale(scale, scale, pivot = Offset.Zero)
                        }) {
                            drawPainterCropped(painter, Size(basePx, basePx))
                        }
                        if (strokeFade > 0.01f) {
                            drawPath(
                                path,
                                Color.Gray.copy(alpha = 0.2f * strokeFade),
                                style = morphStroke
                            )
                        }
                    }
                }
                // 底边延伸段（方图之外，故在 clipPath 外画）：与真实节点同法——整张
                // 方图按 ext/1px 纵向拉伸、支点让"最底下一行像素"的底边正好落在条带
                // 底边，再裁在 [side, side+ext] 内。
                // 出现时机：只在**接近满屏端点**时渐显（smoothStep 两端零导数），
                // 中前段不画——它是满屏封面的专属细节，动画中段提前出现会显得突兀
                // （真机反馈）。
                val extWeight = smoothStep(0.9f, 1f, p * frame.pageT)
                if (extPx > 0f && extWeight > 0.01f) {
                    val k = extPx
                    val pivot = side + extPx / (1f - k)
                    clipRect(
                        frame.left,
                        frame.top + side,
                        frame.left + side,
                        frame.top + side + extPx
                    ) {
                        withTransform({
                            translate(frame.left, frame.top)
                            scale(1f, k, pivot = Offset(0f, pivot))
                        }) {
                            drawPainterCropped(painter, Size(side, side), alpha = extWeight)
                        }
                    }
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = MorphFadeStops,
                        startY = fadeStartY,
                        endY = fadeEndY
                    ),
                    topLeft = Offset(bandRect.left, fadeStartY),
                    size = Size(bandRect.width, bandRect.bottom - fadeStartY),
                    blendMode = BlendMode.DstIn
                )
                drawContext.canvas.restore()
            }
        }
    }
}

/**
 * 以 ContentScale.Crop 的语义把 Painter 画进 box。
 *
 * 必须自己算裁切：真实封面节点用的是 `Image(contentScale = Crop)`，而 `Painter.draw()`
 * 只是把图**拉伸**到给定尺寸。非正方形封面下两者结果不同——morph 期间会拉伸变形，
 * 落位交回真实节点时再"啪"地跳成裁切版。用同样的 Crop 逻辑就不存在这个差异。
 */
private fun DrawScope.drawPainterCropped(
    painter: androidx.compose.ui.graphics.painter.Painter,
    box: Size,
    alpha: Float = 1f
) {
    val intrinsic = painter.intrinsicSize
    if (!intrinsic.isSpecified || intrinsic.width <= 0f || intrinsic.height <= 0f) {
        with(painter) { draw(box, alpha = alpha) }
        return
    }
    val k = maxOf(box.width / intrinsic.width, box.height / intrinsic.height)
    val dw = intrinsic.width * k
    val dh = intrinsic.height * k
    translate((box.width - dw) / 2f, (box.height - dh) / 2f) {
        with(painter) { draw(Size(dw, dh), alpha = alpha) }
    }
}

private const val morphShadowAlpha = 0.23f

// 封面 morph 阴影的垂直偏移权重两端点：顶栏 69dp 封面档用 ShadowType.Small(0.11)、
// 大封面档用 ShadowType.Large(0.08)。按 pageT 插值，交接瞬间阴影不跳。
private val morphShadowOffsetYBar = ShadowType.Small.offsetY
private val morphShadowOffsetYAlbum = ShadowType.Large.offsetY

// 全屏端点底边淡出的离屏图层向外扩的余量（px）：让描边（12px、半宽 6px）与
// 抗锯齿边也落在图层内，被同一条 DstIn 渐变擦除。
private const val morphFadeBandMargin = 8f

// 复刻 DropShadow.dropShadow 的几何，参数与全屏封面完全同参：
// 面积按 areaWeight 收缩、角半径沿用同一 dp 值（不随收缩缩放）、
// 偏移 = offsetY*边长 + 居中补偿，模糊半径直接用 dp 换算的像素值。
//
// 关键：本函数在**屏幕坐标**下调用，因此不需要任何 1/scale 补偿——
// DropShadow 也是在节点自身（1:1 屏幕）空间里按这套像素值画的，
// 参数相同，交接时才逐像素一致。
// morph 封面两道描边共用的 Stroke（宽度固定，避免每帧新建对象）。
private val morphStroke = Stroke(width = 12f)
private val MorphFadeStops = arrayOf(
    0f to Color.Black,
    1f to Color.Transparent
)

private fun DrawScope.drawCoverShadow(
    paint: Paint,
    frameRect: Rect,
    shadowShape: Shape,
    alpha: Float,
    blurPx: Float,
    shadowType: ShadowType,
    density: androidx.compose.ui.unit.Density,
    // 由调用方 remember 的模糊滤镜，避免每帧分配。
    maskFilter: android.graphics.BlurMaskFilter? = null,
    // 覆盖 shadowType 的垂直偏移权重：封面 morph 需要随页面档位插值
    // （顶栏 69dp 档=Small 0.11，大封面档=Large 0.08），否则交接瞬间阴影会跳 ~2dp。
    offsetYOverride: Float? = null
) {
    val w = frameRect.width
    val h = frameRect.height
    if (w <= 0f || h <= 0f) return
    val weight = shadowType.areaWeight
    val shadowOutline = shadowShape.createOutline(
        Size(w * weight, h * weight),
        LayoutDirection.Ltr,
        density
    )
    val offsetX = shadowType.offsetX * w + (w * (1f - weight)) / 2f
    val offsetYWeight = offsetYOverride ?: shadowType.offsetY
    val offsetY = offsetYWeight * h + (h * (1f - weight)) / 2f

    paint.color = Color(0xFF000000).copy(alpha = alpha)
    paint.blendMode = BlendMode.Overlay
    if (blurPx > 0f) {
        paint.asFrameworkPaint().maskFilter = maskFilter
    }
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(frameRect.left + offsetX, frameRect.top + offsetY)
    canvas.drawOutline(shadowOutline, paint)
    canvas.restore()
}

// 平滑阶梯：把 0..1 进度映射为 edge0..edge1 之间的 Hermite 平滑值。
// 用于 miniAlpha / insetProgress / playerAlpha / opticFade / edgeFade 的统一时间轴。
internal fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * 落位（展开端点静止）判据：动画全程壳保持圆角，只有动画结束后才切直角。
 *
 * 主判据是动画生命周期（拖拽已交还 + 运动 Job 已清空）；但这条信号会卡住：
 * 落位 Job 尾部的 waitForMorphHandoff 靠 withFrameNanos 推进，窗口停止出帧（息屏/
 * 切后台）时协程永不返回，playerMotionJob 就永久非 null。所以叠加一个几何兑底：
 * offsetY 已经贴在展开端点 [endpointTolerancePx] 内，即认为落位——主曲线是
 * 临界阻尼弹簧（不过冲），最后 1px 内视觉上已经不动，提前一帧切直角不可辨。
 *
 * 拖拽中（dragActive）一律不算落位：手指拖到顶时仍保持屏幕圆角，松手落位后才直角。
 */
internal data class PlayerDragSettlePlan(
    val targetProgress: Float,
    val shortCircuitIdle: Boolean,
    val skipSpringAnimation: Boolean,
)

/**
 * 计算播放器外壳拖拽松手后的落位决策：
 * - [shortCircuitIdle] 仅在"拖拽终点"与"底层 offsetY"都已经停在目标端点时为 true，
 *   避免无位移手势（如收起态继续下拉、展开态继续上拉）空转动画 Job 引起材质闪烁；
 *   若拖拽已把壳从一端拉到另一端（例如小窗里从展开态向下拖出窗口底边使 dragOffsetY 顶到 0），
 *   底层 offsetY 仍停在起手位置，绝不能短路，必须先 snapTo 目标端点再交还 dragActive。
 * - [skipSpringAnimation] 在拖拽终点已贴死目标端点时跳过多余的弹簧补帧，直接同步端点并完成交接。
 */
internal fun resolvePlayerDragSettlePlan(
    finalOffsetPx: Float,
    currentOffsetPx: Float,
    anchorPx: Float,
    committedAnchorPx: Float,
    releaseVelocity: Float?,
    velocityThreshold: Float,
    endpointTolerancePx: Float = 0.5f,
): PlayerDragSettlePlan {
    val clampedFinal = finalOffsetPx.coerceIn(0f, anchorPx)
    val targetProgress = when {
        releaseVelocity != null && releaseVelocity > velocityThreshold -> 1f
        releaseVelocity != null && releaseVelocity < -velocityThreshold -> 0f
        // 提交距离阈值：原先要拖过行程一半才展开，偏"黏"。
        // Flamingo 最新版按屏幕高 0.18 判定（反编译确认
        // `fH * 0.18f`），换算到本项目的 anchor（≈2300px）
        // 约为行程的 0.22，拖过约 1/5 即果断展开。
        clampedFinal >= anchorPx * 0.22f -> 1f
        else -> 0f
    }
    val targetOffsetPx = targetProgress * anchorPx
    val pinnedAtTarget =
        (targetProgress == 0f && clampedFinal <= 0f) ||
            (targetProgress == 1f && clampedFinal >= anchorPx)
    val offsetAlreadyAtTarget =
        abs(currentOffsetPx - targetOffsetPx) <= endpointTolerancePx &&
            (targetProgress == 0f || abs(committedAnchorPx - anchorPx) <= endpointTolerancePx)
    return PlayerDragSettlePlan(
        targetProgress = targetProgress,
        shortCircuitIdle = pinnedAtTarget && offsetAlreadyAtTarget,
        skipSpringAnimation = pinnedAtTarget,
    )
}

internal fun isShellSettledExpanded(
    progress: Float,
    dragActive: Boolean,
    motionJobActive: Boolean,
    offsetPx: Float,
    anchorPx: Float,
    endpointTolerancePx: Float = 1f
): Boolean {
    if (dragActive || progress <= 0.5f) return false
    if (!motionJobActive) return true
    return anchorPx > 0f && offsetPx >= anchorPx - endpointTolerancePx
}

/**
 * 播放壳圆角时间轴（px）：progress=0 是迷你条的胶囊半径，progress=1 是"屏幕圆角"；
 * 动画结束落位后返回 0（矩形铺满屏幕，即真全屏直角）。
 *
 * 两条约束：
 *  - 行程内半径单调增大（胶囊 → 屏幕圆角），与壳体“长回全屏”同一条时间线；
 *  - 切直角发生在壳体静止之后，而不是动画途中；backdrop 的形状蒙版只在节点尺寸
 *    变化时重录，所以壳面在 radius==0 时改走 background 分支、摘掉 backdrop 节点
 *    （见 PlayerShell 的 shellRadiusDp != 0.dp 门禁），否则弧角会永久残留。
 * 高/宽一半的 clamp 留在调用方（需要 Density），本函数保持纯数值、可直接单测。
 */
internal fun shellRadiusPx(
    progress: Float,
    collapsedRadiusPx: Float,
    screenCornerPx: Float,
    dragActive: Boolean,
    motionJobActive: Boolean,
    offsetPx: Float,
    anchorPx: Float,
): Float {
    val settled = isShellSettledExpanded(
        progress = progress,
        dragActive = dragActive,
        motionJobActive = motionJobActive,
        offsetPx = offsetPx,
        anchorPx = anchorPx
    )
    return if (settled) 0f else lerp(collapsedRadiusPx, screenCornerPx, progress)
}

// 迷你播放条高度（顶层常量，便于 TabletMiniContent / PlayPauseButton / TransportIconButton 直接引用）
private val miniPlayerHeightDp: Dp = 62.dp

// 通用传输图标按钮（上一首 / 下一首 / 歌词 / 队列等），外壳与原胶囊内 next Box 行为一致。
// boxSize 默认 36dp；平板右侧歌词/队列调用处传 34dp 与 PlayPause 对齐。
// iconSize 只在“触摸盒要大于图标墨迹”时传（窄屏紧凑迷你条）；默认 null 走 fillMaxSize，
// 所有既有调用方的观感不变。
@Composable
private fun TransportIconButton(
    iconRes: Int,
    contentDescription: String?,
    enabled: Boolean,
    boxSize: Dp = 36.dp,
    iconSize: Dp? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(boxSize)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            modifier = if (iconSize == null) Modifier.fillMaxSize() else Modifier.size(iconSize),
            tint = Color.Black withNight Color.White
        )
    }
}

// 播放/暂停按钮（手机默认 34dp，平板分支调用方显式传 46dp 等更大尺寸）。
// iconSize 语义与 TransportIconButton 一致：仅把墨迹缩小，触摸盒仍是 boxSize。
@Composable
private fun PlayPauseButton(
    progressGate: Boolean,
    boxSize: Dp = 34.dp,
    iconSize: Dp? = null
) {
    val iconModifier = if (iconSize == null) Modifier.fillMaxSize() else Modifier.size(iconSize)
    Box(
        modifier = Modifier
            .size(boxSize)
            .clickable(
                enabled = progressGate,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false),
                onClick = {
                    // 只发命令，不预写播放态：fadePlay/fadePause 内部会同步写入目标态，
                    // 而这里先写会在 mediaControl 为 null / 命令失败时留下永久错误图标。
                    if (!MediaViewModelObject.isPlaying.value) {
                        MediaController.mediaControl?.fadePlay()
                    } else {
                        MediaController.mediaControl?.fadePause()
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = MediaViewModelObject.isPlaying.value,
            transitionSpec = {
                (scaleIn(initialScale = 0.3f) + fadeIn()).togetherWith(
                    scaleOut(targetScale = 0.3f) + fadeOut()
                )
            }
        ) { playing ->
            if (playing) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_nowplaying_mp_pause),
                    contentDescription = "Pause",
                    modifier = iconModifier,
                    tint = Color.Black withNight Color.White
                )
            } else {
                Icon(
                    painter = painterResource(id = R.drawable.ic_nowplaying_mp_play),
                    contentDescription = "Play",
                    modifier = iconModifier,
                    tint = Color.Black withNight Color.White
                )
            }
        }
    }
}

// 平板扩展迷你条（maxWidth >= 600.dp 时启用）。
// 从左到右：随机播放 | 上一首 | 播放/暂停 | 下一首 | 循环模式 | 封面 | 歌曲(标题/歌手) | 歌词 | 播放列表
@Composable
private fun TabletMiniContent(
    modifier: Modifier = Modifier.height(miniPlayerHeightDp),
    progressGate: Boolean,
    animatePlayerTo: (Float) -> Unit,
    onLyrics: () -> Unit,
    onPlaylist: () -> Unit,
    // 封面 morph：上报本迷你封面节点的坐标；suppressed 为 true 时在图层面隐藏，
    // 由外壳单封面层接管，避免与全屏封面同时画出两张图。
    coverCoordsOnChanged: (LayoutCoordinates) -> Unit = {},
    coverSuppressed: () -> Boolean = { false },
    onSwipeActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    // 与迷你条玻璃面（withNight）同源判定应用内主题，避免系统/应用主题不一致时副标题反色
    val isLight = !isFlamingoInDarkMode()
    val subTitleColor = if (isLight) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.6f)

    // shuffle / repeat 状态统一读 MediaViewModelObject 共享值；点击只改 mediaControl，由 Player.Listener 回流
    val shuffleEnabledState = MediaViewModelObject.shuffleModeEnabled
    val repeatModeState = MediaViewModelObject.repeatMode

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // --- 左：5 个传输控制（间距 12dp，与右端歌词/队列统一） ---
        ShuffleToggleButton(
            shuffleModeEnabledLambda = { shuffleEnabledState.value },
            onShuffleChanged = { shuffleEnabledState.value = it },
            buttonSize = 34.dp,
            iconSize = 40.dp,
            enabled = progressGate,
            useOverlayEffect = false,
            adaptiveMiniBar = true
        )
        Spacer(modifier = Modifier.width(16.dp))
        TransportIconButton(
            iconRes = R.drawable.ic_nowplaying_rewind,
            contentDescription = "Previous",
            enabled = progressGate,
            boxSize = 32.dp,
            onClick = {
                Vibrator.click(context)
                MediaController.userSkipPrevious()
            }
        )
        Spacer(modifier = Modifier.width(16.dp))
                                                        PlayPauseButton(progressGate = progressGate, boxSize = 46.dp)
        Spacer(modifier = Modifier.width(16.dp))
        TransportIconButton(
            iconRes = R.drawable.ic_nowplaying_fforward,
            contentDescription = "Next",
            enabled = progressGate,
            boxSize = 32.dp,
            onClick = {
                Vibrator.click(context)
                MediaController.userSkipNext()
            }
        )
        Spacer(modifier = Modifier.width(16.dp))
        RepeatToggleButton(
            repeatModeLambda = { repeatModeState.intValue },
            onRepeatChanged = { repeatModeState.intValue = it },
            buttonSize = 34.dp,
            iconSize = 40.dp,
            enabled = progressGate,
            useOverlayEffect = false,
            adaptiveMiniBar = true
        )

        // --- 中：封面 + 标题/歌手 ---
        Spacer(modifier = Modifier.width(16.dp))
        YosWrapper {
            if (SettingsLibrary.NowplayingVinylCover) {
                VinylDiscArtwork(
                    data = MediaViewModelObject.bitmap.value,
                    highRes = false,
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer {
                            alpha = if (coverSuppressed()) 0f else 1f
                        }
                        .onGloballyPositioned {
                            coverCoordsOnChanged(it)
                        },
                )
            } else {
                ShadowImageWithCache(
                    dataLambda = { MediaViewModelObject.bitmap.value },
                    contentDescription = null,
                                                                    modifier = Modifier.size(40.dp)
                                                                        .graphicsLayer {
                                                                            alpha =
                                                                                if (coverSuppressed()) 0f else 1f
                                                                        }
                                                                        .onGloballyPositioned {
                                                                            coverCoordsOnChanged(it)
                                                                        },
                                                                    cornerRadius = 4.dp,
                    shadowAlpha = 0f,
                    imageQuality = ImageQuality.LOW
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        // 自适应内容色（迷你条收起态由 MainActivity provide）：null 回退主题色
        val adaptiveMiniColor =
            LocalGlassContentColor.current ?: (Color.Black withNight Color.White)
        val adaptiveSubColor =
            LocalGlassContentColor.current?.copy(alpha = 0.6f) ?: subTitleColor
        val currentTrack = MediaController.musicPlaying.value
        if (currentTrack != null) {
            MiniPlayerTrackSwipe(
                track = currentTrack,
                modifier = Modifier.weight(1f),
                edgeInset = 8.dp,
                enabled = progressGate,
                onSwipeActiveChanged = onSwipeActiveChanged,
            ) { visibleTrack, allowMarquee ->
                MiniPlayerMarqueeTitleLines(
                    track = visibleTrack,
                    defaultTitle = defaultTitle,
                    titleFontSize = 14.sp,
                    titleLineHeight = 16.sp,
                    artistFontSize = 12.sp,
                    artistLineHeight = 12.sp,
                    titleColor = adaptiveMiniColor,
                    artistColor = adaptiveSubColor,
                    marqueeEnabled = progressGate,
                    allowMarquee = allowMarquee,
                    fadeWidth = 8.dp,
                )
            }
        } else {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                Text(
                    text = defaultTitle,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = adaptiveMiniColor
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))

        // --- 右：歌词 + 播放列表（与 PlayPause 同尺寸 34dp、间距 10dp） ---
        TransportIconButton(
            iconRes = R.drawable.ic_nowplaying_lyrics,
            contentDescription = "Lyrics",
            enabled = progressGate,
            boxSize = 34.dp,
            onClick = onLyrics
        )
        Spacer(modifier = Modifier.width(10.dp))
        TransportIconButton(
            iconRes = R.drawable.ic_nowplaying_queue,
            contentDescription = "Queue",
            enabled = progressGate,
            boxSize = 34.dp,
            onClick = onPlaylist
        )
    }
}

/**
 * 播放壳是否要在运动期（拖拽中，或展开/收起动画的 Job 还活着）**摘掉三个昂贵装饰层**
 * （黑边环绕高光环 / 投影环 / 白高光层）。
 *
 * 写成文件级私有函数而不是 composable 内的局部 fun：局部 fun 一旦捕获外部变量，每次外层重组
 * 都会新建一个包装对象，而这个作用域在动画期间是逐帧重组的——正好是要优化的那条路径。
 *
 * 两个运动信号来自动画生命周期而不是延时/阈值判定：运动 Job 为 null 是"落定"的唯一可靠
 * 信号，用 progress==1 会因 anchor 漂移永远等不到（见 shellRadius 的同款注释）。
 *
 * 返回 true 时调用点的 highlight/shadow 槽拿到 null，库就不会建那两个每帧重录的离屏层。
 * 观感由 [drawShellCheapRim] 用几条绘制指令补偿回来，见 [GlassProbe.motionCheapRim]。
 */
private fun shellDecorationsOff(
    probe: GlassProbe,
    dragActive: Boolean,
    motionJobAlive: Boolean,
): Boolean = !probe.motionExpensiveDecorations && (dragActive || motionJobAlive)
