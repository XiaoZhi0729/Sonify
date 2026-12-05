package yos.music.player.ui.pages.listentogether

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.kyant.capsule.Continuity
import com.kyant.capsule.ContinuousCapsule
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.listentogether.MusicRoomBrief
import yos.music.player.data.listentogether.RoomSession
import yos.music.player.data.listentogether.toRoomSong
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.AppleSearchField
import yos.music.player.ui.widgets.basic.SearchCancelButton
import yos.music.player.ui.widgets.basic.SearchFieldRow
import yos.music.player.ui.widgets.basic.SearchMorphSpec
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.rememberRawImeAnimatedBottomPxState
import yos.music.player.ui.widgets.basic.rememberRawImeTargetVisibleState
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiAvatarStack
import yos.music.player.ui.widgets.mochi.MochiButton
import yos.music.player.ui.widgets.mochi.MochiButtonDefaults
import yos.music.player.ui.widgets.mochi.MochiButtonStyle
import yos.music.player.ui.widgets.mochi.MochiSegmentedControl
import yos.music.player.ui.widgets.mochi.mochiPressDeform

/**
 * 一起听（众乐房）广场页（纯正 Apple / Sonify 视觉语言）。
 *
 * - 顶部对齐捐赠页：右上角 `TitleBarIcon(Refresh)` + 下拉刷新（手势/点击共用同一刷新态，自动抢占旧分页请求）；
 * - 搜索栏直接复用搜索页同款 `AppleSearchField` + `SearchFieldRow` 弹性「取消」；
 * - 房间列表采用与「音乐视频」同款的分组连体大圆角卡片（首项顶 20dp / 末项底 20dp / 中间 5dp / 3.5dp 清晰细缝 / 按压微缩形变），左侧保持 1:1 方形圆角封面；
 * - 广场过滤 0 人空房；「我的房间」保留 0 人房以便房主回房并展示「暂无人在线」。
 */
@Composable
fun ListenTogetherPage(
    navController: NavController,
    initialAction: String = "",
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var scopeIndex by remember { mutableIntStateOf(0) } // 0 = 广场, 1 = 我的房间
    var myRoomDetailTabIndex by remember { mutableIntStateOf(0) } // 0 = 歌单, 1 = 点歌/成员, 2 = 成员
    var searchQuery by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showJoinSheet by remember { mutableStateOf(false) }
    var showMyRoomSongPicker by remember { mutableStateOf(false) }
    var confirmMyRoomOwnerExit by remember { mutableStateOf(false) }
    var exitingMyRoom by remember { mutableStateOf(false) }
    var previewTarget by remember { mutableStateOf<MusicRoomBrief?>(null) }

    val searchMorph = remember { Animatable(0f) }
    val searchMorphFraction = remember { { searchMorph.value } }
    LaunchedEffect(searchActive) {
        searchMorph.animateTo(if (searchActive) 1f else 0f, SearchMorphSpec)
    }

    val imeBottomPxState = rememberRawImeAnimatedBottomPxState()
    val imeTargetVisibleState = rememberRawImeTargetVisibleState()
    var wasImeVisible by remember { mutableStateOf(false) }
    var imeSessionArmed by remember { mutableStateOf(false) }
    var imeHidePending by remember { mutableStateOf(false) }
    var reopenImeSeq by remember { mutableIntStateOf(0) }

    fun hideSearchKeyboard() {
        imeSessionArmed = false
        wasImeVisible = false
        if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
            imeHidePending = true
        }
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    LaunchedEffect(imeHidePending) {
        if (!imeHidePending) return@LaunchedEffect
        withTimeoutOrNull(450L) {
            snapshotFlow { imeBottomPxState.value == 0 && !imeTargetVisibleState.value }
                .first { it }
        }
        imeHidePending = false
    }

    LaunchedEffect(reopenImeSeq) {
        if (reopenImeSeq <= 0 || !searchActive || scopeIndex != 0) return@LaunchedEffect
        imeSessionArmed = false
        wasImeVisible = false
        if (imeHidePending) {
            withTimeoutOrNull(450L) {
                snapshotFlow { imeHidePending }.first { !it }
            }
            imeHidePending = false
        }
        withFrameNanos {}
        if (searchActive && scopeIndex == 0) {
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
            imeSessionArmed = true
        }
    }

    LaunchedEffect(searchActive, scopeIndex) {
        if (!searchActive || scopeIndex != 0) {
            wasImeVisible = false
            imeSessionArmed = false
            return@LaunchedEffect
        }
        snapshotFlow {
            imeSessionArmed to (imeBottomPxState.value > 0 || imeTargetVisibleState.value)
        }.distinctUntilChanged().collect { (armed, imeOpen) ->
            if (!armed) return@collect
            if (imeOpen) {
                wasImeVisible = true
            } else if (wasImeVisible && searchFocused) {
                delay(50L)
                if (
                    imeSessionArmed &&
                    wasImeVisible &&
                    searchFocused &&
                    searchActive &&
                    scopeIndex == 0 &&
                    imeBottomPxState.value == 0 &&
                    !imeTargetVisibleState.value
                ) {
                    imeSessionArmed = false
                    wasImeVisible = false
                    focusManager.clearFocus()
                    if (searchQuery.isEmpty()) {
                        searchActive = false
                    }
                }
            }
        }
    }

    BackHandler(
        enabled = searchActive &&
            scopeIndex == 0 &&
            !showCreateSheet &&
            !showJoinSheet &&
            !showMyRoomSongPicker &&
            previewTarget == null
    ) {
        hideSearchKeyboard()
        searchQuery = ""
        searchActive = false
    }

    // 响应资料库大卡带入的快捷意图（create / join）
    LaunchedEffect(initialAction) {
        when (initialAction) {
            "create" -> {
                if (KugouAccountState.isLoggedIn) {
                    showCreateSheet = true
                } else {
                    ListenTogetherObject.emitToast("请先登录酷狗账号后再创建房间")
                }
            }
            "join" -> {
                if (KugouAccountState.isLoggedIn) {
                    showJoinSheet = true
                } else {
                    ListenTogetherObject.emitToast("请先登录酷狗账号后再加入房间")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        ListenTogetherObject.ensureSquareLoaded()
    }

    // 广场触底自动加载更多
    LaunchedEffect(listState, scopeIndex) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            total > 0 && lastVisible >= total - 4
        }.distinctUntilChanged().collect { nearBottom ->
            if (nearBottom && scopeIndex == 0 && searchQuery.isBlank() &&
                ListenTogetherObject.hasMore && !ListenTogetherObject.loadingSquare &&
                !ListenTogetherObject.loadingMore
            ) {
                ListenTogetherObject.loadSquare(refresh = false, manual = false)
            }
        }
    }

    val activeSession = ListenTogetherObject.activeSession
    val tick = ListenTogetherObject.sessionTick
    val rooms = ListenTogetherObject.rooms
    val myRooms = ListenTogetherObject.myRooms
    val loadingSquare = ListenTogetherObject.loadingSquare
    val refreshingSquare = ListenTogetherObject.refreshingSquare
    val loadingMore = ListenTogetherObject.loadingMore
    val squareError = ListenTogetherObject.squareError
    val loadingMyRooms = ListenTogetherObject.loadingMyRooms
    val refreshingMyRooms = ListenTogetherObject.refreshingMyRooms
    val myRoomsError = ListenTogetherObject.myRoomsError

    val isRefreshing = if (scopeIndex == 0) refreshingSquare else refreshingMyRooms

    val filteredRooms = remember(rooms, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) rooms
        else rooms.filter { r ->
            r.name.lowercase().contains(q) ||
                r.ownerName.lowercase().contains(q) ||
                r.currentSongName.lowercase().contains(q) ||
                r.currentArtistName.lowercase().contains(q) ||
                r.roomId.lowercase().contains(q)
        }
    }

    // 「我的房间」展示逻辑：若当前已身处任一房间（无论房主还是听众），置顶展示当前进入的房间，
    // 而不是空态引导「创建一个房间」。
    val playingMedia = MediaController.musicPlaying.value
    val displayedMyRooms = remember(myRooms, rooms, activeSession, tick, playingMedia) {
        val session = activeSession?.takeIf { !it.closed }
        if (session == null) {
            myRooms
        } else {
            val fallback = myRooms.firstOrNull { it.roomId == session.roomId }
                ?: rooms.firstOrNull { it.roomId == session.roomId }
            val currentBrief = session.toRoomBrief(fallback = fallback)
            listOf(currentBrief) + myRooms.filterNot { it.roomId == session.roomId }
        }
    }

    fun openRoomInNativePlayer(openHub: Boolean = false) {
        ListenTogetherObject.requestOpenPlayer(openHub = openHub)
    }

    fun requireLoginOrRun(action: () -> Unit) {
        if (!KugouAccountState.isLoggedIn) {
            ListenTogetherObject.emitToast("请先在设置中登录酷狗账号")
            return
        }
        action()
    }

    fun triggerRefresh() {
        scope.launch {
            if (scopeIndex == 0) {
                ListenTogetherObject.loadSquare(refresh = true, manual = true)
            } else {
                val session = ListenTogetherObject.activeSession?.takeIf { !it.closed }
                if (session != null) {
                    launch { runCatching { session.refreshSongs() } }
                }
                if (!KugouAccountState.isLoggedIn) {
                    ListenTogetherObject.emitToast("请先登录后再查看我的房间")
                } else {
                    ListenTogetherObject.loadMyRooms(manual = true)
                }
            }
        }
    }

    val primaryButtonColors = ltApplePrimaryButtonColors()
    val secondaryButtonColors = ltAppleSecondaryButtonColors()
    val pageGradient = LocalPageGradient.current
    val activeGradient = pageGradient?.current()
    val pageCardSurface = activeGradient?.cardSurface ?: MaterialTheme.colorScheme.onSecondary
    val liveSession = activeSession?.takeIf { !it.closed }

    SettingBackground {
        Title(
            title = "一起听",
            subTitle = "同步节拍，和同好共赏此刻旋律",
            listState = listState,
            onBack = { navController.popBackStackSafely() },
            onRefresh = { triggerRefresh() },
            refreshing = isRefreshing,
            rightBarIcon = {
                TitleBarIcon(
                    icon = Icons.Rounded.Refresh,
                    onBack = { triggerRefresh() },
                )
            },
        ) {
            // 1. 当前活动会话回归条（仅在广场页显示；「我的房间」内直接展示完整房间详情）
            if (liveSession != null && scopeIndex == 0) {
                item(key = "active_room_banner_$tick") {
                    ActiveRoomBanner(
                        session = liveSession,
                        onClick = { openRoomInNativePlayer(openHub = false) },
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
            }

            // 2. 顶部快捷操作栏（Apple 风格主次按钮）
            item(key = "action_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MochiButton(
                        onClick = { requireLoginOrRun { showCreateSheet = true } },
                        colors = primaryButtonColors,
                        modifier = Modifier.weight(1f),
                        minHeight = 44.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("创建房间", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    MochiButton(
                        onClick = { requireLoginOrRun { showJoinSheet = true } },
                        colors = secondaryButtonColors,
                        modifier = Modifier.weight(1f),
                        minHeight = 44.dp,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lt_key),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text("房间号加入", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 3. 分段切换：广场 / 我的房间 + 搜索页同款 AppleSearchField
            item(key = "scope_switcher") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MochiSegmentedControl(
                        selectedIndex = scopeIndex,
                        onSelect = { idx ->
                            if (idx == scopeIndex) return@MochiSegmentedControl
                            if (idx == 1 && !KugouAccountState.isLoggedIn) {
                                ListenTogetherObject.emitToast("请先登录后再查看我的房间")
                                return@MochiSegmentedControl
                            }
                            scopeIndex = idx
                            searchQuery = ""
                            searchActive = false
                            hideSearchKeyboard()
                            if (idx == 1) {
                                scope.launch { ListenTogetherObject.loadMyRooms(manual = false) }
                            }
                        },
                        items = listOf("广场", "我的房间"),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                    )
                    if (scopeIndex == 0) {
                        SearchFieldRow(
                            fraction = searchMorphFraction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            field = {
                                AppleSearchField(
                                    text = searchQuery,
                                    placeholder = "筛选房名、房主或正在播放",
                                    onValueChange = { searchQuery = it },
                                    onSearch = {
                                        hideSearchKeyboard()
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    fraction = searchMorphFraction,
                                    focusRequester = searchFocusRequester,
                                    onFocusChanged = { focused ->
                                        searchFocused = focused
                                        if (focused) {
                                            searchActive = true
                                            if (imeHidePending) {
                                                reopenImeSeq += 1
                                            } else {
                                                imeSessionArmed = true
                                            }
                                        } else if (searchQuery.isEmpty()) {
                                            imeSessionArmed = false
                                            wasImeVisible = false
                                            searchActive = false
                                        }
                                    },
                                )
                            },
                            cancel = {
                                SearchCancelButton(
                                    fraction = searchMorphFraction,
                                    hasText = searchQuery.isNotEmpty(),
                                    onClick = {
                                        if (searchQuery.isNotEmpty()) {
                                            searchQuery = ""
                                            imeSessionArmed = false
                                            searchActive = true
                                            runCatching { searchFocusRequester.requestFocus() }
                                            if (imeHidePending) {
                                                wasImeVisible = false
                                                reopenImeSeq += 1
                                            } else {
                                                wasImeVisible = imeBottomPxState.value > 0 || imeTargetVisibleState.value
                                                keyboardController?.show()
                                                imeSessionArmed = true
                                            }
                                        } else {
                                            hideSearchKeyboard()
                                            searchActive = false
                                        }
                                    },
                                )
                            },
                        )
                    }
                }
            }

            // 4. 列表内容三态（房间列表采用与音乐视频同款的分组连体大圆角样式）
            if (scopeIndex == 0) {
                when {
                    loadingSquare && rooms.isEmpty() -> {
                        item(key = "square_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                MochiActivityIndicator(size = 26.dp)
                            }
                        }
                    }
                    filteredRooms.isEmpty() -> {
                        item(key = "square_empty") {
                            ListenEmptyBlock(
                                message = if (searchQuery.isNotBlank()) {
                                    "没有找到匹配「$searchQuery」的房间"
                                } else {
                                    squareError ?: "暂时还没有开放的房间"
                                },
                                actionText = if (searchQuery.isNotBlank()) "清除筛选" else "重新加载",
                                isPrimaryAction = searchQuery.isBlank(),
                                onAction = {
                                    if (searchQuery.isNotBlank()) {
                                        searchQuery = ""
                                        searchActive = false
                                        hideSearchKeyboard()
                                    } else {
                                        triggerRefresh()
                                    }
                                },
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = filteredRooms,
                            key = { idx, r -> "sq_${idx}_${r.roomId}" },
                            contentType = { _, _ -> "lt_room_card" },
                        ) { index, room ->
                            val isCurrent = activeSession != null && !activeSession.closed && activeSession.roomId == room.roomId
                            ListenRoomCard(
                                room = room,
                                isFirst = index == 0,
                                isLast = index == filteredRooms.lastIndex,
                                isCurrent = isCurrent,
                                onClick = {
                                    if (searchActive) {
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                    }
                                    if (isCurrent) {
                                        openRoomInNativePlayer(openHub = false)
                                    } else {
                                        requireLoginOrRun { previewTarget = room }
                                    }
                                },
                            )
                            if (index < filteredRooms.lastIndex) {
                                Spacer(Modifier.height(3.5.dp))
                            }
                        }
                        if (loadingMore) {
                            item(key = "square_loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MochiActivityIndicator(size = 20.dp)
                                }
                            }
                        }
                    }
                }
            } else if (liveSession != null) {
                // 已身处房间时：「我的房间」展示与播放页 Sheet 一致的完整房间详情（房间信息 + 正在播放 + 歌单/点歌/成员）
                val songs = liveSession.playlist
                val orders = liveSession.songOrders
                val members = liveSession.members
                val currentHash = playingMedia?.toRoomSong()?.hash.orEmpty()
                val detailTabs = if (liveSession.isOwner) {
                    listOf(
                        "歌单 (${songs.size})",
                        if (orders.isNotEmpty()) "点歌 (${orders.size})" else "点歌",
                        "成员 (${members.size})",
                    )
                } else {
                    listOf(
                        "歌单 (${songs.size})",
                        "成员 (${members.size})",
                    )
                }
                val safeDetailTab = myRoomDetailTabIndex.coerceIn(0, detailTabs.lastIndex)
                val isDetailPlaylist = safeDetailTab == 0
                val isDetailOrders = liveSession.isOwner && safeDetailTab == 1
                val otherCreatedRooms = myRooms.filterNot { it.roomId == liveSession.roomId }

                item(key = "my_active_room_card_${liveSession.roomId}_$tick") {
                    ActiveRoomDetailCard(
                        session = liveSession,
                        playingMedia = playingMedia,
                        surfaceColor = pageCardSurface,
                        confirmOwnerExit = confirmMyRoomOwnerExit,
                        exiting = exitingMyRoom,
                        onOpenPlayer = { openRoomInNativePlayer(openHub = false) },
                        onOpenMembers = { myRoomDetailTabIndex = detailTabs.lastIndex },
                        onOpenSongPicker = { showMyRoomSongPicker = true },
                        onRequestExit = {
                            if (exitingMyRoom) return@ActiveRoomDetailCard
                            if (liveSession.isOwner) {
                                confirmMyRoomOwnerExit = true
                            } else {
                                exitingMyRoom = true
                                scope.launch {
                                    ListenTogetherObject.exitRoom(dismiss = false)
                                    ListenTogetherObject.emitToast("已离开房间")
                                    exitingMyRoom = false
                                }
                            }
                        },
                        onCancelOwnerExit = { confirmMyRoomOwnerExit = false },
                        onOwnerLeaveOnly = {
                            if (exitingMyRoom) return@ActiveRoomDetailCard
                            exitingMyRoom = true
                            confirmMyRoomOwnerExit = false
                            scope.launch {
                                ListenTogetherObject.exitRoom(dismiss = false)
                                ListenTogetherObject.emitToast("已离开房间")
                                exitingMyRoom = false
                            }
                        },
                        onOwnerDismissRoom = {
                            if (exitingMyRoom) return@ActiveRoomDetailCard
                            exitingMyRoom = true
                            confirmMyRoomOwnerExit = false
                            scope.launch {
                                ListenTogetherObject.exitRoom(dismiss = true)
                                ListenTogetherObject.emitToast("已解散房间")
                                exitingMyRoom = false
                            }
                        },
                        modifier = Modifier.padding(horizontal = 18.dp),
                    )
                }

                item(key = "my_active_room_tabs") {
                    MochiSegmentedControl(
                        selectedIndex = safeDetailTab,
                        onSelect = { myRoomDetailTabIndex = it },
                        items = detailTabs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 10.dp),
                    )
                }

                when {
                    isDetailPlaylist -> {
                        if (songs.isEmpty()) {
                            item(key = "my_room_songs_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
                                            modifier = Modifier.size(28.dp),
                                        )
                                        Text(
                                            text = if (liveSession.isOwner) {
                                                "房间歌单还是空的，点上方加几首歌吧"
                                            } else {
                                                "房主还没有添加歌曲"
                                            },
                                            fontSize = 13.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = songs,
                                key = { idx, s -> "my_ps_${idx}_${s.hash}_${s.mixSongId}" },
                                contentType = { _, _ -> "lt_room_song_row" },
                            ) { index, song ->
                                val isPlayingThis = currentHash.isNotEmpty() &&
                                    (song.hash.equals(currentHash, ignoreCase = true) ||
                                        song.originalHash.equals(currentHash, ignoreCase = true))
                                RoomSongGroupedRow(
                                    song = song,
                                    isPlayingThis = isPlayingThis,
                                    isOwner = liveSession.isOwner,
                                    isFirst = index == 0,
                                    isLast = index == songs.lastIndex,
                                    surfaceColor = pageCardSurface,
                                    onClick = { liveSession.ownerSwitchSong(song) },
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                                if (index < songs.lastIndex) {
                                    Spacer(Modifier.height(3.5.dp))
                                }
                            }
                        }
                    }
                    isDetailOrders -> {
                        if (orders.isEmpty()) {
                            item(key = "my_room_orders_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "暂时还没有听众点歌",
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = orders,
                                key = { idx, o -> "my_po_${idx}_${o.orderUserId}_${o.song.hash}" },
                                contentType = { _, _ -> "lt_room_order_row" },
                            ) { index, entry ->
                                OrderSongRow(
                                    entry = entry,
                                    isFirst = index == 0,
                                    isLast = index == orders.lastIndex,
                                    surfaceColor = pageCardSurface,
                                    onApprove = {
                                        scope.launch {
                                            runCatching {
                                                liveSession.ownerAddSongs(listOf(entry.song), orderUserId = entry.orderUserId)
                                            }
                                        }
                                    },
                                    onReject = {
                                        scope.launch { runCatching { liveSession.ownerRemoveOrder(entry) } }
                                    },
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                                if (index < orders.lastIndex) {
                                    Spacer(Modifier.height(3.5.dp))
                                }
                            }
                        }
                    }
                    else -> {
                        if (members.isEmpty()) {
                            item(key = "my_room_members_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "成员列表加载中…",
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f),
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = members,
                                key = { idx, m -> "my_hm_${idx}_${m.userId}" },
                                contentType = { _, _ -> "lt_room_member_row" },
                            ) { index, member ->
                                val isOwnerRow = member.userId.isNotEmpty() && member.userId == liveSession.ownerUserId
                                val isSelfRow = member.userId.isNotEmpty() && member.userId == liveSession.selfUserId
                                RoomMemberGroupedRow(
                                    member = member,
                                    isOwnerRow = isOwnerRow,
                                    isSelfRow = isSelfRow,
                                    isFirst = index == 0,
                                    isLast = index == members.lastIndex,
                                    surfaceColor = pageCardSurface,
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                )
                                if (index < members.lastIndex) {
                                    Spacer(Modifier.height(3.5.dp))
                                }
                            }
                        }
                    }
                }

                if (otherCreatedRooms.isNotEmpty()) {
                    item(key = "my_other_rooms_header") {
                        Text(
                            text = "我创建的房间",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f),
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 8.dp),
                        )
                    }
                    itemsIndexed(
                        items = otherCreatedRooms,
                        key = { idx, r -> "my_other_${idx}_${r.roomId}" },
                        contentType = { _, _ -> "lt_my_room_card" },
                    ) { index, room ->
                        ListenRoomCard(
                            room = room,
                            isFirst = index == 0,
                            isLast = index == otherCreatedRooms.lastIndex,
                            isCurrent = false,
                            onClick = { requireLoginOrRun { previewTarget = room } },
                        )
                        if (index < otherCreatedRooms.lastIndex) {
                            Spacer(Modifier.height(3.5.dp))
                        }
                    }
                }
            } else {
                when {
                    loadingMyRooms && displayedMyRooms.isEmpty() -> {
                        item(key = "my_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                MochiActivityIndicator(size = 26.dp)
                            }
                        }
                    }
                    displayedMyRooms.isEmpty() -> {
                        item(key = "my_empty") {
                            ListenEmptyBlock(
                                message = myRoomsError ?: "还没有创建过一起听房间",
                                actionText = "创建一个房间",
                                isPrimaryAction = true,
                                onAction = { requireLoginOrRun { showCreateSheet = true } },
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            items = displayedMyRooms,
                            key = { idx, r -> "my_${idx}_${r.roomId}" },
                            contentType = { _, _ -> "lt_my_room_card" },
                        ) { index, room ->
                            ListenRoomCard(
                                room = room,
                                isFirst = index == 0,
                                isLast = index == displayedMyRooms.lastIndex,
                                isCurrent = false,
                                onClick = { requireLoginOrRun { previewTarget = room } },
                            )
                            if (index < displayedMyRooms.lastIndex) {
                                Spacer(Modifier.height(3.5.dp))
                            }
                        }
                    }
                }
            }

            item(key = "bottom_pad") {
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // ---- 弹出式 Mochi 面板 ----
    CreateRoomSheet(
        visible = showCreateSheet,
        onDismiss = { showCreateSheet = false },
        onCreated = { _ -> openRoomInNativePlayer(openHub = false) },
    )

    JoinRoomSheet(
        visible = showJoinSheet,
        onDismiss = { showJoinSheet = false },
        onSubmitRoomId = { rid ->
            previewTarget = MusicRoomBrief.byRoomId(rid)
        },
    )

    RoomPreviewSheet(
        targetBrief = previewTarget,
        onDismiss = { previewTarget = null },
        onEnterConfirmed = { _, _ -> openRoomInNativePlayer(openHub = false) },
    )

    if (liveSession != null) {
        RoomSongPickerSheet(
            visible = showMyRoomSongPicker,
            isOwner = liveSession.isOwner,
            onDismiss = { showMyRoomSongPicker = false },
            onConfirmSongs = { chosen ->
                if (liveSession.isOwner) {
                    liveSession.ownerAddSongs(chosen)
                } else {
                    chosen.firstOrNull()?.let { liveSession.orderSong(it) }
                }
            },
        )
    }
}

/**
 * 「一起听 -> 我的房间」当前所在房间详情卡（与播放页 RoomHubSheet 保持统一的 Apple 排版）：
 * - 房名 + 身份标识 + 叠层头像人数 + 可点复制房号；
 * - 正在播放条目（点击直达原生播放页）；
 * - 主次操作按钮（加歌/点歌 + 离开/房主解散确认）。
 */
@Composable
private fun ActiveRoomDetailCard(
    session: RoomSession,
    playingMedia: yos.music.player.data.libraries.YosMediaItem?,
    surfaceColor: Color,
    confirmOwnerExit: Boolean,
    exiting: Boolean,
    onOpenPlayer: () -> Unit,
    onOpenMembers: () -> Unit,
    onOpenSongPicker: () -> Unit,
    onRequestExit: () -> Unit,
    onCancelOwnerExit: () -> Unit,
    onOwnerLeaveOnly: () -> Unit,
    onOwnerDismissRoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val isDark = isFlamingoInDarkMode()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val subtleText = onSurface.copy(alpha = 0.56f)
    val accent = MaterialTheme.colorScheme.primary
    val appleRed = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)
    val cardShape = remember { ContinuousRoundedRectangle(20.dp, Continuity.Default) }
    val innerStripShape = remember { ContinuousRoundedRectangle(14.dp, Continuity.Default) }
    val members = session.members

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceColor)
            .animateContentSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 顶部：房名 + 身份徽标
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = session.roomName,
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.25).sp,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val rolePillShape = remember { ContinuousCapsule(Continuity.Default) }
            Box(
                modifier = Modifier
                    .clip(rolePillShape)
                    .background(accent.copy(alpha = if (isDark) 0.20f else 0.12f))
                    .padding(horizontal = 9.dp, vertical = 3.5.dp),
            ) {
                Text(
                    text = if (session.isOwner) "房主控场" else "正在一起听",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
        }

        // 元信息：叠层头像人数 + 点击即复制房号
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val memberSummary = if (session.capacity > 0) {
                "${members.size}/${session.capacity} 人在线"
            } else {
                "${members.size} 人在线"
            }
            Row(
                modifier = Modifier
                    .clip(ContinuousCapsule(Continuity.Default))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onOpenMembers,
                    )
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (members.isNotEmpty()) {
                    MochiAvatarStack(
                        avatars = remember(members) {
                            members.map { it.avatar to it.nickname }
                        },
                        totalCount = members.size,
                        maxVisible = 3,
                        avatarSize = 20.dp,
                        overlap = 6.dp,
                        ringColor = surfaceColor,
                        ringWidth = 1.5.dp,
                    )
                }
                Text(
                    text = memberSummary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = subtleText,
                    maxLines = 1,
                )
            }

            Spacer(Modifier.width(8.dp))
            Text(
                text = "·",
                fontSize = 13.sp,
                color = onSurface.copy(alpha = 0.28f),
            )
            Spacer(Modifier.width(8.dp))

            val copyChipShape = remember { ContinuousCapsule(Continuity.Default) }
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .mochiPressDeform(scale = 0.96f, follow = 1.dp)
                    .clip(copyChipShape)
                    .background(onSurface.copy(alpha = if (isDark) 0.10f else 0.06f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        clipboard.setText(AnnotatedString(session.roomId))
                        ListenTogetherObject.emitToast("房间号 ${session.roomId} 已复制")
                    }
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "房号 ${session.roomId}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = onSurface.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "复制房号",
                    tint = onSurface.copy(alpha = 0.54f),
                    modifier = Modifier.size(12.dp),
                )
            }
        }

        // 当前播放条目（点击展开原生播放页）
        val nowTitle = playingMedia?.title?.takeIf { it.isNotBlank() } ?: "正在同步房间播放…"
        val nowArtist = playingMedia?.artists?.takeIf { it.isNotBlank() }.orEmpty()
        val nowCover = playingMedia?.thumb?.toString().orEmpty()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .mochiPressDeform(scale = 0.985f, follow = 1.dp)
                .clip(innerStripShape)
                .background(onSurface.copy(alpha = if (isDark) 0.07f else 0.045f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenPlayer,
                )
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            ListenCoverArt(url = nowCover, size = 42.dp, cornerRadius = 10.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lt_waveform),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(11.5.dp),
                    )
                    Text(
                        text = nowTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (nowArtist.isNotEmpty()) {
                    Text(
                        text = nowArtist,
                        fontSize = 12.sp,
                        color = subtleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "进入播放页",
                tint = onSurface.copy(alpha = 0.42f),
                modifier = Modifier.size(18.dp),
            )
        }

        // 操作栏：加歌/点歌 + 离开（与 RoomHubSheet 共用 Mochi 模糊绒球切换与长按 1 秒解散）
        RoomOwnerActionBar(
            isOwner = session.isOwner,
            confirmOwnerExit = confirmOwnerExit,
            exiting = exiting,
            surfaceBg = surfaceColor,
            buttonHeight = 42.dp,
            primaryFontSize = 14.sp,
            secondaryFontSize = 13.5.sp,
            onOpenSongPicker = onOpenSongPicker,
            onRequestExit = onRequestExit,
            onCancelOwnerExit = onCancelOwnerExit,
            onOwnerLeaveOnly = onOwnerLeaveOnly,
            onOwnerDismissRoom = onOwnerDismissRoom,
        )
    }
}

@Composable
private fun ActiveRoomBanner(
    session: RoomSession,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = remember { ContinuousRoundedRectangle(20.dp, Continuity.Default) }
    val pulse by rememberInfiniteTransition(label = "lt_pulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "lt_pulse_alpha",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .mochiPressDeform(scale = 0.985f, follow = 1.5.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        accent.copy(alpha = if (isFlamingoInDarkMode()) 0.24f else 0.14f),
                        accent.copy(alpha = if (isFlamingoInDarkMode()) 0.11f else 0.06f),
                    )
                )
            )
            .border(0.6.dp, accent.copy(alpha = 0.32f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lt_headphones),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(pulse)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    text = "正在一起听 · ${if (session.isOwner) "房主" else "听众"}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
            Text(
                text = "${session.roomName} · ${session.members.size} 人在线",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "进入播放页",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 房间展示卡片：严格对齐搜索页「音乐视频」(`MvResultCard`) 的分组连体大圆角样式与按压形变，
 * 左侧封面保留 1:1 方形圆角（56dp × 56dp，11dp G2 圆角），去掉多余右箭头。
 */
@Composable
private fun ListenRoomCard(
    room: MusicRoomBrief,
    isFirst: Boolean,
    isLast: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val topRadius = if (isFirst) 20.dp else 5.dp
    val bottomRadius = if (isLast) 20.dp else 5.dp
    val cardShape = remember(topRadius, bottomRadius) {
        ContinuousRoundedRectangle(
            topStart = CornerSize(topRadius),
            topEnd = CornerSize(topRadius),
            bottomEnd = CornerSize(bottomRadius),
            bottomStart = CornerSize(bottomRadius),
        )
    }
    val thumbShape = remember { ContinuousRoundedRectangle(11.dp) }
    val pageGradient = LocalPageGradient.current
    val activeGradient = pageGradient?.current()
    val cardBg = activeGradient?.cardSurface ?: MaterialTheme.colorScheme.onSecondary
    val subtitleColor = activeGradient?.cardSecondaryText
        ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.54f)
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .mochiPressDeform(scale = 0.985f, follow = 1.5.dp)
            .clip(cardShape)
            .background(cardBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ListenCoverArt(url = room.thumbnailUrl, size = 56.dp, cornerRadius = 12.dp)

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = room.name,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isCurrent) {
                    val pill = ContinuousCapsule(Continuity.Default)
                    Box(
                        modifier = Modifier
                            .clip(pill)
                            .background(accent.copy(alpha = 0.15f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "当前",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                        )
                    }
                }
            }

            if (room.currentSongName.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lt_waveform),
                        contentDescription = null,
                        tint = accent.copy(alpha = 0.88f),
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = buildString {
                            append(room.currentSongName)
                            if (room.currentArtistName.isNotEmpty()) append(" · ${room.currentArtistName}")
                        },
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        color = onSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (room.notice.isNotEmpty()) {
                Text(
                    text = room.notice,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = room.ownerName,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lt_people),
                        contentDescription = null,
                        tint = subtitleColor,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = when {
                            room.memberCount <= 0 -> "暂无人在线"
                            room.capacity > 0 -> "${room.memberCount}/${room.capacity}"
                            else -> "${room.memberCount} 人"
                        },
                        fontSize = 12.5.sp,
                        lineHeight = 15.sp,
                        color = subtitleColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun ListenEmptyBlock(
    message: String,
    actionText: String,
    isPrimaryAction: Boolean = false,
    onAction: () -> Unit,
) {
    val buttonColors = if (isPrimaryAction) {
        ltApplePrimaryButtonColors()
    } else {
        ltAppleSecondaryButtonColors()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_lt_headphones),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
            modifier = Modifier.size(42.dp),
        )
        Text(
            text = message,
            fontSize = 14.5.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
        )
        MochiButton(
            onClick = onAction,
            colors = buttonColors,
            minHeight = 42.dp,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Text(actionText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
