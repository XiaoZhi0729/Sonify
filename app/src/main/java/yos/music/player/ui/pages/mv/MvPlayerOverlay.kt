package yos.music.player.ui.pages.mv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.BlurMaskFilter
import android.graphics.Matrix
import android.graphics.Path
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.OnlineProxyHealth
import yos.music.player.code.VolumeChangeReceiver
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MvPlayerState
import yos.music.player.data.repositories.KugouMvItem
import yos.music.player.data.repositories.KugouMvRepository
import yos.music.player.data.repositories.formatMvPlaybackTime
import yos.music.player.ui.pages.FadingMarqueeText
import yos.music.player.ui.widgets.liquid.InteractiveHighlight
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBorderWidth
import yos.music.player.ui.widgets.liquid.applyGlassDragScale
import yos.music.player.ui.widgets.liquid.classyabaBlackRim
import yos.music.player.ui.widgets.liquid.classyabaWhiteEdge
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import yos.music.player.ui.widgets.liquid.glassBlurScale
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiToastDefaults
import yos.music.player.ui.widgets.mochi.MochiToastHost
import yos.music.player.ui.widgets.mochi.rememberMochiToastState
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tanh

private const val LONG_PRESS_SPEED_DELAY_MS = 320L
private const val SPEED_BOOST_RATE = 2.0f

/**
 * 挂载于 MainActivity 根部 [MochiMvLaunchHost] 内的 MV 全屏模态宿主。
 * 未打开 MV 时零组合、零解码器分配；打开/关闭由 Mochi 容器变形宿主统一驱动，
 * 保留底层页面滚动与状态。
 */
@Composable
fun MvPlayerOverlayHost(
    activeItem: KugouMvItem,
    isClosing: Boolean,
    isBackActive: Boolean,
    isSettled: Boolean = true,
    onRequestClose: () -> Unit
) {
    MvPlayerTheaterModal(
        activeItem = activeItem,
        isClosing = isClosing,
        isBackActive = isBackActive,
        isSettled = isSettled,
        hasPrevious = MvPlayerState.hasPrevious,
        hasNext = MvPlayerState.hasNext,
        onPrevious = { MvPlayerState.playPrevious() },
        onNext = { MvPlayerState.playNext() },
        onRequestClose = onRequestClose
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun MvPlayerTheaterModal(
    activeItem: KugouMvItem,
    isClosing: Boolean,
    isBackActive: Boolean,
    isSettled: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRequestClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val currentOnRequestClose by rememberUpdatedState(onRequestClose)
    var resumeOnReopen by remember { mutableStateOf(false) }

    // 缓存当前屏幕方向下非零的系统栏高度：系统栏隐显切换时 HUD 顶/底栏绝对不发生位移跳变，
    // 确保播放中与暂停时的 HUD 弹入/弹出动画完全一致顺滑。
    val liveStatusTopPx = WindowInsets.statusBars.getTop(density)
    val liveNavBottomPx = WindowInsets.navigationBars.getBottom(density)
    var cachedStatusTopPx by remember(configuration.orientation) { mutableIntStateOf(liveStatusTopPx) }
    var cachedNavBottomPx by remember(configuration.orientation) { mutableIntStateOf(liveNavBottomPx) }
    if (liveStatusTopPx > 0 && liveStatusTopPx != cachedStatusTopPx) {
        cachedStatusTopPx = liveStatusTopPx
    }
    if (liveNavBottomPx > 0 && liveNavBottomPx != cachedNavBottomPx) {
        cachedNavBottomPx = liveNavBottomPx
    }
    val stableStatusTopDp = with(density) { cachedStatusTopPx.toDp() }
    val stableNavBottomDp = with(density) { cachedNavBottomPx.toDp() }

    // HUD 与交互状态
    val hudVisibleState = remember { mutableStateOf(true) }
    var hudVisible by hudVisibleState
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    var activeControlTouches by remember { mutableIntStateOf(0) }
    var fillMode by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(true) }
    var manualLandscape by remember { mutableStateOf(false) }
    val speedBoostState = remember { mutableStateOf(false) }
    var isSpeedBoostActive by speedBoostState
    var isAdjustingVolume by remember { mutableStateOf(false) }

    // 顶部 Mochi 胶囊轻提示（用于画质就绪、双指铺满切换等反馈）
    val toastState = rememberMochiToastState()

    // 播放解析与进度状态
    var isResolving by remember { mutableStateOf(true) }
    val loadErrorState = remember { mutableStateOf<String?>(null) }
    var loadError by loadErrorState
    var reloadNonce by remember { mutableIntStateOf(0) }
    var candidateUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var urlAttemptIndex by remember { mutableIntStateOf(0) }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var isEnded by remember { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(activeItem.durationSec * 1000L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableLongStateOf(0L) }

    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    // HUD 连续显隐动画进度（0f=完全隐藏，1f=完全显现）：
    // 驱动整个控制层的淡入淡出与轻盈弹缩，且仅在完全退场（<=0.01f）后才关闭玻璃采样与隐藏系统栏。
    val hudTarget = if (hudVisible && !isClosing) 1f else 0f
    val hudProgressState = animateFloatAsState(
        targetValue = hudTarget,
        animationSpec = tween(
            durationMillis = if (hudTarget > 0.5f) 240 else 280,
            easing = FastOutSlowInEasing
        ),
        label = "mv_hud_progress"
    )
    val hudProgress = hudProgressState.value
    val hudMounted = hudTarget > 0.5f || hudProgress > 0.005f
    val hudInteractive = hudVisible && !isClosing

    fun bumpHudTimer() {
        hudInteractionTick += 1
    }

    fun onControlTouchChange(down: Boolean) {
        if (down) {
            activeControlTouches += 1
        } else {
            activeControlTouches = (activeControlTouches - 1).coerceAtLeast(0)
            bumpHudTimer()
        }
    }

    // 系统媒体音量状态（驱动右上角液态玻璃声音控制胶囊，并与实体音量键双向同步）
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volumeFraction by remember(audioManager, maxVolume) {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf((current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f))
    }
    var lastNonZeroVolumeFraction by remember {
        mutableFloatStateOf(if (volumeFraction > 0.02f) volumeFraction else 0.5f)
    }

    fun applySystemVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        volumeFraction = clamped
        if (clamped > 0.02f) lastNonZeroVolumeFraction = clamped
        val targetStep = (clamped * maxVolume).roundToInt().coerceIn(0, maxVolume)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
        }
    }

    DisposableEffect(context, audioManager, maxVolume) {
        val receiver = VolumeChangeReceiver { step ->
            if (!isAdjustingVolume) {
                val frac = (step.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
                volumeFraction = frac
                if (frac > 0.02f) lastNonZeroVolumeFraction = frac
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val speedBoostProgressState = animateFloatAsState(
        targetValue = if (isSpeedBoostActive && !isClosing) 1f else 0f,
        animationSpec = if (isSpeedBoostActive) {
            spring(dampingRatio = 0.90f, stiffness = 520f)
        } else {
            tween(140, easing = FastOutSlowInEasing)
        },
        label = "mv_speed_boost_progress"
    )
    val speedBoostMounted = (isSpeedBoostActive && !isClosing) || speedBoostProgressState.value > 0.005f

    // 实时采样底层视频帧的液态玻璃背景源：
    // 退场动画走完（hudProgress / speedBoostProgress <= 0.005f）前始终保持启用，避免玻璃在退场第 1 帧就突然消失。
    val videoBackdrop = rememberLayerBackdrop(blitRecordedContent = true)
    val videoFrameTick = remember { mutableIntStateOf(0) }
    val isClosingState = rememberUpdatedState(isClosing)
    val isSettledState = rememberUpdatedState(isSettled)
    val backdropEnabled = remember {
        {
            isSettledState.value &&
                !isClosingState.value &&
                (hudProgressState.value > 0.005f || speedBoostProgressState.value > 0.005f || loadErrorState.value != null)
        }
    }
    val mustRecordVideo = remember {
        {
            videoFrameTick.intValue
            true
        }
    }
    LaunchedEffect(isPlaying, hudMounted, speedBoostMounted, loadError, isClosing, isSettled) {
        if (isSettled && !isClosing && (hudMounted || speedBoostMounted || loadError != null)) {
            videoFrameTick.intValue += 1
            if (isPlaying) {
                while (true) {
                    delay(33L)
                    videoFrameTick.intValue += 1
                }
            }
        }
    }

    val loadFailedFallback = stringResource(id = R.string.mv_load_failed)

    fun applyVideoMatrix(tv: TextureView?, vw: Int, vh: Int, fill: Boolean) {
        if (tv == null || vw <= 0 || vh <= 0) return
        val w = tv.width.toFloat()
        val h = tv.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val (sx, sy) = MvPlayerMath.computeVideoMatrixScale(
            viewWidth = w,
            viewHeight = h,
            videoWidth = vw.toFloat(),
            videoHeight = vh.toFloat(),
            fillMode = fill
        )
        val matrix = Matrix().apply {
            setScale(sx, sy, w / 2f, h / 2f)
        }
        tv.setTransform(matrix)
    }

    // 构建独立 MV ExoPlayer（带代理健康感知的 OkHttpDataSource 与标准电影音频焦点）
    val exoPlayer = remember(context) {
        val okClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .apply {
                if (OnlineProxyHealth.isBypassed()) {
                    proxy(Proxy.NO_PROXY)
                }
            }
            .build()
        val dsFactory = OkHttpDataSource.Factory(okClient)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dsFactory)
        val audioAttrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
                setHandleAudioBecomingNoisy(true)
            }
    }

    // 音频交接：打开 MV 时平滑暂停正在播放的背景音乐，避免串音
    LaunchedEffect(Unit) {
        val mc = MediaController.mediaControl
        if (mc != null && mc.isPlaying) {
            mc.pause()
        }
    }

    // 跟随 Mochi 关闭与中途掉头重开：关闭时立刻暂停音频并复位倍速，若中途点击掉头则无缝恢复播放
    LaunchedEffect(isClosing) {
        if (isClosing) {
            if (isSpeedBoostActive) {
                isSpeedBoostActive = false
                exoPlayer.setPlaybackSpeed(1.0f)
            }
            resumeOnReopen = exoPlayer.isPlaying || exoPlayer.playWhenReady
            exoPlayer.pause()
        } else if (resumeOnReopen) {
            resumeOnReopen = false
            val mc = MediaController.mediaControl
            if (mc != null && mc.isPlaying) {
                mc.pause()
            }
            exoPlayer.play()
        }
    }

    LaunchedEffect(isBackActive) {
        if (isBackActive && isSpeedBoostActive) {
            isSpeedBoostActive = false
            exoPlayer.setPlaybackSpeed(1.0f)
        }
    }

    fun requestClose() {
        if (isClosing) return
        currentOnRequestClose()
    }

    // 仅在手动横屏时优先拦截系统返回；常规态交由外层 MochiMvLaunchHost 的
    // PredictiveBackHandler 承接完整预测性返回与缩回来源卡片动效
    BackHandler(enabled = !isClosing && manualLandscape) {
        manualLandscape = false
    }

    // 播放器事件监听（含备链自动故障转移）
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                isEnded = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) {
                    val d = exoPlayer.duration
                    if (d > 0L) durationMs = d
                    loadError = null
                    videoFrameTick.intValue += 1
                } else if (state == Player.STATE_ENDED) {
                    if (isSpeedBoostActive) {
                        isSpeedBoostActive = false
                        exoPlayer.setPlaybackSpeed(1.0f)
                    }
                    hudVisible = true
                }
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                    applyVideoMatrix(textureViewRef, size.width, size.height, fillMode)
                    videoFrameTick.intValue += 1
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val nextIdx = urlAttemptIndex + 1
                if (nextIdx < candidateUrls.size) {
                    val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    urlAttemptIndex = nextIdx
                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(candidateUrls[nextIdx])))
                    exoPlayer.prepare()
                    if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                    exoPlayer.playWhenReady = true
                } else {
                    isBuffering = false
                    loadError = loadFailedFallback
                    hudVisible = true
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.setPlaybackSpeed(1.0f)
            exoPlayer.clearVideoTextureView(textureViewRef)
            exoPlayer.release()
        }
    }

    // 切后台/熄屏自动暂停
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (isSpeedBoostActive) {
                    isSpeedBoostActive = false
                    exoPlayer.setPlaybackSpeed(1.0f)
                }
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 屏幕常亮与旋转方向控制（退出必恢复）
    DisposableEffect(view, manualLandscape) {
        val activity = view.context.findActivity()
        if (activity != null && manualLandscape) {
            runCatching {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        } else if (activity != null) {
            runCatching {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose { }
    }

    DisposableEffect(view) {
        val activity = view.context.findActivity()
        onDispose {
            runCatching {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    LaunchedEffect(isPlaying, isClosing) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        runCatching {
            if (isPlaying && !isClosing) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // 沉浸式系统栏：仅在 HUD 完全完成退场动画后（hudProgress <= 0.01f）才隐藏系统栏，
    // 防止系统栏窗口切换打断 HUD 的淡出/弹缩动画。
    val hideSystemBars = !hudVisible && hudProgress <= 0.01f && isPlaying && !isClosing && !isBackActive
    DisposableEffect(view, hideSystemBars) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { runCatching { WindowCompat.getInsetsController(it, view) }.getOrNull() }
        runCatching {
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
            if (hideSystemBars) {
                controller?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { runCatching { WindowCompat.getInsetsController(it, view) }.getOrNull() }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        onDispose {
            runCatching {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                if (prevLightStatus != null) controller.isAppearanceLightStatusBars = prevLightStatus
                if (prevLightNav != null) controller.isAppearanceLightNavigationBars = prevLightNav
            }
        }
    }

    // 解析当前 MV 详情与播放直链（进入时不弹画质提示）
    LaunchedEffect(activeItem.mvHash, reloadNonce) {
        isResolving = true
        loadError = null
        isSpeedBoostActive = false
        exoPlayer.setPlaybackSpeed(1.0f)
        positionMs = 0L
        bufferedMs = 0L
        durationMs = activeItem.durationSec * 1000L
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        KugouMvRepository.resolveMvSession(activeItem, MvPlayerState.preferredQuality.value)
            .onSuccess { session ->
                if (session.durationMs > 0L) durationMs = session.durationMs
                val urls = session.playUrl.allUrls
                candidateUrls = urls
                urlAttemptIndex = 0
                isResolving = false
                if (urls.isNotEmpty()) {
                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(urls[0])))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    loadError = loadFailedFallback
                }
            }
            .onFailure {
                isResolving = false
                isBuffering = false
                loadError = loadFailedFallback
                hudVisible = true
            }
    }

    // 画面 Fit / Fill 变更时平滑重算矩阵
    LaunchedEffect(fillMode, videoWidth, videoHeight, isLandscape) {
        applyVideoMatrix(textureViewRef, videoWidth, videoHeight, fillMode)
        videoFrameTick.intValue += 1
    }

    // 进度轮询（仅在播放中以 200ms 间隔轻量更新）
    LaunchedEffect(exoPlayer) {
        while (true) {
            if (!isScrubbing && exoPlayer.playbackState != Player.STATE_IDLE) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration
                positionMs = pos
                bufferedMs = buf
                if (dur > 0L) durationMs = dur
            }
            delay(200L)
        }
    }

    // 播放中 3.5 秒自动隐藏 HUD：
    // 只要手指仍按在任意控件上（activeControlTouches > 0），或正在拖动进度/音量、长按倍速、暂停或出错，一律保持常显。
    LaunchedEffect(
        hudVisible,
        isPlaying,
        activeControlTouches,
        isScrubbing,
        isAdjustingVolume,
        isSpeedBoostActive,
        loadError,
        hudInteractionTick
    ) {
        if (
            hudVisible &&
            isPlaying &&
            activeControlTouches == 0 &&
            !isScrubbing &&
            !isAdjustingVolume &&
            !isSpeedBoostActive &&
            loadError == null
        ) {
            delay(3500L)
            hudVisible = false
        }
    }

    val latestCanBoostSpeed by rememberUpdatedState(!isResolving && loadError == null && durationMs > 0L)
    val timeSlotWidth = if (durationMs >= 3_600_000L) 60.dp else 44.dp

    // 剧场主画布（开合容器变形、圆角、景深缩回与跟手滑动返回均由外层 MochiMvLaunchHost 统一驱动）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // 单击显隐 HUD + 长按画面 2 倍速（遇位移超过 touchSlop 或双指立刻让位给下滑关闭 / 捏合缩放）
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.isConsumed) return@awaitEachGesture

                    var longPressTriggered = false
                    var aborted = false
                    var releasedAsTap = false

                    val waitResult = withTimeoutOrNull(LONG_PRESS_SPEED_DELAY_MS) {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                aborted = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) {
                                aborted = true
                                break
                            }
                            if ((change.position - down.position).getDistance() > slop) {
                                aborted = true
                                break
                            }
                            if (!change.pressed) {
                                releasedAsTap = true
                                break
                            }
                        }
                    }

                    if (releasedAsTap) {
                        hudVisible = !hudVisible
                        if (hudVisible) bumpHudTimer()
                        return@awaitEachGesture
                    }
                    if (aborted || waitResult != null) return@awaitEachGesture

                    if (!latestCanBoostSpeed) return@awaitEachGesture

                    longPressTriggered = true
                    toastState.dismiss()
                    isSpeedBoostActive = true
                    exoPlayer.setPlaybackSpeed(SPEED_BOOST_RATE)
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        if (longPressTriggered) {
                            isSpeedBoostActive = false
                            exoPlayer.setPlaybackSpeed(1.0f)
                        }
                    }
                }
            }
            // 双指捏合切换 Fit / Fill（同步弹出顶部 Mochi 胶囊提示）
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var zoomAccum = 1f
                    var toggled = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            zoomAccum *= zoom
                            if (!toggled && zoomAccum > 1.14f) {
                                toggled = true
                                if (!fillMode) {
                                    fillMode = true
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    toastState.show(
                                        title = context.getString(R.string.mv_fill),
                                        durationMillis = 1400L
                                    )
                                }
                            } else if (!toggled && zoomAccum < 0.86f) {
                                toggled = true
                                if (fillMode) {
                                    fillMode = false
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    toastState.show(
                                        title = context.getString(R.string.mv_fit),
                                        durationMillis = 1400L
                                    )
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        // 1. 视频画面采样层（TextureView 参与硬件录制，供上方液态玻璃按钮与进度胶囊实时折射）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .layerBackdrop(
                    backdrop = videoBackdrop,
                    mustRecord = mustRecordVideo,
                    enabled = backdropEnabled
                )
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                            applyVideoMatrix(this, videoWidth, videoHeight, fillMode)
                        }
                        exoPlayer.setVideoTextureView(this)
                        textureViewRef = this
                    }
                },
                update = { tv ->
                    textureViewRef = tv
                    applyVideoMatrix(tv, videoWidth, videoHeight, fillMode)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. 初始解析/缓冲居中指示器（HUD 隐藏时也能感知加载）
        if ((isResolving || isBuffering) && loadError == null && !hudMounted) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MochiActivityIndicator(size = 28.dp, color = Color.White)
            }
        }

        // 3. 解析/播放失败兜底态
        if (loadError != null) {
            val retryScope = rememberCoroutineScope()
            val retryHighlight = remember(retryScope) {
                InteractiveHighlight(
                    animationScope = retryScope,
                    onTap = {
                        loadError = null
                        reloadNonce += 1
                    },
                    isDarkMode = true
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = loadError ?: loadFailedFallback,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                )
                Spacer(Modifier.height(16.dp))
                MvLiquidGlassCapsule(
                    backdrop = videoBackdrop,
                    surfaceAlpha = 0.34f,
                    interactiveHighlight = retryHighlight,
                    modifier = Modifier.then(retryHighlight.claimingGestureModifier)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(id = R.string.mv_retry),
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 4. iOS 27 风格液态玻璃悬浮控制层（HUD）：
        // 全部使用 CompositingStrategy.ModulateAlpha 直接叠在实底屏幕上，杜绝 Auto 离屏层
        // 导致 Ios27GlassEdge 的 ColorBurn 暗环在黑色区域边缘反亮发白。
        if (hudMounted) {
            Box(Modifier.fillMaxSize()) {
                // 顶部与底部极轻柔渐变暗角（保证亮画面下的白字可读性，不抢玻璃通透感）
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(136.dp)
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = hudProgressState.value
                        }
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.56f),
                                    Color.Black.copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .align(Alignment.BottomCenter)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = hudProgressState.value
                        }
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.20f),
                                    Color.Black.copy(alpha = 0.62f)
                                )
                            )
                        )
                )

                // ---- 顶部栏：独立液态玻璃关闭圆钮 + 普通字重跑马灯标题/歌手 + 右上角 4 态音量胶囊 ----
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(top = stableStatusTopDp)
                        .padding(
                            horizontal = if (isLandscape) 24.dp else 16.dp,
                            vertical = 12.dp
                        )
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            val p = hudProgressState.value
                            alpha = p
                            translationY = -10.dp.toPx() * (1f - p)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MvLiquidCircleButton(
                        backdrop = videoBackdrop,
                        size = 40.dp,
                        interactive = hudInteractive,
                        onTouchActiveChange = ::onControlTouchChange,
                        onClick = { requestClose() }
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_xmark_bold),
                            contentDescription = stringResource(id = R.string.mv_close),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                    ) {
                        FadingMarqueeText(
                            text = activeItem.title,
                            fontSize = 15.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Normal,
                            leftFadeWidth = 8.dp,
                            rightFadeWidth = 14.dp
                        )
                        if (activeItem.artist.isNotBlank()) {
                            FadingMarqueeText(
                                text = activeItem.artist,
                                fontSize = 12.5.sp,
                                color = Color.White.copy(alpha = 0.68f),
                                fontWeight = FontWeight.Normal,
                                leftFadeWidth = 8.dp,
                                rightFadeWidth = 14.dp
                            )
                        }
                    }

                    MvVolumeGlassCapsule(
                        backdrop = videoBackdrop,
                        volumeFraction = volumeFraction,
                        capsuleWidth = if (isLandscape) 156.dp else 128.dp,
                        enabled = hudInteractive,
                        onTouchActiveChange = ::onControlTouchChange,
                        onDragStateChange = { dragging ->
                            isAdjustingVolume = dragging
                            bumpHudTimer()
                        },
                        onVolumeChange = { frac ->
                            applySystemVolume(frac)
                            bumpHudTimer()
                        },
                        onToggleMute = {
                            if (volumeFraction <= 0.01f) {
                                applySystemVolume(lastNonZeroVolumeFraction.coerceAtLeast(0.25f))
                            } else {
                                lastNonZeroVolumeFraction = volumeFraction
                                applySystemVolume(0f)
                            }
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            bumpHudTimer()
                        }
                    )
                }

                // ---- 中部核心播控：三颗晶莹液态玻璃圆球（精确光学居中 + SF Symbols 10s 图标） ----
                if (loadError == null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                val p = hudProgressState.value
                                alpha = p
                                val s = 0.88f + 0.12f * p
                                scaleX = s
                                scaleY = s
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 28.dp else 18.dp)
                    ) {
                        if (hasPrevious || hasNext) {
                            MvLiquidCircleButton(
                                backdrop = videoBackdrop,
                                size = 44.dp,
                                enabled = hasPrevious,
                                interactive = hudInteractive,
                                onTouchActiveChange = ::onControlTouchChange,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onPrevious()
                                    bumpHudTimer()
                                }
                            ) {
                                // 双左箭头几何质心偏右 +2.75/40，向左微调 -1.5dp 实现圆内光学居中
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_nowplaying_rewind),
                                    contentDescription = stringResource(id = R.string.mv_previous),
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(width = 23.dp, height = 19.5.dp)
                                        .offset(x = (-1.5).dp)
                                )
                            }
                        }

                        MvLiquidCircleButton(
                            backdrop = videoBackdrop,
                            size = 52.dp,
                            enabled = !isResolving && durationMs > 0L,
                            interactive = hudInteractive,
                            onTouchActiveChange = ::onControlTouchChange,
                            onClick = {
                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                positionMs = target
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                bumpHudTimer()
                            }
                        ) {
                            // 顶部箭头突出使整体质心略偏下，向上轻抬 -0.8dp 让圆环视觉居中
                            Icon(
                                painter = painterResource(id = R.drawable.ic_mv_replay_10),
                                contentDescription = "-10s",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(27.dp)
                                    .offset(y = (-0.8).dp)
                            )
                        }

                        // 主播放/暂停大玻璃圆球：
                        // AnimatedContent 撑满 70dp 圆域并关闭 SizeTransform 裁剪，杜绝三角形动画途中右侧被切；
                        // ic_nowplaying_play 源矢量已内含右偏（x=4..38），配 +0.6dp 精确落于圆形光学中心，
                        // 且高度 31dp（有效高 27.7dp）与暂停双杠 28dp 视觉等高。
                        MvLiquidCircleButton(
                            backdrop = videoBackdrop,
                            size = 70.dp,
                            enabled = !isResolving,
                            interactive = hudInteractive,
                            surfaceAlpha = 0.28f,
                            refractionHeight = 10.dp,
                            refractionAmount = 26.dp,
                            onTouchActiveChange = ::onControlTouchChange,
                            onClick = {
                                if (isEnded) {
                                    isEnded = false
                                    exoPlayer.seekTo(0L)
                                    exoPlayer.playWhenReady = true
                                } else if (isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    val mc = MediaController.mediaControl
                                    if (mc != null && mc.isPlaying) mc.pause()
                                    exoPlayer.play()
                                }
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                bumpHudTimer()
                            }
                        ) {
                            if (isResolving || isBuffering) {
                                MochiActivityIndicator(size = 28.dp, color = Color.White)
                            } else {
                                AnimatedContent(
                                    targetState = isPlaying,
                                    transitionSpec = {
                                        ((scaleIn(initialScale = 0.35f) + fadeIn(snap())).togetherWith(
                                            scaleOut(targetScale = 0.35f) + fadeOut(snap())
                                        )).using(SizeTransform(clip = false))
                                    },
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize(),
                                    label = "mv_play_pause"
                                ) { playing ->
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (playing) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_nowplaying_pause),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_nowplaying_play),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .size(31.dp)
                                                    .offset(x = 0.6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        MvLiquidCircleButton(
                            backdrop = videoBackdrop,
                            size = 52.dp,
                            enabled = !isResolving && durationMs > 0L,
                            interactive = hudInteractive,
                            onTouchActiveChange = ::onControlTouchChange,
                            onClick = {
                                val target = (exoPlayer.currentPosition + 10_000L)
                                    .coerceAtMost(durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(target)
                                positionMs = target
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                bumpHudTimer()
                            }
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_mv_forward_10),
                                contentDescription = "+10s",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(27.dp)
                                    .offset(y = (-0.8).dp)
                            )
                        }

                        if (hasPrevious || hasNext) {
                            MvLiquidCircleButton(
                                backdrop = videoBackdrop,
                                size = 44.dp,
                                enabled = hasNext,
                                interactive = hudInteractive,
                                onTouchActiveChange = ::onControlTouchChange,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onNext()
                                    bumpHudTimer()
                                }
                            ) {
                                // 双右箭头几何质心偏左 -3.75/40，向右微调 +2.0dp 实现圆内光学居中
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_nowplaying_fforward),
                                    contentDescription = stringResource(id = R.string.mv_next),
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(width = 23.dp, height = 19.5.dp)
                                        .offset(x = 2.0.dp)
                                )
                            }
                        }
                    }
                }

                // ---- 底部控制舱：锁定时间列宽的液态玻璃进度胶囊 + 独立对角箭头全屏圆钮 ----
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = stableNavBottomDp)
                        .padding(
                            horizontal = if (isLandscape) 24.dp else 16.dp,
                            vertical = if (isLandscape) 14.dp else 18.dp
                        )
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            val p = hudProgressState.value
                            alpha = p
                            translationY = 12.dp.toPx() * (1f - p)
                        }
                ) {
                    val displayPos = if (isScrubbing) scrubPreviewMs else positionMs
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    val progressFraction = (displayPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    val bufferedFraction = (bufferedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

                    // 拖动进度条时在胶囊正上方浮现液态玻璃时间预览胶囊（走 ModulateAlpha 无白边闪烁）
                    val scrubPreviewProgressState = animateFloatAsState(
                        targetValue = if (isScrubbing && durationMs > 0L) 1f else 0f,
                        animationSpec = tween(durationMillis = if (isScrubbing) 130 else 150),
                        label = "mv_scrub_preview"
                    )
                    if (scrubPreviewProgressState.value > 0.005f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 10.dp)
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    val p = scrubPreviewProgressState.value
                                    alpha = p
                                    val s = 0.90f + 0.10f * p
                                    scaleX = s
                                    scaleY = s
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                }
                        ) {
                            MvLiquidGlassCapsule(
                                backdrop = videoBackdrop,
                                surfaceAlpha = 0.42f
                            ) {
                                Text(
                                    text = formatMvPlaybackTime(scrubPreviewMs),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val rightTime = if (showRemainingTime) {
                            formatMvPlaybackTime((durationMs - displayPos).coerceAtLeast(0L), remaining = true)
                        } else {
                            formatMvPlaybackTime(durationMs)
                        }

                        MvBottomScrubberCapsule(
                            backdrop = videoBackdrop,
                            elapsedText = formatMvPlaybackTime(displayPos),
                            rightTimeText = rightTime,
                            timeSlotWidth = timeSlotWidth,
                            progress = progressFraction,
                            buffered = bufferedFraction,
                            enabled = hudInteractive && durationMs > 0L && !isResolving,
                            onTouchActiveChange = ::onControlTouchChange,
                            onScrubStart = { fraction ->
                                isScrubbing = true
                                scrubPreviewMs = (fraction * safeDuration).roundToLong()
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                bumpHudTimer()
                            },
                            onScrubMove = { fraction ->
                                scrubPreviewMs = (fraction * safeDuration).roundToLong()
                            },
                            onScrubEnd = { fraction ->
                                val target = (fraction * safeDuration).roundToLong()
                                exoPlayer.seekTo(target)
                                positionMs = target
                                isScrubbing = false
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                bumpHudTimer()
                            },
                            onToggleTimeMode = {
                                showRemainingTime = !showRemainingTime
                                bumpHudTimer()
                            },
                            modifier = Modifier.weight(1f)
                        )

                        MvLiquidCircleButton(
                            backdrop = videoBackdrop,
                            size = 40.dp,
                            interactive = hudInteractive,
                            onTouchActiveChange = ::onControlTouchChange,
                            onClick = {
                                manualLandscape = !isLandscape
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                bumpHudTimer()
                            }
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (isLandscape) R.drawable.ic_mv_fullscreen_exit else R.drawable.ic_mv_fullscreen
                                ),
                                contentDescription = stringResource(id = R.string.mv_rotate),
                                tint = Color.White,
                                modifier = Modifier.size(16.5.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. 长按画面 2 倍速液态玻璃指示胶囊（HUD 隐藏时同样可见，走 ModulateAlpha 无白边闪烁）
        if (speedBoostMounted) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = stableStatusTopDp + 14.dp)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val p = speedBoostProgressState.value.coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.88f + 0.12f * p
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
            ) {
                MvLiquidGlassCapsule(
                    backdrop = videoBackdrop,
                    surfaceAlpha = 0.42f
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(id = R.string.mv_speed_2x),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }

        // 6. 顶部 Mochi 胶囊提示宿主（画质就绪 / 画面铺满切换轻提示）
        MochiToastHost(
            state = toastState,
            colors = MochiToastDefaults.colors(
                container = Color(0xE81C1C1E),
                content = Color.White,
                secondary = Color.White.copy(alpha = 0.68f),
                glow = Color.White,
                hairline = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = stableStatusTopDp + 6.dp)
        )
    }
}

/**
 * 观察任意控件上的按住状态（Initial 阶段只读不消费，完全不干扰子控件点击/拖动与高光）：
 * 只要手指按在控件上未抬起，就通知外层暂停 HUD 自动隐藏计时。
 */
private fun Modifier.trackControlTouch(
    enabled: Boolean,
    onTouchActiveChange: (Boolean) -> Unit
): Modifier = if (!enabled) {
    this
} else {
    this.pointerInput(onTouchActiveChange) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            onTouchActiveChange(true)
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.none { it.pressed }) break
                }
            } finally {
                onTouchActiveChange(false)
            }
        }
    }
}

/**
 * iOS 27 液态玻璃圆形按钮（对齐 [LiquidTopBarButton] / [SonifyDialog] 材质与拖拽形变规范）：
 * - 采样底层视频实时画面进行 vibrancy + blur + lens 折射，叠加 iOS 27 双层立体边框（[classyabaWhiteEdge]）；
 * - 按住拖拽时通过 [claimingGestureModifier] + [applyGlassDragScale] 产生各向异性形变拉伸、tanh 弹性位移与跟手高光，
 *   未拖过 touchSlop 抬手触发点击；
 * - 使用 [CompositingStrategy.ModulateAlpha] 避免离屏合成层引起的黑色背景边缘发白。
 */
@Composable
private fun MvLiquidCircleButton(
    backdrop: Backdrop,
    size: Dp,
    enabled: Boolean = true,
    interactive: Boolean = true,
    surfaceAlpha: Float = 0.26f,
    refractionHeight: Dp = 8.dp,
    refractionAmount: Dp = 22.dp,
    onTouchActiveChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val glassOn = SettingsLibrary.BarBlurEffect
    val glassScale = glassBlurScale
    val frostedScale = frostedBlurScale
    val animationScope = rememberCoroutineScope()
    val canInteract = enabled && interactive
    val latestCanInteract by rememberUpdatedState(canInteract)
    val latestOnClick by rememberUpdatedState(onClick)
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            onTap = {
                if (latestCanInteract) latestOnClick()
            },
            isDarkMode = true
        )
    }
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.36f,
        animationSpec = tween(150),
        label = "mv_circle_alpha"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                alpha = contentAlpha
                applyGlassDragScale(interactiveHighlight.pressProgress, interactiveHighlight.offset)
            }
            .size(size)
            .drawWithCache {
                val path = Path()
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                var lastBlur = -1f
                onDrawBehind {
                    val blurRadius = (8f * density).coerceAtLeast(0.1f)
                    val spread = 1.5f * density
                    val outerR = this.size.minDimension / 2f + spread
                    val innerR = this.size.minDimension / 2f
                    path.rewind()
                    path.addCircle(center.x, center.y, outerR, Path.Direction.CW)
                    path.addCircle(center.x, center.y, innerR, Path.Direction.CCW)
                    paint.color = android.graphics.Color.argb(46, 0, 0, 0)
                    if (blurRadius != lastBlur) {
                        lastBlur = blurRadius
                        paint.maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
                    }
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawPath(path, paint)
                    }
                }
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .trackControlTouch(enabled = canInteract, onTouchActiveChange = onTouchActiveChange)
                // 点击统一由 claimingGestureModifier 的 onTap 承接，clickable 仅保留无障碍语义不重复触发
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = canInteract,
                    onClick = {}
                )
                .mvLiquidGlassSurface(
                    backdrop = backdrop,
                    glassOn = glassOn,
                    glassScale = glassScale,
                    frostedScale = frostedScale,
                    surfaceAlpha = surfaceAlpha,
                    refractionHeight = refractionHeight,
                    refractionAmount = refractionAmount,
                    pressProgress = { interactiveHighlight.pressProgress }
                )
                .then(interactiveHighlight.modifier)
                .then(if (canInteract) interactiveHighlight.claimingGestureModifier else Modifier)
        ) {
            content()
        }
    }
}

/**
 * 通用 iOS 27 液态玻璃胶囊容器（用于音量胶囊、进度条胶囊、时间预览气泡、2x 倍速指示、重试胶囊等）：
 * 针对长条宽胶囊改按「固定 dp 绝对扩张量」分别计算 X/Y 缩放（而非沿用圆形按 height 算 10% 乘在整条宽度上），
 * 防止手机横屏或平板宽屏下进度条胶囊按压放大溢出屏幕边缘，同时保留跟手弹性位移与各向异性微拉伸。
 */
@Composable
private fun MvLiquidGlassCapsule(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    surfaceAlpha: Float = 0.28f,
    refractionHeight: Dp = 8.dp,
    refractionAmount: Dp = 22.dp,
    interactiveHighlight: InteractiveHighlight? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glassOn = SettingsLibrary.BarBlurEffect
    val glassScale = glassBlurScale
    val frostedScale = frostedBlurScale

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                if (interactiveHighlight != null) {
                    val progress = interactiveHighlight.pressProgress.coerceIn(0f, 1f)
                    val offset = interactiveHighlight.offset
                    if (progress > 0f || offset != Offset.Zero) {
                        val w = size.width.coerceAtLeast(1f)
                        val h = size.height.coerceAtLeast(1f)
                        val maxDim = size.maxDimension.coerceAtLeast(1f)
                        val growXPx = 3f.dp.toPx() * progress
                        val growYPx = 2.5f.dp.toPx() * progress
                        val angle = atan2(offset.y, offset.x)
                        val dragStretchX = (2f.dp.toPx() / w) * abs(cos(angle) * offset.x / maxDim)
                        val dragStretchY = (1.5f.dp.toPx() / h) * abs(sin(angle) * offset.y / maxDim)
                        scaleX *= (1f + growXPx / w + dragStretchX)
                        scaleY *= (1f + growYPx / h + dragStretchY)
                        translationX += 3.5f.dp.toPx() * tanh(offset.x / 90f.dp.toPx())
                        translationY += 2.5f.dp.toPx() * tanh(offset.y / 60f.dp.toPx())
                    }
                }
            }
            .clip(CircleShape)
            .mvLiquidGlassSurface(
                backdrop = backdrop,
                glassOn = glassOn,
                glassScale = glassScale,
                frostedScale = frostedScale,
                surfaceAlpha = surfaceAlpha,
                refractionHeight = refractionHeight,
                refractionAmount = refractionAmount,
                pressProgress = { interactiveHighlight?.pressProgress ?: 0f }
            )
            .then(interactiveHighlight?.modifier ?: Modifier)
    ) {
        content()
    }
}

/**
 * 右上角 iOS 26/27 同款液态玻璃声音控制胶囊：
 * 左侧为纯白无圆点水平音量柱（支持点按与横向拖动调节系统媒体音量），
 * 右侧为 4 态 Apple SF Variable Color 扬声器图标（静音 / 1 格 / 2 格 / 3 格声波），点击切换静音。
 */
@Composable
private fun MvVolumeGlassCapsule(
    backdrop: Backdrop,
    volumeFraction: Float,
    capsuleWidth: Dp,
    enabled: Boolean,
    onTouchActiveChange: (Boolean) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    val barHeight by animateDpAsState(
        targetValue = if (dragging) 8.dp else 5.dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 560f),
        label = "mv_volume_bar_h"
    )
    val animatedVolume by animateFloatAsState(
        targetValue = volumeFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (dragging) 0 else 120),
        label = "mv_volume_frac"
    )
    val volumeLevel = when {
        volumeFraction <= 0.01f -> 0
        volumeFraction <= 0.34f -> 1
        volumeFraction <= 0.67f -> 2
        else -> 3
    }
    val animationScope = rememberCoroutineScope()
    val highlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            isDarkMode = true
        )
    }
    val latestDragChange by rememberUpdatedState(onDragStateChange)
    val latestVolumeChange by rememberUpdatedState(onVolumeChange)

    MvLiquidGlassCapsule(
        backdrop = backdrop,
        surfaceAlpha = 0.26f,
        refractionHeight = 8.dp,
        refractionAmount = 22.dp,
        interactiveHighlight = highlight,
        modifier = Modifier
            .width(capsuleWidth)
            .height(40.dp)
            .trackControlTouch(enabled = enabled, onTouchActiveChange = onTouchActiveChange)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 13.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        val startPadPx = 13.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val w = size.width.coerceAtLeast(1).toFloat()
                            dragging = true
                            latestDragChange(true)
                            highlight.externalDragStart(Offset(down.position.x + startPadPx, down.position.y))
                            latestVolumeChange((down.position.x / w).coerceIn(0f, 1f))
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    highlight.externalDragMove(
                                        Offset(change.position.x + startPadPx, change.position.y)
                                    )
                                    latestVolumeChange((change.position.x / w).coerceIn(0f, 1f))
                                }
                            } finally {
                                dragging = false
                                latestDragChange(false)
                                highlight.externalDragEnd()
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedVolume)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            Spacer(Modifier.width(4.dp))

            val latestToggleMute by rememberUpdatedState(onToggleMute)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .pointerInput(enabled, capsuleWidth) {
                        if (!enabled) return@pointerInput
                        val slop = viewConfiguration.touchSlop
                        val speakerStartX = (capsuleWidth - 34.dp).toPx().coerceAtLeast(0f)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            highlight.externalDragStart(Offset(down.position.x + speakerStartX, down.position.y + 6.dp.toPx()))
                            var moved = false
                            var releasedCleanly = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        releasedCleanly = true
                                        break
                                    }
                                    if ((change.position - down.position).getDistance() > slop) {
                                        moved = true
                                    }
                                    change.consume()
                                    highlight.externalDragMove(
                                        Offset(change.position.x + speakerStartX, change.position.y + 6.dp.toPx())
                                    )
                                }
                            } finally {
                                highlight.externalDragEnd()
                            }
                            if (releasedCleanly && !moved) {
                                latestToggleMute()
                            }
                        }
                    }
            ) {
                Crossfade(
                    targetState = volumeLevel,
                    animationSpec = tween(140),
                    modifier = Modifier.fillMaxSize(),
                    label = "mv_volume_icon"
                ) { level ->
                    val iconRes = when (level) {
                        0 -> R.drawable.ic_mv_volume_mute
                        1 -> R.drawable.ic_mv_volume_1
                        2 -> R.drawable.ic_mv_volume_2
                        else -> R.drawable.ic_mv_volume_3
                    }
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = stringResource(
                                id = if (level == 0) R.string.mv_muted else R.string.mv_volume
                            ),
                            tint = Color.Unspecified,
                            modifier = Modifier
                                .size(18.dp)
                                .alpha(if (level == 0) 0.78f else 1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 底部 iOS 26/27 悬浮液态玻璃进度胶囊舱：
 * 左右时间戳锁定固定宽度 [timeSlotWidth]，杜绝拖动时因数字字宽变化引起中间进度条 X 坐标左右抽搐；
 * 中间为无圆点纯白进度柱，按下拖动时平滑胀大并泛起跟手高光。
 */
@Composable
private fun MvBottomScrubberCapsule(
    backdrop: Backdrop,
    elapsedText: String,
    rightTimeText: String,
    timeSlotWidth: Dp,
    progress: Float,
    buffered: Float,
    enabled: Boolean,
    onTouchActiveChange: (Boolean) -> Unit,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onToggleTimeMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val trackHeight by animateDpAsState(
        targetValue = if (pressed) 8.5.dp else 5.dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 560f),
        label = "mv_scrubber_height"
    )
    val animationScope = rememberCoroutineScope()
    val highlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            isDarkMode = true
        )
    }
    val latestStart by rememberUpdatedState(onScrubStart)
    val latestMove by rememberUpdatedState(onScrubMove)
    val latestEnd by rememberUpdatedState(onScrubEnd)
    val trackLeadingOffset = 14.dp + timeSlotWidth + 10.dp

    MvLiquidGlassCapsule(
        backdrop = backdrop,
        surfaceAlpha = 0.26f,
        refractionHeight = 9.dp,
        refractionAmount = 24.dp,
        interactiveHighlight = highlight,
        modifier = modifier
            .height(40.dp)
            .trackControlTouch(enabled = enabled, onTouchActiveChange = onTouchActiveChange)
    ) {
        val latestToggleTime by rememberUpdatedState(onToggleTimeMode)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled, timeSlotWidth) {
                    if (!enabled) return@pointerInput
                    val slop = viewConfiguration.touchSlop
                    val rightZoneStartPx = (size.width - (14.dp + timeSlotWidth + 6.dp).toPx()).coerceAtLeast(0f)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.isConsumed) return@awaitEachGesture
                        down.consume()
                        highlight.externalDragStart(down.position)
                        var moved = false
                        var releasedCleanly = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    releasedCleanly = true
                                    break
                                }
                                if ((change.position - down.position).getDistance() > slop) {
                                    moved = true
                                }
                                change.consume()
                                highlight.externalDragMove(change.position)
                            }
                        } finally {
                            highlight.externalDragEnd()
                        }
                        if (releasedCleanly && !moved && down.position.x >= rightZoneStartPx) {
                            latestToggleTime()
                        }
                    }
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = elapsedText,
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Start,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.width(timeSlotWidth)
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(enabled, trackLeadingOffset) {
                        if (!enabled) return@pointerInput
                        val leadPx = trackLeadingOffset.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val w = size.width.coerceAtLeast(1).toFloat()
                            var currentFrac = (down.position.x / w).coerceIn(0f, 1f)
                            pressed = true
                            highlight.externalDragStart(Offset(down.position.x + leadPx, down.position.y))
                            latestStart(currentFrac)
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    highlight.externalDragMove(
                                        Offset(change.position.x + leadPx, change.position.y)
                                    )
                                    currentFrac = (change.position.x / w).coerceIn(0f, 1f)
                                    latestMove(currentFrac)
                                }
                            } finally {
                                pressed = false
                                highlight.externalDragEnd()
                                latestEnd(currentFrac)
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    // 已缓冲进度
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(buffered.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.34f))
                    )
                    // 无圆点纯白已播进度柱
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            Text(
                text = rightTimeText,
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .width(timeSlotWidth)
                    .padding(vertical = 4.dp)
            )
        }
    }
}

/**
 * MV 剧场统一的 iOS 27 液态玻璃材质修饰器：
 * - 开启液态玻璃：vibrancy + blur(4dp × glassScale) + lens(API 33+) + iOS 27 双层立体描边；
 * - 关闭液态玻璃：去折射的深色细腻磨砂玻璃 + 0.75dp 细白边框。
 */
private fun Modifier.mvLiquidGlassSurface(
    backdrop: Backdrop,
    glassOn: Boolean,
    glassScale: Float,
    frostedScale: Float,
    surfaceAlpha: Float,
    refractionHeight: Dp,
    refractionAmount: Dp,
    pressProgress: () -> Float
): Modifier = if (glassOn) {
    this
        .drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(4.dp.toPx() * glassScale)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(refractionHeight.toPx(), refractionAmount.toPx())
                }
            },
            highlight = classyabaBlackRim,
            shadow = { null },
            onDrawSurface = {
                drawRect(Color(0xFF1C1C1E).copy(alpha = surfaceAlpha))
                val p = pressProgress()
                if (p > 0.005f) {
                    drawRect(Color.White.copy(alpha = 0.08f * p))
                }
            }
        )
        .classyabaWhiteEdge(CircleShape)
} else {
    this
        .drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                blur(TitleBarFrostedBlurDp.toPx() * frostedScale)
            },
            highlight = { null },
            shadow = { null },
            onDrawSurface = {
                drawRect(Color(0xFF1E1E24).copy(alpha = 0.64f))
                val p = pressProgress()
                if (p > 0.005f) {
                    drawRect(Color.White.copy(alpha = 0.08f * p))
                }
            }
        )
        .border(TitleBarFrostedBorderWidth, Color.White.copy(alpha = 0.18f), CircleShape)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
