@file:Suppress("DEPRECATION")

package yos.music.player.ui.pages

import android.graphics.RenderEffect as AndroidRenderEffect
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick as onSemanticsClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.MediaController.mediaControl
import yos.music.player.code.MediaController.musicPlaying
import yos.music.player.code.MediaController.playingMusicList
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.code.utils.player.QueueAutoplayController
import yos.music.player.code.utils.player.QueueDisplayEntry
import yos.music.player.code.utils.player.buildQueueDisplayEntries
import yos.music.player.code.utils.player.reorderShuffleOrder
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.listentogether.toPlayableYosMediaItem
import yos.music.player.data.listentogether.toRoomSong
import yos.music.player.ui.pages.listentogether.AnimatedWaveformBars
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.LiquidDropdownColumn
import yos.music.player.ui.widgets.basic.LiquidDropdownLayout
import yos.music.player.ui.widgets.basic.LiquidDropdownProgress
import yos.music.player.ui.widgets.basic.LiquidDropdownRow
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.OptionDialog
import yos.music.player.ui.widgets.basic.ShadowImageWithCache
import yos.music.player.ui.widgets.basic.SongNameField
import yos.music.player.ui.widgets.basic.SongSwipeActionsRow
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.ui.widgets.basic.SonifyDialogTextField
import yos.music.player.ui.widgets.basic.copySongName
import yos.music.player.ui.widgets.basic.liquidDropdownAnchorFollow
import yos.music.player.ui.widgets.basic.liquidDropdownHeightCap
import yos.music.player.ui.widgets.basic.rememberLiquidDropdownFollowState
import yos.music.player.ui.widgets.dropdown.DropdownPanelDragSelectState
import yos.music.player.ui.widgets.dropdown.LocalMenuEntryAutoNavigateDelayMillis
import yos.music.player.ui.widgets.dropdown.SonifyCascadingSubmenuHeader
import yos.music.player.ui.widgets.dropdown.SonifyCascadingSubmenuOverlay
import yos.music.player.ui.widgets.dropdown.cascadingSourceRowBounds
import yos.music.player.ui.widgets.dropdown.dropdownTriggerGesture
import yos.music.player.ui.widgets.dropdown.rememberDropdownTriggerGestureState
import yos.music.player.ui.widgets.dropdown.rememberSonifyCascadingState
import yos.music.player.ui.widgets.effects.overlayEffect
import yos.music.player.ui.widgets.mochi.LocalMochiToast
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private val QueueRowHeightDp = 56.dp
private val QueueTrailingIconColor = Color.White.copy(alpha = 0.36f)
private val QueueRowShapeLocal = RoundedCornerShape(12.dp)
private val QueueDestructiveRed = Color(0xFFFF453A)
private val QueueNoFontPaddingStyle = PlatformTextStyle(includeFontPadding = false)
private val QueueMenuPanelWidth = 224.dp

/** 队列「更多」菜单的二级级联子段落。 */
private enum class QueueMenuSection { Sort }

/** 兼容入口：保留既有 `PlayingList(...)` 调用签名（含 Demo 页等），统一转交新版 [PlayerQueuePage]。 */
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
    PlayerQueuePage(
        shuffleModeEnabledLambda = shuffleModeEnabledLambda,
        shuffleModeOnChanged = shuffleModeOnChanged,
        repeatModeLambda = repeatModeLambda,
        repeatModeOnChanged = repeatModeOnChanged,
        thisMusicPlayingLambda = thisMusicPlayingLambda,
        heightFraction = heightFraction,
        modifier = modifier,
        active = active,
        selected = active,
        inlineCurrent = false,
    )
}

/**
 * 播放页待播队列页（深度对标 MeiloX-2.0.1 `PlayerQueuePage` + Apple Music 风格）：
 * - 顶部 4 颗模式胶囊（随机 / 循环 / 自动连播 ∞ / 自动混音），选中态白底镂空反色；
 * - 支持内联当前歌曲头（竖屏经典顶栏模式随队列上滑收起、下拉看「历史记录 + 清除」、三档回弹吸附）；
 * - 随机播放不再隐藏队列，直接展示播放器真实随机顺序且支持拖拽改序；
 * - 每首待播歌曲右侧常驻 `≡` 拖拽排序把手（常态即拖），同时保留左滑移除 + 撤销 Toast、
 *   行长按玻璃菜单「从队列移除」，以及 `...` 队列菜单（全部喜欢 / 存为歌单 / 排序 / 批量编辑）；
 * - 兼容「一起听」房间歌单、底部信息栏歌词排版与平板/手机横屏布局。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerQueuePage(
    shuffleModeEnabledLambda: () -> Boolean,
    shuffleModeOnChanged: (Boolean) -> Unit,
    repeatModeLambda: () -> Int,
    repeatModeOnChanged: (Int) -> Unit,
    thisMusicPlayingLambda: () -> YosMediaItem?,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 26.dp,
    heightFraction: Float = 1f,
    active: Boolean = true,
    selected: Boolean = active,
    inlineCurrent: Boolean = false,
    landscapeHeader: Boolean = false,
    currentHeaderHeight: Dp = 70.dp,
    bottomContentPadding: Dp = 44.dp,
    /**
     * 叶子级淡入淡出透明度（0..1）：直接喂给每个 `.overlayEffect { ... }` 与非叠亮叶子，
     * 避免在外层宿主挂 `alpha < 1f` 离屏缓冲而破坏 `BlendMode.Plus`（杜绝动画途中变暗、结束闪亮）。
     */
    contentAlpha: () -> Float = { 1f },
    currentHeader: (@Composable () -> Unit)? = null,
    onHeaderPositionChanged: (State<PlayerQueueHeaderPosition>) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val queueScope = rememberCoroutineScope()
    val mochiToast = LocalMochiToast.current

    val showInlineHeaderBar = inlineCurrent && currentHeader != null && !landscapeHeader
    val visualCoverHeightPx = with(density) { (if (showInlineHeaderBar) currentHeaderHeight else 1.dp).toPx() }
    val coverSlotFallbackPx = with(density) { (if (showInlineHeaderBar) currentHeaderHeight + 16.dp else 1.dp).toPx() }
    val historyGap = if (landscapeHeader || !showInlineHeaderBar) 6.dp else PlayerQueueHistoryGap
    val historyGapPx = with(density) { historyGap.toPx() }
    val rowHeightPx = with(density) { QueueRowHeightDp.roundToPx().toFloat() }
    val snapDirectionThresholdPx = with(density) { 8.dp.toPx() }
    val reportHeaderPosition by rememberUpdatedState(onHeaderPositionChanged)

    // 房间一起听态
    val roomSession = ListenTogetherObject.activeSession?.takeIf { !it.closed }
    val inRoom = roomSession != null
    @Suppress("UNUSED_VARIABLE")
    val roomTick = if (inRoom) ListenTogetherObject.sessionTick else 0L
    val roomPlaylist = roomSession?.playlist.orEmpty()

    // 播放模式状态
    val shuffleEnabled = shuffleModeEnabledLambda()
    val repeatMode = repeatModeLambda()
    val fmEnabled = MediaController.isFmQueue.value
    val autoplayEnabled = QueueAutoplayController.enabled.value && !inRoom && !fmEnabled
    val autoplayStartKey = QueueAutoplayController.autoplayStartKey.value
    val autoMixEnabled = SettingsLibrary.isAutoMixActive()
    val queueTitle = MediaController.queueTitle.value

    // 首次进入播放列表的「播放模式」介绍卡片
    var showModesIntro by remember { mutableStateOf(false) }
    LaunchedEffect(active, selected, inRoom, SettingsLibrary.QueueModesIntroDismissed) {
        showModesIntro = false
        if (active && selected && !inRoom && !SettingsLibrary.QueueModesIntroDismissed) {
            delay(420)
            showModesIntro = true
        }
    }
    val dismissModesIntro: () -> Unit = {
        showModesIntro = false
        SettingsLibrary.QueueModesIntroDismissed = true
    }

    // 队列数据与真实顺序（顺序 & 随机模式统一可读！）
    val rawQueueItems = playingMusicList.value ?: emptyList()
    val orderVersion = MediaController.queueOrderVersion.intValue
    val currentRawIdx = MediaController.currentRawIndex.intValue
    val currentPlaying = thisMusicPlayingLambda() ?: musicPlaying.value

    val entries: List<QueueDisplayEntry> = remember(
        inRoom,
        roomPlaylist,
        rawQueueItems,
        orderVersion,
        shuffleEnabled,
        currentPlaying,
    ) {
        if (inRoom && roomPlaylist.isNotEmpty()) {
            val curRoom = currentPlaying?.toRoomSong()
            val mapped = roomPlaylist.map { song ->
                val playable = song.toPlayableYosMediaItem()
                if (currentPlaying != null && curRoom != null && curRoom.hash.isNotEmpty() && song.sameAs(curRoom)) {
                    currentPlaying.copy(
                        title = currentPlaying.title?.takeIf { it.isNotBlank() } ?: playable.title,
                        artists = currentPlaying.artists?.takeIf { it.isNotBlank() } ?: playable.artists,
                        thumb = currentPlaying.thumb ?: playable.thumb,
                    )
                } else {
                    playable
                }
            }
            buildQueueDisplayEntries(mapped, mapped.indices.toList())
        } else {
            val order = MediaController.currentPlaybackOrder()
            buildQueueDisplayEntries(rawQueueItems, order)
        }
    }

    val currentQueueIndex = remember(entries, currentRawIdx, currentPlaying, inRoom) {
        if (entries.isEmpty()) -1
        else if (!inRoom && currentRawIdx in rawQueueItems.indices) {
            val byRaw = entries.indexOfFirst { it.rawIndex == currentRawIdx }
            if (byRaw >= 0 && (currentPlaying?.mediaId == null || entries[byRaw].item.mediaId == currentPlaying.mediaId)) {
                byRaw
            } else if (currentPlaying?.mediaId != null) {
                entries.indexOfFirst { it.item.mediaId == currentPlaying.mediaId }.takeIf { it >= 0 } ?: byRaw
            } else {
                byRaw
            }
        } else if (currentPlaying?.mediaId != null) {
            entries.indexOfFirst { it.item.mediaId == currentPlaying.mediaId }
        } else if (currentPlaying != null) {
            entries.indexOfFirst { it.item == currentPlaying }
        } else {
            -1
        }
    }
    val currentEntry = entries.getOrNull(currentQueueIndex)

    val historyEntries = remember(entries, currentQueueIndex, inRoom) {
        if (inRoom || currentQueueIndex <= 0) emptyList()
        else entries.subList(0, currentQueueIndex)
    }
    val upcomingEntries = remember(entries, currentQueueIndex, inRoom) {
        if (inRoom) entries
        else if (currentQueueIndex >= 0) entries.subList((currentQueueIndex + 1).coerceAtMost(entries.size), entries.size)
        else entries
    }
    val upcomingEntryIndices = remember(upcomingEntries) {
        upcomingEntries.mapIndexed { index, entry -> entry.key to index }.toMap()
    }
    val historyEntryIndices = remember(historyEntries) {
        historyEntries.mapIndexed { index, entry -> entry.key to index }.toMap()
    }
    val autoplayQueueIndex = remember(entries, autoplayStartKey) {
        if (autoplayStartKey == null) -1 else entries.indexOfFirst { it.key == autoplayStartKey }
    }
    val autoplaySectionIndex = remember(autoplayEnabled, currentQueueIndex, autoplayQueueIndex, upcomingEntries.size) {
        if (autoplayEnabled && autoplayQueueIndex >= 0) {
            playerQueueAutoplaySectionIndex(
                currentQueueIndex = currentQueueIndex,
                autoplayQueueIndex = autoplayQueueIndex,
                displayedCount = upcomingEntries.size,
                inlineCurrent = true,
            )
        } else {
            upcomingEntries.size
        }
    }
    val showAutoplayHeader = !inRoom && autoplayEnabled && autoplayQueueIndex >= 0

    // 批量编辑 & 菜单 & 弹窗状态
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
                delay(360)
                editControlsHold = false
            }
        }
    }
    val editControlsMounted = !inRoom && (editMode || editControlsHold)
    var showQueueMenu by remember { mutableStateOf(false) }
    var queueMenuAnchorBounds by remember { mutableStateOf(IntRect.Zero) }
    val queueMenuAnchorCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val queueMenuDragSelect = remember { DropdownPanelDragSelectState() }
    val queueMenuFollow = rememberLiquidDropdownFollowState(active = showQueueMenu)
    val updateQueueMenuAnchorBounds: (LayoutCoordinates) -> Unit = { coords ->
        if (coords.isAttached) {
            val pos = coords.positionInWindow()
            val next = IntRect(
                left = pos.x.roundToInt(),
                top = pos.y.roundToInt(),
                right = (pos.x + coords.size.width).roundToInt(),
                bottom = (pos.y + coords.size.height).roundToInt(),
            )
            if (next != queueMenuAnchorBounds) {
                queueMenuAnchorBounds = next
            }
        }
    }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var confirmLikeAll by remember { mutableStateOf(false) }
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    var savePlaylistName by remember { mutableStateOf("") }
    var savePlaylistBusy by remember { mutableStateOf(false) }
    var likeAllBusy by remember { mutableStateOf(false) }

    // 行长按「从队列移除」玻璃菜单
    var rowMenuEntry by remember { mutableStateOf<QueueDisplayEntry?>(null) }
    var rowMenuAnchorBounds by remember { mutableStateOf(IntRect.Zero) }
    var rowMenuOpen by remember { mutableStateOf(false) }

    // 拖拽排序与落位回弹状态（常态下直接长按右侧 ≡ 即可拖拽，不需进入编辑模式）
    var dragGeometry by remember { mutableStateOf<QueueDragGeometryState?>(null) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragActive by remember { mutableStateOf(false) }
    var dragLatched by remember { mutableStateOf(false) }
    var settlingKey by remember { mutableStateOf<String?>(null) }
    var dragCommitTargetTopPx by remember { mutableFloatStateOf(0f) }
    val settleOffsetY = remember { Animatable(0f) }
    val settleScale = remember { Animatable(1f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dragMaskFrame by remember { mutableIntStateOf(0) }
    val itemHeightPx = remember { mutableIntStateOf(0) }
    val displayGeometry = dragGeometry?.takeIf { g ->
        dragKey != null && upcomingEntries.getOrNull(g.fromIndex)?.key == dragKey
    }

    fun clearSettle() {
        settleJob?.cancel()
        settleJob = null
        settlingKey = null
        queueScope.launch(start = CoroutineStart.UNDISPATCHED) {
            settleOffsetY.snapTo(0f)
            settleScale.snapTo(1f)
        }
    }

    fun clearDrag() {
        dragActive = false
        dragLatched = false
        dragGeometry = null
        dragKey = null
    }

    fun toggleSelect(entry: QueueDisplayEntry) {
        if (entry.key in selectedIds) selectedIds.remove(entry.key) else selectedIds.add(entry.key)
    }

    fun removeSingleEntry(entry: QueueDisplayEntry) {
        if (inRoom) return
        val currentList = playingMusicList.value.orEmpty()
        if (currentList.size <= 1) {
            Toast.makeText(context, R.string.queue_cannot_remove_last, Toast.LENGTH_SHORT).show()
            return
        }
        val removedIndex = entry.rawIndex
        val removedSong = entry.item
        val songTitle = removedSong.title ?: defaultTitle
        queueScope.launch { MediaController.removeQueueItems(listOf(removedIndex)) }
        mochiToast?.show(
            title = context.getString(R.string.swipe_toast_removed_queue),
            subtitle = songTitle,
            icon = { _ ->
                Icon(
                    painter = painterResource(R.drawable.ic_song_menu_trash),
                    contentDescription = null,
                    tint = QueueDestructiveRed,
                    modifier = Modifier.size(19.dp),
                )
            },
            durationMillis = 3600L,
            actionLabel = context.getString(R.string.swipe_action_undo),
            onAction = {
                queueScope.launch { MediaController.insertQueueItem(removedIndex, removedSong) }
                mochiToast.show(
                    title = context.getString(R.string.swipe_toast_restored),
                    subtitle = songTitle,
                )
            },
        )
    }

    // 列表几何与动效状态
    val listState = rememberLazyListState()
    val isListDragged by listState.interactionSource.collectIsDraggedAsState()
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var measuredHeaderHeightPx by remember { mutableIntStateOf(0) }
    var controlsHeadingHeightPx by remember { mutableIntStateOf(0) }
    var historyHeadingHeightPx by remember { mutableIntStateOf(0) }
    var autoplayHeadingHeightPx by remember { mutableIntStateOf(0) }
    var emptyHistoryPaddingPx by remember { mutableFloatStateOf(0f) }
    var rowsTransition by remember { mutableStateOf<QueueRowsTransition?>(null) }

    var initialScrollPending by remember { mutableStateOf(true) }
    var wasQueueSelected by remember { mutableStateOf(false) }
    var automaticScrollInProgress by remember { mutableStateOf(false) }
    var selectedHeaderAlignmentKey by remember { mutableStateOf<String?>(null) }
    var selectedHeaderCollapsed by remember { mutableStateOf(false) }
    var pendingHeaderAlignmentKey by remember { mutableStateOf<String?>(null) }
    var pendingHeaderAlignmentAnimated by remember { mutableStateOf(false) }
    var pendingHeaderCollapsed by remember { mutableStateOf(false) }
    var queueContentRevision by remember { mutableIntStateOf(0) }
    val renderedContentRevision = queueContentRevision

    val showHistorySection = !inRoom && (historyEntries.isNotEmpty() || emptyHistoryPaddingPx > 0f)
    val currentHeaderIndex = if (inRoom) 0 else historyEntries.size + if (showHistorySection) 4 else 2
    val historyHeightPx = historyHeadingHeightPx + historyEntries.size * rowHeightPx + historyGapPx
    val inlineHeaderHeightPx = if (!inRoom && currentEntry != null) {
        measuredHeaderHeightPx.takeIf { it > 0 }?.toFloat() ?: coverSlotFallbackPx
    } else 0f
    val inlineContentHeightPx = inlineHeaderHeightPx + controlsHeadingHeightPx +
        upcomingEntries.size * rowHeightPx + (if (showAutoplayHeader) autoplayHeadingHeightPx.toFloat() else 0f)

    val headerScrolledOut by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.any {
                (it.key == PlayerQueueCurrentHeaderKey && it.offset < 0) ||
                    (it.key == PlayerQueueUpcomingControlsKey && it.offset <= 0)
            }
        }
    }
    val tailHeightPx = if (!inRoom) {
        ceil(
            playerQueueTailHeight(
                viewportHeight = viewportSize.height.toFloat(),
                contentHeight = inlineContentHeightPx,
                rowHeight = rowHeightPx,
                bottomContentPadding = with(density) { bottomContentPadding.toPx() },
                coverHeight = inlineHeaderHeightPx,
                keepHeaderCollapsed = headerScrolledOut || (pendingHeaderAlignmentKey != null && pendingHeaderCollapsed),
            ).toDouble(),
        ).toInt()
    } else with(density) { bottomContentPadding.roundToPx() }

    val initialLayoutReady = viewportSize.height > 0 &&
        (inRoom || !showInlineHeaderBar || measuredHeaderHeightPx > 0) &&
        (controlsHeadingHeightPx > 0 || inlineHeaderHeightPx >= viewportSize.height)

    val headerAnchor = rememberPlayerQueueHeaderAnchor(
        listState = listState,
        currentKey = currentEntry?.key,
        enabled = active && !inRoom && !initialScrollPending,
        historyTailKey = entries.getOrNull(currentQueueIndex - 1)?.key,
        historyGap = historyGapPx,
        contentRevision = renderedContentRevision,
    )

    // 上下双向弹性越界回弹（复用全局 iOS 抛物线阻尼 overScrollVertical + 惯性撞边回弹）
    var overscrollOffsetPx by remember { mutableFloatStateOf(0f) }
    var viewportCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val onUserScrollNow = rememberUpdatedState {
        if (active && !inRoom) {
            selectedHeaderAlignmentKey = null
            pendingHeaderAlignmentKey = null
            initialScrollPending = false
        }
    }
    // 挂在 overScrollVertical 内侧，仅观察用户滚动与实际列表消费增量，不拦截越界回弹
    val queueScrollObserver = remember(headerAnchor) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    onUserScrollNow.value()
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                headerAnchor.onScroll(consumed.y)
                return Offset.Zero
            }
        }
    }

    // 非活跃或切入房间时清理编辑与弹窗状态
    LaunchedEffect(inRoom, active) {
        if (inRoom || !active) {
            editMode = false
            clearDrag()
            clearSettle()
            selectedIds.clear()
            showQueueMenu = false
            confirmBulkDelete = false
            rowMenuOpen = false
        }
    }

    fun startDropSettle(
        key: String,
        initialOffsetY: Float,
        targetSlotTop: Float,
        fromScale: Float = 1.022f,
    ) {
        settleJob?.cancel()
        settlingKey = key
        dragCommitTargetTopPx = targetSlotTop
        val maxDelta = (itemHeightPx.intValue.takeIf { it > 0 }?.toFloat() ?: rowHeightPx) * 2f
        val clampedDelta = initialOffsetY.coerceIn(-maxDelta, maxDelta)
        settleJob = queueScope.launch(start = CoroutineStart.UNDISPATCHED) {
            settleOffsetY.snapTo(clampedDelta)
            settleScale.snapTo(fromScale)
            val offsetAnim = launch {
                settleOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 560f,
                    ),
                )
            }
            val scaleAnim = launch {
                settleScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 560f,
                    ),
                )
            }
            offsetAnim.join()
            scaleAnim.join()
            if (settlingKey == key) {
                settlingKey = null
            }
        }
    }

    // 拖拽落定提交（顺序模式走 moveQueueItem，随机模式走 setShuffleOrder，松手顺滑弹簧落位）
    fun commitDrag(viewportStartPx: Int, viewportEndPx: Int) {
        val geometry = dragGeometry ?: run {
            clearDrag()
            return
        }
        val key = dragKey
        val itemHeight = itemHeightPx.intValue
        dragActive = false
        val clampedTop = QueueDragMath.clampDraggedTop(
            draggedTopPx = geometry.draggedTopPx,
            itemHeightPx = itemHeight,
            viewportStartPx = viewportStartPx,
            viewportEndPx = viewportEndPx,
        )
        val displacement = QueueDragMath.displayedDisplacementPx(
            draggedTopPx = geometry.draggedTopPx,
            untransformedTopPx = geometry.untransformedTopPx,
            itemHeightPx = itemHeight,
            viewportStartPx = viewportStartPx,
            viewportEndPx = viewportEndPx,
        )
        val target = QueueDragMath.targetIndex(
            fromIndex = geometry.fromIndex,
            logicalOffsetPx = displacement,
            itemHeightPx = itemHeight,
            itemCount = upcomingEntries.size,
        )
        val resolvedTarget = target ?: geometry.fromIndex
        val targetVisibleTop = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == upcomingEntries.getOrNull(resolvedTarget)?.key }
            ?.offset?.toFloat()
        val targetSlotTop = targetVisibleTop
            ?: (geometry.untransformedTopPx + (resolvedTarget - geometry.fromIndex) * itemHeight)
        if (key != null && itemHeight > 0) {
            startDropSettle(
                key = key,
                initialOffsetY = clampedTop - targetSlotTop,
                targetSlotTop = targetSlotTop,
            )
        }
        if (target != null && target != geometry.fromIndex) {
            if (shuffleEnabled) {
                val baseOffset = (currentQueueIndex + 1).coerceAtLeast(0)
                val currentOrder = entries.map { it.rawIndex }
                val nextOrder = reorderShuffleOrder(
                    currentOrder = currentOrder,
                    fromDisplayIndex = baseOffset + geometry.fromIndex,
                    toDisplayIndex = baseOffset + target,
                )
                if (nextOrder != null) {
                    queueScope.launch { MediaController.setShuffleOrder(nextOrder) }
                } else {
                    clearDrag()
                }
            } else {
                val fromRaw = upcomingEntries.getOrNull(geometry.fromIndex)?.rawIndex
                val toRaw = upcomingEntries.getOrNull(target)?.rawIndex
                if (fromRaw != null && toRaw != null && fromRaw != toRaw) {
                    queueScope.launch { MediaController.moveQueueItem(fromRaw, toRaw) }
                } else {
                    clearDrag()
                }
            }
        } else {
            clearDrag()
        }
    }

    LaunchedEffect(upcomingEntries) {
        if (dragActive && dragKey != null) {
            val idx = upcomingEntries.indexOfFirst { it.key == dragKey }
            val g = dragGeometry
            if (idx < 0 || g == null || idx != g.fromIndex) clearDrag()
        } else if (!dragActive && dragLatched) {
            // 落定提交的新顺序已回传，立刻解除锁存（由原位行无缝承接 settleOffsetY / settleScale 弹簧落位）
            clearDrag()
        }
    }
    LaunchedEffect(dragActive) {
        if (!dragActive && dragLatched) {
            delay(800)
            if (!dragActive) clearDrag()
        }
    }
    // 拖拽与落位弹簧期间每帧刷新视口羽化遮罩（行位移动画不会改变 LazyListLayoutInfo）
    LaunchedEffect(active, dragLatched, settlingKey) {
        if (active && (dragLatched || settlingKey != null)) {
            while (isActive) {
                withFrameNanos { dragMaskFrame++ }
            }
        }
    }
    // 拖拽贴近视口上下边缘自动滚动（上缘按吸顶控制栏底边起算）
    LaunchedEffect(dragActive, itemHeightPx.intValue) {
        if (dragActive && itemHeightPx.intValue > 0) {
            val edgeThresholdPx = with(density) { 80.dp.toPx() }
            val maxSpeedPxPerSecond = with(density) { 480.dp.toPx() }
            var lastFrameNanos = 0L
            while (dragActive) {
                val geometry = dragGeometry ?: break
                val layoutInfo = listState.layoutInfo
                val controlsBottom = layoutInfo.visibleItemsInfo
                    .firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
                    ?.let { (it.offset + it.size).coerceAtLeast(0).toFloat() }
                    ?: layoutInfo.viewportStartOffset.toFloat()
                val draggedCenter = geometry.draggedTopPx + itemHeightPx.intValue / 2f
                val now = withFrameNanos { it }
                val elapsedSeconds = if (lastFrameNanos == 0L) 0f
                else ((now - lastFrameNanos).coerceIn(0L, 100_000_000L) / 1_000_000_000f)
                lastFrameNanos = now
                val delta = QueueDragMath.edgeScrollDelta(
                    draggedCenterPx = draggedCenter,
                    viewportStartPx = maxOf(layoutInfo.viewportStartOffset.toFloat(), controlsBottom),
                    viewportEndPx = layoutInfo.viewportEndOffset.toFloat(),
                    edgeThresholdPx = edgeThresholdPx,
                    maxDeltaPx = maxSpeedPxPerSecond * elapsedSeconds,
                    canScrollBackward = listState.canScrollBackward,
                    canScrollForward = listState.canScrollForward,
                )
                if (delta != 0f) {
                    var consumed = 0f
                    listState.scroll { consumed = scrollBy(delta) }
                    if (consumed != 0f && dragActive) {
                        dragGeometry = dragGeometry?.afterScroll(consumed)
                    }
                }
            }
        }
    }

    // 切歌与重排时的快照、行平移动画与头部锚定
    val measuredRowIndices = remember(
        historyEntries,
        upcomingEntries,
        inRoom,
        showHistorySection,
        currentEntry?.key,
        currentHeaderIndex,
        showAutoplayHeader,
        autoplaySectionIndex,
        entries.isEmpty(),
    ) {
        buildMap<String, Int> {
            if (!inRoom) {
                if (showHistorySection) historyEntries.forEachIndexed { index, e -> put(e.key, index + 2) }
                if (currentEntry != null) put(PlayerQueueCurrentHeaderKey, currentHeaderIndex)
            }
            val headerSlots = if (inRoom) 1 else currentHeaderIndex + 1 + (if (currentEntry != null) 1 else 0)
            val start = headerSlots + (if (entries.isEmpty()) 1 else 0)
            upcomingEntries.forEachIndexed { index, e ->
                put(e.key, start + index + if (showAutoplayHeader && index >= autoplaySectionIndex) 1 else 0)
            }
        }
    }
    fun isMeasuredQueueLayout(layout: LazyListLayoutInfo): Boolean = layout.visibleItemsInfo.all { item ->
        measuredRowIndices[item.key.toString()]?.let { it == item.index } ?: true
    }

    fun captureRows(
        model: List<QueueDisplayEntry>,
        playingKey: String?,
        layout: LazyListLayoutInfo,
    ): QueueRowsSnapshot {
        val tops = layout.visibleItemsInfo.associate { it.key.toString() to it.offset.toFloat() }.toMutableMap()
        layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueUpcomingControlsKey }?.let {
            tops["queue_upcoming_controls_bottom"] = (it.offset + it.size).toFloat()
        }
        val snapshot = QueueRowsSnapshot(
            entries = model,
            currentKey = playingKey,
            tops = tops,
            viewportHeight = viewportSize.height.toFloat(),
            rowHeight = rowHeightPx,
            historyGap = historyGapPx,
            autoplayKey = autoplayStartKey,
            autoplayEnabled = showAutoplayHeader,
            autoplayHeight = layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueAutoplaySectionKey }?.size?.toFloat()
                ?: autoplayHeadingHeightPx.toFloat(),
        )
        val headerHeight = measuredHeaderHeightPx.takeIf { it > 0 }?.toFloat() ?: coverSlotFallbackPx
        val headerTop = snapshot.headerTop(headerHeight, controlsHeadingHeightPx.toFloat())
            ?: if (model.indexOfFirst { it.key == playingKey } == 0 && emptyHistoryPaddingPx > 0f) {
                layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueHistoryPaddingKey }
                    ?.let { (it.offset + it.size).toFloat() }
            } else null
        headerTop?.let { top ->
            tops.putIfAbsent(PlayerQueueCurrentHeaderKey, top)
            tops.putIfAbsent("queue_upcoming_controls_bottom", top + headerHeight + controlsHeadingHeightPx)
        }
        return snapshot
    }

    // 检测当前曲或队列顺序变更并触发平滑行位移动画与锚点锁定
    var previousEntriesRef by remember { mutableStateOf(entries) }
    var previousCurrentKeyRef by remember { mutableStateOf(currentEntry?.key) }
    SideEffect {
        val prevEntries = previousEntriesRef
        val prevKey = previousCurrentKeyRef
        val nextKey = currentEntry?.key
        val changedTrack = prevKey != nextKey
        val changedOrder = prevEntries.map { it.key } != entries.map { it.key }
        if (!inRoom && (changedTrack || changedOrder)) {
            val prevQueueIdx = prevEntries.indexOfFirst { it.key == prevKey }
            val nextQueueIdx = currentQueueIndex
            val historyEmptied = prevQueueIdx > 0 && nextQueueIdx == 0
            val alignSelected = changedTrack && nextKey != null && selectedHeaderAlignmentKey == nextKey
            val alignCollapsed = alignSelected && selectedHeaderCollapsed
            if (changedTrack) {
                selectedHeaderAlignmentKey = null
                if (alignSelected) {
                    pendingHeaderAlignmentAnimated = true
                    pendingHeaderCollapsed = alignCollapsed
                    pendingHeaderAlignmentKey = nextKey
                }
            }
            val nextRevision = queueContentRevision + 1
            val layout = listState.layoutInfo
            val snapshot = captureRows(prevEntries, prevKey, layout)
            val headerTop = snapshot.headerTop(inlineHeaderHeightPx, controlsHeadingHeightPx.toFloat())
            val oldHeaderIdx = prevQueueIdx + if (prevQueueIdx > 0 || emptyHistoryPaddingPx > 0f) 4 else 2
            val anchorTop = if (changedTrack && prevKey != null && nextKey != null) {
                (headerTop ?: if (listState.firstVisibleItemIndex > oldHeaderIdx) {
                    -inlineHeaderHeightPx
                } else viewportSize.height.toFloat()).coerceIn(-inlineHeaderHeightPx, viewportSize.height.toFloat())
            } else headerTop?.takeIf { it in -inlineHeaderHeightPx..viewportSize.height.toFloat() }
            headerAnchor.update(
                key = nextKey,
                enabled = active && !initialScrollPending,
                historyTailKey = entries.getOrNull(nextQueueIdx - 1)?.key,
                historyGap = historyGapPx,
                headerTop = anchorTop,
                layoutChanged = changedOrder && !dragActive && !dragLatched,
                contentRevision = nextRevision,
            )
            val nextKeysSet = entries.mapTo(HashSet()) { it.key }
            val retainedReorder = historyEmptied && !changedTrack && prevEntries.all { it.key in nextKeysSet }
            if (active && viewportSize.height > 0 && !dragActive && !dragLatched &&
                prevKey != null && nextKey != null &&
                (changedTrack || historyEmptied || (rowsTransition != null && changedOrder))
            ) {
                val before = rowsTransition?.frames(layout) ?: snapshot.rows()
                if (historyEmptied && !retainedReorder) {
                    val rowsHeight = prevQueueIdx * rowHeightPx
                    val headingHeight = historyHeadingHeightPx.toFloat()
                    emptyHistoryPaddingPx = headingHeight + rowsHeight + historyGapPx +
                        playerQueueHistoryPadding(viewportSize.height.toFloat(), headingHeight, rowsHeight, historyGapPx)
                } else if (nextQueueIdx > 0 || historyEmptied) {
                    emptyHistoryPaddingPx = 0f
                }
                rowsTransition = QueueRowsTransition(
                    snapshot = snapshot,
                    beforeLayout = layout,
                    initial = before,
                    alignHeader = alignSelected || (nextQueueIdx == 0 && emptyHistoryPaddingPx > 0f),
                    headerCollapsed = alignCollapsed,
                )
            } else {
                rowsTransition = null
                emptyHistoryPaddingPx = 0f
            }
            queueContentRevision = nextRevision
        }
        previousEntriesRef = entries
        previousCurrentKeyRef = nextKey
    }

    LaunchedEffect(rowsTransition, active, inRoom, viewportSize) {
        val motion = rowsTransition ?: return@LaunchedEffect
        if (active && !inRoom && motion.snapshot.viewportHeight == viewportSize.height.toFloat()) {
            val layout = snapshotFlow { listState.layoutInfo to headerAnchor.isPending }
                .onEach { (layout, pending) ->
                    if (pending && layout !== motion.beforeLayout && isMeasuredQueueLayout(layout)) {
                        headerAnchor.restore(renderedContentRevision) { measured ->
                            captureRows(entries, currentEntry?.key, measured)
                                .headerTop(inlineHeaderHeightPx, controlsHeadingHeightPx.toFloat())
                        }
                    }
                }
                .first { (layout, pending) ->
                    if (layout === motion.beforeLayout || pending || !isMeasuredQueueLayout(layout)) return@first false
                    if (!motion.alignHeader || historyEntries.isNotEmpty()) return@first true
                    val header = layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueCurrentHeaderKey }
                    val padding = layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueHistoryPaddingKey }
                    val retainedPadding = (emptyHistoryPaddingPx - historyHeadingHeightPx)
                        .coerceAtLeast(0f).roundToInt()
                    padding?.size == retainedPadding ||
                        (header?.index == currentHeaderIndex && header.offset <= 0) ||
                        listState.firstVisibleItemIndex > currentHeaderIndex
                }.first
            val target = captureRows(entries, currentEntry?.key, layout)
            val targetHeaderTop = target.headerTop(inlineHeaderHeightPx, controlsHeadingHeightPx.toFloat())
                ?: motion.snapshot.headerTop(inlineHeaderHeightPx, controlsHeadingHeightPx.toFloat())
            val alignedHeaderTop = if (motion.headerCollapsed) -inlineHeaderHeightPx else 0f
            val returnDistance = if (motion.alignHeader && targetHeaderTop != null) {
                (targetHeaderTop - alignedHeaderTop).coerceAtLeast(0f)
            } else 0f
            val destinationSnapshot = if (motion.alignHeader && targetHeaderTop != null) target.copy(
                tops = target.tops + mapOf(
                    PlayerQueueCurrentHeaderKey to targetHeaderTop,
                    "queue_upcoming_controls_bottom" to (targetHeaderTop + inlineHeaderHeightPx + controlsHeadingHeightPx),
                ),
            ) else target
            val destination = destinationSnapshot.rows(motion.before.keys, viewportExtension = returnDistance)
            motion.before = motion.snapshot.rows(destination.keys) + motion.before
            motion.after = destination
            animatePlayerQueueRows(motion.progress, listState, returnDistance) { isListDragged }
        }
        if (rowsTransition === motion) rowsTransition = null
    }

    LaunchedEffect(currentEntry?.key, historyEntries.isEmpty(), rowsTransition, emptyHistoryPaddingPx) {
        if (historyEntries.isNotEmpty() || emptyHistoryPaddingPx <= 0f || rowsTransition != null) return@LaunchedEffect
        snapshotFlow {
            val header = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == PlayerQueueCurrentHeaderKey }
            !listState.isScrollInProgress &&
                (header?.let { it.offset <= 0 } ?: (listState.firstVisibleItemIndex > currentHeaderIndex))
        }.first { it }
        emptyHistoryPaddingPx = 0f
    }

    // 首次进入 / 重新打开队列页对齐到当前歌曲头（跳过上方隐藏历史区）
    LaunchedEffect(currentEntry?.key, currentHeaderIndex, active, selected, inRoom) {
        val reopening = !inRoom && selected && !wasQueueSelected
        val closing = !inRoom && !selected && wasQueueSelected
        wasQueueSelected = selected
        if (closing) {
            selectedHeaderAlignmentKey = null
            pendingHeaderAlignmentKey = null
            initialScrollPending = false
        }
        if (inRoom) {
            if (selected && currentQueueIndex >= 0) {
                listState.scrollToItem(currentQueueIndex + 1)
            }
            return@LaunchedEffect
        }
        val key = currentEntry?.key ?: return@LaunchedEffect
        if (reopening || initialScrollPending) {
            pendingHeaderAlignmentAnimated = false
            pendingHeaderCollapsed = false
            pendingHeaderAlignmentKey = key
            automaticScrollInProgress = true
            try {
                listState.scrollToItem(currentHeaderIndex)
            } finally {
                automaticScrollInProgress = false
            }
        }
    }

    PlayerQueueHeaderAlignmentEffect(
        listState = listState,
        requestKey = pendingHeaderAlignmentKey,
        headerIndex = currentHeaderIndex,
        animated = pendingHeaderAlignmentAnimated,
        headerScrollOffset = if (pendingHeaderCollapsed) inlineHeaderHeightPx.roundToInt() else 0,
        canAlign = {
            val layout = listState.layoutInfo
            val vh = layout.viewportEndOffset - layout.viewportStartOffset
            !inRoom && initialLayoutReady && pendingHeaderAlignmentKey == currentEntry?.key &&
                (selected || initialScrollPending) && vh > 0 && vh == viewportSize.height &&
                !automaticScrollInProgress && rowsTransition == null && !headerAnchor.isPending
        },
        onScrollInProgress = { automaticScrollInProgress = it },
        onAligned = { key ->
            if (pendingHeaderAlignmentKey == key) pendingHeaderAlignmentKey = null
            if (active) initialScrollPending = false
        },
    )

    // 顶部有历史记录并拉过历史顶端时，才随顶部回弹下移历史内容；其余所有回弹均仅作用于播放列表行，
    // 顶部 4 颗模式按钮与「继续播放」标题（以及内联封面头）保持完全静止。
    val historyTopBouncePx: () -> Float = {
        if (showHistorySection && historyEntries.isNotEmpty() && overscrollOffsetPx > 0f) {
            overscrollOffsetPx
        } else 0f
    }

    // 上报内联头位置给外部外壳（驱动封面/全屏静态封面小卡同步位移与渐隐）
    val headerPosition = rememberPlayerQueueHeaderPosition(
        listState = listState,
        headerKey = currentEntry?.let { PlayerQueueCurrentHeaderKey },
        headerIndex = currentHeaderIndex,
        headerHeight = visualCoverHeightPx,
        visualOffset = historyTopBouncePx,
    )
    SideEffect {
        if (showInlineHeaderBar) reportHeaderPosition(headerPosition)
    }

    LaunchedEffect(listState, inRoom) {
        if (inRoom) return@LaunchedEffect
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                selectedHeaderAlignmentKey = null
                pendingHeaderAlignmentKey = null
                initialScrollPending = false
            }
        }
    }

    // 三档回弹吸附（历史展开 / 默认头态 / 收起头态；越界回弹期间暂不介入避免打架）
    PlayerQueueSnapEffect(
        listState = listState,
        active = active && !inRoom,
        canSnap = {
            currentEntry != null && rowsTransition == null && !headerAnchor.isPending &&
                !initialScrollPending && !automaticScrollInProgress && pendingHeaderAlignmentKey == null &&
                abs(overscrollOffsetPx) < 1f
        },
        isReordering = { dragActive || dragLatched },
        coverTop = {
            val layout = listState.layoutInfo
            layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueCurrentHeaderKey }?.offset?.toFloat()
                ?: if (listState.firstVisibleItemIndex > currentHeaderIndex) {
                    -inlineHeaderHeightPx - 1f
                } else {
                    (layout.viewportEndOffset - layout.viewportStartOffset).toFloat() + 1f
                }
        },
        snapTarget = { top, travel ->
            val layout = listState.layoutInfo
            val height = (layout.viewportEndOffset - layout.viewportStartOffset).toFloat()
            val direction = when {
                travel >= snapDirectionThresholdPx -> 1
                travel <= -snapDirectionThresholdPx -> -1
                else -> 0
            }
            val headerTextTop = if (showInlineHeaderBar) {
                with(density) { ((currentHeaderHeight - 38.dp) / 2f).coerceAtLeast(0.dp).toPx() }
            } else 0f
            playerQueueSnapTarget(
                coverTop = top,
                coverHeight = inlineHeaderHeightPx,
                viewportHeight = height,
                scrollDirection = direction,
                hasHistory = historyEntries.isNotEmpty(),
                canPinUpcoming = showInlineHeaderBar &&
                    (inlineContentHeightPx + tailHeightPx >= height + inlineHeaderHeightPx - 0.5f),
                historyHeight = historyHeightPx,
                headerTextTop = headerTextTop,
            )
        },
    )

    val liveRowsModifier = Modifier.graphicsLayer { alpha = if (rowsTransition == null) 1f else 0f }

    val selectEntry: (QueueDisplayEntry) -> Unit = { entry ->
        if (inRoom) {
            if (roomSession.isOwner) {
                roomPlaylist.getOrNull(entry.rawIndex)?.let { roomSession.ownerSwitchSong(it) }
            }
        } else if (editMode) {
            toggleSelect(entry)
        } else {
            selectedHeaderCollapsed = listState.layoutInfo.visibleItemsInfo.any {
                it.key == PlayerQueueUpcomingControlsKey && it.offset <= 0
            }
            selectedHeaderAlignmentKey = entry.key
            queueScope.launch { MediaController.seekToQueueRawIndex(entry.rawIndex) }
        }
    }

    // 批量编辑顶部吸顶栏零离屏弹簧进度（0=正常模式，1=批量编辑）：
    // 由叶子 .overlayEffect { normalControlsAlpha() } 直接驱动透明度，杜绝父级离屏层导致 Plus 提亮在动画中发灰变暗。
    val editTransitionProgress by animateFloatAsState(
        targetValue = if (editMode && !inRoom) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 420f,
        ),
        label = "queueStickyEditProgress",
    )
    val normalControlsAlpha: () -> Float = {
        val local = (1f - editTransitionProgress / 0.48f).coerceIn(0f, 1f)
        contentAlpha().coerceIn(0f, 1f) * local
    }
    val editBarAlpha: () -> Float = {
        val local = ((editTransitionProgress - 0.30f) / 0.70f).coerceIn(0f, 1f)
        contentAlpha().coerceIn(0f, 1f) * local
    }

    // 4 颗模式胶囊
    val modeControls: @Composable (Modifier) -> Unit = { controlsMod ->
        Row(
            modifier = controlsMod.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QueueModeCapsuleButton(
                iconRes = R.drawable.ic_queue_shuffle,
                label = stringResource(R.string.queue_mode_shuffle),
                selected = shuffleEnabled,
                enabled = !fmEnabled,
                alpha = normalControlsAlpha,
                modifier = Modifier.weight(1f),
                onClick = {
                    Vibrator.click(context)
                    val next = !shuffleEnabled
                    mediaControl?.shuffleModeEnabled = next
                    shuffleModeOnChanged(next)
                },
            )
            QueueModeCapsuleButton(
                iconRes = if (repeatMode == REPEAT_MODE_ONE) R.drawable.ic_queue_repeat_one else R.drawable.ic_queue_repeat,
                label = stringResource(R.string.queue_mode_repeat),
                selected = repeatMode != REPEAT_MODE_OFF,
                alpha = normalControlsAlpha,
                modifier = Modifier.weight(1f),
                onClick = {
                    Vibrator.click(context)
                    val nextMode = when (repeatMode) {
                        REPEAT_MODE_OFF -> REPEAT_MODE_ALL
                        REPEAT_MODE_ALL -> REPEAT_MODE_ONE
                        else -> REPEAT_MODE_OFF
                    }
                    mediaControl?.repeatMode = nextMode
                    repeatModeOnChanged(nextMode)
                },
            )
            QueueModeCapsuleButton(
                iconRes = R.drawable.ic_queue_infinity,
                label = stringResource(R.string.queue_autoplay),
                selected = autoplayEnabled,
                enabled = QueueAutoplayController.isAvailable(inRoom = inRoom),
                alpha = normalControlsAlpha,
                modifier = Modifier.weight(1f),
                onClick = {
                    Vibrator.click(context)
                    if (showModesIntro) dismissModesIntro()
                    QueueAutoplayController.setEnabled(!autoplayEnabled)
                },
            )
            QueueModeCapsuleButton(
                iconRes = R.drawable.ic_queue_automix,
                label = stringResource(R.string.settings_play_crossfade_mode_automix),
                selected = autoMixEnabled,
                alpha = normalControlsAlpha,
                modifier = Modifier.weight(1f),
                onClick = {
                    Vibrator.click(context)
                    if (showModesIntro) dismissModesIntro()
                    SettingsLibrary.toggleAutoMixFromQueue()
                },
            )
        }
    }

    // 「继续播放 / 来自 xxx」标题行 + 右侧 `...` 队列菜单
    val continueHeading: @Composable (Modifier) -> Unit = { headingMod ->
        Row(
            modifier = headingMod.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .overlayEffect(alpha = normalControlsAlpha),
            ) {
                Text(
                    text = if (inRoom) "房间歌单" else stringResource(R.string.queue_continue_playing),
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sourceLabel = queueTitle?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.queue_default_source)
                Text(
                    text = if (inRoom) {
                        stringResource(R.string.page_library_playlists_music_total, entries.size)
                    } else {
                        stringResource(R.string.queue_from_source, sourceLabel)
                    },
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            if (!inRoom && entries.isNotEmpty()) {
                val menuTriggerGesture = rememberDropdownTriggerGestureState(queueMenuDragSelect)
                val openMenu: () -> Unit = {
                    Vibrator.click(context)
                    queueMenuAnchorCoordsRef[0]?.let(updateQueueMenuAnchorBounds)
                    showQueueMenu = true
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .dropdownTriggerGesture(
                            state = menuTriggerGesture,
                            expanded = { showQueueMenu },
                            onTap = openMenu,
                            onExpand = openMenu,
                        )
                        .semantics {
                            role = Role.Button
                            onSemanticsClick {
                                openMenu()
                                true
                            }
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .onGloballyPositioned { coords ->
                                queueMenuAnchorCoordsRef[0] = coords
                                if (showQueueMenu) updateQueueMenuAnchorBounds(coords)
                            },
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nowplaying_more),
                            contentDescription = stringResource(R.string.queue_actions),
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier
                                .overlayEffect(alpha = normalControlsAlpha)
                                .size(19.dp)
                                .liquidDropdownAnchorFollow(queueMenuFollow),
                        )
                    }
                }
            }
        }
    }

    // 平板横屏紧凑标题栏：继续播放 + ... + 自动连播 & 自动混音 双胶囊
    val landscapeHeading: @Composable (Modifier) -> Unit = { headingMod ->
        val headingWidth = with(density) { viewportSize.width.toDp() } - horizontalPadding * 2
        val buttonWidth = ((headingWidth - 144.dp) / 2).coerceIn(48.dp, 76.dp)
        Row(
            modifier = headingMod
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (buttonWidth <= 52.dp) 8.dp else 12.dp),
        ) {
            continueHeading(Modifier.weight(1f))
            if (!inRoom) {
                QueueModeCapsuleButton(
                    iconRes = R.drawable.ic_queue_infinity,
                    label = stringResource(R.string.queue_autoplay),
                    selected = autoplayEnabled,
                    enabled = QueueAutoplayController.isAvailable(inRoom = inRoom),
                    alpha = normalControlsAlpha,
                    modifier = Modifier.width(buttonWidth),
                    onClick = {
                        Vibrator.click(context)
                        if (showModesIntro) dismissModesIntro()
                        QueueAutoplayController.setEnabled(!autoplayEnabled)
                    },
                )
                QueueModeCapsuleButton(
                    iconRes = R.drawable.ic_queue_automix,
                    label = stringResource(R.string.settings_play_crossfade_mode_automix),
                    selected = autoMixEnabled,
                    alpha = normalControlsAlpha,
                    modifier = Modifier.width(buttonWidth),
                    onClick = {
                        Vibrator.click(context)
                        if (showModesIntro) dismissModesIntro()
                        SettingsLibrary.toggleAutoMixFromQueue()
                    },
                )
            }
        }
    }

    // 「历史记录 + 清除」吸顶标题栏
    val historyHeading: @Composable (Modifier) -> Unit = { headingMod ->
        Row(
            modifier = headingMod
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures {} }
                .padding(horizontal = horizontalPadding)
                .padding(top = 4.dp, bottom = 10.dp)
                .overlayEffect(alpha = contentAlpha),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.queue_history),
                modifier = Modifier.weight(1f),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
            )
            Text(
                text = stringResource(R.string.queue_clear),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        enabled = historyEntries.isNotEmpty(),
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                    ) {
                        Vibrator.click(context)
                        rowsTransition = null
                        pendingHeaderAlignmentAnimated = false
                        pendingHeaderCollapsed = false
                        pendingHeaderAlignmentKey = currentEntry?.key
                        queueScope.launch { MediaController.clearQueueHistory() }
                    }
                    .padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                color = Color.White.copy(alpha = if (historyEntries.isNotEmpty()) 0.55f else 0.25f),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
            )
        }
    }

    // 计算吸顶栏下沿与柔和顶部/底部渐隐高度（严格避开吸顶控件自身，同时兼容越界回弹偏移）
    val maxTopFadePx = with(density) { 24.dp.toPx() }
    val bottomFadePx = with(density) { 48.dp.toPx() }

    val upcomingContentTopPx: () -> Float = {
        val controls = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
        val base = controls?.let { (it.offset + it.size).coerceAtLeast(0).toFloat() } ?: 0f
        (base + historyTopBouncePx()).coerceAtLeast(0f)
    }
    val historyContentTopPx: () -> Float = {
        val heading = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == PlayerQueueHistorySectionKey }
        heading?.let { (it.offset + it.size).coerceAtLeast(0).toFloat() } ?: 0f
    }
    val stickyContentTopPx: () -> Float = {
        val visible = listState.layoutInfo.visibleItemsInfo
        val pinnedControls = visible.firstOrNull {
            (it.key == PlayerQueueUpcomingControlsKey || it.key == PlayerQueueHistorySectionKey) && it.offset <= 0
        }
        val base = pinnedControls?.let { (it.offset + it.size).coerceAtLeast(0).toFloat() } ?: 0f
        val bounce = if (pinnedControls?.key == PlayerQueueUpcomingControlsKey) historyTopBouncePx() else 0f
        if (base > 0f) (base + bounce).coerceAtLeast(0f) else 0f
    }
    val upcomingTopFadePx: () -> Float = {
        val visible = listState.layoutInfo.visibleItemsInfo
        val controls = visible.firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
        val controlsBottom = (controls?.let { (it.offset + it.size).coerceAtLeast(0).toFloat() } ?: 0f) + historyTopBouncePx()
        val rowBounce = overscrollOffsetPx
        val firstKey = upcomingEntries.firstOrNull()?.key
        val overPx = if (firstKey == null) {
            0f
        } else {
            val firstRow = visible.firstOrNull { it.key == firstKey }
            if (firstRow == null) {
                if (visible.any { it.key in upcomingEntryIndices || it.key == PlayerQueueAutoplaySectionKey }) {
                    maxTopFadePx
                } else 0f
            } else {
                (controlsBottom - (firstRow.offset + rowBounce)).coerceAtLeast(0f)
            }
        }
        (overPx * 1.5f).coerceIn(0f, maxTopFadePx)
    }
    val historyTopFadePx: () -> Float = {
        val visible = listState.layoutInfo.visibleItemsInfo
        val heading = visible.firstOrNull { it.key == PlayerQueueHistorySectionKey }
        val headingBottom = heading?.let { (it.offset + it.size).coerceAtLeast(0).toFloat() } ?: 0f
        val rowBounce = historyTopBouncePx()
        val firstKey = historyEntries.firstOrNull()?.key
        val overPx = if (firstKey == null) {
            0f
        } else {
            val firstRow = visible.firstOrNull { it.key == firstKey }
            if (firstRow == null) {
                if (visible.any { it.key in historyEntryIndices }) maxTopFadePx else 0f
            } else {
                (headingBottom - (firstRow.offset + rowBounce)).coerceAtLeast(0f)
            }
        }
        (overPx * 1.5f).coerceIn(0f, maxTopFadePx)
    }

    val upcomingNormalFade = Modifier.queueViewportFade(
        viewportCoordinates = viewportCoordinates,
        listState = listState,
        overscrollOffset = { overscrollOffsetPx },
        animationTick = { dragMaskFrame },
        contentTop = upcomingContentTopPx,
        topFadeHeight = upcomingTopFadePx,
        bottomFadeHeight = { bottomFadePx },
        isolatedByOuterLayer = false,
    )
    val upcomingAdditiveFade = Modifier.queueViewportFade(
        viewportCoordinates = viewportCoordinates,
        listState = listState,
        overscrollOffset = { overscrollOffsetPx },
        animationTick = { dragMaskFrame },
        contentTop = upcomingContentTopPx,
        topFadeHeight = upcomingTopFadePx,
        bottomFadeHeight = { bottomFadePx },
        isolatedByOuterLayer = true,
    )
    val historyNormalFade = Modifier.queueViewportFade(
        viewportCoordinates = viewportCoordinates,
        listState = listState,
        overscrollOffset = historyTopBouncePx,
        animationTick = { 0 },
        contentTop = historyContentTopPx,
        topFadeHeight = historyTopFadePx,
        bottomFadeHeight = { bottomFadePx },
        isolatedByOuterLayer = false,
    )
    val historyAdditiveFade = Modifier.queueViewportFade(
        viewportCoordinates = viewportCoordinates,
        listState = listState,
        overscrollOffset = historyTopBouncePx,
        animationTick = { 0 },
        contentTop = historyContentTopPx,
        topFadeHeight = historyTopFadePx,
        bottomFadeHeight = { bottomFadePx },
        isolatedByOuterLayer = true,
    )

    val latestUpcomingEntries = rememberUpdatedState(upcomingEntries)
    val latestUpcomingEntryIndices = rememberUpdatedState(upcomingEntryIndices)
    val latestEditMode = rememberUpdatedState(editMode)

    // 拖拽位移计算状态
    val dragLayoutTargetState = remember(upcomingEntries, itemHeightPx) {
        derivedStateOf {
            val g = if (dragLatched) {
                dragGeometry?.takeIf { dragKey != null && upcomingEntries.getOrNull(it.fromIndex)?.key == dragKey }
            } else null
            if (g == null || itemHeightPx.intValue <= 0) {
                null
            } else {
                val info = listState.layoutInfo
                val controlsBottom = info.visibleItemsInfo
                    .firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
                    ?.let { (it.offset + it.size).coerceAtLeast(0) }
                    ?: info.viewportStartOffset
                val disp = QueueDragMath.displayedDisplacementPx(
                    draggedTopPx = g.draggedTopPx,
                    untransformedTopPx = g.untransformedTopPx,
                    itemHeightPx = itemHeightPx.intValue,
                    viewportStartPx = maxOf(info.viewportStartOffset, controlsBottom),
                    viewportEndPx = info.viewportEndOffset,
                )
                val target = QueueDragMath.targetIndex(
                    fromIndex = g.fromIndex,
                    logicalOffsetPx = disp,
                    itemHeightPx = itemHeightPx.intValue,
                    itemCount = upcomingEntries.size,
                )
                Triple(g.fromIndex, disp, target)
            }
        }
    }

    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        var listWidthPx by remember { mutableIntStateOf(0) }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .fillMaxHeight(heightFraction)
                .clipToBounds()
                .onSizeChanged {
                    viewportSize = it
                    listWidthPx = it.width
                }
                .onGloballyPositioned { viewportCoordinates = it }
                // 右侧常驻 ≡ 把手拖拽手势：
                // 在 PointerEventPass.Initial 监听，未达到按住阈值前不消费移动（右缘轻滑仍正常滚列表），
                // 一旦按住把手满阈值即刻在 Initial 通道接管事件，彻底杜绝被长按菜单/左滑/列表滚动抢走。
                .pointerInput(inRoom) {
                    if (inRoom) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val entriesNow = latestUpcomingEntries.value
                        val indicesNow = latestUpcomingEntryIndices.value
                        if (listWidthPx <= 0 || entriesNow.isEmpty()) return@awaitEachGesture
                        val handleStart = listWidthPx - with(density) { (horizontalPadding + 44.dp).toPx() }
                        if (down.position.x < handleStart) return@awaitEachGesture
                        val minTouchY = upcomingContentTopPx()
                        if (down.position.y < minTouchY) return@awaitEachGesture

                        val viewportTop = listState.layoutInfo.viewportStartOffset
                        val visualBounce = overscrollOffsetPx
                        val hitItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                            val keyStr = info.key as? String ?: return@firstOrNull false
                            keyStr in indicesNow &&
                                down.position.y >= info.offset - viewportTop + visualBounce &&
                                down.position.y < info.offset - viewportTop + visualBounce + info.size
                        } ?: return@awaitEachGesture
                        val upcomingIdx = indicesNow[hitItem.key as String] ?: return@awaitEachGesture
                        if (upcomingIdx !in entriesNow.indices) return@awaitEachGesture

                        // 按住把手 220ms（编辑态 120ms）触发抓起；期间若手指明显滑动则立即让位给列表滚动
                        val holdTimeoutMs = if (latestEditMode.value) 120L else 220L
                        val slop = viewConfiguration.touchSlop
                        var lastPos = down.position
                        val abortedBeforeGrab = withTimeoutOrNull(holdTimeoutMs) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: return@withTimeoutOrNull true
                                if (!change.pressed) return@withTimeoutOrNull true
                                lastPos = change.position
                                if ((change.position - down.position).getDistance() > slop) {
                                    return@withTimeoutOrNull true
                                }
                            }
                        }
                        if (abortedBeforeGrab == true) return@awaitEachGesture

                        // 抓起成功：立即触觉反馈 + 浮起卡片 + 接管拖动
                        clearSettle()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (itemHeightPx.intValue <= 0) {
                            itemHeightPx.intValue = hitItem.size
                        }
                        dragGeometry = QueueDragGeometryState(
                            fromIndex = upcomingIdx,
                            originTopPx = hitItem.offset.toFloat(),
                        )
                        dragKey = entriesNow[upcomingIdx].key
                        dragActive = true
                        dragLatched = true
                        var lastTargetIdx = upcomingIdx
                        var completed = false

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    completed = true
                                    break
                                }
                                val dy = change.position.y - lastPos.y
                                lastPos = change.position
                                change.consume()
                                if (dy != 0f) {
                                    val geometry = dragGeometry?.afterFingerMove(dy)
                                    dragGeometry = geometry
                                    if (geometry != null && itemHeightPx.intValue > 0) {
                                        val info = listState.layoutInfo
                                        val controlsBottom = info.visibleItemsInfo
                                            .firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
                                            ?.let { (it.offset + it.size).coerceAtLeast(0) }
                                            ?: info.viewportStartOffset
                                        val disp = QueueDragMath.displayedDisplacementPx(
                                            draggedTopPx = geometry.draggedTopPx,
                                            untransformedTopPx = geometry.untransformedTopPx,
                                            itemHeightPx = itemHeightPx.intValue,
                                            viewportStartPx = maxOf(info.viewportStartOffset, controlsBottom),
                                            viewportEndPx = info.viewportEndOffset,
                                        )
                                        val t = QueueDragMath.targetIndex(
                                            fromIndex = geometry.fromIndex,
                                            logicalOffsetPx = disp,
                                            itemHeightPx = itemHeightPx.intValue,
                                            itemCount = latestUpcomingEntries.value.size,
                                        )
                                        if (t != null && t != lastTargetIdx) {
                                            lastTargetIdx = t
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        } finally {
                            if (completed && dragActive) {
                                val info = listState.layoutInfo
                                val controlsBottom = info.visibleItemsInfo
                                    .firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
                                    ?.let { (it.offset + it.size).coerceAtLeast(0) }
                                    ?: info.viewportStartOffset
                                commitDrag(
                                    maxOf(info.viewportStartOffset, controlsBottom),
                                    info.viewportEndOffset,
                                )
                            } else {
                                clearDrag()
                            }
                            dragActive = false
                        }
                    }
                },
        ) {
            // 主列表：挂载双向 iOS 抛物线越界回弹（overScrollVertical）与惯性撞边回弹，
            // 回弹位移仅作用于播放列表行而非整表，保证顶部 4 颗模式按钮与「继续播放」标题稳固静止；
            // 顶部/底部渐隐由各滚动行独立挂载 queueViewportFade，保证不破坏吸顶区也不破坏 BlendMode.Plus。
            LazyColumn(
                state = listState,
                flingBehavior = rememberOverscrollFlingBehavior { listState },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(
                        nestedScrollToParent = false,
                        offsetObserver = { overscrollOffsetPx = it },
                        applyVisualOffset = false,
                    )
                    .nestedScroll(queueScrollObserver)
                    .then(headerAnchor)
                    .onGloballyPositioned {
                        if (!inRoom && isMeasuredQueueLayout(listState.layoutInfo)) {
                            headerAnchor.restore(renderedContentRevision) { layout ->
                                captureRows(entries, currentEntry?.key, layout)
                                    .headerTop(inlineHeaderHeightPx, controlsHeadingHeightPx.toFloat())
                            }
                        }
                    },
            ) {
                if (!inRoom && showHistorySection) {
                    stickyHeader(key = PlayerQueueHistorySectionKey) {
                        historyHeading(Modifier.onSizeChanged { historyHeadingHeightPx = it.height })
                    }
                    item(key = PlayerQueueHistoryPaddingKey) {
                        val padPx = if (historyEntries.isEmpty()) {
                            (emptyHistoryPaddingPx - historyHeadingHeightPx).coerceAtLeast(0f)
                        } else 0f
                        Spacer(Modifier.height(with(density) { padPx.toDp() }))
                    }
                    items(
                        count = historyEntries.size,
                        key = { historyEntries[it].key },
                        contentType = { "queue_history_row" },
                    ) { index ->
                        val entry = historyEntries[index]
                        val rowModifier = (if (rowsTransition == null) Modifier.animateItem() else Modifier)
                            .graphicsLayer { translationY = historyTopBouncePx() }
                            .then(liveRowsModifier)
                        SongSwipeActionsRow(
                            enableSwipeRight = false,
                            enableSwipeLeft = !editMode && !dragLatched,
                            onRemove = { removeSingleEntry(entry) },
                            modifier = rowModifier,
                        ) {
                            QueueSongRow(
                                entry = entry,
                                index = index,
                                horizontalPadding = horizontalPadding,
                                editMode = editMode,
                                editControlsMounted = editControlsMounted,
                                animateEditEnter = animateEditEnter,
                                copyNamesEnabled = active && !editMode && !dragLatched,
                                isSelected = { entry.key in selectedIds },
                                showDragHandle = false,
                                showDivider = landscapeHeader && index < historyEntries.lastIndex,
                                normalFade = historyNormalFade,
                                additiveFade = historyAdditiveFade,
                                rowAlpha = contentAlpha,
                                density = density,
                                onClick = { selectEntry(entry) },
                                onLongClick = { bounds ->
                                    if (!editMode && !dragLatched) {
                                        Vibrator.click(context)
                                        rowMenuEntry = entry
                                        rowMenuAnchorBounds = bounds
                                        rowMenuOpen = true
                                    }
                                },
                            )
                        }
                    }
                }

                if (!inRoom) {
                    item(key = "queue_history_gap") {
                        Spacer(Modifier.height(if (historyEntries.isEmpty()) 0.dp else historyGap))
                    }
                    // 当当前歌曲头滚至顶边时自动顶走「历史记录」吸顶栏
                    stickyHeader(key = "queue_current_boundary") {
                        Spacer(Modifier.height(0.dp))
                    }
                    if (currentEntry != null) {
                        item(key = PlayerQueueCurrentHeaderKey, contentType = "current_header") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { translationY = historyTopBouncePx() }
                                    .onSizeChanged { measuredHeaderHeightPx = it.height },
                            ) {
                                if (showInlineHeaderBar) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(currentHeaderHeight),
                                    ) {
                                        currentHeader.invoke()
                                    }
                                    Spacer(Modifier.height(16.dp))
                                } else {
                                    Spacer(Modifier.height(1.dp))
                                }
                            }
                        }
                    }
                }

                // 吸顶控制区（模式胶囊 + 继续播放 / 或批量编辑栏）：
                // 1. 底部与无历史顶部越界回弹时始终保持 0 位移静止，仅在历史记录顶部越界下拉时随历史区整体下移；
                // 2. 用自定义零离屏弹簧 Layout 替代 AnimatedContent(fadeIn/fadeOut)，正常控制区父层 alpha 恒为 1f、
                //    由叶子 .overlayEffect { normalControlsAlpha() } 直接驱动透明度，杜绝动画中变暗、结束才闪亮。
                stickyHeader(key = PlayerQueueUpcomingControlsKey) {
                    val showNormalSlot = !editMode || inRoom || editTransitionProgress < 0.999f
                    val showEditSlot = (editMode && !inRoom) || editTransitionProgress > 0.001f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { translationY = historyTopBouncePx() }
                            .onSizeChanged { controlsHeadingHeightPx = it.height }
                            .pointerInput(Unit) { detectTapGestures {} }
                            .padding(horizontal = horizontalPadding),
                    ) {
                        Layout(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds(),
                            content = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val p = editTransitionProgress.coerceIn(0f, 1f)
                                            val s = 1f - 0.04f * p
                                            scaleX = s
                                            scaleY = s
                                            translationY = -10.dp.toPx() * p
                                            transformOrigin = TransformOrigin(0.5f, 0f)
                                        },
                                ) {
                                    if (showNormalSlot) {
                                        Column(Modifier.fillMaxWidth()) {
                                            if (landscapeHeader) {
                                                landscapeHeading(Modifier)
                                            } else {
                                                if (!inRoom) {
                                                    modeControls(Modifier)
                                                    AnimatedVisibility(
                                                        visible = showModesIntro,
                                                        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                                                        exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
                                                    ) {
                                                        QueueModesIntroBanner(
                                                            onDismiss = dismissModesIntro,
                                                            modifier = Modifier
                                                                .padding(top = 12.dp)
                                                                .graphicsLayer { alpha = normalControlsAlpha() },
                                                        )
                                                    }
                                                    Spacer(Modifier.height(18.dp))
                                                }
                                                continueHeading(Modifier.padding(bottom = 10.dp))
                                            }
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val p = editTransitionProgress.coerceIn(0f, 1f)
                                            val s = 0.96f + 0.04f * p
                                            scaleX = s
                                            scaleY = s
                                            translationY = 10.dp.toPx() * (1f - p)
                                            alpha = editBarAlpha()
                                        },
                                ) {
                                    if (showEditSlot) {
                                        val deleteTint by animateColorAsState(
                                            targetValue = if (selectedIds.isNotEmpty()) {
                                                QueueDestructiveRed
                                            } else {
                                                Color.White.copy(alpha = 0.35f)
                                            },
                                            animationSpec = tween(durationMillis = 180),
                                            label = "queueEditDeleteColor",
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp, bottom = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.14f))
                                                    .clickable {
                                                        Vibrator.click(context)
                                                        editMode = false
                                                        clearDrag()
                                                        clearSettle()
                                                        selectedIds.clear()
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = stringResource(R.string.queue_edit_done),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = stringResource(R.string.queue_selected_count, selectedIds.size),
                                                fontSize = 16.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = stringResource(R.string.queue_select_all),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color.White.copy(alpha = 0.88f),
                                                style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        Vibrator.click(context)
                                                        val allSelectable = historyEntries + upcomingEntries
                                                        if (selectedIds.size >= allSelectable.size) {
                                                            selectedIds.clear()
                                                        } else {
                                                            selectedIds.clear()
                                                            allSelectable.forEach { selectedIds.add(it.key) }
                                                        }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.queue_delete),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = deleteTint,
                                                style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(enabled = selectedIds.isNotEmpty()) {
                                                        Vibrator.click(context)
                                                        confirmBulkDelete = true
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                            },
                        ) { measurables, constraints ->
                            val p = editTransitionProgress.coerceIn(0f, 1f)
                            val childConstraints = constraints.copy(minHeight = 0)
                            val normalPlaceable = measurables[0].measure(childConstraints)
                            val editPlaceable = measurables[1].measure(childConstraints)
                            val targetHeight = when {
                                p <= 0.001f -> normalPlaceable.height
                                p >= 0.999f -> editPlaceable.height
                                else -> (normalPlaceable.height + (editPlaceable.height - normalPlaceable.height) * p)
                                    .roundToInt()
                                    .coerceAtLeast(0)
                            }
                            layout(constraints.maxWidth, targetHeight) {
                                if (p < 0.999f) normalPlaceable.placeRelative(0, 0)
                                if (p > 0.001f) editPlaceable.placeRelative(0, 0)
                            }
                        }
                    }
                }

                if (entries.isEmpty()) {
                    item(key = "queue_empty") {
                        Text(
                            text = stringResource(R.string.queue_empty),
                            modifier = Modifier
                                .graphicsLayer { translationY = overscrollOffsetPx }
                                .padding(horizontal = horizontalPadding, vertical = 28.dp)
                                .overlayEffect(alpha = contentAlpha)
                                .then(upcomingAdditiveFade),
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 15.sp,
                        )
                    }
                }

                fun upcomingSection(startIndex: Int, endIndex: Int) {
                    if (endIndex <= startIndex) return
                    items(
                        count = endIndex - startIndex,
                        key = { upcomingEntries[startIndex + it].key },
                        contentType = { "queue_upcoming_row" },
                    ) { offset ->
                        val index = startIndex + offset
                        val entry = upcomingEntries[index]
                        val dragInfo = dragLayoutTargetState.value
                        val dragOrderStillMatches = dragLatched && displayGeometry != null
                        val currentDragIndex = dragInfo?.first
                        val isDraggedRow = index == currentDragIndex
                        val isSettlingRow = !dragOrderStillMatches && settlingKey == entry.key
                        val targetDisplacement = if (dragInfo != null && itemHeightPx.intValue > 0) {
                            val (fromIdx, _, currentTarget) = dragInfo
                            when {
                                index == fromIdx -> 0f
                                currentTarget != null &&
                                    ((currentTarget > fromIdx && index > fromIdx && index <= currentTarget) ||
                                        (currentTarget < fromIdx && index >= currentTarget && index < fromIdx)) ->
                                    if (currentTarget > fromIdx) -itemHeightPx.intValue.toFloat()
                                    else itemHeightPx.intValue.toFloat()
                                else -> 0f
                            }
                        } else 0f

                        // 整个拖拽期间保持每行位移弹簧挂载，避开“跨过瞬间才创建 Animatable 导致零动画跳变”，
                        // 新顺序回传首帧 displayGeometry 立刻失效，同步归零位移并与原位槽无缝衔接（零闪跳）；
                        // 同时把 translationY 挂在 SongSwipeActionsRow 外侧（其 clipToBounds 之前），避免经过歌曲被裁切消失。
                        val animatedDisplacement = if (dragOrderStillMatches) {
                            animateFloatAsState(
                                targetValue = targetDisplacement,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 520f,
                                ),
                                label = "queueReorderDisp_${entry.key}",
                            ).value
                        } else 0f

                        val outerRowModifier = (if (rowsTransition == null && editControlsMounted && !dragLatched && settlingKey == null) {
                            Modifier.animateItem(
                                fadeInSpec = tween(120),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 460f,
                                ),
                            )
                        } else Modifier)
                            .zIndex(if (isSettlingRow) 2f else 0f)
                            .graphicsLayer {
                                translationY = overscrollOffsetPx +
                                    animatedDisplacement +
                                    if (isSettlingRow) settleOffsetY.value else 0f
                                val s = if (isSettlingRow) settleScale.value else 1f
                                scaleX = s
                                scaleY = s
                            }
                            .then(liveRowsModifier)

                        val settlingLift = if (isSettlingRow) {
                            ((settleScale.value - 1f) / 0.022f).coerceIn(0f, 1f)
                        } else 0f

                        SongSwipeActionsRow(
                            enableSwipeRight = false,
                            enableSwipeLeft = !inRoom && !editMode && !dragLatched,
                            onRemove = { removeSingleEntry(entry) },
                            modifier = outerRowModifier,
                        ) {
                            QueueSongRow(
                                entry = entry,
                                index = index,
                                horizontalPadding = horizontalPadding,
                                editMode = editMode && !inRoom,
                                editControlsMounted = editControlsMounted,
                                animateEditEnter = animateEditEnter,
                                copyNamesEnabled = active && !editMode && !dragLatched,
                                isPlaying = inRoom && index == currentQueueIndex,
                                showPlayingWaveform = inRoom,
                                isSelected = { entry.key in selectedIds },
                                showDragHandle = !inRoom,
                                showDivider = landscapeHeader && (index < endIndex - 1),
                                normalFade = upcomingNormalFade,
                                additiveFade = upcomingAdditiveFade,
                                dragging = isDraggedRow,
                                hideWhenDragging = true,
                                floatingLift = settlingLift,
                                rowAlpha = contentAlpha,
                                density = density,
                                onRowMeasured = { if (itemHeightPx.intValue == 0) itemHeightPx.intValue = it },
                                onClick = { selectEntry(entry) },
                                onLongClick = { bounds ->
                                    if (!inRoom && !editMode && !dragLatched) {
                                        Vibrator.click(context)
                                        rowMenuEntry = entry
                                        rowMenuAnchorBounds = bounds
                                        rowMenuOpen = true
                                    }
                                },
                            )
                        }
                    }
                }

                upcomingSection(0, autoplaySectionIndex.coerceIn(0, upcomingEntries.size))
                if (showAutoplayHeader) {
                    item(key = PlayerQueueAutoplaySectionKey) {
                        QueueAutoplayHeader(
                            modifier = Modifier
                                .graphicsLayer { translationY = overscrollOffsetPx }
                                .then(liveRowsModifier)
                                .onSizeChanged { autoplayHeadingHeightPx = it.height }
                                .padding(horizontal = horizontalPadding),
                            additiveFade = upcomingAdditiveFade,
                            alpha = contentAlpha,
                        )
                    }
                    upcomingSection(autoplaySectionIndex.coerceIn(0, upcomingEntries.size), upcomingEntries.size)
                }

                item(key = "queue_bottom_space") {
                    Spacer(Modifier.height(with(density) { tailHeightPx.toDp() }))
                }
            }

            // 切歌平滑行位移覆盖层（仅在 400ms 过渡窗口内绘制，不改动 LazyColumn 槽位与吸顶头；
            // 行透明度直传叶子，避免父层 alpha < 1f 破坏 BlendMode.Plus）
            rowsTransition?.let { motion ->
                val destination = motion.after.orEmpty()
                val ids = (motion.before.keys - destination.keys) +
                    (destination.keys - motion.before.keys) +
                    destination.keys.intersect(motion.before.keys)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clearAndSetSemantics {},
                ) {
                    for (id in ids) key(id) {
                        val visual = destination[id] ?: motion.before.getValue(id)
                        val transitionRowAlpha: () -> Float = {
                            contentAlpha().coerceIn(0f, 1f) *
                                motion.frame(id, listState.layoutInfo).placement.opacity.coerceIn(0f, 1f)
                        }
                        val rowModifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val placement = motion.frame(id, listState.layoutInfo).placement
                                val bounce = if (visual.history) historyTopBouncePx() else overscrollOffsetPx
                                translationY = placement.top + bounce
                            }
                            .drawWithContent {
                                val layout = listState.layoutInfo
                                val bounce = if (visual.history) historyTopBouncePx() else overscrollOffsetPx
                                val top = motion.frame(id, layout).placement.top + bounce
                                val sectionTop = if (visual.history) stickyContentTopPx() else upcomingContentTopPx()
                                val sectionBottom = if (visual.history) {
                                    layout.visibleItemsInfo.firstOrNull { it.key == PlayerQueueCurrentHeaderKey }
                                        ?.let { it.offset + historyTopBouncePx() - historyGapPx }
                                        ?: if (listState.firstVisibleItemIndex > currentHeaderIndex) 0f else Float.POSITIVE_INFINITY
                                } else Float.POSITIVE_INFINITY
                                val clipTop = (sectionTop - top).coerceIn(0f, size.height)
                                val clipBottom = (sectionBottom - top).coerceIn(clipTop, size.height)
                                clipRect(top = clipTop, bottom = clipBottom) { this@drawWithContent.drawContent() }
                            }
                        val entry = visual.entry
                        if (entry == null) {
                            QueueAutoplayHeader(
                                modifier = rowModifier.padding(horizontal = horizontalPadding),
                                additiveFade = upcomingAdditiveFade,
                                alpha = transitionRowAlpha,
                            )
                        } else {
                            QueueSongRow(
                                entry = entry,
                                index = 0,
                                horizontalPadding = horizontalPadding,
                                copyNamesEnabled = false,
                                showDragHandle = !visual.history,
                                showDivider = false,
                                normalFade = if (visual.history) historyNormalFade else upcomingNormalFade,
                                additiveFade = if (visual.history) historyAdditiveFade else upcomingAdditiveFade,
                                rowAlpha = transitionRowAlpha,
                                density = density,
                                modifier = rowModifier,
                                interactive = false,
                                onClick = {},
                                onLongClick = {},
                            )
                        }
                    }
                }
            }

            // 拖拽中的悬浮行卡片（带苹果风轻浮缩放与柔光背板，上沿限制在吸顶控制栏底边以下，松手无缝衔接入位弹簧）
            val floatingDrag = displayGeometry?.takeIf { dragLatched }
            val floatingIndex = floatingDrag?.fromIndex
            val floatingEntry = floatingIndex?.let { upcomingEntries.getOrNull(it) }
            if (floatingDrag != null && floatingEntry != null && itemHeightPx.intValue > 0) {
                val liftScale = remember(floatingEntry.key) { Animatable(1f) }
                LaunchedEffect(floatingEntry.key, dragActive) {
                    if (dragActive) {
                        liftScale.animateTo(
                            targetValue = 1.022f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 560f,
                            ),
                        )
                    }
                }
                val isCommitSettling = !dragActive && settlingKey == floatingEntry.key
                val activeScale = if (isCommitSettling) settleScale.value else liftScale.value
                val activeLift = ((activeScale - 1f) / 0.022f).coerceIn(0f, 1f)
                QueueSongRow(
                    entry = floatingEntry,
                    index = floatingIndex,
                    horizontalPadding = horizontalPadding,
                    editMode = editMode,
                    editControlsMounted = editControlsMounted,
                    animateEditEnter = animateEditEnter,
                    copyNamesEnabled = false,
                    isSelected = { floatingEntry.key in selectedIds },
                    showDragHandle = true,
                    dragging = true,
                    hideWhenDragging = false,
                    floatingLift = activeLift,
                    rowAlpha = contentAlpha,
                    density = density,
                    onClick = {},
                    onLongClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset {
                            val top = if (isCommitSettling) {
                                dragCommitTargetTopPx + settleOffsetY.value
                            } else {
                                val info = listState.layoutInfo
                                val controlsBottom = info.visibleItemsInfo
                                    .firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
                                    ?.let { (it.offset + it.size).coerceAtLeast(0) }
                                    ?: info.viewportStartOffset
                                QueueDragMath.clampDraggedTop(
                                    floatingDrag.draggedTopPx,
                                    itemHeightPx.intValue,
                                    maxOf(info.viewportStartOffset, controlsBottom),
                                    info.viewportEndOffset,
                                )
                            }
                            IntOffset(0, (top + overscrollOffsetPx).roundToInt())
                        }
                        .graphicsLayer {
                            scaleX = activeScale
                            scaleY = activeScale
                        }
                        .zIndex(10f),
                )
            }

            // 苹果风右侧自动隐退细滚动条
            val historyPaddingHeight = (emptyHistoryPaddingPx - historyHeadingHeightPx).coerceAtLeast(0f)
            val historyListHeight = if (showHistorySection) {
                historyHeadingHeightPx + historyPaddingHeight + historyEntries.size * rowHeightPx
            } else 0f
            val beforeUpcomingHeight = historyListHeight +
                (if (historyEntries.isNotEmpty()) historyGapPx else 0f) +
                inlineHeaderHeightPx + controlsHeadingHeightPx
            val fullListScrollbar = landscapeHeader && !inRoom
            PlayerQueueScrollbar(
                enabled = !initialScrollPending && !automaticScrollInProgress,
                isScrolling = { active && selected && listState.isScrollInProgress },
                viewportTop = {
                    if (fullListScrollbar) 0f
                    else if (!inRoom) {
                        val controls = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
                        controls?.let { (it.offset + it.size).toFloat() + historyTopBouncePx() }
                    } else 0f
                },
                contentStart = {
                    val items = listState.layoutInfo.visibleItemsInfo
                    val row = items.firstOrNull { it.key in upcomingEntryIndices }
                    val index = row?.let { upcomingEntryIndices[it.key] }
                    val autoplayH = if (showAutoplayHeader) autoplayHeadingHeightPx.toFloat() else 0f
                    val start = if (row != null && index != null) {
                        row.offset - index * rowHeightPx - if (index >= autoplaySectionIndex) autoplayH else 0f
                    } else {
                        items.firstOrNull { it.key == PlayerQueueAutoplaySectionKey }
                            ?.let { it.offset - autoplaySectionIndex * rowHeightPx }
                            ?: items.firstOrNull { it.key == "queue_bottom_space" }
                                ?.let { it.offset - upcomingEntries.size * rowHeightPx - autoplayH }
                    }
                    if (fullListScrollbar) {
                        val hRow = items.firstOrNull { it.key in historyEntryIndices }
                        val hIdx = hRow?.let { historyEntryIndices[it.key] }
                        val fullStart = when {
                            hRow != null && hIdx != null ->
                                hRow.offset - historyHeadingHeightPx - historyPaddingHeight - hIdx * rowHeightPx
                            items.any { it.key == PlayerQueueCurrentHeaderKey } ->
                                items.first { it.key == PlayerQueueCurrentHeaderKey }.offset -
                                    historyListHeight - (if (historyEntries.isNotEmpty()) historyGapPx else 0f)
                            start != null -> start - beforeUpcomingHeight
                            else -> items.firstOrNull { it.key == PlayerQueueUpcomingControlsKey }
                                ?.let { it.offset - beforeUpcomingHeight + controlsHeadingHeightPx }
                        }
                        fullStart?.plus(overscrollOffsetPx)
                    } else start?.plus(overscrollOffsetPx)
                },
                contentHeight = (if (fullListScrollbar) beforeUpcomingHeight else 0f) +
                    upcomingEntries.size * rowHeightPx + tailHeightPx +
                    if (showAutoplayHeader) autoplayHeadingHeightPx.toFloat() else 0f,
                initialViewportHeight = (viewportSize.height - if (fullListScrollbar) 0f else
                    inlineHeaderHeightPx + controlsHeadingHeightPx).coerceAtLeast(0f),
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = contentAlpha().coerceIn(0f, 1f) },
            )
        }
    }

    // 队列右侧「更多」液态玻璃菜单（二级级联「排序」置于末位，首次展开前零挂载，切入批量编辑时退场不被裁断）
    val everOpenedQueueMenu = remember { booleanArrayOf(false) }
    if (showQueueMenu) everOpenedQueueMenu[0] = true
    if (everOpenedQueueMenu[0]) {
        QueueActionsDropdownMenu(
            visible = showQueueMenu,
            anchorBounds = queueMenuAnchorBounds,
            onAnchorProgress = queueMenuFollow::onProgress,
            dragSelectState = queueMenuDragSelect,
            likeAllEnabled = !likeAllBusy,
            savePlaylistEnabled = !savePlaylistBusy,
            onLikeAll = {
                showQueueMenu = false
                confirmLikeAll = true
            },
            onSavePlaylist = {
                showQueueMenu = false
                savePlaylistName = queueTitle.orEmpty().take(20)
                showSavePlaylistDialog = true
            },
            onBatchEdit = {
                showQueueMenu = false
                animateEditEnter = true
                editControlsHold = true
                editMode = true
                selectedIds.clear()
            },
            onSortTitle = { descending ->
                showQueueMenu = false
                queueScope.launch {
                    MediaController.sortQueue(compareBy { it.title ?: "" }, descending = descending)
                }
            },
            onSortDuration = { descending ->
                showQueueMenu = false
                queueScope.launch {
                    MediaController.sortQueue(compareBy { it.duration }, descending = descending)
                }
            },
            onDismiss = { showQueueMenu = false },
        )
    }

    // 行长按液态玻璃菜单：「从队列移除」
    val everOpenedRowMenu = remember { booleanArrayOf(false) }
    if (rowMenuOpen) everOpenedRowMenu[0] = true
    if (everOpenedRowMenu[0]) {
        LiquidDropdownLayout(
            expanded = rowMenuOpen,
            anchorBounds = rowMenuAnchorBounds,
            onDismissRequest = { rowMenuOpen = false },
            glasmioBackdrop = LocalTitlePageGlasmioBackdrop.current,
        ) {
            LiquidDropdownColumn {
                LiquidDropdownRow(
                    text = stringResource(R.string.queue_remove),
                    selected = false,
                    showSelectedIcon = false,
                    isFirst = true,
                    isLast = true,
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.ic_song_menu_trash),
                            contentDescription = null,
                            tint = QueueDestructiveRed,
                            modifier = Modifier.size(19.dp),
                        )
                    },
                    onClick = {
                        val target = rowMenuEntry
                        rowMenuOpen = false
                        if (target != null) removeSingleEntry(target)
                    },
                )
            }
        }
    }

    // 批量编辑删除确认
    if (confirmBulkDelete) {
        OptionDialog(
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(52.dp),
                )
            },
            title = stringResource(R.string.queue_delete_confirm, selectedIds.size),
            content = null,
            positiveContent = stringResource(R.string.queue_delete),
            destructive = true,
            negativeContent = stringResource(R.string.common_cancel),
            onPositive = {
                confirmBulkDelete = false
                val indicesToRemove = entries
                    .filter { it.key in selectedIds }
                    .map { it.rawIndex }
                selectedIds.clear()
                editMode = false
                queueScope.launch { MediaController.removeQueueItems(indicesToRemove) }
            },
            onNegative = { confirmBulkDelete = false },
            onDismissRequest = { confirmBulkDelete = false },
        )
    }

    // 将队列全部添加到喜欢确认
    if (confirmLikeAll) {
        val allTracks = entries.map { it.item }
        OptionDialog(
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_song_menu_star),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )
            },
            title = stringResource(R.string.queue_like_all),
            content = {
                Text(
                    text = stringResource(R.string.queue_like_all_confirm, allTracks.size),
                    fontSize = 14.sp,
                )
            },
            positiveContent = stringResource(R.string.common_ok),
            negativeContent = stringResource(R.string.common_cancel),
            onPositive = {
                confirmLikeAll = false
                if (likeAllBusy) return@OptionDialog
                likeAllBusy = true
                queueScope.launch {
                    val outcome = QueueCollectionActions.likeAllQueueTracks(allTracks)
                    likeAllBusy = false
                    mochiToast?.show(
                        title = context.getString(R.string.queue_like_all),
                        subtitle = context.getString(R.string.queue_liked_count, outcome.savedCount, outcome.totalCount),
                    )
                }
            },
            onNegative = { confirmLikeAll = false },
            onDismissRequest = { confirmLikeAll = false },
        )
    }

    // 将队列存为歌单输入框
    if (showSavePlaylistDialog) {
        val allTracks = entries.map { it.item }
        SonifyDialog(
            onDismissRequest = { if (!savePlaylistBusy) showSavePlaylistDialog = false },
            title = stringResource(R.string.queue_save_playlist),
            content = {
                SonifyDialogTextField(
                    value = savePlaylistName,
                    onValueChange = { savePlaylistName = it },
                    placeholder = stringResource(R.string.queue_save_playlist_hint),
                    enabled = !savePlaylistBusy,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            positiveContent = stringResource(R.string.common_ok),
            onPositive = {
                if (savePlaylistBusy || savePlaylistName.isBlank()) return@SonifyDialog
                savePlaylistBusy = true
                val targetName = savePlaylistName.trim()
                queueScope.launch {
                    val result = QueueCollectionActions.saveQueueAsPlaylist(targetName, allTracks)
                    savePlaylistBusy = false
                    showSavePlaylistDialog = false
                    result.onSuccess { outcome ->
                        mochiToast?.show(
                            title = targetName,
                            subtitle = context.getString(
                                R.string.queue_playlist_count,
                                outcome.savedCount,
                                outcome.totalCount,
                            ),
                        )
                    }.onFailure { e ->
                        Toast.makeText(
                            context,
                            e.message ?: context.getString(R.string.queue_collection_failed),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
            negativeContent = stringResource(R.string.common_cancel),
            onNegative = { showSavePlaylistDialog = false },
            positiveEnabled = !savePlaylistBusy && savePlaylistName.isNotBlank(),
            negativeEnabled = !savePlaylistBusy,
            dismissEnabled = !savePlaylistBusy,
            closeOnPositive = false,
        )
    }
}

/**
 * 队列「继续播放」右侧「更多」菜单（1:1 复用播放页 `NowPlayingMoreMenu` 的 Glasmio 两级级联液态玻璃菜单）：
 * 一级顺序：将队列添加到喜欢 → 将队列存为歌单 → 批量编辑 → 排序（置于末位，点击或长按滑选悬停 500ms 展开二级级联卡片）。
 */
@Composable
private fun QueueActionsDropdownMenu(
    visible: Boolean,
    anchorBounds: IntRect,
    onAnchorProgress: (LiquidDropdownProgress) -> Unit,
    dragSelectState: DropdownPanelDragSelectState,
    likeAllEnabled: Boolean,
    savePlaylistEnabled: Boolean,
    onLikeAll: () -> Unit,
    onSavePlaylist: () -> Unit,
    onBatchEdit: () -> Unit,
    onSortTitle: (descending: Boolean) -> Unit,
    onSortDuration: (descending: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cascading = rememberSonifyCascadingState<QueueMenuSection>(parentVisible = visible)
    val sortTitle = stringResource(R.string.queue_sort)
    val rowTextColor = Color.Black withNight Color.White

    LiquidDropdownLayout(
        expanded = visible,
        anchorBounds = anchorBounds,
        onDismissRequest = onDismiss,
        glasmioBackdrop = LocalTitlePageGlasmioBackdrop.current,
        recedeFraction = { cascading.geometry },
        backEnabled = !cascading.isSubmenuExpanded,
        onFractionProgress = onAnchorProgress,
        dragSelectState = dragSelectState,
        overlayContent = { overlayScope ->
            SonifyCascadingSubmenuOverlay(
                overlayScope = overlayScope,
                state = cascading,
                onDismissAll = onDismiss,
                maxHeight = 280.dp,
                enableDragSelect = { true },
                header = { sectionKey, headerState ->
                    when (sectionKey) {
                        QueueMenuSection.Sort -> SonifyCascadingSubmenuHeader(
                            title = sortTitle,
                            headerState = headerState,
                            leadingIcon = painterResource(R.drawable.ic_sort),
                        )
                    }
                },
                body = { sectionKey ->
                    when (sectionKey) {
                        QueueMenuSection.Sort -> {
                            val sortOptions = listOf(
                                R.string.queue_sort_title_asc to { onSortTitle(false) },
                                R.string.queue_sort_title_desc to { onSortTitle(true) },
                                R.string.queue_sort_duration_asc to { onSortDuration(false) },
                                R.string.queue_sort_duration_desc to { onSortDuration(true) },
                            )
                            sortOptions.forEachIndexed { idx, (labelRes, action) ->
                                LiquidDropdownRow(
                                    text = stringResource(labelRes),
                                    selected = false,
                                    showSelectedIcon = false,
                                    isFirst = idx == 0,
                                    isLast = idx == sortOptions.lastIndex,
                                    onClick = {
                                        Vibrator.click(context)
                                        action()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) {
        LiquidDropdownColumn(
            modifier = Modifier
                .width(QueueMenuPanelWidth)
                .heightIn(max = liquidDropdownHeightCap(anchorBounds)),
            onFitsOnScreen = { fits -> dragSelectState.fitsOnScreen = fits },
        ) {
            LiquidDropdownRow(
                text = stringResource(R.string.queue_like_all),
                selected = false,
                showSelectedIcon = false,
                enabled = likeAllEnabled,
                isFirst = true,
                leadingIcon = painterResource(R.drawable.ic_song_menu_star_outline),
                modifier = Modifier.graphicsLayer { alpha = cascading.parentContentAlpha() },
                onClick = {
                    Vibrator.click(context)
                    onLikeAll()
                },
            )
            LiquidDropdownRow(
                text = stringResource(R.string.queue_save_playlist),
                selected = false,
                showSelectedIcon = false,
                enabled = savePlaylistEnabled,
                leadingIcon = painterResource(R.drawable.ic_song_menu_playlist),
                modifier = Modifier.graphicsLayer { alpha = cascading.parentContentAlpha() },
                onClick = {
                    Vibrator.click(context)
                    onSavePlaylist()
                },
            )
            LiquidDropdownRow(
                text = stringResource(R.string.queue_batch_edit),
                selected = false,
                showSelectedIcon = false,
                leadingIcon = painterResource(R.drawable.ic_checklist),
                modifier = Modifier.graphicsLayer { alpha = cascading.parentContentAlpha() },
                onClick = {
                    Vibrator.click(context)
                    onBatchEdit()
                },
            )
            CompositionLocalProvider(LocalMenuEntryAutoNavigateDelayMillis provides 500L) {
                LiquidDropdownRow(
                    text = sortTitle,
                    selected = false,
                    showSelectedIcon = false,
                    isLast = true,
                    leadingIcon = painterResource(R.drawable.ic_sort),
                    modifier = Modifier
                        .cascadingSourceRowBounds(
                            state = cascading,
                            key = QueueMenuSection.Sort,
                            isLast = true,
                        )
                        .graphicsLayer { alpha = cascading.parentRowAlpha(QueueMenuSection.Sort) },
                    trailing = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_action_next),
                            contentDescription = null,
                            modifier = Modifier.height(9.dp),
                            tint = rowTextColor.copy(alpha = 0.45f),
                        )
                    },
                    onClick = {
                        Vibrator.click(context)
                        cascading.toggle(QueueMenuSection.Sort)
                    },
                )
            }
        }
    }
}

/**
 * 顶部苹果风大胶囊模式按钮（对标 MeiloX `QueueModeButton`）：
 * 未选中白 10% 底 + 白 80% 图标；选中白 45% 底 + `BlendMode.DstOut` 镂空反色图标。
 */
@Composable
private fun QueueModeCapsuleButton(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    alpha: () -> Float = { 1f },
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .overlayEffect(alpha = alpha)
            .clip(Capsule())
            .background(Color.White.copy(alpha = if (selected) 0.45f else 0.10f))
            .semantics {
                this.selected = selected
                this.role = Role.Button
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = if (selected) Color.White else Color.White.copy(alpha = if (enabled) 0.80f else 0.30f),
            modifier = Modifier
                .size(22.dp)
                .then(
                    if (selected) {
                        Modifier.graphicsLayer {
                            blendMode = BlendMode.DstOut
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                    } else Modifier,
                ),
        )
    }
}

/** 首次进入队列页的轻量「播放模式」说明卡片（点击即永久关闭）。 */
@Composable
private fun QueueModesIntroBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(16.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), ContinuousRoundedRectangle(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.queue_modes_intro_title),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "✕",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 14.sp,
            )
        }
        QueueModeIntroRow(
            iconRes = R.drawable.ic_queue_infinity,
            title = stringResource(R.string.queue_autoplay),
            description = stringResource(R.string.queue_autoplay_description),
        )
        QueueModeIntroRow(
            iconRes = R.drawable.ic_queue_automix,
            title = stringResource(R.string.settings_play_crossfade_mode_automix),
            description = stringResource(R.string.queue_automix_description),
        )
    }
}

@Composable
private fun QueueModeIntroRow(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.88f),
            modifier = Modifier
                .padding(top = 1.dp)
                .size(18.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.90f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

/** 「∞ 自动连播 · 将继续播放类似音乐」分节标题（对标 MeiloX `QueueAutoplayHeader`）。 */
@Composable
private fun QueueAutoplayHeader(
    modifier: Modifier = Modifier,
    additiveFade: Modifier = Modifier,
    alpha: () -> Float = { 1f },
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .overlayEffect(alpha = alpha)
            .then(additiveFade)
            .padding(top = 16.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_queue_infinity),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(R.string.queue_autoplay),
                modifier = Modifier.padding(start = 6.dp),
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
            )
        }
        Text(
            text = stringResource(R.string.queue_autoplay_description),
            color = Color.White.copy(alpha = 0.50f),
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            style = LocalTextStyle.current.copy(platformStyle = QueueNoFontPaddingStyle),
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

/** 队列歌曲行（56dp 紧凑行高、46dp 圆角封面、右侧常驻 `≡` 拖拽把手 + 编辑模式多选框 + 长按锚点）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueSongRow(
    entry: QueueDisplayEntry,
    index: Int,
    horizontalPadding: Dp,
    editMode: Boolean = false,
    editControlsMounted: Boolean = editMode,
    animateEditEnter: Boolean = false,
    copyNamesEnabled: Boolean = true,
    isPlaying: Boolean = false,
    showPlayingWaveform: Boolean = false,
    isSelected: () -> Boolean = { false },
    showDragHandle: Boolean = true,
    showDivider: Boolean = false,
    normalFade: Modifier = Modifier,
    additiveFade: Modifier = Modifier,
    dragging: Boolean = false,
    hideWhenDragging: Boolean = false,
    floatingLift: Float = 0f,
    rowAlpha: () -> Float = { 1f },
    density: Density = LocalDensity.current,
    interactive: Boolean = true,
    onRowMeasured: (Int) -> Unit = {},
    onClick: () -> Unit,
    onLongClick: (IntRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val music = entry.item
    val floating = (dragging && !hideWhenDragging) || floatingLift > 0.01f
    val artists = music.artistsName
    val sourceKey = music.mediaId ?: music.uri
    val primaryColor = MaterialTheme.colorScheme.primary
    val selectionBgColor = primaryColor.copy(alpha = 0.16f)
    val rowCoordsRef = remember(entry.key) { arrayOfNulls<LayoutCoordinates>(1) }

    // 仅挂在左侧「勾选框 + 封面 + 歌名/歌手」内容区，严禁覆盖右侧 ≡ 拖拽把手，
    // 确保长按 ≡ 永远触发排序拖拽而非弹出「从队列移除」菜单。
    val contentClickModifier = if (interactive) {
        Modifier.combinedClickable(
            interactionSource = remember(entry.key) { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
            onLongClick = if (editMode) null else {
                {
                    val coords = rowCoordsRef[0]?.takeIf { it.isAttached }
                    val bounds = if (coords != null) {
                        val pos = coords.positionInWindow()
                        IntRect(
                            left = pos.x.roundToInt(),
                            top = pos.y.roundToInt(),
                            right = (pos.x + coords.size.width).roundToInt(),
                            bottom = (pos.y + coords.size.height).roundToInt(),
                        )
                    } else IntRect.Zero
                    onLongClick(bounds)
                }
            },
        )
    } else Modifier

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(QueueRowHeightDp)
            .onSizeChanged { onRowMeasured(it.height) }
            .onGloballyPositioned { rowCoordsRef[0] = it }
            .graphicsLayer {
                alpha = if (dragging && hideWhenDragging) 0f else 1f
                shape = QueueRowShapeLocal
                clip = false
            },
    ) {
        if (floatingLift > 0.005f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = rowAlpha().coerceIn(0f, 1f) }
                    .then(normalFade)
                    .drawBehind {
                        val r = 12.dp.toPx()
                        val insetX = (horizontalPadding.toPx() - 8.dp.toPx()).coerceAtLeast(0f)
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.12f * floatingLift),
                            topLeft = Offset(insetX, 1.dp.toPx()),
                            size = Size(
                                (size.width - insetX * 2f).coerceAtLeast(0f),
                                (size.height - 2.dp.toPx()).coerceAtLeast(0f),
                            ),
                            cornerRadius = CornerRadius(r, r),
                        )
                    },
            )
        }
        if (isSelected() || isPlaying) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = rowAlpha().coerceIn(0f, 1f) }
                    .then(normalFade)
                    .drawBehind {
                        val r = 10.dp.toPx()
                        val color = if (isSelected()) selectionBgColor else Color.White.copy(alpha = 0.08f)
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(horizontalPadding.toPx() - 6.dp.toPx(), 1.dp.toPx()),
                            size = Size(
                                size.width - (horizontalPadding.toPx() - 6.dp.toPx()) * 2f,
                                size.height - 2.dp.toPx(),
                            ),
                            cornerRadius = CornerRadius(r, r),
                        )
                    },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧可点击/长按区域：多选框 + 46dp 封面 + 歌名/歌手 + 声纹
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(contentClickModifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 批量编辑模式：Apple 原生列表编辑动效（全可见行同步零延迟临界阻尼弹簧，由左侧滑入并退回左侧）
                if (editControlsMounted) {
                    val checkboxVisibility = remember {
                        MutableTransitionState(if (animateEditEnter) false else editMode)
                    }.apply { targetState = editMode }
                    val checkboxSpringFloat = spring<Float>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 420f,
                    )
                    val checkboxSpringSize = spring<IntSize>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 420f,
                    )
                    AnimatedVisibility(
                        visibleState = checkboxVisibility,
                        enter = fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                            expandHorizontally(
                                animationSpec = checkboxSpringSize,
                                expandFrom = Alignment.Start,
                            ),
                        exit = fadeOut(tween(160, easing = FastOutLinearInEasing)) +
                            shrinkHorizontally(
                                animationSpec = checkboxSpringSize,
                                shrinkTowards = Alignment.Start,
                            ),
                        modifier = Modifier
                            .graphicsLayer { alpha = rowAlpha().coerceIn(0f, 1f) }
                            .then(normalFade),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val checkboxOffsetX by animateFloatAsState(
                                targetValue = if (editMode) 0f else -14f,
                                animationSpec = checkboxSpringFloat,
                                label = "cbOff_$index",
                            )
                            val checkboxScale by animateFloatAsState(
                                targetValue = if (editMode) 1f else 0.78f,
                                animationSpec = checkboxSpringFloat,
                                label = "cbScale_$index",
                            )
                            val checkboxBlurPx by transition.animateFloat(
                                transitionSpec = { checkboxSpringFloat },
                                label = "cbBlur",
                            ) { state ->
                                if (state == EnterExitState.Visible) 0f else with(density) { 4.dp.toPx() }
                            }
                            val checkboxBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkboxBlurPx > 0.01f) {
                                AndroidRenderEffect.createBlurEffect(
                                    checkboxBlurPx,
                                    checkboxBlurPx,
                                    android.graphics.Shader.TileMode.DECAL,
                                ).asComposeRenderEffect()
                            } else null

                            val rowSelected = isSelected()
                            val circleBg by animateColorAsState(
                                targetValue = if (rowSelected) primaryColor else Color.Transparent,
                                animationSpec = tween(durationMillis = 160),
                                label = "cbBg_$index",
                            )
                            val circleBorder by animateColorAsState(
                                targetValue = if (rowSelected) primaryColor else Color.White.copy(alpha = 0.42f),
                                animationSpec = tween(durationMillis = 160),
                                label = "cbBorder_$index",
                            )
                            Box(
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        translationX = checkboxOffsetX
                                        scaleX = checkboxScale
                                        scaleY = checkboxScale
                                        if (checkboxBlur != null) renderEffect = checkboxBlur
                                    }
                                    .clip(CircleShape)
                                    .background(circleBg, CircleShape)
                                    .border(
                                        width = 1.5.dp,
                                        color = circleBorder,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = rowSelected,
                                    enter = scaleIn(
                                        animationSpec = spring(
                                            dampingRatio = 0.75f,
                                            stiffness = 540f,
                                        ),
                                        initialScale = 0.5f,
                                    ) + fadeIn(tween(110)),
                                    exit = scaleOut(
                                        animationSpec = tween(100),
                                        targetScale = 0.6f,
                                    ) + fadeOut(tween(100)),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_checkmark),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                        }
                    }
                }

                // 46dp 圆角封面（挂载 normalFade，独立于 overlayEffect 的 Plus 混合层）
                ShadowImageWithCache(
                    dataLambda = { music.thumb },
                    contentDescription = null,
                    modifier = Modifier
                        .size(46.dp)
                        .graphicsLayer { alpha = rowAlpha().coerceIn(0f, 1f) }
                        .then(if (floating) Modifier.shadow(6.dp, ContinuousRoundedRectangle(5.dp)) else Modifier)
                        .then(normalFade),
                    cornerRadius = 5.dp,
                    shadowAlpha = 0f,
                    imageQuality = ImageQuality.LOW,
                )

                // 文本与声纹挂载 overlayEffect + additiveFade（叶子直传 rowAlpha，不破坏 BlendMode.Plus）
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .overlayEffect(alpha = rowAlpha)
                        .then(additiveFade),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp, end = if (showDragHandle) 6.dp else 0.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = music.title ?: defaultTitle,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.copySongName(
                                music.title,
                                SongNameField.Title,
                                onClick,
                                copyNamesEnabled,
                                sourceKey,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Normal,
                            style = if (floating) {
                                TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 3f))
                            } else LocalTextStyle.current,
                        )
                        Text(
                            text = artists ?: defaultArtistsName,
                            color = Color.White.copy(alpha = 0.50f),
                            modifier = Modifier.copySongName(
                                artists,
                                SongNameField.Artist,
                                onClick,
                                copyNamesEnabled,
                                sourceKey,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            style = if (floating) {
                                TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 2f))
                            } else LocalTextStyle.current,
                        )
                    }

                    // 一起听房间当前曲声纹
                    if (showPlayingWaveform && isPlaying && !editControlsMounted) {
                        AnimatedWaveformBars(
                            color = Color.White.copy(alpha = 0.88f),
                            active = true,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
            }

            // 常驻右侧拖拽排序把手（严格独立于左侧 combinedClickable，对标 MeiloX `line.3.horizontal` 24dp）
            if (showDragHandle) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .fillMaxHeight()
                        .overlayEffect(alpha = rowAlpha)
                        .then(additiveFade),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_queue_drag_handle),
                        contentDescription = stringResource(R.string.queue_reorder),
                        tint = QueueTrailingIconColor,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(start = horizontalPadding + 46.dp + 12.dp, end = horizontalPadding)
                    .graphicsLayer { alpha = rowAlpha().coerceIn(0f, 1f) }
                    .then(normalFade),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.10f),
            )
        }
    }
}

/**
 * 逐行视口裁切与上下边缘柔和羽化遮罩（对标 MeiloX `QueueViewportFadeNode`）：
 * - 精准裁掉滚动到吸顶控制栏（模式胶囊/继续播放/历史记录）后方的行内容，避免半透明穿帮；
 * - 仅对实际落入顶部/底部羽化带内的 1~2 行开辟局部 `saveLayer`，中间行零离屏开销；
 * - 对已经处于 `overlayEffect()` 离屏层的文本/图标设 `isolatedByOuterLayer = true`，不破坏 `BlendMode.Plus`。
 */
private fun Modifier.queueViewportFade(
    viewportCoordinates: LayoutCoordinates?,
    listState: LazyListState,
    overscrollOffset: () -> Float,
    animationTick: () -> Int,
    contentTop: () -> Float,
    topFadeHeight: () -> Float,
    bottomFadeHeight: () -> Float,
    isolatedByOuterLayer: Boolean,
): Modifier = this then QueueViewportFadeElement(
    viewportCoordinates = viewportCoordinates,
    listState = listState,
    overscrollOffset = overscrollOffset,
    animationTick = animationTick,
    contentTop = contentTop,
    topFadeHeight = topFadeHeight,
    bottomFadeHeight = bottomFadeHeight,
    isolatedByOuterLayer = isolatedByOuterLayer,
)

private data class QueueViewportFadeElement(
    val viewportCoordinates: LayoutCoordinates?,
    val listState: LazyListState,
    val overscrollOffset: () -> Float,
    val animationTick: () -> Int,
    val contentTop: () -> Float,
    val topFadeHeight: () -> Float,
    val bottomFadeHeight: () -> Float,
    val isolatedByOuterLayer: Boolean,
) : ModifierNodeElement<QueueViewportFadeNode>() {
    override fun create() = QueueViewportFadeNode(
        viewportCoordinates = viewportCoordinates,
        listState = listState,
        overscrollOffset = overscrollOffset,
        animationTick = animationTick,
        contentTop = contentTop,
        topFadeHeight = topFadeHeight,
        bottomFadeHeight = bottomFadeHeight,
        isolatedByOuterLayer = isolatedByOuterLayer,
    )

    override fun update(node: QueueViewportFadeNode) {
        node.update(
            viewportCoordinates = viewportCoordinates,
            listState = listState,
            overscrollOffset = overscrollOffset,
            animationTick = animationTick,
            contentTop = contentTop,
            topFadeHeight = topFadeHeight,
            bottomFadeHeight = bottomFadeHeight,
            isolatedByOuterLayer = isolatedByOuterLayer,
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "queueViewportFade"
    }
}

private class QueueViewportFadeNode(
    private var viewportCoordinates: LayoutCoordinates?,
    private var listState: LazyListState,
    private var overscrollOffset: () -> Float,
    private var animationTick: () -> Int,
    private var contentTop: () -> Float,
    private var topFadeHeight: () -> Float,
    private var bottomFadeHeight: () -> Float,
    private var isolatedByOuterLayer: Boolean,
) : Modifier.Node(), GlobalPositionAwareModifierNode, DrawModifierNode {
    private var contentCoordinates: LayoutCoordinates? = null
    private var lastPositionInRoot: Offset = Offset.Unspecified
    private var viewportBrush: Brush? = null
    private var cachedFadeTop = Float.NaN
    private var cachedHeight = Float.NaN
    private var cachedTopFade = Float.NaN
    private var cachedBottomFade = Float.NaN

    fun update(
        viewportCoordinates: LayoutCoordinates?,
        listState: LazyListState,
        overscrollOffset: () -> Float,
        animationTick: () -> Int,
        contentTop: () -> Float,
        topFadeHeight: () -> Float,
        bottomFadeHeight: () -> Float,
        isolatedByOuterLayer: Boolean,
    ) {
        val changed = this.viewportCoordinates !== viewportCoordinates ||
            this.listState !== listState ||
            this.overscrollOffset !== overscrollOffset ||
            this.animationTick !== animationTick ||
            this.contentTop !== contentTop ||
            this.topFadeHeight !== topFadeHeight ||
            this.bottomFadeHeight !== bottomFadeHeight ||
            this.isolatedByOuterLayer != isolatedByOuterLayer
        this.viewportCoordinates = viewportCoordinates
        this.listState = listState
        this.overscrollOffset = overscrollOffset
        this.animationTick = animationTick
        this.contentTop = contentTop
        this.topFadeHeight = topFadeHeight
        this.bottomFadeHeight = bottomFadeHeight
        this.isolatedByOuterLayer = isolatedByOuterLayer
        if (changed) invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        contentCoordinates = coordinates
        val pos = coordinates.positionInRoot()
        if (pos != lastPositionInRoot) {
            lastPositionInRoot = pos
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        // 读取列表布局、回弹位移与拖拽动画帧以建立绘制期快照订阅，每帧精确刷新且零重组
        val layout = listState.layoutInfo
        @Suppress("UNUSED_VARIABLE")
        val bounce = overscrollOffset()
        @Suppress("UNUSED_VARIABLE")
        val tick = animationTick()
        val viewport = viewportCoordinates
        val content = contentCoordinates
        val top = if (viewport?.isAttached == true && content?.isAttached == true) {
            viewport.localPositionOf(content, Offset.Zero).y
        } else null
        val visibleTop = contentTop().coerceAtLeast(0f)
        val clipTop = if (top != null) (visibleTop - top).coerceIn(0f, size.height) else 0f
        if (clipTop >= size.height) return

        if (top == null) {
            clipRect(top = clipTop) { this@draw.drawContent() }
            return
        }
        val height = (layout.viewportEndOffset - layout.viewportStartOffset).toFloat()
        if (height <= 0f) {
            clipRect(top = clipTop) { this@draw.drawContent() }
            return
        }

        val fadeTop = visibleTop.coerceAtMost(height)
        val fadeSpan = (height - fadeTop).coerceAtLeast(1f)
        val topFadePx = topFadeHeight().coerceIn(0f, fadeSpan * 0.5f)
        val bottomFadePx = bottomFadeHeight().coerceIn(0f, fadeSpan * 0.5f)
        val topFadeFrac = (topFadePx / fadeSpan).coerceIn(0f, 0.5f)
        val bottomFadeFrac = (bottomFadePx / fadeSpan).coerceIn(0f, 0.5f)

        val needsMask = (topFadePx > 0.5f && top < fadeTop + topFadePx) ||
            (bottomFadePx > 0.5f && top + size.height > height - bottomFadePx)
        if (!needsMask) {
            clipRect(top = clipTop) { this@draw.drawContent() }
            return
        }

        if (viewportBrush == null ||
            cachedFadeTop != fadeTop ||
            cachedHeight != height ||
            cachedTopFade != topFadeFrac ||
            cachedBottomFade != bottomFadeFrac
        ) {
            viewportBrush = Brush.verticalGradient(
                0f to if (topFadeFrac > 0f) Color.Transparent else Color.Black,
                topFadeFrac to Color.Black,
                1f - bottomFadeFrac to Color.Black,
                1f to if (bottomFadeFrac > 0f) Color.Transparent else Color.Black,
                startY = fadeTop,
                endY = height,
            )
            cachedFadeTop = fadeTop
            cachedHeight = height
            cachedTopFade = topFadeFrac
            cachedBottomFade = bottomFadeFrac
        }

        val native = if (!isolatedByOuterLayer) drawContext.canvas.nativeCanvas else null
        val checkpoint = native?.saveLayer(0f, 0f, size.width, size.height, null)
        try {
            clipRect(top = clipTop) { this@draw.drawContent() }
            translate(top = -top) {
                drawRect(
                    brush = checkNotNull(viewportBrush),
                    topLeft = Offset(0f, top),
                    size = size,
                    blendMode = BlendMode.DstIn,
                )
            }
        } finally {
            if (native != null && checkpoint != null) {
                native.restoreToCount(checkpoint)
            }
        }
    }
}

/**
 * 右侧苹果风自动隐退细滚动条（对标 MeiloX `PlayerQueueScrollbar`）：
 * 宽 3dp、白 50%，滚动时立刻显形，停滚 500ms 后 250ms 淡出。
 */
@Composable
private fun PlayerQueueScrollbar(
    enabled: Boolean,
    isScrolling: () -> Boolean,
    viewportTop: () -> Float?,
    contentStart: () -> Float?,
    contentHeight: Float,
    initialViewportHeight: Float,
    modifier: Modifier = Modifier,
) {
    val opacity = remember { Animatable(0f) }
    val scrollingNow by rememberUpdatedState(isScrolling)
    val viewportTopNow by rememberUpdatedState(viewportTop)
    val contentStartNow by rememberUpdatedState(contentStart)
    LaunchedEffect(enabled) {
        if (!enabled) {
            opacity.snapTo(0f)
            return@LaunchedEffect
        }
        var previousOffset: Float? = null
        snapshotFlow {
            if (!scrollingNow()) return@snapshotFlow null
            val top = viewportTopNow()?.coerceAtLeast(0f) ?: return@snapshotFlow null
            val start = contentStartNow() ?: return@snapshotFlow null
            (top - start).coerceAtLeast(0f)
        }.collectLatest { offset ->
            val moved = offset != null && previousOffset?.let { abs(offset - it) > 0.5f } == true
            previousOffset = offset
            if (moved) opacity.snapTo(1f)
            delay(500)
            opacity.animateTo(0f, tween(250))
        }
    }
    Box(
        modifier.drawWithContent {
            drawContent()
            if (!enabled || opacity.value <= 0f) return@drawWithContent
            val top = viewportTop()?.coerceIn(0f, size.height) ?: return@drawWithContent
            val start = contentStart() ?: return@drawWithContent
            val viewport = size.height - top
            val inset = 2.dp.toPx()
            val width = 3.dp.toPx()
            val trackHeight = viewport - inset * 2f
            if (viewport <= 0f || contentHeight <= viewport || trackHeight <= 0f) return@drawWithContent
            val initialTrackHeight = (initialViewportHeight - inset * 2f).coerceAtLeast(0f)
            val thumbHeight = maxOf(32.dp.toPx(), initialTrackHeight * initialViewportHeight / contentHeight)
            val fraction = ((top - start) / (contentHeight - viewport)).coerceIn(0f, 1f)
            clipRect(top = top + inset, bottom = size.height - inset) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.5f * opacity.value),
                    topLeft = Offset(
                        size.width - inset - width,
                        top + inset + (trackHeight - thumbHeight).coerceAtLeast(0f) * fraction,
                    ),
                    size = Size(width, thumbHeight),
                    cornerRadius = CornerRadius(width / 2f),
                )
            }
        },
    )
}
