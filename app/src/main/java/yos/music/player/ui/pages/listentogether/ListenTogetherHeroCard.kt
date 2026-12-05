package yos.music.player.ui.pages.listentogether

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.Continuity
import com.kyant.capsule.ContinuousCapsule
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.listentogether.MusicRoomBrief
import yos.music.player.data.listentogether.RoomSession
import yos.music.player.ui.pages.library.DailyRecommendPaging
import yos.music.player.ui.pages.library.libraryCoverRingColor
import yos.music.player.ui.pages.library.libraryHairlineColor
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiButton
import yos.music.player.ui.widgets.mochi.MochiPeerTransition
import yos.music.player.ui.widgets.mochi.MochiPeerTransitionSpec
import yos.music.player.ui.widgets.mochi.MochiSprings
import yos.music.player.ui.widgets.mochi.mochiPressDeform
import kotlin.math.roundToInt

/**
 * 资料库顶部横滑大卡第 3 张：「一起听」大卡（紧跟「每日推荐」与「私人电台」）。
 *
 * 尺寸与圆角与前两张卡完全一致（176dp 高、18dp G2 连续圆角）：
 * - 未进房态：预览广场热门房间 + 快捷「建房 / 输房号」入口，整卡点击进入一起听广场；
 * - 已进房态：实时房间状态卡（呼吸灯 + 房名 + 当前曲目 + 在线人数 + 一键回房）。
 */
@Composable
fun ListenTogetherWidgetCard(
    modifier: Modifier = Modifier,
    isCompactPhone: Boolean = false,
    onOpenSquare: () -> Unit,
    onQuickCreate: () -> Unit,
    onQuickJoin: () -> Unit,
) {
    LaunchedEffect(Unit) {
        ListenTogetherObject.ensureSquareLoaded()
    }

    val session = ListenTogetherObject.activeSession?.takeIf { !it.closed }
    val tick = ListenTogetherObject.sessionTick
    val scope = rememberCoroutineScope()
    val allRooms = ListenTogetherObject.rooms
    val isLoading = ListenTogetherObject.loadingSquare
    val squareError = ListenTogetherObject.squareError
    val hasMore = ListenTogetherObject.hasMore
    val loadingMore = ListenTogetherObject.loadingMore
    val surfaceColor = Color(0xFFF5F5F7) withNight Color(0xFF1C1C1E)
    val hairline = libraryHairlineColor()
    val cardShape = remember { ContinuousRoundedRectangle(18.dp) }
    val accent = MaterialTheme.colorScheme.primary
    val isDark = isFlamingoInDarkMode()

    if (session != null) {
        ActiveRoomWidgetCardContent(
            session = session,
            tick = tick,
            cardShape = cardShape,
            hairline = hairline,
            accent = accent,
            isDark = isDark,
            onOpenPlayer = { ListenTogetherObject.requestOpenPlayer(openHub = false) },
            onOpenRoomHub = { ListenTogetherObject.requestOpenPlayer(openHub = true) },
            onOpenSquare = onOpenSquare,
            modifier = modifier,
        )
    } else {
        IdleSquareWidgetCardContent(
            rooms = allRooms,
            isLoading = isLoading,
            squareError = squareError,
            hasMore = hasMore,
            loadingMore = loadingMore,
            surfaceColor = surfaceColor,
            cardShape = cardShape,
            hairline = hairline,
            accent = accent,
            isCompactPhone = isCompactPhone,
            onOpenSquare = onOpenSquare,
            onQuickCreate = onQuickCreate,
            onQuickJoin = onQuickJoin,
            onSelectRoom = { ListenTogetherObject.requestRoomPreview(it) },
            onRetry = { scope.launch { ListenTogetherObject.loadSquare(refresh = true) } },
            onLoadMore = { scope.launch { ListenTogetherObject.loadSquare(refresh = false) } },
            modifier = modifier,
        )
    }
}

@Composable
private fun ActiveRoomWidgetCardContent(
    session: RoomSession,
    @Suppress("UNUSED_PARAMETER") tick: Long,
    cardShape: ContinuousRoundedRectangle,
    hairline: Color,
    accent: Color,
    isDark: Boolean,
    onOpenPlayer: () -> Unit,
    onOpenRoomHub: () -> Unit,
    onOpenSquare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val curSong = MediaController.musicPlaying.value
    val coverUrl = curSong?.thumb?.toString().orEmpty().ifEmpty { session.backgroundUrl }
    val pulse by rememberInfiniteTransition(label = "card_pulse").animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "card_pulse_alpha",
    )
    val bgBrush = Brush.linearGradient(
        listOf(
            accent.copy(alpha = if (isDark) 0.28f else 0.16f),
            if (isDark) Color(0xFF1C1C1E) else Color(0xFFF5F5F7),
        )
    )

    Column(
        modifier = modifier
            .height(176.dp)
            .clip(cardShape)
            .background(bgBrush)
            .border(0.6.dp, accent.copy(alpha = 0.36f), cardShape)
            .clickable(onClick = onOpenPlayer)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
            Row(
                modifier = Modifier
                    .clip(ContinuousCapsule(Continuity.Default))
                    .clickable(onClick = onOpenSquare)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "广场",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ListenCoverArt(url = coverUrl, size = 56.dp, cornerRadius = 13.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = session.roomName,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = curSong?.title?.takeIf { it.isNotBlank() }?.let { t ->
                        val a = curSong.artists?.takeIf { it.isNotBlank() }
                        if (a != null) "$t · $a" else t
                    } ?: "同步播放中",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lt_people),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.size(13.5.dp),
                )
                Text(
                    text = if (session.capacity > 0) {
                        "${session.members.size}/${session.capacity} 人在线"
                    } else {
                        "${session.members.size} 人在线"
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(ContinuousCapsule(Continuity.Default))
                        .background(ltCardSurface())
                        .border(0.5.dp, ltCardBorder(), ContinuousCapsule(Continuity.Default))
                        .clickable(onClick = onOpenRoomHub)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (session.hasPendingSongOrders) "管理·新点歌" else "房间管理",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(ContinuousCapsule(Continuity.Default))
                        .background(accent)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "进入播放页",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleSquareWidgetCardContent(
    rooms: List<MusicRoomBrief>,
    isLoading: Boolean,
    squareError: String?,
    hasMore: Boolean,
    loadingMore: Boolean,
    surfaceColor: Color,
    cardShape: ContinuousRoundedRectangle,
    hairline: Color,
    accent: Color,
    isCompactPhone: Boolean,
    onOpenSquare: () -> Unit,
    onQuickCreate: () -> Unit,
    onQuickJoin: () -> Unit,
    onSelectRoom: (MusicRoomBrief) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val context = LocalContext.current
    val density = LocalDensity.current

    val pageCount = DailyRecommendPaging.pageCount(rooms.size)
    var currentPage by remember { mutableIntStateOf(0) }

    LaunchedEffect(pageCount) {
        if (pageCount == 0 && currentPage != 0) {
            currentPage = 0
        } else if (pageCount > 0 && currentPage >= pageCount) {
            currentPage = pageCount - 1
        }
    }

    val safePage = if (pageCount == 0) 0 else currentPage.coerceIn(0, pageCount - 1)

    LaunchedEffect(safePage, pageCount, hasMore, loadingMore, isLoading) {
        if (pageCount > 0 && safePage >= pageCount - 1 && hasMore && !loadingMore && !isLoading) {
            onLoadMore()
        }
    }

    fun switchToPage(target: Int) {
        if (target == currentPage) return
        currentPage = target
        Vibrator.click(context)
    }

    Row(
        modifier = modifier
            .height(176.dp)
            .clip(cardShape)
            .background(surfaceColor)
            .border(0.5.dp, hairline, cardShape)
            .clickable(onClick = onOpenSquare)
            .padding(start = 14.dp, end = 10.dp),
    ) {
        // 左侧：对齐每日推荐宽度与边距节奏，紧凑信息层级 + 双 Mochi 按钮
        Column(
            modifier = Modifier
                .width(if (isCompactPhone) 94.dp else 104.dp)
                .fillMaxHeight()
                .padding(top = 13.dp, bottom = 12.dp, end = 10.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Column(modifier = Modifier.padding(top = 2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lt_headphones),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "众乐房",
                        color = accent,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "一起听",
                    color = onSurface,
                    fontSize = if (isCompactPhone) 19.sp else 21.sp,
                    lineHeight = if (isCompactPhone) 22.sp else 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        rooms.isNotEmpty() -> "${rooms.size} 个热门房间"
                        isLoading -> "加载中…"
                        else -> "同步共享节拍"
                    },
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = onSurface.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.weight(1f))

            val primaryBtnColors = ltApplePrimaryButtonColors()
            val secondaryBtnColors = ltAppleSecondaryButtonColors()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MochiButton(
                    onClick = onQuickCreate,
                    colors = primaryBtnColors,
                    minHeight = 31.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "建房间",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                MochiButton(
                    onClick = onQuickJoin,
                    colors = secondaryBtnColors,
                    minHeight = 31.dp,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lt_key),
                        contentDescription = null,
                        modifier = Modifier.size(12.5.dp),
                    )
                    Text(
                        text = "输房号",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        // 竖向细分割线（与每日推荐卡片一致）
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(top = 13.dp, bottom = 12.dp)
                .width(0.5.dp)
                .background(hairline),
        )

        // 右侧：与每日推荐同款纵向滑动分页列表（展示全部热门房间，无顶部标题与箭头）
        if (rooms.isEmpty()) {
            val isError = !isLoading && squareError != null
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (isError) Modifier.clickable(onClick = onRetry) else Modifier)
                    .padding(start = 10.dp, top = 13.dp, bottom = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                when {
                    isLoading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        MochiActivityIndicator(size = 14.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "加载热门房间中…",
                            fontSize = 12.sp,
                            color = onSurface.copy(alpha = 0.55f),
                        )
                    }

                    isError -> Text(
                        text = "加载失败，点击重试",
                        fontSize = 12.sp,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )

                    else -> Text(
                        text = "逛逛广场，看看大家正在听什么好歌",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = onSurface.copy(alpha = 0.52f),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        } else {
            val pages = remember(pageCount) { (0 until pageCount).toList() }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiPeerTransition(
                    targetState = safePage,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    pages = pages,
                    onPageChange = { target -> switchToPage(target) },
                    orientation = Orientation.Vertical,
                    background = Color.Transparent,
                    backdrop = Color.Transparent,
                    edgeFadeExtent = 20.dp,
                    spec = MochiPeerTransitionSpec(),
                    retainPages = false,
                ) { page ->
                    val range = DailyRecommendPaging.pageRange(rooms.size, page)
                    val rowCount = if (range.isEmpty()) 0 else (range.last - range.first + 1)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 13.dp, bottom = 12.dp),
                    ) {
                        for (slot in 0 until DailyRecommendPaging.PAGE_SIZE) {
                            if (slot < rowCount) {
                                val room = rooms[range.first + slot]
                                HotRoomCompactRow(
                                    room = room,
                                    onClick = { onSelectRoom(room) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                )
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                )
                            }
                            if (slot < DailyRecommendPaging.PAGE_SIZE - 1) {
                                if (slot < rowCount - 1) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(hairline),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(0.5.dp))
                                }
                            }
                        }
                    }
                }

                if (pageCount > 1) {
                    val trackHeight = 44.dp
                    val thumbHeight = (trackHeight / pageCount).coerceIn(10.dp, 22.dp)
                    val thumbProgress by animateFloatAsState(
                        targetValue = safePage.toFloat() / (pageCount - 1),
                        animationSpec = MochiSprings.crisp(320),
                        label = "listen_together_page_thumb",
                    )
                    val travelPx = with(density) { (trackHeight - thumbHeight).toPx() }
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .fillMaxHeight()
                            .padding(top = 13.dp, bottom = 12.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    val nextPage = (safePage + 1) % pageCount
                                    switchToPage(nextPage)
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(trackHeight)
                                .clip(CircleShape)
                                .background(onSurface.copy(alpha = 0.14f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(0, (travelPx * thumbProgress).roundToInt()) }
                                    .width(3.dp)
                                    .height(thumbHeight)
                                    .clip(CircleShape)
                                    .background(onSurface.copy(alpha = 0.50f)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HotRoomCompactRow(
    room: MusicRoomBrief,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val rowShape = remember { ContinuousRoundedRectangle(10.dp) }
    Row(
        modifier = modifier
            .clip(rowShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ListenCoverArt(url = room.thumbnailUrl, size = 34.dp, cornerRadius = 8.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = room.name,
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (room.currentSongName.isNotEmpty()) {
                    "${room.currentSongName} · ${room.memberCount}人"
                } else {
                    "${room.ownerName} · ${room.memberCount}人在线"
                },
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = onSurface.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 原生播放页控制带内嵌的一起听状态胶囊（Apple Music SharePlay 极简毛玻璃风格）：
 * - 位于传输键/音量条与底部功能行之间垂直居中，避开挖孔摄像头与顶栏，单手可触；
 * - 克制的信息层级：微呼吸声波图标 + 房名 + 细竖线 + 在线人数 + 轻箭头（有待审点歌时显示计数角标）；
 * - 听众个人暂停不改变房间本身的播放状态，因此不在胶囊内追加「已暂停 / 归位」等干扰文案。
 */
@Composable
fun NowPlayingListenTogetherCapsule(
    onOpenHub: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = ListenTogetherObject.activeSession?.takeIf { !it.closed } ?: return
    @Suppress("UNUSED_VARIABLE")
    val tick = ListenTogetherObject.sessionTick
    val waveAlpha by rememberInfiniteTransition(label = "np_lt_wave").animateFloat(
        initialValue = 0.62f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "np_lt_wave_alpha",
    )
    val capsuleShape = remember { ContinuousCapsule(Continuity.Default) }
    val memberText = if (session.capacity > 0) {
        "${session.members.size}/${session.capacity}"
    } else {
        "${session.members.size} 人"
    }

    Row(
        modifier = modifier
            .height(32.dp)
            .mochiPressDeform(scale = 0.96f, follow = 1.dp)
            .clip(capsuleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.5.dp, Color.White.copy(alpha = 0.20f), capsuleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onOpenHub,
            )
            .padding(start = 12.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_lt_waveform),
            contentDescription = null,
            tint = Color.White.copy(alpha = waveAlpha),
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = session.roomName,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 172.dp),
        )
        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(10.dp)
                .background(Color.White.copy(alpha = 0.24f)),
        )
        Text(
            text = memberText,
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (session.hasPendingSongOrders) {
            Box(
                modifier = Modifier
                    .clip(capsuleShape)
                    .background(Color(0xFFFF3B30))
                    .padding(horizontal = 5.5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = "+${session.songOrders.size}",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "打开房间控制",
            tint = Color.White.copy(alpha = 0.50f),
            modifier = Modifier.size(14.dp),
        )
    }
}
