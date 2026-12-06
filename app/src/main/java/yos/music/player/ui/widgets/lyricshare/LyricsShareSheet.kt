package yos.music.player.ui.widgets.lyricshare

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp as lerpFloat
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import com.kyant.capsule.ContinuousRoundedRectangle
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import io.github.alexzhirkevich.cupertino.icons.CupertinoIcons
import io.github.alexzhirkevich.cupertino.icons.outlined.Character
import io.github.alexzhirkevich.cupertino.icons.outlined.DocOnDoc
import io.github.alexzhirkevich.cupertino.icons.outlined.MusicNote
import io.github.alexzhirkevich.cupertino.icons.outlined.Photo
import io.github.alexzhirkevich.cupertino.icons.outlined.Sparkles
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.hdr.LyricHdr
import yos.music.player.code.utils.lrc.LyricCustomFontManager
import yos.music.player.code.utils.lrc.parseLyricFontWeight
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.ui.widgets.basic.SonifyDialogHost
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiButton
import yos.music.player.ui.widgets.mochi.MochiButtonDefaults
import yos.music.player.ui.widgets.mochi.MochiButtonStyle
import yos.music.player.ui.widgets.mochi.MochiCounterText
import yos.music.player.ui.widgets.mochi.MochiSheetCloseButton
import yos.music.player.ui.widgets.mochi.MochiToastHost
import yos.music.player.ui.widgets.mochi.mochiPressDeform
import yos.music.player.ui.widgets.mochi.rememberMochiToastState

private enum class LyricsShareStep { SELECTING, PREVIEW }

/** 蓄力弹出曲线：初段顺滑提起、末端饱满停住，营造歌词被“拎起来”的势能感。 */
private val ChargeUpEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

/** 重质感飞入落座曲线：带着惯性缓缓起步、中段沉稳下沉、尾段绵长收刹重重落稳。 */
private val WeightyFlightEasing = CubicBezierEasing(0.24f, 0.04f, 0.14f, 1.0f)

/** 顶栏原生圆形按钮尺寸（与 MochiSheetCloseButton 的 SheetBarItemSize = 44.dp 严格一致）。 */
private val SheetTopBarButtonSize = 44.dp

@Composable
internal fun LyricsShareDialog(
    request: LyricsShareRequest,
    onDismiss: () -> Unit,
) {
    val parentDensity = LocalDensity.current
    val parentConfig = LocalConfiguration.current
    val context = LocalContext.current
    val isTabletCentered = parentConfig.smallestScreenWidthDp >= 600 &&
        parentConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isDark = isFlamingoInDarkMode()
    val sheetBackground = if (isDark) Color(0xFF161618) else Color(0xFFF2F2F7)

    var step by remember(request) { mutableStateOf(LyricsShareStep.SELECTING) }
    var closing by remember(request) { mutableStateOf(false) }
    var backPull by remember(request) { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember(request) { mutableFloatStateOf(0f) }

    // 封面与 PearMesh 流光底图提前在 Dialog 层加载，同时供给飞行歌词卡、选词流光卡与海报预览
    val artworkRequest = remember(context, request.artworkUri) {
        ImageRequest.Builder(context)
            .data(request.artworkUri)
            .size(1024)
            .allowHardware(false)
            .crossfade(false)
            .build()
    }
    val artworkPainter = rememberAsyncImagePainter(model = artworkRequest)
    val backdrop = rememberLyricsShareBackdrop(request.artworkUri, artworkPainter.state)

    // 长按歌词「蓄力 → 缓缓下沉 → 重重落座」动画状态
    val hasFlyIn = request.sourceBoundsInWindow != null && !isTabletCentered
    val popProgress = remember(request) { Animatable(if (hasFlyIn) 0f else 1f) }
    val flyProgress = remember(request) { Animatable(if (hasFlyIn) 0f else 1f) }
    val landingCushion = remember(request) { Animatable(1f) }
    var flyFinished by remember(request) { mutableStateOf(!hasFlyIn) }
    var targetCardBoundsInWindow by remember(request) { mutableStateOf<Rect?>(null) }

    val sheetProgress = remember(request) { Animatable(0f) }
    val windowSize = LocalWindowInfo.current.containerSize
    val windowHeightPx = windowSize.height.toFloat().coerceAtLeast(1f)
    val latestDismiss by rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()

    val requestClose: () -> Unit = {
        if (!closing) {
            flyFinished = true
            closing = true
        }
    }

    val ultraHdrWindowActive = Build.VERSION.SDK_INT >= 34 &&
        step == LyricsShareStep.PREVIEW &&
        SettingsLibrary.LyricsShareUltraHdr &&
        LyricHdr.supported

    Dialog(
        onDismissRequest = {
            if (!closing) {
                if (step == LyricsShareStep.PREVIEW) step = LyricsShareStep.SELECTING
                else requestClose()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        CompositionLocalProvider(
            LocalDensity provides parentDensity,
            LocalConfiguration provides parentConfig,
        ) {
            LyricsShareWindowEffect(dark = isDark, hdrActive = ultraHdrWindowActive)

            PredictiveBackHandler(enabled = !closing) { progressFlow ->
                try {
                    progressFlow.collect { event ->
                        backPull = event.progress.coerceIn(0f, 1f)
                    }
                    if (step == LyricsShareStep.PREVIEW) {
                        step = LyricsShareStep.SELECTING
                        backPull = 0f
                    } else {
                        requestClose()
                    }
                } catch (_: CancellationException) {
                    backPull = 0f
                }
            }

            val firstDraw = remember(request) { CompletableDeferred<Unit>() }
            LaunchedEffect(request, closing) {
                if (!closing) {
                    firstDraw.await()
                    withFrameNanos { }
                    if (hasFlyIn) {
                        // ① 蓄力压浮：歌词原位带着分量微微抬升、磨砂高光与投影舒缓漾开
                        popProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 210, easing = ChargeUpEasing),
                        )
                        // ② 极短势能停顿（45ms），强化 Apple 式蓄力呼吸感
                        delay(45L)
                        // ③ 弹窗沉稳升起 + 悬浮歌词缓缓滑降、重重落座
                        val sheetJob = launch {
                            sheetProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.94f,
                                    stiffness = 175f,
                                ),
                            )
                        }
                        val flyJob = launch {
                            flyProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = 560,
                                    easing = WeightyFlightEasing,
                                ),
                            )
                            // ④ 落地瞬间极克制的重物微压缓冲 + 轻微触觉回馈
                            Vibrator.tick(context)
                            landingCushion.animateTo(
                                targetValue = 0.988f,
                                animationSpec = tween(durationMillis = 55, easing = FastOutSlowInEasing),
                            )
                            landingCushion.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = 520f),
                            )
                        }
                        sheetJob.join()
                        flyJob.join()
                        flyFinished = true
                    } else {
                        sheetProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.92f,
                                stiffness = 210f,
                            ),
                        )
                    }
                } else {
                    sheetProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 1f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                    latestDismiss()
                }
            }

            val dismissDragState = rememberDraggableState { delta ->
                if (!isTabletCentered && step == LyricsShareStep.SELECTING && !closing) {
                    dragOffsetPx = (dragOffsetPx + delta).coerceAtLeast(0f)
                }
            }

            val phoneSheetShape = remember {
                ContinuousRoundedRectangle(
                    topStart = CornerSize(32.dp),
                    topEnd = CornerSize(32.dp),
                    bottomEnd = CornerSize(0.dp),
                    bottomStart = CornerSize(0.dp),
                )
            }
            val tabletSheetShape = remember { ContinuousRoundedRectangle(30.dp) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        drawContent()
                        if (!firstDraw.isCompleted) firstDraw.complete(Unit)
                    },
            ) {
                // 1. 底层独立全窗遮罩：只有真正点到弹窗外部才会关闭
                val scrimPresence = maxOf(
                    if (hasFlyIn && !closing) popProgress.value * 0.72f else 0f,
                    (sheetProgress.value * (1f - if (step == LyricsShareStep.SELECTING) backPull * 0.45f else 0f) -
                        (dragOffsetPx / windowHeightPx)).coerceIn(0f, 1f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(Color.Black.copy(alpha = (if (isTabletCentered) 0.52f else 0.48f) * scrimPresence))
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = requestClose,
                        ),
                )

                // 2. 弹窗容器：G2 连续平滑圆角 + 显式消费空白处点击，彻底杜绝点击穿透误关
                val containerModifier = if (isTabletCentered) {
                    Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp, vertical = 28.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                        .graphicsLayer {
                            val p = sheetProgress.value.coerceIn(0f, 1f)
                            alpha = p
                            val scale = 0.92f + 0.08f * p
                            scaleX = scale
                            scaleY = scale
                            translationY = (1f - p) * 40.dp.toPx()
                        }
                        .clip(tabletSheetShape)
                        .background(sheetBackground)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .statusBarsPadding()
                        .padding(top = 12.dp)
                        .fillMaxSize()
                        .graphicsLayer {
                            val pullShift = if (step == LyricsShareStep.SELECTING) backPull * size.height * 0.18f else 0f
                            translationY = (1f - sheetProgress.value) * size.height + dragOffsetPx + pullShift
                        }
                        .clip(phoneSheetShape)
                        .background(sheetBackground)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                }

                Box(modifier = containerModifier) {
                    val toastState = rememberMochiToastState()
                    SonifyDialogHost {
                        LyricsShareWorkflow(
                            request = request,
                            step = step,
                            isDark = isDark,
                            isTabletCentered = isTabletCentered,
                            artworkPainter = artworkPainter,
                            backdrop = backdrop,
                            flyFinished = flyFinished,
                            staggerRevealProgress = {
                                if (!hasFlyIn) 1f else ((flyProgress.value - 0.42f) / 0.58f).coerceIn(0f, 1f)
                            },
                            onInitialCardBoundsChanged = { rect ->
                                val currentSheetShift = (1f - sheetProgress.value) * windowHeightPx + dragOffsetPx
                                val settledRect = Rect(
                                    left = rect.left,
                                    top = rect.top - currentSheetShift,
                                    right = rect.right,
                                    bottom = rect.bottom - currentSheetShift,
                                )
                                if (settledRect.width > 10f && settledRect.height > 10f) {
                                    targetCardBoundsInWindow = settledRect
                                }
                            },
                            backPull = { if (step == LyricsShareStep.PREVIEW) backPull else 0f },
                            onStepChange = { next ->
                                backPull = 0f
                                step = next
                            },
                            onShowToast = { msg -> toastState.show(title = msg) },
                            onDismiss = requestClose,
                            headerDragModifier = if (!isTabletCentered) {
                                Modifier.draggable(
                                    state = dismissDragState,
                                    orientation = Orientation.Vertical,
                                    enabled = step == LyricsShareStep.SELECTING && !closing,
                                    onDragStopped = { velocity ->
                                        if (dragOffsetPx > windowHeightPx * 0.18f || velocity > 1400f) {
                                            requestClose()
                                        } else {
                                            scope.launch {
                                                val anim = Animatable(dragOffsetPx)
                                                anim.animateTo(
                                                    0f,
                                                    spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
                                                ) { dragOffsetPx = value }
                                            }
                                        }
                                    },
                                )
                            } else {
                                Modifier
                            },
                        )
                        MochiToastHost(
                            state = toastState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 86.dp),
                        )
                    }
                }

                // 3. 悬浮飞行歌词层：首帧 100% 保持播放器歌词版式，飞入中通过交叉淡入淡出过渡为弹窗卡片版式
                val sourceBounds = request.sourceBoundsInWindow
                if (hasFlyIn && !flyFinished && !closing && sourceBounds != null) {
                    val density = LocalDensity.current
                    val fallbackTarget = remember(windowSize, density) {
                        with(density) {
                            val padH = 20.dp.toPx()
                            val topY = 152.dp.toPx()
                            Rect(
                                left = padH,
                                top = topY,
                                right = (windowSize.width.toFloat() - padH).coerceAtLeast(padH + 100f),
                                bottom = topY + 76.dp.toPx(),
                            )
                        }
                    }
                    val destination = targetCardBoundsInWindow ?: fallbackTarget
                    val selectionImage = remember(backdrop.selectionBitmap) {
                        backdrop.selectionBitmap?.asImageBitmap()
                    }
                    FlyingLyricOverlay(
                        line = request.initialLine,
                        sourceStyle = request.sourceStyle,
                        showSheetTranslation = SettingsLibrary.NowPlayingTranslation,
                        sourceRect = sourceBounds,
                        targetRect = destination,
                        popProgress = popProgress.value,
                        flyProgress = flyProgress.value,
                        landingCushion = landingCushion.value,
                        selectionImage = selectionImage,
                        accent = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/**
 * Apple Music 级重质感悬浮飞行歌词层：
 * - 阶段 1 (popProgress 0→1)：在源歌词位置蓄力抬升（scale 1→1.045, lift -5dp），内部文字 100% 复现播放器歌词真实版式；
 * - 阶段 2 (flyProgress 0→1)：容器沿重质感曲线缓缓下沉到目标槽位，背景由磨砂高光转为 PearMesh 专辑流光底；
 *   同时内部双层文字通过交叉淡入淡出（Crossfade）完成「播放器大字版式 → 弹窗紧凑卡片版式」的丝滑变形，绝不逐帧改字号抖动；
 * - 阶段 3 (landingCushion)：落座瞬间极轻的重量缓冲，与真实选词卡片无缝交接。
 */
@Composable
private fun FlyingLyricOverlay(
    line: ISyncedLine,
    sourceStyle: LyricsShareSourceStyle?,
    showSheetTranslation: Boolean,
    sourceRect: Rect,
    targetRect: Rect,
    popProgress: Float,
    flyProgress: Float,
    landingCushion: Float,
    selectionImage: ImageBitmap?,
    accent: Color,
) {
    val density = LocalDensity.current
    val t = flyProgress.coerceIn(0f, 1f)
    val pop = popProgress.coerceIn(0f, 1f)

    // 蓄力上浮偏移在飞入初期平滑归零，让轨迹呈现“先略抬蓄力 → 再沉稳下坠落座”的优雅弧度
    val chargeLiftPx = with(density) { (-5.dp).toPx() } * pop * (1f - t)
    val left = lerpFloat(sourceRect.left, targetRect.left, t)
    val top = lerpFloat(sourceRect.top, targetRect.top, t) + chargeLiftPx
    val widthPx = lerpFloat(sourceRect.width, targetRect.width, t).coerceAtLeast(1f)
    val heightPx = lerpFloat(sourceRect.height, targetRect.height, t).coerceAtLeast(1f)

    val chargeScale = 1f + 0.045f * pop * (1f - t)
    val totalScale = chargeScale * landingCushion
    val cornerDp = lerpFloat(20f, 18f, t).dp
    val shape = ContinuousRoundedRectangle(cornerDp)

    // 双层交叉淡入淡出曲线：前半段源版式柔和退场，中后段弹窗版式优雅浮现
    val sourceLayerAlpha = (1f - ((t - 0.14f) / 0.42f).coerceIn(0f, 1f))
    val targetLayerAlpha = ((t - 0.28f) / 0.50f).coerceIn(0f, 1f)
    val sourceLayerScale = lerpFloat(1f, 0.88f, t)
    val targetLayerScale = lerpFloat(1.06f, 1f, targetLayerAlpha)

    val mainText = remember(line) { line.shareText().trim() }
    val translationText = remember(line) { line.shareTranslation()?.trim()?.takeIf { it.isNotEmpty() } }
    val phoneticText = remember(line) { line.sharePhonetic()?.trim()?.takeIf { it.isNotEmpty() } }

    Box(
        modifier = Modifier
            .graphicsLayer {
                translationX = left
                translationY = top
                scaleX = totalScale
                scaleY = totalScale
                alpha = pop
            }
            .width(with(density) { widthPx.toDp() })
            .height(with(density) { heightPx.toDp() })
            .shadow(
                elevation = lerpFloat(18f, 4f, t).dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.32f),
                spotColor = Color.Black.copy(alpha = 0.32f),
            )
            .clip(shape)
            .drawBehind {
                // 蓄力期：柔和半透磨砂白胶囊；飞入中段平滑过渡为 PearMesh 专辑流光底图
                drawRect(Color.White.copy(alpha = 0.22f * (1f - t)))
                if (selectionImage != null) {
                    drawImage(
                        image = selectionImage,
                        dstSize = IntSize(size.width.roundToInt(), (size.height * 2.6f).roundToInt()),
                        alpha = lerpFloat(0.28f, 1f, t),
                    )
                } else {
                    drawRect(
                        color = lerp(Color(0xFF42424A), accent, 0.35f),
                        alpha = lerpFloat(0.40f, 1f, t),
                    )
                }
            },
    ) {
        // 层 A：播放器歌词原版式（100% 还原播放器字号、字体、字重、对唱对齐、音译与译文）
        if (sourceLayerAlpha > 0.005f) {
            val alignment = if (sourceStyle?.isRightAligned == true) Alignment.CenterEnd else Alignment.CenterStart
            val textAlign = if (sourceStyle?.isRightAligned == true) TextAlign.End else TextAlign.Start
            val pivotX = if (sourceStyle?.isRightAligned == true) 1f else 0f
            val sourceContentWidthDp = with(density) {
                (sourceStyle?.sourceContentWidthPx ?: sourceRect.width).coerceAtLeast(100f).toDp()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = sourceLayerAlpha
                        scaleX = sourceLayerScale
                        scaleY = sourceLayerScale
                        transformOrigin = TransformOrigin(pivotX, 0.5f)
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = alignment,
            ) {
                Column(
                    modifier = Modifier.width(sourceContentWidthDp),
                    horizontalAlignment = if (sourceStyle?.isRightAligned == true) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val baseColor = sourceStyle?.textColor ?: Color.White
                    if (sourceStyle?.showPhonetic == true && phoneticText != null) {
                        Text(
                            text = phoneticText,
                            style = sourceStyle.phoneticStyle.copy(
                                color = baseColor.copy(alpha = 0.72f),
                                textAlign = textAlign,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = mainText,
                        style = (sourceStyle?.mainStyle ?: TextStyle(
                            fontSize = 34.sp,
                            lineHeight = 42.sp,
                            fontWeight = FontWeight.Bold,
                        )).copy(
                            color = baseColor,
                            textAlign = textAlign,
                        ),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (sourceStyle?.showTranslation == true && translationText != null) {
                        Text(
                            text = translationText,
                            style = sourceStyle.translationStyle.copy(
                                color = baseColor.copy(alpha = 0.78f),
                                textAlign = textAlign,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 层 B：弹窗选词卡片目标版式（与 AppleLyricSelectionCard 100% 同款排版，平滑淡入无缝落地）
        if (targetLayerAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = targetLayerAlpha
                        scaleX = targetLayerScale
                        scaleY = targetLayerScale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = mainText,
                        color = Color.White,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.24f),
                                offset = Offset(0f, 1.5f),
                                blurRadius = 4f,
                            )
                        ),
                    )
                    if (showSheetTranslation && translationText != null) {
                        Text(
                            text = translationText,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun LyricsShareWindowEffect(dark: Boolean, hdrActive: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setWindowAnimations(0)
        if (Build.VERSION.SDK_INT >= 26) {
            val supportsHdr = view.display?.hdrCapabilities?.supportedHdrTypes?.isNotEmpty() == true
            window.colorMode = if (hdrActive && supportsHdr) {
                ActivityInfo.COLOR_MODE_HDR
            } else {
                ActivityInfo.COLOR_MODE_DEFAULT
            }
        }
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

@Composable
private fun LyricsShareWorkflow(
    request: LyricsShareRequest,
    step: LyricsShareStep,
    isDark: Boolean,
    isTabletCentered: Boolean,
    artworkPainter: AsyncImagePainter,
    backdrop: LyricsShareBackdrop,
    flyFinished: Boolean,
    staggerRevealProgress: () -> Float,
    onInitialCardBoundsChanged: (Rect) -> Unit,
    backPull: () -> Float,
    onStepChange: (LyricsShareStep) -> Unit,
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit,
    headerDragModifier: Modifier,
) {
    val context = LocalContext.current

    val selectableLines = remember(request.lyrics) {
        request.lyrics.lines.filter { it.shareText().isNotBlank() }
    }
    val initialLineIndex = remember(selectableLines, request.initialLine) {
        lyricsShareInitialScrollIndex(selectableLines, request.initialLine)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (initialLineIndex - 1).coerceAtLeast(0),
    )

    var selectedIndices by remember(request) {
        mutableStateOf(if (selectableLines.isEmpty()) emptySet() else setOf(initialLineIndex))
    }
    val selectedLines = remember(selectedIndices, selectableLines) {
        selectedIndices.sorted().mapNotNull { selectableLines.getOrNull(it) }
    }
    val charCount = remember(selectedIndices, selectableLines) {
        selectedCharacterCount(selectableLines, selectedIndices)
    }

    var previousSelectedCount by remember(request) { mutableIntStateOf(selectedLines.size) }
    val countDirection = remember(selectedLines.size) {
        val dir = if (selectedLines.size >= previousSelectedCount) 1 else -1
        previousSelectedCount = selectedLines.size
        dir
    }

    var pendingReplaceTarget by remember(request) { mutableStateOf<LyricsShareTapResult.RequiresReplace?>(null) }

    var showTranslation by remember(request) { mutableStateOf(SettingsLibrary.NowPlayingTranslation) }
    var showPhonetic by remember(request) { mutableStateOf(SettingsLibrary.LyricShowPhonetic) }

    val fontWeight = remember(SettingsLibrary.LyricFontWeight) {
        parseLyricFontWeight(SettingsLibrary.LyricFontWeight)
    }
    val fontFamily = remember(SettingsLibrary.LyricCustomFontPath, fontWeight) {
        LyricCustomFontManager.resolveFontFamily(
            customPath = SettingsLibrary.LyricCustomFontPath,
            weight = fontWeight,
        )
    }

    val ultraHdrEnabled = SettingsLibrary.LyricsShareUltraHdr
    val highResolution = SettingsLibrary.LyricsShareHighRes
    val posterFormat = lyricsShareImageFormat(ultraHdrEnabled, Build.VERSION.SDK_INT)

    val savedMsg = stringResource(R.string.lyrics_share_saved)
    val copiedMsg = stringResource(R.string.lyrics_share_copied)
    val errorMsg = stringResource(R.string.lyrics_share_error)
    val filenamePattern = stringResource(R.string.lyrics_share_filename, System.currentTimeMillis())

    var pendingDocument by remember { mutableStateOf<CompletableDeferred<Uri?>?>(null) }
    val saveDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(posterFormat.mimeType)
    ) { uri ->
        pendingDocument?.complete(uri)
    }

    val foreground = if (isDark) Color(0xFFF5F5F7) else Color(0xFF1D1D1F)
    val mutedForeground = foreground.copy(alpha = 0.54f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (!isTabletCentered) Modifier.navigationBarsPadding() else Modifier),
    ) {
        if (!isTabletCentered) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(headerDragModifier)
                    .padding(top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(foreground.copy(alpha = 0.18f)),
                )
            }
        }

        AnimatedContent(
            targetState = step,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
            transitionSpec = {
                val direction = if (targetState == LyricsShareStep.PREVIEW) 1 else -1
                val slideSpec = spring(
                    dampingRatio = 0.92f,
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = IntOffset.VisibilityThreshold,
                )
                (slideInHorizontally(slideSpec) { it * direction / 3 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(slideSpec) { -it * direction / 5 } + fadeOut(tween(150)))
            },
            label = "lyricsShareStepTransition",
        ) { currentStep ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (currentStep == LyricsShareStep.PREVIEW) {
                            val pull = backPull()
                            translationX = size.width * 0.28f * pull
                            alpha = 1f - 0.35f * pull
                        }
                    },
            ) {
                when (currentStep) {
                    LyricsShareStep.SELECTING -> {
                        LyricsSelectionStep(
                            selectableLines = selectableLines,
                            initialLineIndex = initialLineIndex,
                            selectedIndices = selectedIndices,
                            selectedCount = selectedLines.size,
                            countDirection = countDirection,
                            charCount = charCount,
                            listState = listState,
                            artworkPainter = artworkPainter,
                            selectionBitmap = backdrop.selectionBitmap,
                            showTranslationPreview = showTranslation,
                            isDark = isDark,
                            foreground = foreground,
                            mutedForeground = mutedForeground,
                            headerDragModifier = headerDragModifier,
                            flyFinished = flyFinished,
                            staggerRevealProgress = staggerRevealProgress,
                            onInitialCardBoundsChanged = onInitialCardBoundsChanged,
                            onLineTap = { index ->
                                when (val result = resolveSelectionTap(selectableLines, selectedIndices, index)) {
                                    is LyricsShareTapResult.Updated -> {
                                        if (result.selectedIndices != selectedIndices) {
                                            Vibrator.tick(context)
                                            selectedIndices = result.selectedIndices
                                        }
                                    }
                                    is LyricsShareTapResult.RequiresReplace -> {
                                        Vibrator.tick(context)
                                        pendingReplaceTarget = result
                                    }
                                }
                            },
                            onLineLongPress = { index ->
                                val extended = extendSelectionRange(selectableLines, selectedIndices, index)
                                if (extended != selectedIndices) {
                                    Vibrator.click(context)
                                    selectedIndices = extended
                                }
                            },
                            onCopyText = {
                                val text = buildSharePlainText(
                                    selectedLines = selectedLines,
                                    title = request.title,
                                    artist = request.artist,
                                    includeTranslation = showTranslation,
                                )
                                if (text.isNotBlank()) {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Sonify Lyrics", text))
                                    Vibrator.click(context)
                                    onShowToast(copiedMsg)
                                }
                            },
                            onNextToPreview = {
                                Vibrator.click(context)
                                onStepChange(LyricsShareStep.PREVIEW)
                            },
                            onDismiss = onDismiss,
                        )
                    }

                    LyricsShareStep.PREVIEW -> {
                        LyricsPreviewStep(
                            selectedLines = selectedLines,
                            title = request.title,
                            artist = request.artist,
                            artworkPainter = artworkPainter,
                            backdrop = backdrop,
                            posterFormat = posterFormat,
                            ultraHdrEnabled = ultraHdrEnabled,
                            highResolution = highResolution,
                            showTranslation = showTranslation,
                            showPhonetic = showPhonetic,
                            fontFamily = fontFamily,
                            fontWeight = fontWeight,
                            fontScale = SettingsLibrary.LyricFontScale,
                            isDark = isDark,
                            foreground = foreground,
                            onToggleUltraHdr = {
                                Vibrator.tick(context)
                                SettingsLibrary.LyricsShareUltraHdr = !SettingsLibrary.LyricsShareUltraHdr
                            },
                            onToggleHighRes = {
                                Vibrator.tick(context)
                                SettingsLibrary.LyricsShareHighRes = !SettingsLibrary.LyricsShareHighRes
                            },
                            onToggleTranslation = {
                                Vibrator.tick(context)
                                showTranslation = !showTranslation
                            },
                            onTogglePhonetic = {
                                Vibrator.tick(context)
                                showPhonetic = !showPhonetic
                            },
                            onBack = { onStepChange(LyricsShareStep.SELECTING) },
                            onDismiss = onDismiss,
                            onSave = { bitmap, format, hdrMask ->
                                val destination = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                                    val deferred = CompletableDeferred<Uri?>()
                                    pendingDocument = deferred
                                    try {
                                        saveDocument.launch("$filenamePattern.${format.extension}")
                                        deferred.await()
                                    } finally {
                                        pendingDocument = null
                                    }
                                } else {
                                    null
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || destination != null) {
                                    val result = withContext(Dispatchers.IO) {
                                        if (destination == null) {
                                            saveLyricsShareToGallery(context, bitmap, format, hdrMask)
                                        } else {
                                            saveLyricsShareToDocument(context, bitmap, destination, format, hdrMask)
                                        }
                                    }
                                    result.fold(
                                        onSuccess = {
                                            Vibrator.click(context)
                                            onShowToast(savedMsg)
                                        },
                                        onFailure = {
                                            Log.e("LyricsShare", "Failed to save lyrics poster", it)
                                            onShowToast(errorMsg)
                                        },
                                    )
                                }
                            },
                            onShare = { bitmap, format, hdrMask ->
                                val result = withContext(Dispatchers.IO) {
                                    shareLyricsShareImage(context, bitmap, format, hdrMask)
                                }
                                result.onSuccess { uri ->
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = format.mimeType
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            clipData = ClipData.newRawUri("Sonify Lyrics", uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        val chooser = Intent.createChooser(intent, null)
                                        if (context !is Activity) {
                                            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(chooser)
                                    }.onFailure {
                                        Log.e("LyricsShare", "Failed to launch share chooser", it)
                                        onShowToast(errorMsg)
                                    }
                                }.onFailure {
                                    Log.e("LyricsShare", "Failed to prepare shared lyrics poster", it)
                                    onShowToast(errorMsg)
                                }
                            },
                            onCaptureError = { onShowToast(errorMsg) },
                        )
                    }
                }
            }
        }
    }

    pendingReplaceTarget?.let { replace ->
        val messageRes = when (replace.reason) {
            LyricsShareLimitReason.CHAR_LIMIT -> R.string.lyrics_share_replace_message_char
            LyricsShareLimitReason.LINE_LIMIT -> R.string.lyrics_share_replace_message_line
        }
        SonifyDialog(
            title = stringResource(R.string.lyrics_share_replace_title),
            message = stringResource(messageRes),
            positiveContent = stringResource(R.string.lyrics_share_replace_confirm),
            negativeContent = stringResource(android.R.string.cancel),
            onPositive = {
                Vibrator.click(context)
                selectedIndices = setOf(replace.targetIndex)
                pendingReplaceTarget = null
            },
            onNegative = { pendingReplaceTarget = null },
            onDismissRequest = { pendingReplaceTarget = null },
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        )
    }
}

/** 与 MochiSheetCloseButton 严格同规格的 44dp Apple 返回圆钮。 */
@Composable
private fun LyricsSheetBackButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val isDark = isFlamingoInDarkMode()
    val container = if (isDark) Color(0xFF2C2C2E) else Color.White
    val tint = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .size(SheetTopBarButtonSize)
            .mochiPressDeform()
            .clip(CircleShape)
            .background(container)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ios_back),
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(16.dp)
                .offset(x = (-1).dp),
        )
    }
}

@Composable
private fun LyricsSelectionStep(
    selectableLines: List<ISyncedLine>,
    initialLineIndex: Int,
    selectedIndices: Set<Int>,
    selectedCount: Int,
    countDirection: Int,
    charCount: Int,
    listState: LazyListState,
    artworkPainter: AsyncImagePainter,
    selectionBitmap: Bitmap?,
    showTranslationPreview: Boolean,
    isDark: Boolean,
    foreground: Color,
    mutedForeground: Color,
    headerDragModifier: Modifier,
    flyFinished: Boolean,
    staggerRevealProgress: () -> Float,
    onInitialCardBoundsChanged: (Rect) -> Unit,
    onLineTap: (Int) -> Unit,
    onLineLongPress: (Int) -> Unit,
    onCopyText: () -> Unit,
    onNextToPreview: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = AppAccentColors.onPrimaryFor(accent)
    val overscrollFling = rememberOverscrollFlingBehavior { listState }
    val selectionImageBitmap = remember(selectionBitmap) { selectionBitmap?.asImageBitmap() }
    val headerCoverShape = remember { ContinuousRoundedRectangle(11.dp) }

    var listTopInWindowPx by remember { mutableFloatStateOf(0f) }
    var listHeightPx by remember { mutableFloatStateOf(1f) }
    var listWidthPx by remember { mutableFloatStateOf(1f) }

    Column(Modifier.fillMaxSize()) {
        // Apple Music 风格顶栏：平滑圆角封面 + 滚动数字「已选择 N 行」+ 字符统计 + 原生 44dp 关闭按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier)
                .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(headerCoverShape)
                    .background(foreground.copy(alpha = 0.08f))
                    .border(
                        width = 0.5.dp,
                        color = foreground.copy(alpha = 0.12f),
                        shape = headerCoverShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (artworkPainter.state is AsyncImagePainter.State.Success) {
                    Image(
                        painter = artworkPainter,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        imageVector = CupertinoIcons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = mutedForeground,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(Modifier.width(13.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val countStyle = TextStyle(
                        color = foreground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.lyrics_share_selected_prefix),
                        style = countStyle,
                    )
                    MochiCounterText(
                        text = selectedCount.toString(),
                        direction = countDirection,
                        color = foreground,
                        style = countStyle,
                    )
                    Text(
                        text = stringResource(R.string.lyrics_share_selected_suffix),
                        style = countStyle,
                    )
                }
                val nearLimit = charCount >= (LyricsShareCharLimit * 0.9f).toInt()
                Text(
                    text = stringResource(R.string.lyrics_share_char_counter, charCount, LyricsShareCharLimit),
                    color = if (nearLimit) accent else mutedForeground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            MochiSheetCloseButton(
                onClick = onDismiss,
                contentDescription = stringResource(R.string.lyrics_share_close),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(foreground.copy(alpha = 0.08f)),
        )

        if (selectableLines.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.lyrics_share_empty),
                    color = mutedForeground,
                    fontSize = 15.sp,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        listTopInWindowPx = coords.positionInWindow().y
                        listWidthPx = coords.size.width.toFloat().coerceAtLeast(1f)
                        listHeightPx = coords.size.height.toFloat().coerceAtLeast(1f)
                    }
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val fadePx = 22.dp.toPx().coerceAtMost(size.height * 0.12f)
                        if (fadePx > 1f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black),
                                    startY = 0f,
                                    endY = fadePx,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startY = size.height - fadePx,
                                    endY = size.height,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .overScrollVertical(nestedScrollToParent = false),
                    flingBehavior = overscrollFling,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    itemsIndexed(
                        items = selectableLines,
                        key = { index, line -> "${line.start}-$index" },
                    ) { index, line ->
                        val isSelected = index in selectedIndices
                        val connectedTop = isSelected && (index - 1) in selectedIndices
                        val connectedBottom = isSelected && (index + 1) in selectedIndices
                        val isReachable = isSelected || canSelectLine(selectableLines, selectedIndices, index)
                        val isInitialTarget = index == initialLineIndex

                        val topGap by animateDpAsState(
                            targetValue = when {
                                index == 0 -> 0.dp
                                connectedTop -> 4.dp
                                else -> 10.dp
                            },
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            label = "lyricCardTopGap",
                        )

                        val distanceFromInitial = abs(index - initialLineIndex).coerceAtMost(6)
                        val itemRevealAlpha: () -> Float = {
                            if (isInitialTarget) {
                                if (flyFinished) 1f else 0f
                            } else {
                                val p = staggerRevealProgress()
                                val start = distanceFromInitial * 0.09f
                                ((p - start) / (1f - start).coerceAtLeast(0.22f)).coerceIn(0f, 1f)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = topGap)
                                .graphicsLayer {
                                    val r = itemRevealAlpha()
                                    alpha = r
                                    if (!isInitialTarget && r < 1f) {
                                        translationY = (1f - r) * 14.dp.toPx()
                                    }
                                },
                        ) {
                            AppleLyricSelectionCard(
                                text = line.shareText().trim(),
                                translation = if (showTranslationPreview) line.shareTranslation()?.trim() else null,
                                selected = isSelected,
                                connectedTop = connectedTop,
                                connectedBottom = connectedBottom,
                                reachable = isReachable,
                                isDark = isDark,
                                accent = accent,
                                selectionImage = selectionImageBitmap,
                                listTopInWindowPx = { listTopInWindowPx },
                                listWidthPx = { listWidthPx },
                                listHeightPx = { listHeightPx },
                                reportBounds = if (isInitialTarget && !flyFinished) onInitialCardBoundsChanged else null,
                                onClick = { onLineTap(index) },
                                onLongClick = { onLineLongPress(index) },
                            )
                        }
                    }
                }
            }
        }

        // 底部双按钮操作坞：严格 1:1 等宽对称、统一 50dp 高度 + Apple SF Symbols 图标
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(foreground.copy(alpha = 0.08f)),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val secondaryBg = foreground.copy(alpha = if (isDark) 0.11f else 0.08f)
            MochiButton(
                onClick = onCopyText,
                enabled = selectedCount > 0,
                style = MochiButtonStyle.Filled,
                colors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
                    container = secondaryBg,
                    content = foreground,
                ),
                cornerRadius = 16.dp,
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = CupertinoIcons.Outlined.DocOnDoc,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.lyrics_share_copy_text),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            MochiButton(
                onClick = onNextToPreview,
                enabled = selectedCount > 0,
                style = MochiButtonStyle.Filled,
                colors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
                    container = accent,
                    content = onAccent,
                ),
                cornerRadius = 16.dp,
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.lyrics_share_create_card),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppleLyricSelectionCard(
    text: String,
    translation: String?,
    selected: Boolean,
    connectedTop: Boolean,
    connectedBottom: Boolean,
    reachable: Boolean,
    isDark: Boolean,
    accent: Color,
    selectionImage: ImageBitmap?,
    listTopInWindowPx: () -> Float,
    listWidthPx: () -> Float,
    listHeightPx: () -> Float,
    reportBounds: ((Rect) -> Unit)?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val selectedProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "lyricCardSelected",
    )
    // Apple G2 平滑圆角动态融合：相邻两行同时选中时接触边从 18dp 弹簧收缩为 6dp
    val topRadius by animateDpAsState(
        targetValue = if (connectedTop) 6.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "lyricCardTopCorner",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (connectedBottom) 6.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "lyricCardBottomCorner",
    )
    val cardBaseColor by animateColorAsState(
        targetValue = when {
            isDark && reachable -> Color(0xFF2C2C2E)
            isDark -> Color(0xFF1E1E21)
            reachable -> Color.White
            else -> Color(0xFFE5E5EA)
        },
        animationSpec = tween(durationMillis = 200),
        label = "lyricCardBaseColor",
    )
    val unselectedTextColor by animateColorAsState(
        targetValue = when {
            isDark && reachable -> Color(0xFFF5F5F7)
            isDark -> Color(0xFFF5F5F7).copy(alpha = 0.28f)
            reachable -> Color(0xFF1D1D1F)
            else -> Color(0xFF1D1D1F).copy(alpha = 0.30f)
        },
        animationSpec = tween(durationMillis = 200),
        label = "lyricCardTextColor",
    )
    val mainTextColor = lerp(unselectedTextColor, Color.White, selectedProgress)
    val subTextColor = lerp(
        unselectedTextColor.copy(alpha = if (reachable) 0.58f else 0.24f),
        Color.White.copy(alpha = 0.78f),
        selectedProgress,
    )

    var cardTopInWindowPx by remember { mutableFloatStateOf(0f) }
    val cardShape = ContinuousRoundedRectangle(
        topStart = CornerSize(topRadius),
        topEnd = CornerSize(topRadius),
        bottomEnd = CornerSize(bottomRadius),
        bottomStart = CornerSize(bottomRadius),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .mochiPressDeform(scale = 0.975f, follow = 2.dp)
            .onGloballyPositioned { coords ->
                val pos = coords.positionInWindow()
                cardTopInWindowPx = pos.y
                reportBounds?.invoke(
                    Rect(
                        left = pos.x,
                        top = pos.y,
                        right = pos.x + coords.size.width,
                        bottom = pos.y + coords.size.height,
                    )
                )
            }
            .clip(cardShape)
            .drawBehind {
                drawRect(cardBaseColor)
                if (selectedProgress > 0.005f) {
                    val img = selectionImage
                    if (img != null) {
                        val vw = listWidthPx().coerceAtLeast(size.width)
                        val vh = listHeightPx().coerceAtLeast(size.height)
                        val relY = (cardTopInWindowPx - listTopInWindowPx()).coerceIn(-vh * 0.25f, vh)
                        val dstHeight = vh.coerceAtLeast(size.height * 2.4f)
                        drawImage(
                            image = img,
                            dstOffset = IntOffset(0, -relY.roundToInt()),
                            dstSize = IntSize(vw.roundToInt(), dstHeight.roundToInt()),
                            alpha = selectedProgress,
                        )
                    } else {
                        drawRect(
                            color = lerp(Color(0xFF3A3A44), accent, 0.35f),
                            alpha = selectedProgress,
                        )
                    }
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Checkbox,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 18.dp, vertical = 15.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = text,
                color = mainTextColor,
                fontSize = 19.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                style = TextStyle(
                    shadow = if (selectedProgress > 0.15f) {
                        Shadow(
                            color = Color.Black.copy(alpha = 0.24f * selectedProgress),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 4f,
                        )
                    } else {
                        null
                    },
                ),
            )
            if (!translation.isNullOrBlank()) {
                Text(
                    text = translation,
                    color = subTextColor,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun LyricsPreviewStep(
    selectedLines: List<ISyncedLine>,
    title: String,
    artist: String,
    artworkPainter: AsyncImagePainter,
    backdrop: LyricsShareBackdrop,
    posterFormat: LyricsShareImageFormat,
    ultraHdrEnabled: Boolean,
    highResolution: Boolean,
    showTranslation: Boolean,
    showPhonetic: Boolean,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    fontWeight: Int,
    fontScale: Float,
    isDark: Boolean,
    foreground: Color,
    onToggleUltraHdr: () -> Unit,
    onToggleHighRes: () -> Unit,
    onToggleTranslation: () -> Unit,
    onTogglePhonetic: () -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onSave: suspend (Bitmap, LyricsShareImageFormat, Bitmap?) -> Unit,
    onShare: suspend (Bitmap, LyricsShareImageFormat, Bitmap?) -> Unit,
    onCaptureError: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val captureController = rememberLyricsShareCaptureController()
    val maskCaptureController = rememberLyricsShareCaptureController()
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = AppAccentColors.onPrimaryFor(accent)
    val previewShadowShape = remember { ContinuousRoundedRectangle(24.dp) }

    val unknownTitle = stringResource(R.string.lyrics_share_unknown_title)
    val unknownArtist = stringResource(R.string.lyrics_share_unknown_artist)

    val backdropPainter = remember(backdrop.posterBitmap) {
        backdrop.posterBitmap?.let { BitmapPainter(it.asImageBitmap()) }
    }
    val footerBackdropPainter = remember(backdrop.footerBitmap) {
        backdrop.footerBitmap?.let { BitmapPainter(it.asImageBitmap()) }
    }

    val hdrPreviewEnabled = Build.VERSION.SDK_INT >= 34 &&
        posterFormat == LyricsShareImageFormat.ULTRA_HDR_JPEG &&
        LyricHdr.supported

    var exporting by remember { mutableStateOf(false) }
    val latestSettled by rememberUpdatedState(backdrop.settled)

    fun triggerExport(share: Boolean) {
        if (exporting || !backdrop.settled) return
        exporting = true
        scope.launch {
            try {
                val captured = captureController.capture { latestSettled }.asAndroidBitmap()
                val hdrMask = if (posterFormat == LyricsShareImageFormat.ULTRA_HDR_JPEG) {
                    maskCaptureController.capture { latestSettled }.asAndroidBitmap()
                } else {
                    null
                }
                if (share) onShare(captured, posterFormat, hdrMask)
                else onSave(captured, posterFormat, hdrMask)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Log.e("LyricsShare", "Poster capture failed", error)
                onCaptureError()
            } finally {
                exporting = false
            }
        }
    }

    val hasTranslation = remember(selectedLines) {
        selectedLines.any { !it.shareTranslation().isNullOrBlank() }
    }
    val hasPhonetic = remember(selectedLines) {
        selectedLines.any { !it.sharePhonetic().isNullOrBlank() }
    }

    Column(Modifier.fillMaxSize()) {
        // 顶栏：左侧原生 44dp Apple 返回键 + 居中标题 + 右侧原生 44dp 圆形关闭键
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LyricsSheetBackButton(
                onClick = onBack,
                contentDescription = stringResource(R.string.lyrics_share_back),
            )

            Text(
                text = stringResource(R.string.lyrics_share_preview_title),
                modifier = Modifier.weight(1f),
                color = foreground,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            MochiSheetCloseButton(
                onClick = onDismiss,
                contentDescription = stringResource(R.string.lyrics_share_close),
            )
        }

        // 中部海报卡片自适应视口（G2 平滑圆角投影壳）
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.shadow(
                    elevation = if (isDark) 24.dp else 18.dp,
                    shape = previewShadowShape,
                    ambientColor = Color.Black.copy(alpha = 0.28f),
                    spotColor = Color.Black.copy(alpha = 0.28f),
                ),
            ) {
                Layout(
                    content = {
                        CompositionLocalProvider(
                            LocalDensity provides Density(
                                density = lyricsShareExportDensity(highResolution),
                                fontScale = 1f,
                            )
                        ) {
                            Box {
                                if (posterFormat == LyricsShareImageFormat.ULTRA_HDR_JPEG) {
                                    LyricsShareCapturable(
                                        controller = maskCaptureController,
                                        renderToScreen = false,
                                    ) {
                                        LyricsShareCard(
                                            selectedLines = selectedLines,
                                            title = title,
                                            artist = artist,
                                            artworkPainter = artworkPainter,
                                            backdropPainter = backdropPainter,
                                            footerBackdropPainter = footerBackdropPainter,
                                            posterFormat = posterFormat,
                                            unknownTitle = unknownTitle,
                                            unknownArtist = unknownArtist,
                                            showTranslation = showTranslation,
                                            showPhonetic = showPhonetic,
                                            fontFamily = fontFamily,
                                            fontWeight = fontWeight,
                                            fontScale = fontScale,
                                            hdrPreviewActive = false,
                                            maskOnly = true,
                                        )
                                    }
                                }

                                val cardContent: @Composable (Boolean) -> Unit = { liveHdr ->
                                    LyricsShareCard(
                                        selectedLines = selectedLines,
                                        title = title,
                                        artist = artist,
                                        artworkPainter = artworkPainter,
                                        backdropPainter = backdropPainter,
                                        footerBackdropPainter = footerBackdropPainter,
                                        posterFormat = posterFormat,
                                        unknownTitle = unknownTitle,
                                        unknownArtist = unknownArtist,
                                        showTranslation = showTranslation,
                                        showPhonetic = showPhonetic,
                                        fontFamily = fontFamily,
                                        fontWeight = fontWeight,
                                        fontScale = fontScale,
                                        hdrPreviewActive = liveHdr,
                                        maskOnly = false,
                                    )
                                }

                                LyricsShareCapturable(
                                    controller = captureController,
                                    renderToScreen = !hdrPreviewEnabled,
                                ) { cardContent(false) }

                                if (hdrPreviewEnabled) {
                                    cardContent(true)
                                }
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val exportWidth = lyricsShareExportWidth(highResolution)
                    val card = measurables.single().measure(Constraints.fixedWidth(exportWidth))
                    val scale = lyricsSharePreviewScale(
                        availableWidth = constraints.maxWidth,
                        posterWidth = card.width,
                        availableHeight = constraints.maxHeight,
                        posterHeight = card.height,
                    )
                    val width = constraints.constrainWidth(lyricsSharePreviewSize(card.width, scale))
                    val height = constraints.constrainHeight(lyricsSharePreviewSize(card.height, scale))
                    layout(width, height) {
                        card.placeWithLayer(0, 0) {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = scale
                            scaleY = scale
                        }
                    }
                }
            }

            if (!backdrop.settled || exporting) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    MochiActivityIndicator(size = 22.dp, color = Color.White)
                }
            }
        }

        // 卡片下方紧凑小胶囊开关条：统一 34dp 高度、全部配备 Apple SF Symbols 图标
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewOptionPill(
                label = if (highResolution) {
                    stringResource(R.string.lyrics_share_res_2k)
                } else {
                    stringResource(R.string.lyrics_share_res_1080p)
                },
                vectorIcon = CupertinoIcons.Outlined.Photo,
                active = highResolution,
                enabled = !exporting,
                isDark = isDark,
                foreground = foreground,
                accent = accent,
                onAccent = onAccent,
                onClick = onToggleHighRes,
            )

            if (Build.VERSION.SDK_INT >= 34) {
                PreviewOptionPill(
                    label = if (ultraHdrEnabled) {
                        stringResource(R.string.lyrics_share_format_hdr)
                    } else {
                        stringResource(R.string.lyrics_share_format_png)
                    },
                    vectorIcon = CupertinoIcons.Outlined.Sparkles,
                    active = ultraHdrEnabled,
                    enabled = !exporting,
                    isDark = isDark,
                    foreground = foreground,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = onToggleUltraHdr,
                )
            }

            if (hasTranslation) {
                PreviewOptionPill(
                    label = stringResource(R.string.lyrics_share_toggle_translation),
                    drawableIconRes = R.drawable.ic_translate_glyph,
                    active = showTranslation,
                    enabled = !exporting,
                    isDark = isDark,
                    foreground = foreground,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = onToggleTranslation,
                )
            }

            if (hasPhonetic) {
                PreviewOptionPill(
                    label = stringResource(R.string.lyrics_share_toggle_phonetic),
                    vectorIcon = CupertinoIcons.Outlined.Character,
                    active = showPhonetic,
                    enabled = !exporting,
                    isDark = isDark,
                    foreground = foreground,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = onTogglePhonetic,
                )
            }
        }

        // 底部保存 / 分享主操作栏：严格 1:1 等宽、50dp 高度 + Apple SF Symbols 图标
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val secondaryBg = foreground.copy(alpha = if (isDark) 0.11f else 0.08f)
            MochiButton(
                onClick = { triggerExport(share = false) },
                enabled = backdrop.settled && !exporting,
                style = MochiButtonStyle.Filled,
                colors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
                    container = secondaryBg,
                    content = foreground,
                ),
                cornerRadius = 16.dp,
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_save_apple),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.lyrics_share_save),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            MochiButton(
                onClick = { triggerExport(share = true) },
                enabled = backdrop.settled && !exporting,
                style = MochiButtonStyle.Filled,
                colors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
                    container = accent,
                    content = onAccent,
                ),
                cornerRadius = 16.dp,
                minHeight = 50.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.lyrics_share_share),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PreviewOptionPill(
    label: String,
    vectorIcon: ImageVector? = null,
    @DrawableRes drawableIconRes: Int? = null,
    active: Boolean,
    enabled: Boolean,
    isDark: Boolean,
    foreground: Color,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (active) accent else foreground.copy(alpha = if (isDark) 0.11f else 0.08f),
        animationSpec = tween(180),
        label = "previewOptionPillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) onAccent else foreground.copy(alpha = 0.84f),
        animationSpec = tween(180),
        label = "previewOptionPillContent",
    )
    Row(
        modifier = Modifier
            .height(34.dp)
            .mochiPressDeform(scale = 0.94f, follow = 1.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (vectorIcon != null) {
            Icon(
                imageVector = vectorIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
        } else if (drawableIconRes != null) {
            Icon(
                painter = painterResource(drawableIconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
