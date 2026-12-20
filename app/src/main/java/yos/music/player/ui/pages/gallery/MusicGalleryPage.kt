package yos.music.player.ui.pages.gallery

import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.applyGlassDragScale
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import com.kyant.shapes.Capsule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.utils.player.FadeExo.fadePause
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.code.utils.player.FadeExo.fadePlay
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.data.objects.PersonalFmObject
import yos.music.player.data.repositories.KugouNewSong
import yos.music.player.data.repositories.FavoriteRepository
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.theme.YosRoundedCornerShape
import yos.music.player.ui.navigation.LocalHouseActive
import yos.music.player.ui.navigation.LocalHouseScrimTransition
import yos.music.player.ui.navigation.cirro.LocalCirroPageFrozen
import yos.music.player.ui.widgets.basic.LocalBottomOverlayHeight
import yos.music.player.ui.widgets.basic.LocalOccludedByFullscreenPlayer
import yos.music.player.ui.widgets.basic.LocalSonifyTopTabBarActive
import yos.music.player.ui.widgets.basic.LocalSonifySidebarMorphing
import yos.music.player.ui.widgets.basic.rememberRegisteredActiveContentBackdrop
import yos.music.player.ui.widgets.basic.rawNavigationBarsBottomDp
import yos.music.player.ui.widgets.basic.rawStatusBarsTopDp
import yos.music.player.ui.widgets.effects.YosFloatingLight
import yos.music.player.ui.widgets.effects.overlayEffect
import yos.music.player.ui.widgets.effects.pearmesh.isPearMeshSupported
import yos.music.player.ui.widgets.effects.warmUpMeshArtwork
import yos.music.player.ui.widgets.liquid.claimDragGestures
import yos.music.player.ui.widgets.mochi.rememberMochiSheetState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 音乐画廊（底栏根页，亦可由资料库作为子页打开）。
 *
 * **运动模型**：界面上**恒定只有 4 个实体卡片容器**，整个流程里没有任何卡片被
 * 创建或销毁、也没有卡片从屏幕外进入或飞出。4 个固定物理槽位构成顺时针闭环
 * `Slot0(右上主焦点) → Slot1(右侧) → Slot2(正下方) → Slot3(左中) → Slot0`，
 * 向右滑动时四张卡沿环顺畅位移。
 *
 * **换图时机（延后一拍）**：卡片刚离开主焦点（Slot0→Slot1）时封面**纹丝不动**，
 * 作为"上一首被切走的视觉记忆"；直到它从 Slot1 滑向 Slot2（右侧→正下方）那一段，
 * 才在槽位内部用双层 `AsyncImage` 做交叉渐变，悄悄换成队列里的新歌。
 * 这一点由 [GallerySlotGeometry.crossfadeAlpha] 保证：它只在该段从 0 涨到 1。
 *
 * 手势：**手指向右滑 = 下一首**（scrollIndex 增大）；向左滑回退。
 * 松手用低刚度柔顺弹簧吸附归位。
 *
 * **滚动无上界**：画廊是电台式的循环轨道，内容用环形取模映射到队列，
 * 因此永远不会"滑到某一首就滑不动"；队列补货由 ensureAhead 在后台持续进行。
 *
 * 背景 = 播放页同款 [YosFloatingLight] 双实例（偶数锚点恒在下层 alpha=1，
 * 奇数锚点在上层按 frac 交叉淡化，弹簧微震荡不会触发底层 Uri 重载）。
 *
 * 性能红线：scrollIndex 只在 graphicsLayer / draw lambda 里读取；
 * 容器数量恒为 4，拖拽期间零新增节点。
 *
 * **按钮玻璃的采样边界（新增，务必遵守）**：按钮的液态玻璃要能透出背后的封面糊图，
 * 必须有一个页内 `LayerBackdrop` 作为采样源。录制范围**只**包含「背景 + 顶部 scrim +
 * 4 张封面卡」这一层（[galleryBackdropTarget]），按钮与文字区是它的**兄弟节点**。
 *  - 按钮**不能**进录制 Box：`drawBackdrop` 消费者采样到含自身的层 =
 *    RenderNode 自引用递归，RenderThread 原生栈溢出秒崩（ArtistDetail / SongCommentsPanel
 *    反复记录的同一条红线）。
 *  - 文字区**不进**录制 Box：歌名/歌手名的 `overlayEffect()` 是 `BlendMode.Plus`，
 *    它的颜色正确性依赖「Plus 的底是整页画布」（见歌手名处的长注释）；把它卷进任何
 *    新图层都可能让加色的底变成离屏缓冲的透明黑，静止与拖动中出现色差。
 *  - 也**不能**退回去采样 MainActivity 的 `navBackdrop`：本页整页就在
 *    `NavPageVisual` 的 `layerBackdrop(navBackdrop)` 子树内，同样自引用。
 */

/**
 * 松手归位弹簧：低刚度、高阻尼的**柔顺慢弹簧**。
 *
 * 旧值（stiffness 260~350）刚度太高，松手后卡片像磁铁一样"啪"地吸死，生硬急促。
 * stiffness 95 让归位舒展、慢速、有空气阻尼感；dampingRatio 0.96 接近临界阻尼，
 * 柔和收尾不来回晃。visibilityThreshold 压到 0.0005 是因为吸附行程可能不足一个
 * 整槽（0.22 阈值触发），粗阈值会让动画在还差几像素时提前判定结束。
 */
private val GallerySettleSpec = spring<Float>(
    dampingRatio = 0.96f,
    stiffness = 95f,
    visibilityThreshold = 0.0005f
)

/** 底部「上一首 / 下一首」按钮步进专用弹簧：响应跟手、连点顺滑且不过冲。 */
private val GalleryButtonStepSpec = spring<Float>(
    dampingRatio = 0.92f,
    stiffness = 180f,
    visibilityThreshold = 0.0005f
)

/**
 * 手势满行程距离占舞台宽度比例。
 *
 * 0.25 * 1280px = 320px ≈ 98dp 就是 100% 进度，轻轻一拨即可走完一次轮转。
 */
private const val TRIGGER_FRACTION = 0.25f

/** 松手翻页的位移阈值（占一个整槽的比例）：拖过 22% 就翻页。 */
private const val COMMIT_FRACTION = 0.22f

/** 松手翻页的速度阈值（索引单位/秒）。≈ 300dp/s ÷ (0.25 × 屏宽)。 */
private const val SETTLE_VELOCITY = 0.75f

/**
 * 传入 animateTo 的初速度限幅（索引单位/秒）。
 *
 * 不限幅时，用力甩一下会把手势速度原样灌进弹簧，归位瞬间过猛、冲过目标再回弹，
 * 正是"生硬"的来源之一。限到 ±2.2 后，无论轻拨还是快甩，卡片都以从容的节奏
 * 沿圆环滑入目标槽位。
 */
private const val MAX_SETTLE_VELOCITY = 2.2f

/** 封面卡片圆角：接近直角的微圆角实体唱片封面（不要大圆角 App 图标观感）。 */
private val GalleryCardCornerRadius = 4.dp

/** 文字区高度：容纳最多 2 行 30sp/36sp 标题 + 6dp + 16sp 歌手名（随系统字号等比放大）。 */
private val GalleryTitleBlockHeight = 104.dp

private val GalleryPillWidth = 108.dp
private val GalleryPillHeight = 46.dp

// =====================================================================================
// 按钮的液态玻璃材质与拖动防穿透（Glasmio 0.1.6 原生 GlassSurface(NavigationGlassMaterial.Clear)）
// =====================================================================================

/**
 * 按钮外层拖动防穿透：消费越过 touchSlop 后的拖动，防止从按钮起手拖拽误触画廊根节点的圆弧翻页手势；
 * 挂在外层热区 Box 上（Main 阶段晚于内层 GlassSurface 执行），因此不干扰内层按压高光、弹性拉伸与点击。
 */
private fun Modifier.galleryButtonClaimDrag(enabled: Boolean): Modifier =
    if (!enabled) this else pointerInput(Unit) {
        claimDragGestures(
            onStart = {},
            onEnd = {},
            onCancel = {},
            onDrag = {},
        )
    }

/** 以 [song] 为起点、当前 FM 队列为上下文开始播放。 */
private fun playGallerySong(scope: CoroutineScope, song: KugouNewSong) {
    val item = KugouRepository.toQueueMediaItem(song)
    scope.launch(Dispatchers.IO) {
        val queue = PersonalFmObject.songs.value.map { KugouRepository.toQueueMediaItem(it) }
        MediaController.prepare(item, queue, fmQueue = true)
    }
}


@Composable
fun MusicGalleryPage(navController: NavController, isTabRoot: Boolean = false) {
    val active = LocalHouseActive.current
    val fade = LocalHouseScrimTransition.current
    // NavHost 保留栈。仅在可见或淡出期间挂载画廊，切走后释放图片、背景和手势协程。
    val position = rememberSaveable { mutableFloatStateOf(0f) }
    if (!active.value && fade?.transitioning?.value != true) return

    val frozen = LocalCirroPageFrozen.current
    val covered = LocalOccludedByFullscreenPlayer.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val foreground by remember(active, frozen, covered, lifecycle) {
        derivedStateOf {
            active.value && lifecycle.value.isAtLeast(Lifecycle.State.STARTED) && !frozen() && !covered()
        }
    }
    LaunchedEffect(foreground) { if (foreground) PersonalFmObject.ensureLoaded() }
    // 淡出期间保持本页最后一次的底栏高度，避免迷你条重新出现时封面跳动。
    val inset = maxOf(LocalBottomOverlayHeight.current, rawNavigationBarsBottomDp())
    val lastInset = remember { mutableStateOf(inset) }
    if (foreground) SideEffect { lastInset.value = inset }
    val controlsBottom = (if (foreground) inset else lastInset.value) + 14.dp
    val headerTop = rawStatusBarsTopDp() + if (LocalSonifyTopTabBarActive.current) 58.dp else 0.dp

    val songs = PersonalFmObject.songs.value
    val loading = PersonalFmObject.loading.value
    val loadError = PersonalFmObject.loadError.value
    val songCount = songs.size

    // 连续浮点索引：0.0 → 1.0 → 2.0 …（向右滑增=下一首，向左滑减=上一首）
    //
    // **刻意不设上界**：画廊是电台式循环轨道，内容用环形取模映射到队列，
    // 因此可以无限往前滑。曾经把它 coerceIn(0, songs.size-1) 会有两个后果：
    //   · 队列只有 10 首时"滑到第十首就滑不动"；
    //   · 补货/重载导致 songs 暂时变短时，索引被夹到 0 → "松手后突然跳回第一张"。
    // 只有下界 0（第一首之前不让继续往回拖）是有意义的。
    var scrollIndex by position
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    // 进行中的落位目标（供上一首/下一首连点累进与上一首按钮即时启闭判定）
    var settleTarget by remember { mutableStateOf<Int?>(null) }
    // 落位动画的当前速度（供按钮连点时衔接速度，避免每次归零顿挫）
    var settleVelocity by remember { mutableFloatStateOf(0f) }
    // 按钮步进后的短防抖切歌任务（手势接管或点按播放/暂停时取消）
    var buttonFollowJob by remember { mutableStateOf<Job?>(null) }
    val tracker = remember { VelocityTracker() }
    val currentStage = remember { mutableStateOf(GalleryStage(1f, 0f, 0f)) }
    val context = LocalContext.current
    val meshSupported = remember(context) { isPearMeshSupported(context) }
    // 系统「移除动画」开关：关闭后落位直接跳转，不跑弹簧
    val isAnimationsEnabled = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    }
    val effectiveBgMode = resolveGalleryBackgroundMode(
        followPlayback = SettingsLibrary.GalleryFollowPlaybackBackground,
        customGalleryMode = SettingsLibrary.GalleryBackgroundMode,
        playbackEffectEnabled = SettingsLibrary.NowplayingBackgroundEffect,
        playbackMode = SettingsLibrary.NowplayingBackgroundMode,
        meshSupported = meshSupported,
    )
    val useMeshBg = effectiveBgMode == SettingsLibrary.GALLERY_BG_MESH
    val configuration = LocalConfiguration.current
    val sheetSpec = resolveGallerySettingsSheetSpec(
        contentHeightEstimateDp = GallerySettingsEstimatedHeightDp,
        windowHeightDp = configuration.screenHeightDp.toFloat(),
    )
    val settingsSheetState = key(sheetSpec) {
        rememberMochiSheetState(
            detents = sheetSpec.detents,
            initial = sheetSpec.initial,
            mediumFraction = sheetSpec.mediumFraction,
        )
    }
    // 本次手势净位移方向（>0 = 向前/下一首），供松手判据区分 floor/ceil 侧
    var gestureNetX by remember { mutableFloatStateOf(0f) }
    // 是否有手势正在拖拽（松手落位与看门狗都依赖它）
    var dragging by remember { mutableStateOf(false) }
    // 滑动翻页自动切歌的扳机：只在手势落位到另一张卡时置位。页面刚打开、
    // 看门狗兜底归位、手势被抢占都不置位——进画廊只是浏览，不能劫持后台正在播的歌。
    var pendingFollow by remember { mutableStateOf(false) }
    // 手势按下时的整数聚焦位：落位回到同一张卡时不切歌
    var dragStartIndex by remember { mutableStateOf(0) }
    // 进页锚定只做一次：补货会让列表增长（songCount 变化），不能反复重锚。
    var entryAnchored by remember { mutableStateOf(false) }

    // 在 200ms 淡出期间也不能让未落位的旧手势或延迟按钮回调切掉新页面的歌。
    LaunchedEffect(foreground) {
        if (!foreground) {
            buttonFollowJob?.cancel()
            pendingFollow = false
        }
    }

    fun settle(
        target: Float,
        initialVelocity: Float,
        spec: AnimationSpec<Float> = GallerySettleSpec
    ) {
        settleJob?.cancel()
        // 系统关闭动画时直接落位，不跑弹簧
        if (!isAnimationsEnabled) {
            settleJob = null
            settleTarget = null
            settleVelocity = 0f
            scrollIndex = target
            return
        }
        settleTarget = target.roundToInt().coerceAtLeast(0)
        // 速度限幅：见 MAX_SETTLE_VELOCITY 注释（防大力滑动时归位过猛）。
        val clampedVelocity = initialVelocity.coerceIn(-MAX_SETTLE_VELOCITY, MAX_SETTLE_VELOCITY)
        settleJob = scope.launch {
            try {
                // block 为无参接收者形式（Compose 1.10）：Animatable.() -> Unit，经 this.value 写回
                Animatable(scrollIndex).animateTo(target, spec, clampedVelocity) {
                    scrollIndex = value
                    settleVelocity = velocity
                }
            } finally {
                // 必须清空：看门狗用 settleJob != null 判断"动画在跑"，
                // 残留非 null 会让它永远认为还在落位，从此再不介入。
                if (settleJob === coroutineContext[Job]) {
                    settleJob = null
                    settleTarget = null
                    settleVelocity = 0f
                }
            }
        }
    }

    fun playSongAt(index: Int) {
        if (!foreground) return
        val currentSongs = PersonalFmObject.songs.value
        if (currentSongs.isEmpty()) return
        val song = currentSongs.getOrNull(GallerySlotGeometry.wrapSong(index, currentSongs.size))
            ?: return
        // 已在播（含暂停态）就是这首歌：不打断、不从头重播
        if (MediaController.musicPlaying.value?.mediaId ==
            KugouRepository.toQueueMediaItem(song).mediaId
        ) {
            return
        }
        playGallerySong(scope, song)
    }

    fun stepSong(delta: Int) {
        if (songCount == 0) return
        val currentTarget = (settleTarget ?: scrollIndex.roundToInt()).coerceAtLeast(0)
        val next = GallerySlotGeometry.stepTarget(scrollIndex, settleTarget, delta)
        if (next == currentTarget) return
        Vibrator.click(context)
        dragging = false
        pendingFollow = false
        PersonalFmObject.ensureQueueAhead(next)
        val carryVelocity = if (settleJob != null) settleVelocity else 0f
        settle(next.toFloat(), carryVelocity, GalleryButtonStepSpec)
        buttonFollowJob?.cancel()
        buttonFollowJob = scope.launch {
            delay(150L)
            playSongAt(next)
        }
    }

    fun onCardClick(containerIndex: Int) {
        if (songCount == 0) return
        val currentTarget = (settleTarget ?: scrollIndex.roundToInt()).coerceAtLeast(0)
        val target = GallerySlotGeometry.cardClickTarget(
            containerIndex = containerIndex,
            scrollIndex = scrollIndex,
            activeTarget = settleTarget,
            size = songCount
        )
        val targetSong = songs.getOrNull(GallerySlotGeometry.wrapSong(target, songCount)) ?: return
        val targetMediaId = KugouRepository.toQueueMediaItem(targetSong).mediaId
        val playingMediaId = MediaController.musicPlaying.value?.mediaId
        val playingNow = MediaViewModelObject.isPlaying.value
        if (target == currentTarget) {
            if (playingMediaId == targetMediaId) {
                if (!playingNow) {
                    Vibrator.click(context)
                    MediaController.mediaControl?.fadePlay()
                }
            } else {
                Vibrator.click(context)
                playSongAt(target)
            }
            return
        }
        stepSong(target - currentTarget)
        if (playingMediaId == targetMediaId && !playingNow) {
            MediaController.mediaControl?.fadePlay()
        }
    }

    /**
     * 兜底归位 + 滑动翻页自动切歌（合并为单一观察者，且在拖拽/落位期间短路返回 null，
     * 避免 60~120 FPS 动画期间每帧分配 Triple 并唤醒协程空转）。
     *
     * 只要「没有手势在拖、也没有落位动画在跑」：
     * 1. 若索引停在半途（pointerInput 被取消导致悬空），吸回最近的整数位；
     * 2. 若已稳定在整数位且 pendingFollow 置位，则触发自动切歌。
     */
    LaunchedEffect(Unit) {
        snapshotFlow {
            if (!entryAnchored || dragging || settleJob != null) null else scrollIndex
        }.collect { value ->
            val current = value ?: return@collect
            val nearest = current.roundToInt().coerceAtLeast(0)
            if (abs(current - nearest) > 0.001f) {
                settle(nearest.toFloat(), 0f)
            } else if (pendingFollow) {
                pendingFollow = false
                if (PersonalFmObject.songs.value.isNotEmpty()) {
                    playSongAt(nearest)
                }
            }
        }
    }

    // ---------- 进页锚定：聚焦当前正在播的歌 ----------
    // 切回时优先跟随当前 FM 曲目，否则恢复浏览位置。只查 hash，避免为整条队列创建媒体对象。
    LaunchedEffect(songCount) {
        if (entryAnchored || songCount == 0) return@LaunchedEffect
        val saved = scrollIndex.roundToInt().coerceAtLeast(0)
        val hash = MediaController.musicPlaying.value?.mediaId?.takeIf { it.startsWith("kugou-online-") }
            ?.removePrefix("kugou-online-")
        val playing = if (hash == null) -1 else songs.indexOfFirst { it.hash.equals(hash, ignoreCase = true) }
        scrollIndex = if (playing >= 0 && saved % songCount != playing) playing.toFloat() else saved.toFloat()
        entryAnchored = true
    }

    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // 手势：**不限制方向**地独占拖动（claimDragGestures）。
            //
            // 为什么不能用 claimHorizontalDragGestures：它只在"横向分量占优"时认领，
            // 而「转着圈滑」恰恰要求沿圆弧拖动——绕枢轴划弧时纵向分量天然很大
            // （例如 dx=100 / dy=300），会被判成"纵向滚动"直接放弃，卡片纹丝不动。
            // 画廊页是独立全屏页、没有外层滚动容器，不存在"纵向要留给父级"的问题，
            // 因此这里安全地认领任意方向的拖动。
            //
            // key 必须是 Unit，**不能**是任何会变的值：pointerInput 的 key 一变，
            // 手势节点会整个重建、正在跑的协程被取消——而被取消时既不走 onEnd
            // 也不走 onCancel，于是 scrollIndex 永久停在中间态（实机"松手不归位"）。
            .pointerInput(Unit) {
                var accumX = 0f
                // 手指当前位置（相对舞台中心，像素）——「转着圈滑」要靠它算切线方向。
                var fingerX = 0f
                var fingerY = 0f
                var didDrag = false
                claimDragGestures(
                    onStart = { down ->
                        // 仅记起点，不打断按钮点击或进行中的落位动画：
                        // 非拖动点按（例如点击底部上一首/下一首）在抬手时会由子 clickable 先触发 stepSong()，
                        // 若此处提前取消或抬手再走 onEnd() 归零，会把轮盘动画和切歌时机全打乱。
                        didDrag = false
                        tracker.resetTracking()
                        accumX = 0f
                        gestureNetX = 0f
                        dragStartIndex = scrollIndex.roundToInt().coerceAtLeast(0)
                        // 手指坐标换算到「环心」坐标系，与槽位偏移共用同一标尺
                        val stage = currentStage.value
                        fingerX = down.position.x - stage.centerX
                        fingerY = down.position.y - stage.centerY
                    },
                    onEnd = {
                        if (!didDrag) return@claimDragGestures
                        dragging = false
                        val stage = currentStage.value
                        val triggerPx = (stage.unit * TRIGGER_FRACTION).coerceAtLeast(1f)
                        val velocity = runCatching { tracker.calculateVelocity() }.getOrNull()?.x ?: 0f
                        // 手势方向：向右滑(dx>0) = 下一首 = scrollIndex 增大，故速度直接同号。
                        val vIndex = velocity / triggerPx
                        val s = scrollIndex
                        val target = when {
                            // 只在下界（第一首之前）弹回；上界不设限，永不"滑不动"
                            s <= 0f -> 0f
                            else -> {
                                // 吸附目标基于 floor/ceil 与本次位移方向，不写 round±1
                                val base = floor(s)
                                val frac = s - base
                                if (gestureNetX > 0f) {
                                    // 向前（下一首）：越过 22% 行程或速度过阈 → ceil
                                    if (frac >= COMMIT_FRACTION || vIndex > SETTLE_VELOCITY) base + 1f else base
                                } else {
                                    // 向后（上一首）：退回 22% 以内或速度过阈 → floor
                                    if (frac <= 1f - COMMIT_FRACTION || vIndex < -SETTLE_VELOCITY) base else base + 1f
                                }
                            }
                        }
                        // 落在另一张卡上才置切歌扳机；弹回原卡不动播放
                        pendingFollow = GallerySlotGeometry.isPlaybackFollowRequired(
                            dragStartIndex,
                            target.roundToInt().coerceAtLeast(0)
                        )
                        // 真正翻页给一次触感，与按钮步进一致
                        if (pendingFollow) Vibrator.click(context)
                        settle(target, vIndex)
                    },
                    onCancel = {
                        if (!didDrag) return@claimDragGestures
                        dragging = false
                        // 手势被抢占：就近吸附，不视为翻页意图
                        pendingFollow = false
                        settle(scrollIndex.roundToInt().coerceAtLeast(0).toFloat(), 0f)
                    },
                    onDrag = { delta ->
                        if (!didDrag) {
                            // 真正越过 touchSlop 开始拖动时才打断旧落位/按钮防抖并置 dragging
                            didDrag = true
                            settleJob?.cancel()
                            settleJob = null
                            settleTarget = null
                            settleVelocity = 0f
                            buttonFollowJob?.cancel()
                            buttonFollowJob = null
                            dragging = true
                        }
                        val stage = currentStage.value
                        if (stage.unit <= 0f) return@claimDragGestures
                        val triggerPx = stage.unit * TRIGGER_FRACTION
                        // 手指位置随位移推进（切线方向依赖当前位置）
                        fingerX += delta.x
                        fingerY += delta.y
                        accumX += delta.x
                        // 手势方向（决定松手吸附方向）：沿用"净横向位移"的语义，
                        // 转圈手势的纵向分量不该翻转翻页方向。
                        gestureNetX += delta.x
                        tracker.addPosition(SystemClock.uptimeMillis(), Offset(accumX, 0f))
                        // 「转着圈滑」：手指位移投影到圆弧切线方向换算成环位移；
                        // 靠近枢轴时平滑退回横向。见 GallerySlotGeometry.dragToRingDelta。
                        val ringDelta = GallerySlotGeometry.dragToRingDelta(
                            dx = delta.x,
                            dy = delta.y,
                            fingerX = fingerX,
                            fingerY = fingerY,
                            stageWidthPx = stage.unit,
                            triggerPx = triggerPx
                        )
                        // 越界橡皮筋只作用在下界（第一首之前）。
                        scrollIndex = GallerySlotGeometry.rubberBand(
                            scrollIndex + ringDelta,
                            0f,
                            Float.MAX_VALUE
                        )
                    }
                )
            }
    ) {
        val stageWidthPx = with(density) { maxWidth.toPx() }
        val stageHeightPx = with(density) { maxHeight.toPx() }
        // 小横屏仍需分栏，否则扣除导航和上下控件后几乎没有封面空间。
        val isLandscape = maxWidth >= 480.dp && GallerySlotGeometry.isWideLayout(stageWidthPx, stageHeightPx)
        val controlsWidth = GalleryPillWidth + GalleryMinTouchTarget * 2 + 16.dp * 2 + 24.dp + 8.dp
        val titleTop = headerTop + maxOf(68.dp, 48.dp * density.fontScale + 8.dp)
        val titleRoom = maxHeight - controlsBottom - titleTop
        val compactTitle = titleRoom < 210.dp * density.fontScale ||
            (!isLandscape && titleRoom < 300.dp + 132.dp * density.fontScale)
        val titleHeight = (if (compactTitle) 68.dp else 132.dp) * density.fontScale
        val headerOnly = if (isLandscape) titleRoom < 56.dp + titleHeight else titleRoom < 160.dp + titleHeight
        val ringTop = if (isLandscape || headerOnly) titleTop else titleTop + titleHeight + 8.dp
        val ringBottom = if (isLandscape) controlsBottom else controlsBottom + 64.dp
        val stage = remember(stageWidthPx, stageHeightPx, density, isLandscape, ringTop, ringBottom) {
            with(density) {
                GallerySlotGeometry.stageGeom(
                    widthPx = stageWidthPx,
                    heightPx = stageHeightPx,
                    wide = isLandscape,
                    topPx = ringTop.toPx(),
                    bottomPx = ringBottom.toPx(),
                    controlsWidthPx = controlsWidth.toPx(),
                )
            }
        }
        SideEffect { currentStage.value = stage }
        val centerShiftX = stage.centerX - stageWidthPx / 2f
        val centerShiftY = stage.centerY - stageHeightPx / 2f
        // 卡片基准尺寸：scale=1.0 时边长 = unit * 0.52
        val baseSize: Dp = with(density) {
            (stage.unit * GallerySlotGeometry.BASE_SIZE_FRACTION).toDp()
        }
        val sharedShadowImage = if (songCount > 0 && !LocalSonifySidebarMorphing.current()) {
            rememberGalleryCardShadow(baseSize + GalleryShadowPad * 2)
        } else null

        // 当前四舍五入聚焦位（背景暖热与锚点使用；由 derivedStateOf 门控，仅跨半程整数切换时变化）
        val focusedIdx by remember { derivedStateOf { scrollIndex.roundToInt().coerceAtLeast(0) } }

        // ---------- 背景层：静态 / 慢速漂移（奇偶双槽）/ 流体网格（单实例） ----------
        // 锚点取半程中点：evenIdx = floor((s+1)/2)*2、oddIdx = floor(s/2)*2+1，
        // 弹簧在整数位 ±2~3% 超弹震荡不会跨过锚点切换 → Uri 稳定不重载。
        val evenIdx by remember { derivedStateOf { (floor((scrollIndex + 1f) / 2f) * 2f).toInt() } }
        val oddIdx by remember { derivedStateOf { (floor(scrollIndex / 2f) * 2f + 1f).toInt() } }
        val isPlayingGlobally = MediaViewModelObject.isPlaying
        // 打开设置面板期间允许动态背景流动，方便用户暂停时也能实时预览三种模式差异；关闭后严格跟随播放态。
        val animateBg = foreground && (isPlayingGlobally.value || settingsSheetState.isVisible)

        LaunchedEffect(foreground, focusedIdx, songCount, useMeshBg) {
            if (!foreground || !useMeshBg || songCount <= 0) return@LaunchedEffect
            val nextUri = songs.getOrNull(GallerySlotGeometry.wrapSong(focusedIdx + 1, songCount))
                ?.artworkUrl?.let(Uri::parse) ?: return@LaunchedEffect
            warmUpMeshArtwork(context, nextUri)
        }

        LaunchedEffect(foreground, settingsSheetState.isVisible, focusedIdx, songCount) {
            if (!foreground || !settingsSheetState.isVisible || !meshSupported || songCount <= 0) return@LaunchedEffect
            val focusedUri = songs.getOrNull(GallerySlotGeometry.wrapSong(focusedIdx, songCount))
                ?.artworkUrl?.let(Uri::parse) ?: return@LaunchedEffect
            warmUpMeshArtwork(context, focusedUri)
        }

        // ---------- 按钮玻璃的采样源（页内 Glasmio LayerBackdrop） ----------
        // 录制范围 = 背景 + 顶部 scrim + 4 张封面卡；开关关闭时 captureEnabled=false 零录制开销。
        // reuseContent=true 录制一次并直接复用到屏幕，避免每帧把网格背景和 4 张封面画两遍。
        val glassOn = SettingsLibrary.BarBlurEffect
        val pageBackdrop = rememberLayerBackdrop()
        // 底栏只采样背景和封面，复用按钮已有的图层，避免再次录制整页控件。
        if (glassOn) rememberRegisteredActiveContentBackdrop(pageBackdrop)
        val accentColor = MaterialTheme.colorScheme.primary
        val galleryGlassColors = remember(accentColor) {
            defaultGlassColors(isDark = true, accent = accentColor)
        }

        Box(
            Modifier
                .fillMaxSize()
                .conditionalLayerBackdrop(
                    backdrop = pageBackdrop,
                    captureEnabled = glassOn,
                    reuseContent = true,
                )
                .trackBackdropPosition(pageBackdrop)
        ) {
            if (songCount == 0) {
                Box(Modifier.fillMaxSize().background(Color(0xFF202024)))
            } else if (useMeshBg) {
                YosFloatingLight(
                    modifier = Modifier.fillMaxSize(),
                    album = {
                        songs.getOrNull(GallerySlotGeometry.wrapSong(focusedIdx, songCount))
                            ?.artworkUrl?.let(Uri::parse)
                    },
                    isPlaying = { animateBg },
                    nowPage = { "NowPlaying" },
                    showMiniPlayer = false,
                    enableMesh = true,
                    overrideBackgroundMode = SettingsLibrary.GALLERY_BG_MESH,
                )
            } else {
                YosFloatingLight(
                    modifier = Modifier.fillMaxSize(),
                    album = {
                        songs.getOrNull(GallerySlotGeometry.wrapSong(evenIdx, songCount))
                            ?.artworkUrl?.let(Uri::parse)
                    },
                    isPlaying = {
                        effectiveBgMode != SettingsLibrary.GALLERY_BG_STATIC &&
                            animateBg && evenIdx == focusedIdx
                    },
                    nowPage = { "NowPlaying" },
                    showMiniPlayer = false,
                    enableMesh = false,
                    overrideBackgroundMode = effectiveBgMode,
                )
                // 上层（奇数锚点）：base 偶 → alpha=frac；base 奇 → alpha=1-frac。
                // 不与下层同时改 alpha，避免上层 alpha=1 时完全挡住下层渐变。
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = scrollIndex
                            val base = floor(s).toInt()
                            val frac = s - floor(s)
                            alpha = if (base % 2 == 0) frac else 1f - frac
                        }
                ) {
                    YosFloatingLight(
                        modifier = Modifier.fillMaxSize(),
                        album = {
                            songs.getOrNull(GallerySlotGeometry.wrapSong(oddIdx, songCount))
                                ?.artworkUrl?.let(Uri::parse)
                        },
                        isPlaying = {
                            effectiveBgMode != SettingsLibrary.GALLERY_BG_STATIC &&
                                animateBg && oddIdx == focusedIdx
                        },
                        nowPage = { "NowPlaying" },
                        showMiniPlayer = false,
                        enableMesh = false,
                        overrideBackgroundMode = effectiveBgMode,
                    )
                }
            }

            // 顶部 scrim，保证标题区与歌手名在浅色封面上可读（背景层已自带烘焙压暗）
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(GalleryTopScrimBrush)
            )

            // ---------- 封面卡片层：恒定 4 个容器，无增删 ----------
            if (songCount > 0) {
                for (containerIndex in 0 until GallerySlotGeometry.SLOT_COUNT) {
                    key(containerIndex) {
                        GalleryCardContainer(
                            containerIndex = containerIndex,
                            songs = songs,
                            stageUnit = stage.unit,
                            centerShiftX = centerShiftX,
                            centerShiftY = centerShiftY,
                            baseSize = baseSize,
                            shadowImage = sharedShadowImage,
                            scroll = { scrollIndex },
                            onClick = { onCardClick(containerIndex) },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }

        // ---------- 顶栏与底部控件位于录制层之外，安全下发深色玻璃配色与 GlasmioBackdropProvider ----------
        GlasmioBackdropProvider(pageBackdrop) {
            CompositionLocalProvider(LocalGlassColors provides galleryGlassColors) {
                GalleryTopBar(
                    showSongInHeader = headerOnly,
                    songs = songs,
                    songCount = songCount,
                    scroll = { scrollIndex },
                    pageBackdrop = pageBackdrop,
                    glassOn = glassOn,
                    onBack = if (isTabRoot) null else ({ navController.popBackStackSafely() }),
                    onOpenSettings = {
                        Vibrator.click(context)
                        settingsSheetState.show()
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(start = if (isTabRoot) 24.dp else 16.dp, end = 24.dp, top = headerTop + 5.dp)
                )

                // ---------- 文字区：当前歌 ↔ 下一首 的交叉淡化（Draw 阶段淡出，零每帧重组） ----------
                if (songCount > 0 && !headerOnly) {
                    GalleryTitleCrossfade(
                        compact = compactTitle,
                        songs = songs,
                        songCount = songCount,
                        scroll = { scrollIndex },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            // 横屏时文字只占左栏，避免压到右侧的卡片环
                            .fillMaxWidth(if (isLandscape) 0.40f else 1f)
                            .padding(start = 24.dp, end = 24.dp, top = titleTop)
                    )
                }

                if (songCount > 0) {
                    // 上一首 + 播放药丸 + 下一首
                    GalleryBottomControls(
                        songs = songs,
                        songCount = songCount,
                        scroll = { scrollIndex },
                        settleTarget = { settleTarget },
                        pageBackdrop = pageBackdrop,
                        glassOn = glassOn,
                        onStepSong = ::stepSong,
                        onCancelButtonFollow = {
                            buttonFollowJob?.cancel()
                            buttonFollowJob = null
                        },
                        modifier = Modifier
                            // 横屏时控件贴左栏底部，避开右侧卡片环
                            .align(if (isLandscape) Alignment.BottomStart else Alignment.BottomCenter)
                            .padding(start = if (isLandscape) 24.dp else 0.dp, bottom = controlsBottom)
                    )
                }
            }
        }

        // ---------- 加载 / 空态 ----------
        if (loading && songCount == 0) {
            Box(Modifier.fillMaxSize().padding(top = headerTop + 56.dp, bottom = controlsBottom), contentAlignment = Alignment.Center) {
                MochiActivityIndicator(size = 32.dp, color = Color.White)
            }
        } else if (songCount == 0 && !loading) {
            Box(Modifier.fillMaxSize().padding(top = headerTop + 56.dp, bottom = controlsBottom), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(
                            if (loadError != null) R.string.page_music_gallery_load_failed
                            else R.string.personal_fm_empty
                        ),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.page_music_gallery_retry),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .heightIn(min = GalleryMinTouchTarget)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .clickable { PersonalFmObject.load() }
                            .semantics { role = Role.Button }
                            .padding(horizontal = 22.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }

    // 翻页预热：聚焦位变化时检查是否需要补货（ensureQueueAhead 内部自带节流守卫，
    // 且补到的新批会同步追加进活动播放队列——画廊浏览与播放队列同序增长）
    LaunchedEffect(foreground, entryAnchored) {
        if (!foreground || !entryAnchored) return@LaunchedEffect
        snapshotFlow { GallerySlotGeometry.segmentAt(scrollIndex) }
            .collect { PersonalFmObject.ensureQueueAhead(it) }
    }

    // 画廊设置面板（MOCHI 底部弹出面板：根据当前高度裁定半屏或全屏）
    MusicGallerySettingsSheet(
        state = settingsSheetState,
        meshSupported = meshSupported,
    )
}

@Composable
private fun GalleryTopBar(
    showSongInHeader: Boolean,
    songs: List<KugouNewSong>,
    songCount: Int,
    scroll: () -> Float,
    pageBackdrop: Backdrop,
    glassOn: Boolean,
    onBack: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusedSongIndex by remember(songCount) {
        derivedStateOf {
            GallerySlotGeometry.wrapSong(scroll().roundToInt().coerceAtLeast(0), songCount)
        }
    }
    val focusedSong = songs.getOrNull(focusedSongIndex)
    val focusedItem = remember(focusedSong) { focusedSong?.let { KugouRepository.toQueueMediaItem(it) } }
    val focusedFavorite = focusedItem?.let { FavoriteRepository.isFavorite(it) } == true
    val favoriteFailedText = stringResource(R.string.song_menu_favorite_failed)

    val hapticFeedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    val galleryAccent = MaterialTheme.colorScheme.primary
    val galleryGlassColors = remember(galleryAccent) {
        io.github.neoruaa.glasmio.core.defaultGlassColors(isDark = true, accent = galleryAccent)
    }
    val backDescription = stringResource(R.string.page_music_gallery_back)
    val favoriteDescription = stringResource(
        if (focusedFavorite) R.string.song_menu_unfavorite else R.string.song_menu_favorite
    )
    val settingsDescription = stringResource(R.string.page_music_gallery_settings_title)
    val onToggleFavorite: () -> Unit = {
        val item = focusedItem
        if (item != null) {
            Vibrator.click(context)
            scope.launch {
                val result = if (FavoriteRepository.isFavorite(item)) {
                    FavoriteRepository.removeFavorite(item)
                } else {
                    FavoriteRepository.addFavorite(item)
                }
                result.onFailure {
                    Toast.makeText(context, favoriteFailedText, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val leadingFallback: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (onBack != null) {
            GalleryCircleButton(
                iconRes = R.drawable.ic_back,
                backdrop = yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop.current ?: pageBackdrop,
                glassOn = glassOn,
                contentDescription = backDescription,
                iconSize = 18.dp,
                iconOffset = DpOffset((-2).dp, 0.dp),
                onClick = onBack,
            )
        }
    }
    val trailingFallback: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        GalleryCircleButton(
            iconRes = if (focusedFavorite) R.drawable.ic_artist_star_fill else R.drawable.ic_artist_star,
            backdrop = yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop.current ?: pageBackdrop,
            glassOn = glassOn,
            contentDescription = favoriteDescription,
            iconTint = Color.White.copy(alpha = if (focusedItem != null) 1f else 0.35f),
            enabled = focusedItem != null,
            onClick = onToggleFavorite,
        )
        Spacer(Modifier.width(8.dp))
        GalleryCircleButton(
            iconRes = R.drawable.ic_gallery_settings,
            backdrop = yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop.current ?: pageBackdrop,
            glassOn = glassOn,
            contentDescription = settingsDescription,
            onClick = onOpenSettings,
        )
    }

    val sharedHeader = yos.music.player.ui.widgets.basic.RegisterSonifyHeader(
        leading = {
            if (onBack != null) {
                if (glassOn) {
                    val backPainter = painterResource(R.drawable.ic_back)
                    yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                        actionKey = "navigation-back",
                        visualKey = "navigation-back",
                        contentDescription = backDescription,
                        groupKey = yos.music.player.ui.widgets.basic.SonifyHeaderLeadingGroupKey,
                        glassHosted = true,
                        onClick = {
                            hapticFeedback.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm
                            )
                            onBack()
                        },
                    ) {
                        Icon(
                            painter = backPainter,
                            contentDescription = null,
                            modifier = Modifier
                                .size(18.dp)
                                .offset(x = (-2).dp),
                            tint = io.github.neoruaa.glasmio.core.LocalGlassColors.current.content,
                        )
                    }
                } else {
                    yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                        actionKey = "navigation-back",
                        visualKey = "navigation-back",
                        contentDescription = backDescription,
                        groupKey = yos.music.player.ui.widgets.basic.SonifyHeaderLeadingGroupKey,
                        glassHosted = false,
                    ) {
                        GalleryCircleButton(
                            iconRes = R.drawable.ic_back,
                            backdrop = yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop.current ?: pageBackdrop,
                            glassOn = false,
                            contentDescription = backDescription,
                            iconSize = 18.dp,
                            iconOffset = DpOffset((-2).dp, 0.dp),
                            onClick = onBack,
                        )
                    }
                }
            }
        },
        trailing = {
            if (glassOn) {
                val favPainter = painterResource(
                    if (focusedFavorite) R.drawable.ic_artist_star_fill else R.drawable.ic_artist_star
                )
                val settingsPainter = painterResource(R.drawable.ic_gallery_settings)
                yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                    actionKey = "gallery-favorite",
                    visualKey = focusedFavorite,
                    contentDescription = favoriteDescription,
                    groupKey = yos.music.player.ui.widgets.basic.SonifyHeaderTrailingGroupKey,
                    glassHosted = true,
                    enabled = focusedItem != null,
                    onClick = onToggleFavorite,
                ) {
                    Icon(
                        painter = favPainter,
                        contentDescription = null,
                        modifier = Modifier.size(23.dp),
                        tint = io.github.neoruaa.glasmio.core.LocalGlassColors.current.content
                            .copy(alpha = if (focusedItem != null) 1f else 0.35f),
                    )
                }
                yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                    actionKey = "gallery-settings",
                    visualKey = "gallery-settings",
                    contentDescription = settingsDescription,
                    groupKey = yos.music.player.ui.widgets.basic.SonifyHeaderTrailingGroupKey,
                    glassHosted = true,
                    onClick = {
                        hapticFeedback.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm
                        )
                        onOpenSettings()
                    },
                ) {
                    Icon(
                        painter = settingsPainter,
                        contentDescription = null,
                        modifier = Modifier.size(23.dp),
                        tint = io.github.neoruaa.glasmio.core.LocalGlassColors.current.content,
                    )
                }
            } else {
                yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                    actionKey = "gallery-favorite",
                    visualKey = focusedFavorite,
                    contentDescription = favoriteDescription,
                    groupKey = yos.music.player.ui.widgets.basic.SonifyHeaderTrailingGroupKey,
                    glassHosted = false,
                ) {
                    GalleryCircleButton(
                        iconRes = if (focusedFavorite) R.drawable.ic_artist_star_fill else R.drawable.ic_artist_star,
                        backdrop = yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop.current ?: pageBackdrop,
                        glassOn = false,
                        contentDescription = favoriteDescription,
                        iconTint = Color.White.copy(alpha = if (focusedItem != null) 1f else 0.35f),
                        enabled = focusedItem != null,
                        onClick = onToggleFavorite,
                    )
                }
                yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                    actionKey = "gallery-settings",
                    visualKey = "gallery-settings",
                    contentDescription = settingsDescription,
                    groupKey = yos.music.player.ui.widgets.basic.SonifyHeaderTrailingGroupKey,
                    glassHosted = false,
                ) {
                    GalleryCircleButton(
                        iconRes = R.drawable.ic_gallery_settings,
                        backdrop = yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop.current ?: pageBackdrop,
                        glassOn = false,
                        contentDescription = settingsDescription,
                        onClick = onOpenSettings,
                    )
                }
            }
        },
        colors = if (glassOn) galleryGlassColors else null,
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            if (sharedHeader) Spacer(Modifier.size(44.dp)) else leadingFallback()
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = if (showSongInHeader && focusedSong != null) focusedSong.name
                    else stringResource(R.string.page_music_gallery_title),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (songCount > 0) {
                GalleryCounter(songCount, scroll)
            } else {
                Text(
                    text = stringResource(R.string.page_music_gallery_subtitle),
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    letterSpacing = 2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (sharedHeader) Spacer(Modifier.width(96.dp)) else trailingFallback()
    }
}

@Composable
private fun GalleryTitleCrossfade(
    compact: Boolean,
    songs: List<KugouNewSong>,
    songCount: Int,
    scroll: () -> Float,
    modifier: Modifier = Modifier
) {
    val segment by remember {
        derivedStateOf { GallerySlotGeometry.segmentAt(scroll()) }
    }
    val fontScale = LocalDensity.current.fontScale
    Column(modifier = modifier) {
        if (!compact) {
            Text(
                text = stringResource(R.string.home_personal_fm_title),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
        }
        // Crossfade 容器：两层各自叠在同一个左上角，靠绘制期 graphicsLayer/overlayEffect
        // 完成淡入淡出与纵向位移，拖拽与动画期间零组合重组、零文本重排。
        Box(
            Modifier
                .fillMaxWidth()
                .height((if (compact) 68.dp else GalleryTitleBlockHeight) * fontScale)
        ) {
            if (songCount > 0) {
                for (i in segment..(segment + 1)) {
                    val songIndex = GallerySlotGeometry.wrapSong(i, songCount)
                    key(songIndex) {
                        val song = songs[songIndex]
                        Box(
                            Modifier
                                .fillMaxSize()
                                // 只做位移，**不设 alpha**：translationY 不会触发父级离屏层，
                                // 从而保证歌手名 overlayEffect 的 Plus 混合底色始终为整页背景。
                                .graphicsLayer {
                                    translationY =
                                        GallerySlotGeometry.textTranslationYDp(i - scroll()).dp.toPx()
                                }
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(
                                    text = song.name,
                                    color = Color.White,
                                    fontSize = if (compact) 24.sp else 30.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    lineHeight = 36.sp,
                                    maxLines = if (compact) 1 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = GalleryTitleTextStyle,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = GallerySlotGeometry.textAlpha(i - scroll())
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = song.author,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.overlayEffect {
                                        GallerySlotGeometry.textAlpha(i - scroll())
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

@Composable
private fun GalleryCounter(
    songCount: Int,
    scroll: () -> Float,
    modifier: Modifier = Modifier
) {
    val counterValue by remember(songCount) {
        derivedStateOf {
            GallerySlotGeometry.wrapSong(
                scroll().roundToInt().coerceAtLeast(0),
                songCount
            ) + 1
        }
    }
    AnimatedContent(
        targetState = counterValue,
        transitionSpec = {
            // 方向按环形距离判定：跨过队尾回绕到第 1 首仍算向前
            val isForward =
                GallerySlotGeometry.isCounterForward(initialState, targetState, songCount)
            val offsetSpec = tween<IntOffset>(240)
            if (isForward) {
                (slideInVertically(offsetSpec) { it / 2 } + fadeIn(tween(240))) togetherWith
                    (slideOutVertically(offsetSpec) { -it / 2 } + fadeOut(tween(150)))
            } else {
                (slideInVertically(offsetSpec) { -it / 2 } + fadeIn(tween(240))) togetherWith
                    (slideOutVertically(offsetSpec) { it / 2 } + fadeOut(tween(150)))
            }
        },
        label = "galleryCounter",
        modifier = modifier
    ) { value ->
        Text(
            text = String.format(Locale.US, "%d / %d", value, songCount),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun GalleryBottomControls(
    songs: List<KugouNewSong>,
    songCount: Int,
    scroll: () -> Float,
    settleTarget: () -> Int?,
    pageBackdrop: Backdrop,
    glassOn: Boolean,
    onStepSong: (Int) -> Unit,
    onCancelButtonFollow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val canGoPrevious by remember {
        derivedStateOf { GallerySlotGeometry.canStepPrevious(scroll(), settleTarget()) }
    }
    val focusedSongIndex by remember(songCount) {
        derivedStateOf {
            GallerySlotGeometry.wrapSong(scroll().roundToInt().coerceAtLeast(0), songCount)
        }
    }
    val focusedSong = songs.getOrNull(focusedSongIndex)
    val focusedItem = remember(focusedSong) { focusedSong?.let { KugouRepository.toQueueMediaItem(it) } }
    val playingMediaId = MediaController.musicPlaying.value?.mediaId
    val playingNow = MediaViewModelObject.isPlaying.value
    val isFocusedPlaying = playingNow && playingMediaId == focusedItem?.mediaId

    fun playFocused() {
        onCancelButtonFollow()
        val song = focusedSong ?: return
        val item = KugouRepository.toQueueMediaItem(song)
        val nowPlayingId = MediaController.musicPlaying.value?.mediaId
        YosDiagnostics.log(
            "GALLERY_PLAY",
            "focused" to item.mediaId,
            "cur" to nowPlayingId,
            "playing" to MediaViewModelObject.isPlaying.value
        )
        if (nowPlayingId == item.mediaId) {
            if (MediaViewModelObject.isPlaying.value) MediaController.mediaControl?.fadePause()
            else MediaController.mediaControl?.fadePlay()
        } else {
            playGallerySong(scope, song)
        }
    }

    val playLabel = stringResource(
        if (isFocusedPlaying) R.string.fm_button_pause else R.string.normal_button_play
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GalleryCircleButton(
            iconRes = R.drawable.ic_nowplaying_rewind,
            backdrop = pageBackdrop,
            glassOn = glassOn,
            contentDescription = stringResource(R.string.page_music_gallery_prev),
            iconTint = Color.White.copy(alpha = if (canGoPrevious) 1f else 0.35f),
            buttonSize = GalleryPillHeight,
            iconSize = 22.dp,
            fallbackSurfaceAlpha = 0.22f,
            enabled = canGoPrevious,
            onClick = { onStepSong(-1) }
        )
        key(glassOn) {
            Box(
                modifier = Modifier
                    .galleryButtonClaimDrag(enabled = true)
                    .semantics {
                        role = Role.Button
                        contentDescription = playLabel
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (glassOn) {
                    GlassSurface(
                        backdrop = pageBackdrop,
                        shape = GalleryPillGlassShape,
                        material = NavigationGlassMaterial.Clear,
                        nativeNavigationFlex = true,
                        onClick = { playFocused() },
                        modifier = Modifier
                            .width(GalleryPillWidth)
                            .height(GalleryPillHeight),
                    ) {
                        Icon(
                            painter = if (isFocusedPlaying) {
                                painterResource(R.drawable.ic_nowplaying_pause)
                            } else {
                                painterResource(R.drawable.button_icon_play)
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(if (isFocusedPlaying) 17.dp else 27.dp)
                        )
                    }
                } else {
                    val fallbackHighlight = remember(scope) { InteractiveHighlight(scope) }
                    Box(
                        Modifier
                            .graphicsLayer {
                                applyGlassDragScale(
                                    pressProgress = fallbackHighlight.pressProgress,
                                    offset = fallbackHighlight.offset,
                                    nativeButtonLift = true,
                                    allowPressOvershoot = true,
                                )
                            }
                            .width(GalleryPillWidth)
                            .height(GalleryPillHeight)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .then(fallbackHighlight.modifier)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { playFocused() }
                            .then(fallbackHighlight.gestureModifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = if (isFocusedPlaying) {
                                painterResource(R.drawable.ic_nowplaying_pause)
                            } else {
                                painterResource(R.drawable.button_icon_play)
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(if (isFocusedPlaying) 17.dp else 27.dp)
                        )
                    }
                }
            }
        }
        GalleryCircleButton(
            iconRes = R.drawable.ic_nowplaying_fforward,
            backdrop = pageBackdrop,
            glassOn = glassOn,
            contentDescription = stringResource(R.string.page_music_gallery_next),
            iconTint = Color.White,
            buttonSize = GalleryPillHeight,
            iconSize = 22.dp,
            fallbackSurfaceAlpha = 0.22f,
            enabled = true,
            onClick = { onStepSong(1) }
        )
    }
}

/**
 * 单个实体卡片容器：**恒定存在**，不随歌曲切换增删。
 *
 * 内部双层 `AsyncImage`（旧图 A / 新图 B）+ 交叉渐变：
 * 只有当容器处于 `Slot1 → Slot2`（右侧 → 正下方）这一段时，
 * [GallerySlotGeometry.crossfadeAlpha] 才从 0 涨到 1，上层旧图淡出、露出底层新图。
 * 其余三段进度恒为 0，封面纹丝不动——这就是"延后一拍换图"。
 *
 * 闪白防护：`ImageRequest` 按 URL `remember` 缓存、关闭 Coil 自身的 crossfade、
 * 不设 placeholder（未命中时保留上一帧），避免重组时从占位图重新淡入。
 */
@Composable
private fun GalleryCardContainer(
    containerIndex: Int,
    songs: List<KugouNewSong>,
    stageUnit: Float,
    centerShiftX: Float,
    centerShiftY: Float,
    baseSize: Dp,
    shadowImage: ImageBitmap?,
    scroll: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 层级按**实时尺寸序**取，derivedStateOf 保证只有排名真正变化（一次翻页 1 次）才重组。
    val zRank by remember(containerIndex) {
        derivedStateOf { GallerySlotGeometry.zRank(containerIndex, scroll()) }
    }
    // 逐帧复用的几何暂存区（避免每帧分配 GallerySlot）
    val geom = remember { FloatArray(3) }
    Box(
        modifier
            .zIndex(GallerySlotGeometry.zIndexForRank(zRank))
            // 节点尺寸 = 卡片 + 一圈阴影留白。
            .size(baseSize + GalleryShadowPad * 2)
            .graphicsLayer {
                val p = GallerySlotGeometry.ringPosition(containerIndex, scroll())
                GallerySlotGeometry.readGeometry(p, geom)
                translationX = centerShiftX + geom[0] * stageUnit
                translationY = centerShiftY +
                    (geom[1] + GallerySlotGeometry.STAGE_Y_BIAS) * stageUnit
                scaleX = geom[2]
                scaleY = geom[2]
            }
            .drawBehind {
                if (shadowImage != null) {
                    drawImage(image = shadowImage, topLeft = Offset.Zero)
                }
            }
    ) {
        // 卡片本体：内缩一圈留白，落在节点中央，位置与「无留白」时完全一致
        Box(
            Modifier
                .fillMaxSize()
                .padding(GalleryShadowPad)
                .clip(GalleryCardShape)
                .clickable(onClick = onClick)
        ) {
            val songCount = songs.size
            val songPair by remember(containerIndex, songCount) {
                derivedStateOf { GallerySlotGeometry.songPair(containerIndex, scroll(), songCount) }
            }
            val isCrossfading by remember(containerIndex, songCount) {
                derivedStateOf {
                    GallerySlotGeometry.crossfadeAlpha(containerIndex, scroll(), songCount) > 0f
                }
            }

            // 图层：**恒定两个固定槽位 + 固定 key**，只换 model、绝不增删节点。
            // 仅在 isCrossfading 时显示并绘制淡出上层；非换图段将 card-fade 的 alpha 置 0
            // 跳过过绘（节点本身常驻不销毁，消除 100% 静止态双倍纹理采样）。
            val baseSong = songs.getOrNull(
                if (isCrossfading) songPair.second else songPair.first
            )
            val fadeSong = songs.getOrNull(songPair.first)

            // 封面未解码完成时的底色，避免露出空框
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.06f))
            )

            if (baseSong != null) {
                key("card-base") {
                    GalleryCardImage(
                        song = baseSong,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (fadeSong != null) {
                key("card-fade") {
                    GalleryCardImage(
                        song = fadeSong,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val f = GallerySlotGeometry.crossfadeAlpha(
                                    containerIndex, scroll(), songCount
                                )
                                alpha = if (f > 0f) 1f - f else 0f
                            }
                    )
                }
            }
        }
    }
}

/** 单张封面：ImageRequest 按 URL 缓存，避免重组时重建请求导致闪白。 */
@Composable
private fun GalleryCardImage(song: KugouNewSong, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val request = remember(song.artworkUrl) {
        ImageRequest.Builder(context)
            .data(song.artworkUrl)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = song.name,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

/** 卡片圆角形状：微圆角实体唱片封面。 */
private val GalleryCardShape = YosRoundedCornerShape(GalleryCardCornerRadius)

/** 卡片四周的阴影留白：节点比卡片大一圈，阴影才不会被离屏层裁掉。 */
private val GalleryShadowPad = 28.dp

/**
 * 固定弥散投影：**预渲染到软件位图**再当普通图片绘制。
 *
 * 为什么必须这么做（"阴影时有时无"的根因之一）：
 *  `BlurMaskFilter` 在 **硬件加速画布上不受支持**。Android 的 HWUI 对
 *  `Paint.setMaskFilter` 是静默忽略的——不报错、不告警，只是那一次绘制没有模糊。
 *  而 Compose 的 `drawWithCache`/`onDrawBehind` 走的是 RenderNode 的硬件画布，
 *  于是表现会随 RenderNode 是否走了离屏层/软件回退而摇摆：有的帧糊了、有的帧
 *  变成硬边、有的帧整个看不见。修法是在 `drawWithCache` 里建一张
 *  `ARGB_8888` 软件位图，在**软件 Canvas** 上画带 maskFilter 的圆角矩形
 *  （软件光栅化支持 maskFilter），再转成 `ImageBitmap` 每帧 `drawImage`——
 *  硬件画布上完全确定性。
 *
 * 为什么还要留白（第二个根因）：graphicsLayer 在 alpha<1 / scale≠1 时会创建
 *  离屏层，离屏层**裁剪到节点边界**。阴影画在卡片边界之外，于是只有 alpha 不足 1
 *  的卡会丢阴影。调用方因此把节点放大 `GalleryShadowPad`，卡片本体内缩同样距离，
 *  阴影落在边界内，任何 alpha/缩放都不被裁。
 */
@Composable
private fun rememberGalleryCardShadow(nodeSize: Dp): ImageBitmap? {
    val density = LocalDensity.current
    val sizePx = with(density) { nodeSize.roundToPx() }
    val padPx = with(density) { GalleryShadowPad.toPx() }
    val cornerPx = with(density) { GalleryCardCornerRadius.toPx() }
    val blurPx = with(density) { 16.dp.toPx() }
    val offsetPx = with(density) { 8.dp.toPx() }

    // 在后台生成四张封面共用的阴影，避免首帧在主线程分配和模糊大位图。
    if (sizePx <= 0) return null
    return key(sizePx, density) {
        produceState<ImageBitmap?>(null) {
            value = withContext(Dispatchers.Default) {
                val bitmap = android.graphics.Bitmap.createBitmap(
                    sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888
                )
                val canvas = android.graphics.Canvas(bitmap)
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.argb((0.38f * 255f).toInt(), 0, 0, 0)
                    maskFilter = android.graphics.BlurMaskFilter(
                        blurPx, android.graphics.BlurMaskFilter.Blur.NORMAL
                    )
                }
                val rect = android.graphics.RectF(
                    padPx,
                    padPx + offsetPx,
                    sizePx - padPx,
                    sizePx - padPx + offsetPx
                )
                canvas.drawRoundRect(rect, cornerPx, cornerPx, paint)
                bitmap.asImageBitmap()
            }
        }.value
    }
}

/**
 * 圆形玻璃按钮（顶栏返回 / 收藏 / 设置，以及底部上一首 / 下一首）。
 *
 * 两种外观按「工具栏液态玻璃」开关切换：
 *  - 开：Glasmio 原生 `GlassSurface(NavigationGlassMaterial.Clear, nativeNavigationFlex = true)`，
 *    实时采样深色封面背景 + 4 张封面卡；外层 48dp 热区挂载 [galleryButtonClaimDrag] 防止拖动穿透至圆弧翻页。
 *  - 关：退回半透明白圆（白 [fallbackSurfaceAlpha]）+ Glasmio 原生按压弹性反馈。
 */
@Composable
private fun GalleryCircleButton(
    iconRes: Int,
    backdrop: Backdrop,
    glassOn: Boolean,
    contentDescription: String? = null,
    iconTint: Color = Color.White,
    buttonSize: Dp = 42.dp,
    iconSize: Dp = 23.dp,
    iconOffset: DpOffset = DpOffset.Zero,
    fallbackSurfaceAlpha: Float = 0.18f,
    enabled: Boolean = true,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val painter = painterResource(iconRes)
    val touchSize = if (buttonSize < GalleryMinTouchTarget) GalleryMinTouchTarget else buttonSize
    key(glassOn) {
        Box(
            modifier
                .size(touchSize)
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onClick() }
                .galleryButtonClaimDrag(enabled = enabled)
                .semantics {
                    role = Role.Button
                    if (!enabled) disabled()
                },
            contentAlignment = Alignment.Center
        ) {
            if (glassOn) {
                GlassSurface(
                    backdrop = backdrop,
                    shape = CircleShape,
                    material = NavigationGlassMaterial.Clear,
                    nativeNavigationFlex = true,
                    enabled = enabled,
                    onClick = onClick,
                    modifier = Modifier.size(buttonSize),
                ) {
                    Icon(
                        painter = painter,
                        contentDescription = contentDescription,
                        tint = iconTint,
                        modifier = Modifier
                            .size(iconSize)
                            .offset(x = iconOffset.x, y = iconOffset.y)
                    )
                }
            } else {
                val scope = rememberCoroutineScope()
                val highlight = remember(scope) { InteractiveHighlight(scope) }
                LaunchedEffect(enabled) {
                    if (!enabled) highlight.cancelPress()
                }
                Box(
                    Modifier
                        .size(buttonSize)
                        .graphicsLayer {
                            applyGlassDragScale(
                                pressProgress = highlight.pressProgress,
                                offset = highlight.offset,
                                nativeButtonLift = true,
                                allowPressOvershoot = true,
                            )
                        }
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = fallbackSurfaceAlpha))
                        .then(if (enabled) highlight.modifier else Modifier)
                        .clickable(
                            enabled = enabled,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick,
                        )
                        .then(if (enabled) highlight.gestureModifier else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painter,
                        contentDescription = contentDescription,
                        tint = iconTint,
                        modifier = Modifier
                            .size(iconSize)
                            .offset(x = iconOffset.x, y = iconOffset.y)
                    )
                }
            }
        }
    }
}

/** 圆钮最小触控热区（视觉尺寸更小时热区取该值）。 */
private val GalleryMinTouchTarget = 48.dp

/** 播放药丸的玻璃形状（惰性构造，避免 JVM 单测在 JDK 17 下 `<clinit>` 触发加载 Java 21 `Capsule`）。 */
private object GalleryShapes {
    val pill: Shape by lazy(LazyThreadSafetyMode.NONE) { Capsule() }
}

private val GalleryPillGlassShape: Shape
    get() = GalleryShapes.pill

/** 顶部 scrim 渐变画刷：覆盖标题区与歌手名。 */
private val GalleryTopScrimBrush = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.30f),
    1f to Color.Transparent
)

/** 标题文本投影样式（静态常量，淡出透明度通过 graphicsLayer.alpha 同步缩放）。 */
private val GalleryTitleTextStyle = TextStyle(
    shadow = Shadow(
        color = Color.Black.copy(alpha = 0.18f),
        blurRadius = 8f
    )
)
