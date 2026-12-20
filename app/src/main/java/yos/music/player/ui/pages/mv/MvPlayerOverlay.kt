package yos.music.player.ui.pages.mv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Matrix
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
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
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.applyGlassDragScale
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.OnlineProxyHealth
import yos.music.player.code.VolumeChangeReceiver
import yos.music.player.code.utils.player.AppVolumeController
import yos.music.player.code.utils.player.AppVolumePolicy
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MvPlayerState
import yos.music.player.data.repositories.KugouMvItem
import yos.music.player.data.repositories.KugouMvRepository
import yos.music.player.data.repositories.formatMvPlaybackTime
import yos.music.player.ui.pages.FadingMarqueeText
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBorderWidth
import yos.music.player.ui.widgets.liquid.frostedBlurScale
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
 * MV 播放共用的 OkHttpClient（按是否绕过代理各缓存一份）：
 * 避免每次打开 MV 都新建连接池与调度线程池，减轻展开动画首帧的主线程负担。
 */
private object MvHttpClients {
    @Volatile private var direct: OkHttpClient? = null
    @Volatile private var proxied: OkHttpClient? = null

    fun get(bypassProxy: Boolean): OkHttpClient {
        val cached = if (bypassProxy) direct else proxied
        if (cached != null) return cached
        return synchronized(this) {
            val again = if (bypassProxy) direct else proxied
            again ?: OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .apply { if (bypassProxy) proxy(Proxy.NO_PROXY) }
                .build()
                .also { if (bypassProxy) direct = it else proxied = it }
        }
    }
}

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
    val usbState by UsbExclusiveController.state.collectAsState()
    if (usbState.enabled) {
        SonifyDialog(
            title = stringResource(R.string.usb_mv_blocked_title),
            message = stringResource(R.string.usb_mv_blocked_message),
            positiveContent = stringResource(R.string.usb_mv_exit_and_play),
            onPositive = { UsbExclusiveController.setEnabled(false) },
            negativeContent = stringResource(R.string.usb_cancel),
            onNegative = onRequestClose,
            onDismissRequest = onRequestClose,
            dismissOnBackPress = true,
        )
        return
    }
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
    fun performMvHaptic(constant: Int) {
        if (SettingsLibrary.HapticsEnabled) {
            view.performHapticFeedback(constant)
        }
    }
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    // 记录进入 MV 时的初始方向：横屏进入（如横屏平板）右下角切换画面适应/铺满；竖屏进入切换横竖屏
    val enteredInLandscape = remember { isLandscape }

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

    // 锁存「是否曾完成展开落稳」：展开 300ms 期间为 false（零 ExoPlayer/TextureView/IPC 分配），
    // 落稳后置 true 并在整个条目生命周期内保持，确保预测性返回/关闭/中途掉头时画面与播放器无缝衔接。
    var hasEverSettled by remember { mutableStateOf(isSettled) }
    LaunchedEffect(isSettled) {
        if (isSettled && !hasEverSettled) {
            hasEverSettled = true
        }
    }

    // HUD 与交互状态
    val hudVisibleState = remember { mutableStateOf(true) }
    var hudVisible by hudVisibleState
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    var activeControlTouches by remember { mutableIntStateOf(0) }
    var fillMode by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(true) }
    var forcedOrientation by remember { mutableStateOf<Int?>(null) }
    val speedBoostState = remember { mutableStateOf(false) }
    var isSpeedBoostActive by speedBoostState
    var isAdjustingVolume by remember { mutableStateOf(false) }

    // 顶部 Mochi 胶囊轻提示（用于画质就绪、双指铺满切换等反馈）
    val toastState = rememberMochiToastState()

    // 播放解析与进度状态（高频更新的 positionMs / bufferedMs / scrubPreviewMs 仅在底部子组件读取）
    var isResolving by remember { mutableStateOf(true) }
    val loadErrorState = remember { mutableStateOf<String?>(null) }
    var loadError by loadErrorState
    var reloadNonce by remember { mutableIntStateOf(0) }
    var candidateUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var urlAttemptIndex by remember { mutableIntStateOf(0) }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var isEnded by remember { mutableStateOf(false) }
    val durationMsState = remember { mutableLongStateOf(activeItem.durationSec * 1000L) }
    val positionMsState = remember { mutableLongStateOf(0L) }
    val bufferedMsState = remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    val scrubPreviewMsState = remember { mutableLongStateOf(0L) }

    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    val videoTransformMatrix = remember { Matrix() }

    // HUD 连续显隐动画进度（0f=完全隐藏，1f=完全显现）：
    // 严格通过 derivedStateOf 门控显隐与系统栏，杜绝在顶层 1200 行组合域直读 hudProgressState.value
    // 导致 HUD 淡入淡出及关闭缩回期触发 120Hz 全页重组。
    val hudTarget = if (hudVisible && !isClosing) 1f else 0f
    val hudTargetState = rememberUpdatedState(hudTarget)
    val hudProgressState = animateFloatAsState(
        targetValue = hudTarget,
        animationSpec = tween(
            durationMillis = if (hudTarget > 0.5f) 240 else 280,
            easing = FastOutSlowInEasing
        ),
        label = "mv_hud_progress"
    )
    val hudMounted by remember {
        derivedStateOf { hudTargetState.value > 0.5f || hudProgressState.value > 0.005f }
    }
    val hudFullyHidden by remember {
        derivedStateOf { hudProgressState.value <= 0.01f }
    }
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

    // 音量状态（驱动右上角液态玻璃声音控制胶囊）：
    // 开启「应用内独立音量」时仅控制软件增益，否则与系统 STREAM_MUSIC 及实体音量键双向同步
    val useAppVolume = SettingsLibrary.UseAppSoftwareVolume
    val appVolumeSetting = SettingsLibrary.AppSoftwareVolume
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volumeFraction by remember(audioManager, maxVolume) {
        val initial = if (SettingsLibrary.UseAppSoftwareVolume) {
            AppVolumePolicy.sanitizeSliderVolume(SettingsLibrary.AppSoftwareVolume)
        } else {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            (current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
        }
        mutableFloatStateOf(initial)
    }
    var lastNonZeroVolumeFraction by remember {
        mutableFloatStateOf(if (volumeFraction > 0.02f) volumeFraction else 0.5f)
    }

    // 独立 MV ExoPlayer：延后至展开弹簧落稳（hasEverSettled=true）后再按需构建，
    // 彻底消除点击 MV 卡片首帧（Frame 0）15~45ms 的主线程播放器/线程/音频焦点初始化尖峰。
    var exoPlayer by remember(context) { mutableStateOf<ExoPlayer?>(null) }

    fun applyVolume(fraction: Float) {
        val clamped = AppVolumePolicy.sanitizeSliderVolume(fraction, fallback = 0f)
        volumeFraction = clamped
        if (clamped > 0.02f) lastNonZeroVolumeFraction = clamped
        if (SettingsLibrary.UseAppSoftwareVolume) {
            AppVolumeController.setSliderVolume(clamped)
            exoPlayer?.volume = AppVolumeController.currentMasterGain()
        } else {
            val targetStep = (clamped * maxVolume).roundToInt().coerceIn(0, maxVolume)
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
            }
        }
    }

    LaunchedEffect(exoPlayer, useAppVolume, appVolumeSetting) {
        exoPlayer?.volume = AppVolumeController.currentMasterGain()
        if (useAppVolume && !isAdjustingVolume) {
            val target = AppVolumePolicy.sanitizeSliderVolume(appVolumeSetting)
            volumeFraction = target
            if (target > 0.02f) lastNonZeroVolumeFraction = target
        }
    }

    // 延后到展开落稳后再向系统注册音量广播接收器，避免 Frame 0 触发 AMS Binder IPC；
    // 开启软件独立音量时解绑系统广播，不随实体音量键跳动
    DisposableEffect(context, audioManager, maxVolume, hasEverSettled, useAppVolume) {
        if (!hasEverSettled || useAppVolume) {
            return@DisposableEffect onDispose { }
        }
        val currentStep = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val liveFrac = (currentStep.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
        if (!isAdjustingVolume && abs(liveFrac - volumeFraction) > 0.005f) {
            volumeFraction = liveFrac
            if (liveFrac > 0.02f) lastNonZeroVolumeFraction = liveFrac
        }
        val receiver = VolumeChangeReceiver { step ->
            if (!isAdjustingVolume && !SettingsLibrary.UseAppSoftwareVolume) {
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

    val speedBoostTarget = if (isSpeedBoostActive && !isClosing) 1f else 0f
    val speedBoostTargetState = rememberUpdatedState(speedBoostTarget)
    val speedBoostProgressState = animateFloatAsState(
        targetValue = speedBoostTarget,
        animationSpec = if (isSpeedBoostActive) {
            spring(dampingRatio = 0.90f, stiffness = 520f)
        } else {
            tween(140, easing = FastOutSlowInEasing)
        },
        label = "mv_speed_boost_progress"
    )
    val speedBoostMounted by remember {
        derivedStateOf { speedBoostTargetState.value > 0.5f || speedBoostProgressState.value > 0.005f }
    }

    // 实时采样底层视频帧的 Glasmio 液态玻璃背景源：
    // - 展开 300ms 期间为纯黑背景，跳过 Frame 0 录制与折射；
    // - 落稳后（hasEverSettled=true）永久保持液态玻璃折射激活，切换 MV 加载期间绝不丢失玻璃材质；
    // - 关闭缩回期（isClosing=true）暂停录制，复用既有缓冲帧完成淡出。
    val videoBackdrop = rememberLayerBackdrop()
    val videoFrameTick = remember { mutableIntStateOf(0) }
    val isClosingState = rememberUpdatedState(isClosing)
    val isSettledState = rememberUpdatedState(isSettled)
    val glassBackdropActive = hasEverSettled
    val effectiveGlassBackdrop: Backdrop = if (glassBackdropActive) videoBackdrop else emptyBackdrop()
    val backdropCaptureEnabled by remember {
        derivedStateOf {
            isSettledState.value &&
                !isClosingState.value &&
                (hudProgressState.value > 0.005f || speedBoostProgressState.value > 0.005f || loadErrorState.value != null)
        }
    }
    val mvAccent = MaterialTheme.colorScheme.primary
    val mvGlassColors = remember(mvAccent) {
        defaultGlassColors(isDark = true, accent = mvAccent)
    }
    LaunchedEffect(activeItem.mvHash, isPlaying, hudMounted, speedBoostMounted, loadError, isClosing, isSettled) {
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
        videoTransformMatrix.reset()
        videoTransformMatrix.setScale(sx, sy, w / 2f, h / 2f)
        tv.setTransform(videoTransformMatrix)
    }

    fun ensureExoPlayer(): ExoPlayer {
        exoPlayer?.let { return it }
        val okClient = MvHttpClients.get(OnlineProxyHealth.isBypassed())
        val dsFactory = OkHttpDataSource.Factory(okClient)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dsFactory)
        val audioAttrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
                setHandleAudioBecomingNoisy(true)
                volume = AppVolumeController.currentMasterGain()
                textureViewRef?.let { setVideoTextureView(it) }
            }
            .also { exoPlayer = it }
    }

    LaunchedEffect(hasEverSettled) {
        if (hasEverSettled) {
            ensureExoPlayer()
            // 音频交接与 MV 准备播放同帧发生：此时下层已被遮蔽，不会引发底栏迷你条动画击穿 underOffscreen 缓存
            val mc = MediaController.mediaControl
            if (mc != null && mc.isPlaying) {
                mc.pause()
            }
        }
    }

    // 绑定 TextureView 与懒创建的 ExoPlayer（两者先后就绪顺序解耦）
    DisposableEffect(exoPlayer, textureViewRef) {
        val player = exoPlayer
        val tv = textureViewRef
        if (player != null && tv != null) {
            player.setVideoTextureView(tv)
        }
        onDispose { }
    }

    // 跟随 Mochi 关闭与中途掉头重开：关闭时立刻暂停音频并复位倍速，若中途点击掉头则无缝恢复播放
    LaunchedEffect(isClosing) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (isClosing) {
            if (isSpeedBoostActive) {
                isSpeedBoostActive = false
                player.setPlaybackSpeed(1.0f)
            }
            resumeOnReopen = player.isPlaying || player.playWhenReady
            player.pause()
        } else if (resumeOnReopen) {
            resumeOnReopen = false
            val mc = MediaController.mediaControl
            if (mc != null && mc.isPlaying) {
                mc.pause()
            }
            player.play()
        }
    }

    LaunchedEffect(isBackActive) {
        if (isBackActive && isSpeedBoostActive) {
            isSpeedBoostActive = false
            exoPlayer?.setPlaybackSpeed(1.0f)
        }
    }

    fun requestClose() {
        if (isClosing) return
        currentOnRequestClose()
    }

    // 仅在竖屏进入后手动强制横屏时优先拦截系统返回；常规态交由外层 MochiMvLaunchHost 的
    // PredictiveBackHandler 承接完整预测性返回与缩回来源卡片动效
    BackHandler(enabled = !isClosing && forcedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
        forcedOrientation = null
    }

    // 播放器事件监听（含备链自动故障转移与首帧出画玻璃刷新）
    DisposableEffect(exoPlayer) {
        val player = exoPlayer ?: return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onRenderedFirstFrame() {
                videoFrameTick.intValue += 1
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                isEnded = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) {
                    val d = player.duration
                    if (d > 0L) durationMsState.longValue = d
                    loadError = null
                    videoFrameTick.intValue += 1
                } else if (state == Player.STATE_ENDED) {
                    if (isSpeedBoostActive) {
                        isSpeedBoostActive = false
                        player.setPlaybackSpeed(1.0f)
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
                    val resumePos = player.currentPosition.coerceAtLeast(0L)
                    urlAttemptIndex = nextIdx
                    player.setMediaItem(MediaItem.fromUri(Uri.parse(candidateUrls[nextIdx])))
                    player.prepare()
                    if (resumePos > 0L) player.seekTo(resumePos)
                    player.playWhenReady = true
                } else {
                    isBuffering = false
                    loadError = loadFailedFallback
                    hudVisible = true
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.setPlaybackSpeed(1.0f)
            player.clearVideoTextureView(textureViewRef)
            player.release()
        }
    }

    // 切后台/熄屏自动暂停
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val player = exoPlayer ?: return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (isSpeedBoostActive) {
                    isSpeedBoostActive = false
                    player.setPlaybackSpeed(1.0f)
                }
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 屏幕常亮与旋转方向控制（仅真正切换过方向时才写 requestedOrientation，杜绝 Frame 0 ATMS Binder IPC）
    var appliedOrientation by remember { mutableStateOf(false) }
    DisposableEffect(view, forcedOrientation) {
        val activity = view.context.findActivity()
        if (activity != null) {
            val target = forcedOrientation
            if (target != null) {
                appliedOrientation = true
                runCatching {
                    activity.requestedOrientation = target
                }
            } else if (appliedOrientation) {
                appliedOrientation = false
                runCatching {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
        onDispose { }
    }

    var appliedKeepScreenOn by remember { mutableStateOf(false) }
    DisposableEffect(view) {
        val activity = view.context.findActivity()
        onDispose {
            runCatching {
                if (appliedOrientation) {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                if (appliedKeepScreenOn) {
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    LaunchedEffect(isPlaying, isClosing) {
        val wantKeepOn = isPlaying && !isClosing
        if (wantKeepOn == appliedKeepScreenOn) return@LaunchedEffect
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        runCatching {
            if (wantKeepOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            appliedKeepScreenOn = wantKeepOn
        }
    }

    // 沉浸式系统栏：仅在 HUD 彻底退场后隐藏、需要恢复时再显示（图标亮暗已由 MainActivity 统一维护，杜绝 Frame 0 重复 IPC）
    val hideSystemBars = !hudVisible && hudFullyHidden && isPlaying && !isClosing && !isBackActive
    var barsHiddenByMv by remember { mutableStateOf(false) }
    DisposableEffect(view, hideSystemBars) {
        if (hideSystemBars && !barsHiddenByMv) {
            val window = view.context.findActivity()?.window
            val controller = window?.let { runCatching { WindowCompat.getInsetsController(it, view) }.getOrNull() }
            runCatching {
                controller?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
                barsHiddenByMv = true
            }
        } else if (!hideSystemBars && barsHiddenByMv) {
            val window = view.context.findActivity()?.window
            val controller = window?.let { runCatching { WindowCompat.getInsetsController(it, view) }.getOrNull() }
            runCatching {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                barsHiddenByMv = false
            }
        }
        onDispose { }
    }

    DisposableEffect(view) {
        onDispose {
            if (barsHiddenByMv) {
                val window = view.context.findActivity()?.window
                val controller = window?.let { runCatching { WindowCompat.getInsetsController(it, view) }.getOrNull() }
                runCatching {
                    controller?.show(WindowInsetsCompat.Type.systemBars())
                    controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                }
            }
        }
    }

    // 解析当前 MV 详情与播放直链（全链路 IO 线程并行预热与解析；等 Mochi 展开弹簧落稳后再提交状态与起播，
    // 彻底消除转场半途回包触发整页重组与 pointerInput 重启）
    LaunchedEffect(activeItem.mvHash, reloadNonce) {
        if (hasEverSettled) {
            isResolving = true
            loadError = null
            isSpeedBoostActive = false
            positionMsState.longValue = 0L
            bufferedMsState.longValue = 0L
            durationMsState.longValue = activeItem.durationSec * 1000L
            exoPlayer?.let { p ->
                p.setPlaybackSpeed(1.0f)
                p.stop()
                p.clearMediaItems()
            }
        }

        val preferred = MvPlayerState.preferredQuality.value
        val result = withContext(Dispatchers.IO) {
            // 与直链解析并行预热 OkHttpClient，落稳构建 ExoPlayer 时零冷建开销
            MvHttpClients.get(OnlineProxyHealth.isBypassed())
            KugouMvRepository.resolveMvSession(activeItem, preferred)
        }

        // 仅在展开弹簧落稳后才写入状态并初始化解码器；若展开中途取消则协程随离场自动取消（零分配），
        // 若中途掉头重新展开则落稳后直接消费已解析好的结果（零重复网络请求）。
        snapshotFlow { isSettledState.value }.first { it }

        result
            .onSuccess { session ->
                if (session.durationMs > 0L) durationMsState.longValue = session.durationMs
                val urls = session.playUrl.allUrls
                candidateUrls = urls
                urlAttemptIndex = 0
                isResolving = false
                if (urls.isNotEmpty()) {
                    val player = ensureExoPlayer()
                    player.setMediaItem(MediaItem.fromUri(Uri.parse(urls[0])))
                    player.prepare()
                    val closingNow = isClosingState.value
                    if (closingNow) resumeOnReopen = true
                    player.playWhenReady = !closingNow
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

    // 画面 Fit / Fill 或容器就绪时重算矩阵
    LaunchedEffect(fillMode, videoWidth, videoHeight, isLandscape, textureViewRef) {
        applyVideoMatrix(textureViewRef, videoWidth, videoHeight, fillMode)
        if (hasEverSettled) {
            videoFrameTick.intValue += 1
        }
    }

    // 进度轮询（仅在播放器已构建且非关闭/返回手势期间运行；只写入底层 State，绝不触发顶层重组）
    LaunchedEffect(exoPlayer, isClosing, isBackActive) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (isClosing || isBackActive) return@LaunchedEffect
        while (true) {
            if (!isScrubbing && player.playbackState != Player.STATE_IDLE) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val buf = player.bufferedPosition.coerceAtLeast(0L)
                val dur = player.duration
                if (positionMsState.longValue != pos) positionMsState.longValue = pos
                if (bufferedMsState.longValue != buf) bufferedMsState.longValue = buf
                if (dur > 0L && durationMsState.longValue != dur) durationMsState.longValue = dur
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

    val hasDuration by remember { derivedStateOf { durationMsState.longValue > 0L } }
    val isHourPlus by remember { derivedStateOf { durationMsState.longValue >= 3_600_000L } }
    val latestCanBoostSpeed by rememberUpdatedState(!isResolving && loadError == null && hasDuration)
    val timeSlotWidth = if (isHourPlus) 60.dp else 44.dp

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
                    exoPlayer?.setPlaybackSpeed(SPEED_BOOST_RATE)
                    performMvHaptic(HapticFeedbackConstants.LONG_PRESS)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        if (longPressTriggered) {
                            isSpeedBoostActive = false
                            exoPlayer?.setPlaybackSpeed(1.0f)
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
                                    performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
                                    toastState.show(
                                        title = context.getString(R.string.mv_fill),
                                        durationMillis = 1400L
                                    )
                                }
                            } else if (!toggled && zoomAccum < 0.86f) {
                                toggled = true
                                if (fillMode) {
                                    fillMode = false
                                    performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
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
        // 1. 视频画面采样层（展开 300ms 期间为纯黑不挂载 TextureView，落稳后按需创建供玻璃实时折射）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .drawWithContent {
                    // 读取 30fps 视频帧 tick 触发重绘，让 conditionalLayerBackdrop 实时捕获 TextureView 新帧
                    videoFrameTick.intValue
                    drawContent()
                }
                .conditionalLayerBackdrop(
                    backdrop = videoBackdrop,
                    captureEnabled = backdropCaptureEnabled,
                    reuseContent = true,
                )
                .trackBackdropPosition(videoBackdrop)
        ) {
            if (hasEverSettled) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                                applyVideoMatrix(this, videoWidth, videoHeight, fillMode)
                            }
                            exoPlayer?.setVideoTextureView(this)
                            textureViewRef = this
                        }
                    },
                    update = { tv ->
                        if (textureViewRef !== tv) {
                            textureViewRef = tv
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 覆盖层（失败重试、HUD 控件、倍速指示）位于视频录制子树之外，安全下发深色玻璃配色与 GlasmioBackdropProvider
        GlasmioBackdropProvider(videoBackdrop) {
        CompositionLocalProvider(LocalGlassColors provides mvGlassColors) {
        // 2. 初始解析/缓冲居中指示器（HUD 隐藏时也能感知加载）
        if ((isResolving || isBuffering) && loadError == null && !hudMounted) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MochiActivityIndicator(size = 28.dp, color = Color.White)
            }
        }

        // 3. 解析/播放失败兜底态
        if (loadError != null) {
            val retryAction = {
                loadError = null
                reloadNonce += 1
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
                if (SettingsLibrary.BarBlurEffect) {
                    GlassSurface(
                        backdrop = effectiveGlassBackdrop,
                        shape = CircleShape,
                        material = NavigationGlassMaterial.Clear,
                        nativeNavigationFlex = true,
                        sampleBackdrop = glassBackdropActive,
                        onClick = retryAction,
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
                } else {
                    MvLiquidGlassCapsule(
                        backdrop = effectiveGlassBackdrop,
                        backdropActive = glassBackdropActive,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = retryAction,
                        )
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
                        backdrop = effectiveGlassBackdrop,
                        backdropActive = glassBackdropActive,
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
                        backdrop = effectiveGlassBackdrop,
                        backdropActive = glassBackdropActive,
                        volumeFraction = volumeFraction,
                        capsuleWidth = if (isLandscape) 156.dp else 128.dp,
                        enabled = hudInteractive,
                        onTouchActiveChange = ::onControlTouchChange,
                        onDragStateChange = { dragging ->
                            isAdjustingVolume = dragging
                            bumpHudTimer()
                        },
                        onVolumeChange = { frac ->
                            applyVolume(frac)
                            bumpHudTimer()
                        },
                        onToggleMute = {
                            if (volumeFraction <= 0.01f) {
                                applyVolume(lastNonZeroVolumeFraction.coerceAtLeast(0.25f))
                            } else {
                                lastNonZeroVolumeFraction = volumeFraction
                                applyVolume(0f)
                            }
                            performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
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
                                backdrop = effectiveGlassBackdrop,
                                backdropActive = glassBackdropActive,
                                size = 44.dp,
                                enabled = hasPrevious,
                                interactive = hudInteractive,
                                onTouchActiveChange = ::onControlTouchChange,
                                onClick = {
                                    performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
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
                            backdrop = effectiveGlassBackdrop,
                            backdropActive = glassBackdropActive,
                            size = 52.dp,
                            enabled = !isResolving && hasDuration,
                            interactive = hudInteractive,
                            onTouchActiveChange = ::onControlTouchChange,
                            onClick = {
                                val player = exoPlayer ?: return@MvLiquidCircleButton
                                val target = (player.currentPosition - 10_000L).coerceAtLeast(0L)
                                player.seekTo(target)
                                positionMsState.longValue = target
                                performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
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
                            backdrop = effectiveGlassBackdrop,
                            backdropActive = glassBackdropActive,
                            size = 70.dp,
                            enabled = true,
                            interactive = hudInteractive && !isResolving,
                            onTouchActiveChange = ::onControlTouchChange,
                            onClick = {
                                val player = exoPlayer ?: return@MvLiquidCircleButton
                                if (isEnded) {
                                    isEnded = false
                                    player.seekTo(0L)
                                    player.playWhenReady = true
                                } else if (isPlaying) {
                                    player.pause()
                                } else {
                                    val mc = MediaController.mediaControl
                                    if (mc != null && mc.isPlaying) mc.pause()
                                    player.play()
                                }
                                performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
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
                            backdrop = effectiveGlassBackdrop,
                            backdropActive = glassBackdropActive,
                            size = 52.dp,
                            enabled = !isResolving && hasDuration,
                            interactive = hudInteractive,
                            onTouchActiveChange = ::onControlTouchChange,
                            onClick = {
                                val player = exoPlayer ?: return@MvLiquidCircleButton
                                val target = (player.currentPosition + 10_000L)
                                    .coerceAtMost(durationMsState.longValue.coerceAtLeast(0L))
                                player.seekTo(target)
                                positionMsState.longValue = target
                                performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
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
                                backdrop = effectiveGlassBackdrop,
                                backdropActive = glassBackdropActive,
                                size = 44.dp,
                                enabled = hasNext,
                                interactive = hudInteractive,
                                onTouchActiveChange = ::onControlTouchChange,
                                onClick = {
                                    performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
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

                // ---- 底部控制舱：独立子 Composable 隔离 200ms 播放轮询与 120Hz 进度拖动重组 ----
                MvBottomHudSection(
                    backdrop = effectiveGlassBackdrop,
                    backdropActive = glassBackdropActive,
                    hudProgressState = hudProgressState,
                    stableNavBottomDp = stableNavBottomDp,
                    isLandscape = isLandscape,
                    isFullscreenExpanded = if (enteredInLandscape) fillMode else isLandscape,
                    fullscreenContentDescription = stringResource(
                        id = when {
                            enteredInLandscape && fillMode -> R.string.mv_fit
                            enteredInLandscape -> R.string.mv_fill
                            else -> R.string.mv_rotate
                        }
                    ),
                    hudInteractive = hudInteractive,
                    isResolving = isResolving,
                    hasDuration = hasDuration,
                    timeSlotWidth = timeSlotWidth,
                    showRemainingTime = showRemainingTime,
                    isScrubbing = isScrubbing,
                    durationMsState = durationMsState,
                    positionMsState = positionMsState,
                    bufferedMsState = bufferedMsState,
                    scrubPreviewMsState = scrubPreviewMsState,
                    onTouchActiveChange = ::onControlTouchChange,
                    onScrubStart = { fraction ->
                        isScrubbing = true
                        val safeDur = durationMsState.longValue.coerceAtLeast(1L)
                        scrubPreviewMsState.longValue = (fraction * safeDur).roundToLong()
                        performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        bumpHudTimer()
                    },
                    onScrubMove = { fraction ->
                        val safeDur = durationMsState.longValue.coerceAtLeast(1L)
                        scrubPreviewMsState.longValue = (fraction * safeDur).roundToLong()
                    },
                    onScrubEnd = { fraction, commit ->
                        if (commit) {
                            val safeDur = durationMsState.longValue.coerceAtLeast(1L)
                            val target = (fraction * safeDur).roundToLong()
                            exoPlayer?.seekTo(target)
                            positionMsState.longValue = target
                            performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        isScrubbing = false
                        bumpHudTimer()
                    },
                    onToggleTimeMode = {
                        showRemainingTime = !showRemainingTime
                        bumpHudTimer()
                    },
                    onToggleFullscreen = {
                        if (enteredInLandscape) {
                            val nextFill = !fillMode
                            fillMode = nextFill
                            toastState.show(
                                title = context.getString(if (nextFill) R.string.mv_fill else R.string.mv_fit),
                                durationMillis = 1400L
                            )
                        } else if (isLandscape) {
                            forcedOrientation = if (forcedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                                null
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            }
                        } else {
                            forcedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        }
                        performMvHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        bumpHudTimer()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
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
                    backdrop = effectiveGlassBackdrop,
                    backdropActive = glassBackdropActive,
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
 * 底部控制舱独立子 Composable：
 * 将 200ms 播放进度轮询与 120Hz 进度条拖动限制在本局部作用域内，
 * 绝不触发外层 [MvPlayerTheaterModal]、[AndroidView]、顶栏与中栏播控的重组。
 */
@Composable
private fun MvBottomHudSection(
    backdrop: Backdrop,
    backdropActive: Boolean,
    hudProgressState: State<Float>,
    stableNavBottomDp: Dp,
    isLandscape: Boolean,
    isFullscreenExpanded: Boolean,
    fullscreenContentDescription: String,
    hudInteractive: Boolean,
    isResolving: Boolean,
    hasDuration: Boolean,
    timeSlotWidth: Dp,
    showRemainingTime: Boolean,
    isScrubbing: Boolean,
    durationMsState: LongState,
    positionMsState: LongState,
    bufferedMsState: LongState,
    scrubPreviewMsState: LongState,
    onTouchActiveChange: (Boolean) -> Unit,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: (Float, Boolean) -> Unit,
    onToggleTimeMode: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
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
        // 拖动进度条时在胶囊正上方浮现液态玻璃时间预览胶囊（derivedStateOf 门控显隐，0 重组淡入淡出）
        val scrubPreviewTarget = if (isScrubbing && hasDuration) 1f else 0f
        val scrubPreviewTargetState = rememberUpdatedState(scrubPreviewTarget)
        val scrubPreviewProgressState = animateFloatAsState(
            targetValue = scrubPreviewTarget,
            animationSpec = tween(durationMillis = if (isScrubbing) 130 else 150),
            label = "mv_scrub_preview"
        )
        val scrubPreviewMounted by remember {
            derivedStateOf { scrubPreviewTargetState.value > 0.5f || scrubPreviewProgressState.value > 0.005f }
        }
        if (scrubPreviewMounted) {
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
                    backdrop = backdrop,
                    backdropActive = backdropActive,
                ) {
                    Text(
                        text = formatMvPlaybackTime(scrubPreviewMsState.longValue),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        val elapsedText by remember(isScrubbing) {
            derivedStateOf {
                val pos = if (isScrubbing) scrubPreviewMsState.longValue else positionMsState.longValue
                formatMvPlaybackTime(pos)
            }
        }
        val rightTimeText by remember(isScrubbing, showRemainingTime) {
            derivedStateOf {
                val dur = durationMsState.longValue
                val pos = if (isScrubbing) scrubPreviewMsState.longValue else positionMsState.longValue
                if (showRemainingTime) {
                    formatMvPlaybackTime((dur - pos).coerceAtLeast(0L), remaining = true)
                } else {
                    formatMvPlaybackTime(dur)
                }
            }
        }
        val progressProvider = remember(isScrubbing) {
            {
                val pos = if (isScrubbing) scrubPreviewMsState.longValue else positionMsState.longValue
                val safeDur = durationMsState.longValue.coerceAtLeast(1L)
                (pos.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
            }
        }
        val bufferedProvider = remember {
            {
                val safeDur = durationMsState.longValue.coerceAtLeast(1L)
                (bufferedMsState.longValue.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MvBottomScrubberCapsule(
                backdrop = backdrop,
                backdropActive = backdropActive,
                elapsedText = elapsedText,
                rightTimeText = rightTimeText,
                timeSlotWidth = timeSlotWidth,
                progressProvider = progressProvider,
                bufferedProvider = bufferedProvider,
                enabled = hudInteractive && hasDuration && !isResolving,
                onTouchActiveChange = onTouchActiveChange,
                onScrubStart = onScrubStart,
                onScrubMove = onScrubMove,
                onScrubEnd = onScrubEnd,
                onToggleTimeMode = onToggleTimeMode,
                modifier = Modifier.weight(1f)
            )

            MvLiquidCircleButton(
                backdrop = backdrop,
                backdropActive = backdropActive,
                size = 40.dp,
                interactive = hudInteractive,
                onTouchActiveChange = onTouchActiveChange,
                onClick = onToggleFullscreen
            ) {
                Icon(
                    painter = painterResource(
                        id = if (isFullscreenExpanded) R.drawable.ic_mv_fullscreen_exit else R.drawable.ic_mv_fullscreen
                    ),
                    contentDescription = fullscreenContentDescription,
                    tint = Color.White,
                    modifier = Modifier.size(16.5.dp)
                )
            }
        }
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

private val MvCircleShapeProvider: () -> Shape = { CircleShape }

/**
 * 音量胶囊与进度胶囊的外部手势按压态桥接：驱动 Glasmio 原生 [InteractiveHighlight] 弥散高光，
 * 并维护跟手弹簧位移供宽胶囊受限形变使用。
 */
private class MvCapsulePressState(
    private val animationScope: CoroutineScope,
) {
    private var startPosition = Offset.Zero
    private var currentPosition by mutableStateOf(Offset.Zero)
    private val highlight = InteractiveHighlight(
        animationScope = animationScope,
        position = { _, _ -> currentPosition },
    )
    private val dragOffsetAnim = Animatable(Offset.Zero, Offset.VectorConverter)

    val pressProgress: Float get() = highlight.pressProgress
    val offset: Offset get() = dragOffsetAnim.value
    val modifier: Modifier = highlight.highlightModifier(positionProvider = { currentPosition })

    fun onStart(position: Offset) {
        startPosition = position
        currentPosition = position
        highlight.startPress(position)
        animationScope.launch { dragOffsetAnim.snapTo(Offset.Zero) }
    }

    fun onMove(position: Offset) {
        currentPosition = position
        animationScope.launch { dragOffsetAnim.snapTo(position - startPosition) }
    }

    fun onEnd() {
        highlight.endPress()
        animationScope.launch {
            dragOffsetAnim.animateTo(Offset.Zero, spring(0.5f, 300f, Offset.VisibilityThreshold))
        }
    }
}

/**
 * iOS 27 液态玻璃圆形按钮（Glasmio 0.1.6 `GlassSurface(NavigationGlassMaterial.Clear, nativeNavigationFlex = true)`）：
 * - 液态玻璃态直走 Glasmio 原生 Clear 光学材质与弹性按压形变；
 * - 磨砂回退态走 Glasmio `drawBackdrop` + `blur` + 原生 `InteractiveHighlight` 与 `applyGlassDragScale`。
 */
@Composable
private fun MvLiquidCircleButton(
    backdrop: Backdrop,
    backdropActive: Boolean,
    size: Dp,
    enabled: Boolean = true,
    interactive: Boolean = true,
    onTouchActiveChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val glassOn = SettingsLibrary.BarBlurEffect
    val frostedScale = frostedBlurScale
    val canInteract = enabled && interactive
    val contentAlphaState = animateFloatAsState(
        targetValue = if (enabled) 1f else 0.36f,
        animationSpec = tween(150),
        label = "mv_circle_alpha"
    )

    if (glassOn) {
        GlassSurface(
            backdrop = backdrop,
            shape = CircleShape,
            material = NavigationGlassMaterial.Clear,
            nativeNavigationFlex = true,
            sampleBackdrop = backdropActive,
            enabled = canInteract,
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .trackControlTouch(enabled = interactive, onTouchActiveChange = onTouchActiveChange),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = contentAlphaState.value
                    }
            ) {
                content()
            }
        }
    } else {
        val animationScope = rememberCoroutineScope()
        val interactiveHighlight = remember(animationScope) { InteractiveHighlight(animationScope) }
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    applyGlassDragScale(
                        pressProgress = interactiveHighlight.pressProgress,
                        offset = interactiveHighlight.offset,
                        nativeButtonLift = true,
                        allowPressOvershoot = true,
                    )
                }
                .size(size)
                .clip(CircleShape)
                .trackControlTouch(enabled = interactive, onTouchActiveChange = onTouchActiveChange)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = canInteract,
                    onClick = onClick,
                )
                .mvFrostedGlassSurface(
                    backdrop = backdrop,
                    backdropActive = backdropActive,
                    frostedScale = frostedScale,
                    pressProgress = { interactiveHighlight.pressProgress }
                )
                .then(if (canInteract) interactiveHighlight.modifier else Modifier)
                .then(if (canInteract) interactiveHighlight.gestureModifier else Modifier)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = contentAlphaState.value
                    }
            ) {
                content()
            }
        }
    }
}

/**
 * 通用 iOS 27 液态玻璃胶囊容器（用于音量胶囊、进度条胶囊、时间预览气泡、2x 倍速指示、重试胶囊等）：
 * 液态态直走 Glasmio 原生 `navigationGlassBackground(NavigationGlassMaterial.Clear)`，
 * 并将宽胶囊受限 dp 弹性形变通过 `layerBlock` 同步作用于折射层与前景内容。
 */
@Composable
private fun MvLiquidGlassCapsule(
    backdrop: Backdrop,
    backdropActive: Boolean,
    modifier: Modifier = Modifier,
    pressState: MvCapsulePressState? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glassOn = SettingsLibrary.BarBlurEffect
    val frostedScale = frostedBlurScale
    val glassColors = LocalGlassColors.current
    val glassAppearance = LocalGlassAppearance.current
    val innerShadows = rememberNavigationInnerShadows(enabled = glassOn)
    val capsuleLayerBlock: GraphicsLayerScope.() -> Unit = remember(pressState) {
        {
            compositingStrategy = CompositingStrategy.ModulateAlpha
            if (pressState != null) {
                val progress = pressState.pressProgress.coerceIn(0f, 1f)
                val offset = pressState.offset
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
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(
                if (glassOn) {
                    Modifier.navigationGlassBackground(
                        backdrop = backdrop,
                        shape = MvCircleShapeProvider,
                        containerColor = glassColors.container,
                        navigationMaterial = true,
                        innerShadows = innerShadows,
                        isDark = true,
                        appearance = glassAppearance,
                        sampleBackdrop = backdropActive,
                        layerBlock = capsuleLayerBlock,
                        shadowAlpha = 0f,
                        material = NavigationGlassMaterial.Clear,
                    )
                } else {
                    Modifier
                        .graphicsLayer(capsuleLayerBlock)
                        .clip(CircleShape)
                        .mvFrostedGlassSurface(
                            backdrop = backdrop,
                            backdropActive = backdropActive,
                            frostedScale = frostedScale,
                            pressProgress = { pressState?.pressProgress ?: 0f }
                        )
                }
            )
            .then(pressState?.modifier ?: Modifier)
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
    backdropActive: Boolean,
    volumeFraction: Float,
    capsuleWidth: Dp,
    enabled: Boolean,
    onTouchActiveChange: (Boolean) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    val barHeightState = animateDpAsState(
        targetValue = if (dragging) 8.dp else 5.dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 560f),
        label = "mv_volume_bar_h"
    )
    val animatedVolumeState = animateFloatAsState(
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
    val pressState = remember(animationScope) { MvCapsulePressState(animationScope) }
    val latestDragChange by rememberUpdatedState(onDragStateChange)
    val latestVolumeChange by rememberUpdatedState(onVolumeChange)

    MvLiquidGlassCapsule(
        backdrop = backdrop,
        backdropActive = backdropActive,
        pressState = pressState,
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
            Canvas(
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
                            pressState.onStart(Offset(down.position.x + startPadPx, down.position.y))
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
                                    pressState.onMove(
                                        Offset(change.position.x + startPadPx, change.position.y)
                                    )
                                    latestVolumeChange((change.position.x / w).coerceIn(0f, 1f))
                                }
                            } finally {
                                dragging = false
                                latestDragChange(false)
                                pressState.onEnd()
                            }
                        }
                    }
            ) {
                val trackH = barHeightState.value.toPx()
                val top = (size.height - trackH) * 0.5f
                val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.24f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackH),
                    cornerRadius = corner
                )
                val fillW = (size.width * animatedVolumeState.value.coerceIn(0f, 1f))
                if (fillW > 0.5f) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, top),
                        size = Size(fillW, trackH),
                        cornerRadius = corner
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
                            pressState.onStart(Offset(down.position.x + speakerStartX, down.position.y + 6.dp.toPx()))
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
                                    pressState.onMove(
                                        Offset(change.position.x + speakerStartX, change.position.y + 6.dp.toPx())
                                    )
                                }
                            } finally {
                                pressState.onEnd()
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
 * 中间为无圆点纯白进度柱，按下拖动时平滑胀大并泛起跟手高光（Canvas 绘制期读取进度，零布局重排）。
 */
@Composable
private fun MvBottomScrubberCapsule(
    backdrop: Backdrop,
    backdropActive: Boolean,
    elapsedText: String,
    rightTimeText: String,
    timeSlotWidth: Dp,
    progressProvider: () -> Float,
    bufferedProvider: () -> Float,
    enabled: Boolean,
    onTouchActiveChange: (Boolean) -> Unit,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: (Float, Boolean) -> Unit,
    onToggleTimeMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val trackHeightState = animateDpAsState(
        targetValue = if (pressed) 8.5.dp else 5.dp,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 560f),
        label = "mv_scrubber_height"
    )
    val animationScope = rememberCoroutineScope()
    val pressState = remember(animationScope) { MvCapsulePressState(animationScope) }
    val latestProgressProvider by rememberUpdatedState(progressProvider)
    val latestStart by rememberUpdatedState(onScrubStart)
    val latestMove by rememberUpdatedState(onScrubMove)
    val latestEnd by rememberUpdatedState(onScrubEnd)
    val trackLeadingOffset = 14.dp + timeSlotWidth + 10.dp

    MvLiquidGlassCapsule(
        backdrop = backdrop,
        backdropActive = backdropActive,
        pressState = pressState,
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
                        pressState.onStart(down.position)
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
                                pressState.onMove(change.position)
                            }
                        } finally {
                            pressState.onEnd()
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

            Canvas(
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
                            var currentFrac = latestProgressProvider().coerceIn(0f, 1f)
                            var prevX = down.position.x
                            var totalAbsDx = 0f
                            var hasMoved = false
                            pressed = true
                            pressState.onStart(Offset(down.position.x + leadPx, down.position.y))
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
                                    pressState.onMove(
                                        Offset(change.position.x + leadPx, change.position.y)
                                    )
                                    val dx = change.position.x - prevX
                                    prevX = change.position.x
                                    if (dx != 0f) {
                                        totalAbsDx += abs(dx)
                                        if (totalAbsDx >= 1.5f) {
                                            hasMoved = true
                                        }
                                        if (hasMoved) {
                                            currentFrac = MvPlayerMath.applyRelativeScrubDelta(currentFrac, dx, w)
                                            latestMove(currentFrac)
                                        }
                                    }
                                }
                            } finally {
                                pressed = false
                                pressState.onEnd()
                                latestEnd(currentFrac, hasMoved)
                            }
                        }
                    }
            ) {
                val trackH = trackHeightState.value.toPx()
                val top = (size.height - trackH) * 0.5f
                val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackH),
                    cornerRadius = corner
                )
                val bufW = size.width * bufferedProvider().coerceIn(0f, 1f)
                if (bufW > 0.5f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.34f),
                        topLeft = Offset(0f, top),
                        size = Size(bufW, trackH),
                        cornerRadius = corner
                    )
                }
                val progW = size.width * progressProvider().coerceIn(0f, 1f)
                if (progW > 0.5f) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, top),
                        size = Size(progW, trackH),
                        cornerRadius = corner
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
 * MV 剧场关闭液态玻璃开关时的磨砂回退表面（Glasmio `drawBackdrop` + `blur`）。
 */
private fun Modifier.mvFrostedGlassSurface(
    backdrop: Backdrop,
    backdropActive: Boolean,
    frostedScale: Float,
    pressProgress: () -> Float
): Modifier = this
    .drawBackdrop(
        backdrop = backdrop,
        shape = MvCircleShapeProvider,
        effects = {
            if (backdropActive) {
                val radiusPx = TitleBarFrostedBlurDp.toPx() * frostedScale
                if (radiusPx > 0.01f) blur(radiusPx)
            }
        },
        highlight = { null },
        shadow = { null },
        onDrawSurface = {
            drawRect(Color(0xFF1E1E24).copy(alpha = 0.64f))
            val p = pressProgress()
            if (p > 0.005f) {
                drawRect(Color.White.copy(alpha = 0.08f * p))
            }
        },
    )
    .border(TitleBarFrostedBorderWidth, Color.White.copy(alpha = 0.18f), CircleShape)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
