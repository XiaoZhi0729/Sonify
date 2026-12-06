package yos.music.player.ui.pages.listentogether

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.RuntimeShader
import android.os.Build
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import com.kyant.capsule.Continuity
import com.kyant.capsule.ContinuousCapsule
import yos.music.player.ui.pages.library.libraryCoverRingColor
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import yos.music.player.code.MediaController
import yos.music.player.data.listentogether.GuestPlayPromptRequest
import yos.music.player.data.listentogether.ListenTogetherApiError
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.listentogether.MusicRoomBrief
import yos.music.player.data.listentogether.OrderSongEntry
import yos.music.player.data.listentogether.RoomMember
import yos.music.player.data.listentogether.RoomPreviewResult
import yos.music.player.data.listentogether.RoomSession
import yos.music.player.data.listentogether.RoomSong
import yos.music.player.data.listentogether.listenTogetherErrorText
import yos.music.player.data.listentogether.roomAudiosFromQueue
import yos.music.player.data.listentogether.toRoomSong
import yos.music.player.data.objects.KugouProfileState
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.R
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.placeholderMusicArtworkRes
import yos.music.player.ui.widgets.basic.AcquireWindowSoftInputAdjustNothing
import yos.music.player.ui.widgets.basic.AppleSearchField
import yos.music.player.ui.widgets.basic.SearchCancelButton
import yos.music.player.ui.widgets.basic.SearchFieldRow
import yos.music.player.ui.widgets.basic.SearchMorphSpec
import yos.music.player.ui.widgets.basic.rawNavigationBarsBottomPx
import yos.music.player.ui.widgets.basic.rememberRawImeAnimatedBottomPxState
import yos.music.player.ui.widgets.basic.rememberRawImeTargetVisibleState
import yos.music.player.ui.widgets.mochi.MochiActivityIndicator
import yos.music.player.ui.widgets.mochi.MochiAvatar
import yos.music.player.ui.widgets.mochi.MochiAvatarStack
import yos.music.player.ui.widgets.mochi.MochiBlurText
import yos.music.player.ui.widgets.mochi.MochiButton
import yos.music.player.ui.widgets.mochi.MochiButtonColors
import yos.music.player.ui.widgets.mochi.MochiButtonDefaults
import yos.music.player.ui.widgets.mochi.MochiButtonStyle
import yos.music.player.ui.widgets.mochi.MochiMotions
import yos.music.player.ui.widgets.mochi.MochiSegmentedControl
import yos.music.player.ui.widgets.mochi.MochiSheet
import yos.music.player.ui.widgets.mochi.MochiSheetCloseButton
import yos.music.player.ui.widgets.mochi.MochiSheetContent
import yos.music.player.ui.widgets.mochi.MochiSheetDetent
import yos.music.player.ui.widgets.mochi.MochiSheetHeader
import yos.music.player.ui.widgets.mochi.MochiSheetState
import yos.music.player.ui.widgets.mochi.MochiSprings
import yos.music.player.ui.widgets.mochi.mochiBlur
import yos.music.player.ui.widgets.mochi.mochiPressDeform
import yos.music.player.ui.widgets.mochi.rememberMochiHaptics
import yos.music.player.ui.widgets.mochi.rememberMochiSheetState
import androidx.compose.ui.res.painterResource

@Composable
internal fun ListenSheetHeader(
    title: String,
    onClose: () -> Unit,
    leadingAction: (@Composable () -> Unit)? = null,
) {
    MochiSheetHeader(
        title = title,
        navigationIcon = leadingAction,
        actions = {
            MochiSheetCloseButton(
                onClick = onClose,
                contentDescription = "关闭",
            )
        },
    )
}

@Composable
internal fun ltCardSurface(): Color =
    if (isFlamingoInDarkMode()) Color(0xFF2C2C2E) else Color.White

@Composable
internal fun ltCardBorder(): Color =
    if (isFlamingoInDarkMode()) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)

@Composable
internal fun ltInputBg(): Color =
    if (isFlamingoInDarkMode()) Color(0xFF2C2C2E) else Color.White

/** Apple 风格主按钮配色（与捐赠页主按钮一致：品牌主色 + 高对比文字）。 */
@Composable
internal fun ltApplePrimaryButtonColors(): MochiButtonColors {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)
    return MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
        container = primary,
        content = onPrimary,
    )
}

/** Apple 风格次按钮配色（中性半透明浅灰/深灰，摒弃 MD3 secondaryContainer 染色感）。 */
@Composable
internal fun ltAppleSecondaryButtonColors(): MochiButtonColors {
    val isDark = isFlamingoInDarkMode()
    return MochiButtonDefaults.colors(MochiButtonStyle.Tonal).copy(
        container = MaterialTheme.colorScheme.onBackground.copy(alpha = if (isDark) 0.11f else 0.08f),
        content = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
internal fun ListenCoverArt(
    url: String,
    size: Dp,
    cornerRadius: Dp = 14.dp,
    borderColor: Color = libraryCoverRingColor(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = remember(cornerRadius) { ContinuousRoundedRectangle(cornerRadius, Continuity.Default) }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                clip = true
                this.shape = shape
            },
        contentAlignment = Alignment.Center,
    ) {
        val placeholderRes = placeholderMusicArtworkRes()
        if (url.isNotBlank()) {
            AsyncImage(
                model = remember(url, placeholderRes) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(true)
                        .precision(Precision.INEXACT)
                        .placeholder(placeholderRes)
                        .error(placeholderRes)
                        .fallback(placeholderRes)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Image(
                painter = painterResource(id = placeholderRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(0.5.dp, borderColor, shape),
        )
    }
}

@Composable
internal fun ListenMemberAvatar(
    url: String,
    name: String,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    MochiAvatar(
        url = url,
        name = name,
        size = size,
        modifier = modifier,
    )
}

@Composable
internal fun ListenTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
) {
    val shape = remember { ContinuousRoundedRectangle(16.dp, Continuity.Default) }
    val textColor = MaterialTheme.colorScheme.onSurface
    val hintColor = textColor.copy(alpha = 0.42f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(ltInputBg())
            .border(0.5.dp, ltCardBorder(), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leadingIcon != null) leadingIcon()
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = hintColor,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Normal),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = imeAction),
                keyboardActions = KeyboardActions(
                    onDone = { onDone?.invoke() },
                    onSearch = { onDone?.invoke() },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (trailing != null) trailing()
    }
}

// ===========================================================================
// 1. 创建房间面板
// ===========================================================================

@Composable
fun CreateRoomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onCreated: (roomId: String) -> Unit,
) {
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.62f,
        fitContent = true,
    )
    LaunchedEffect(visible) {
        if (visible) sheetState.show() else sheetState.hide()
    }

    val scope = rememberCoroutineScope()
    val defaultName = remember(KugouProfileState.nickname) {
        val nick = KugouProfileState.nickname?.trim().orEmpty()
        if (nick.isNotEmpty()) "${nick}的一起听" else "我的一起听房间"
    }
    var roomName by remember(visible) { mutableStateOf(defaultName) }
    var privacyIdx by remember(visible) { mutableIntStateOf(0) } // 0 = 私密房(2), 1 = 公开房(1)
    var capacity by remember(visible) { mutableIntStateOf(5) }
    var seedWithCurrentQueue by remember(visible) { mutableStateOf(true) }
    var creating by remember(visible) { mutableStateOf(false) }
    var errorText by remember(visible) { mutableStateOf<String?>(null) }

    val queueOnlineSongs = remember(visible, MediaController.playingMusicList.value) {
        roomAudiosFromQueue(MediaController.playingMusicList.value.orEmpty(), limit = 30)
    }

    MochiSheet(state = sheetState, onDismiss = onDismiss) {
        ListenSheetHeader(
            title = "创建一起听房间",
            onClose = onDismiss,
        )
        MochiSheetContent(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "房间名称",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
                ListenTextField(
                    value = roomName,
                    onValueChange = { if (it.length <= 24) roomName = it },
                    placeholder = "给房间起个名字",
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "房间类型",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
                MochiSegmentedControl(
                    selectedIndex = privacyIdx,
                    onSelect = { privacyIdx = it },
                    items = listOf("私密房（房间号进入）", "公开房（广场可见）"),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (privacyIdx == 0) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "人数上限",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(2, 5, 10, 20).forEach { cap ->
                            val selected = capacity == cap
                            val chipShape = ContinuousCapsule(Continuity.Default)
                            val accent = MaterialTheme.colorScheme.primary
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(chipShape)
                                    .background(if (selected) accent.copy(alpha = 0.16f) else ltCardSurface())
                                    .border(
                                        width = if (selected) 1.dp else 0.5.dp,
                                        color = if (selected) accent.copy(alpha = 0.6f) else ltCardBorder(),
                                        shape = chipShape,
                                    )
                                    .clickable { capacity = cap },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${cap} 人",
                                    fontSize = 13.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                }
            }

            // 初始歌单提示卡片
            val queueShape = ContinuousRoundedRectangle(16.dp, Continuity.Default)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(queueShape)
                    .background(ltCardSurface())
                    .border(0.5.dp, ltCardBorder(), queueShape)
                    .clickable(enabled = queueOnlineSongs.isNotEmpty()) {
                        seedWithCurrentQueue = !seedWithCurrentQueue
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (queueOnlineSongs.isNotEmpty()) {
                            "带入当前播放队列（${queueOnlineSongs.size} 首在线歌）"
                        } else {
                            "当前队列暂无在线歌曲"
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (queueOnlineSongs.isNotEmpty()) {
                            "开房后会自动从当前歌开始同步；进房后也可随时加歌"
                        } else {
                            "创建空房后可在房间歌单里搜索并添加在线歌曲"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                }
                if (queueOnlineSongs.isNotEmpty()) {
                    val accent = MaterialTheme.colorScheme.primary
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (seedWithCurrentQueue) accent else Color.Transparent)
                            .border(1.5.dp, if (seedWithCurrentQueue) accent else ltCardBorder(), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (seedWithCurrentQueue) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_checkmark),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                )
            }

            MochiButton(
                onClick = {
                    if (creating) return@MochiButton
                    val finalName = roomName.trim().ifEmpty { defaultName }
                    creating = true
                    errorText = null
                    scope.launch {
                        try {
                            val ok = ListenTogetherObject.createAndEnterRoom(
                                roomName = finalName,
                                roomPrivacy = if (privacyIdx == 0) 2 else 1,
                                capacity = capacity,
                                initialSongs = if (seedWithCurrentQueue) queueOnlineSongs else emptyList(),
                            )
                            val rid = ListenTogetherObject.activeSession?.roomId.orEmpty()
                            if (ok && rid.isNotEmpty()) {
                                onDismiss()
                                onCreated(rid)
                            }
                        } catch (e: ListenTogetherApiError) {
                            errorText = listenTogetherErrorText(e)
                        } catch (_: Exception) {
                            errorText = "创建房间失败，请稍后重试"
                        } finally {
                            creating = false
                        }
                    }
                },
                enabled = !creating,
                style = MochiButtonStyle.Filled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (creating) {
                    MochiActivityIndicator(size = 18.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Text("正在创建…", fontWeight = FontWeight.SemiBold)
                } else {
                    Text("创建并进入房间", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ===========================================================================
// 2. 房间号加入面板
// ===========================================================================

@Composable
fun JoinRoomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onSubmitRoomId: (String) -> Unit,
) {
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.42f,
        fitContent = true,
    )
    LaunchedEffect(visible) {
        if (visible) sheetState.show() else sheetState.hide()
    }

    val clipboard = LocalClipboardManager.current
    var roomIdInput by remember(visible) { mutableStateOf("") }

    MochiSheet(state = sheetState, onDismiss = onDismiss) {
        ListenSheetHeader(
            title = "通过房间号加入",
            onClose = onDismiss,
        )
        MochiSheetContent(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "输入好友分享的房间号，立刻同步听同一首歌。",
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            )
            ListenTextField(
                value = roomIdInput,
                onValueChange = { roomIdInput = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' } },
                placeholder = "请输入房间号",
                trailing = {
                    Row(
                        modifier = Modifier
                            .clip(ContinuousCapsule(Continuity.Default))
                            .clickable {
                                val pasted = clipboard.getText()?.text.orEmpty()
                                    .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                                if (pasted.isNotEmpty()) roomIdInput = pasted
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "粘贴",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "粘贴",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                onDone = {
                    val id = roomIdInput.trim()
                    if (id.isNotEmpty()) {
                        onDismiss()
                        onSubmitRoomId(id)
                    }
                },
            )
            MochiButton(
                onClick = {
                    val id = roomIdInput.trim()
                    if (id.isNotEmpty()) {
                        onDismiss()
                        onSubmitRoomId(id)
                    }
                },
                enabled = roomIdInput.trim().isNotEmpty(),
                style = MochiButtonStyle.Filled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("查看并加入房间", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ===========================================================================
// 3. 房间预览面板（入房前存活校验 + 详情/在线成员预览）
// ===========================================================================

@Composable
fun RoomPreviewSheet(
    targetBrief: MusicRoomBrief?,
    onDismiss: () -> Unit,
    onEnterConfirmed: (roomId: String, roomName: String) -> Unit,
) {
    val visible = targetBrief != null
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.56f,
        fitContent = true,
    )
    LaunchedEffect(visible) {
        if (visible) sheetState.show() else sheetState.hide()
    }

    var loading by remember(targetBrief?.roomId) { mutableStateOf(true) }
    var previewResult by remember(targetBrief?.roomId) { mutableStateOf<RoomPreviewResult?>(null) }
    var entering by remember(targetBrief?.roomId) { mutableStateOf(false) }
    var joinError by remember(targetBrief?.roomId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(targetBrief?.roomId) {
        val brief = targetBrief ?: return@LaunchedEffect
        loading = true
        joinError = null
        previewResult = ListenTogetherObject.inspectRoom(brief.roomId, fallbackBrief = brief)
        loading = false
    }

    val clipboard = LocalClipboardManager.current

    MochiSheet(state = sheetState, onDismiss = onDismiss) {
        val alive = previewResult as? RoomPreviewResult.Alive
        val displayBrief = alive?.brief ?: targetBrief
        val hasInitialPreviewData = targetBrief != null &&
            (targetBrief.ownerName.isNotBlank() && targetBrief.ownerName != "房主" ||
                targetBrief.thumbnailUrl.isNotBlank() ||
                targetBrief.currentSongName.isNotBlank())
        val isDark = isFlamingoInDarkMode()
        val accent = MaterialTheme.colorScheme.primary
        val onSurface = MaterialTheme.colorScheme.onSurface
        val secondaryInk = onSurface.copy(alpha = 0.56f)
        val groupedCardBg = ltCardSurface()
        val hairline = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
        val primaryBtnColors = ltApplePrimaryButtonColors()
        val secondaryBtnColors = ltAppleSecondaryButtonColors()

        // Apple SharePlay 风格顶部：仅保留右上角同心圆关闭按钮，让居中封面与房名成为视觉主角
        ListenSheetHeader(
            title = "",
            onClose = onDismiss,
        )
        MochiSheetContent(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            when {
                previewResult is RoomPreviewResult.Dissolved -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "该房间已经解散啦",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "已自动从列表中移除，去逛逛其他房间吧。",
                            fontSize = 14.sp,
                            color = secondaryInk,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        MochiButton(
                            onClick = onDismiss,
                            colors = secondaryBtnColors,
                            minHeight = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("知道了", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                previewResult is RoomPreviewResult.Error -> {
                    val errMsg = (previewResult as RoomPreviewResult.Error).message
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = errMsg,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        MochiButton(
                            onClick = onDismiss,
                            colors = secondaryBtnColors,
                            minHeight = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("关闭", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                loading && !hasInitialPreviewData -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MochiActivityIndicator(size = 24.dp)
                            Text(
                                text = "正在获取房间信息…",
                                fontSize = 13.5.sp,
                                color = secondaryInk,
                            )
                        }
                    }
                }
                displayBrief != null -> {
                    val b = displayBrief
                    val heroCoverShape = remember { ContinuousRoundedRectangle(22.dp, Continuity.Default) }
                    val groupedCardShape = remember { ContinuousRoundedRectangle(18.dp, Continuity.Default) }

                    // 1. Apple 居中主视觉：大号 G2 圆角封面 + 房名 + 正在播放（轻盈留白）
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .shadow(
                                    elevation = if (isDark) 14.dp else 12.dp,
                                    shape = heroCoverShape,
                                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.16f),
                                    spotColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.16f),
                                ),
                        ) {
                            ListenCoverArt(
                                url = b.thumbnailUrl,
                                size = 104.dp,
                                cornerRadius = 22.dp,
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = b.name,
                            fontSize = 21.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )

                        Spacer(Modifier.height(5.dp))

                        if (b.currentSongName.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_lt_waveform),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = buildString {
                                        append(b.currentSongName)
                                        if (b.currentArtistName.isNotEmpty()) append(" · ${b.currentArtistName}")
                                    },
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else if (b.notice.isNotEmpty()) {
                            Text(
                                text = b.notice,
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                color = secondaryInk,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        } else {
                            Text(
                                text = "同步共享此刻节拍",
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                color = secondaryInk,
                            )
                        }
                    }

                    // 2. 纯白/深灰 iOS 分组次级信息卡（与 #F7F7FA / #1C1C1E 面板底形成标准苹果分层对比）
                    val members = alive?.members.orEmpty()
                    val displayCount = maxOf(b.memberCount, members.size)
                    val avatarPairs = remember(members) {
                        members.map { it.avatar to it.nickname }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(groupedCardShape)
                            .background(groupedCardBg),
                    ) {
                        // 行 1：房主
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "房主",
                                fontSize = 14.5.sp,
                                color = secondaryInk,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = b.ownerName,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp)
                                .height(0.5.dp)
                                .background(hairline),
                        )

                        // 行 2：正在听（次级信息：Mochi 叠层头像组 + 人数，紧凑克制不抢视觉）
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "正在听",
                                fontSize = 14.5.sp,
                                color = secondaryInk,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (avatarPairs.isNotEmpty()) {
                                    MochiAvatarStack(
                                        avatars = avatarPairs,
                                        totalCount = displayCount,
                                        maxVisible = 4,
                                        avatarSize = 24.dp,
                                        overlap = 7.dp,
                                        ringColor = groupedCardBg,
                                        ringWidth = 1.8.dp,
                                    )
                                }
                                if (loading && avatarPairs.isEmpty()) {
                                    MochiActivityIndicator(size = 13.dp)
                                }
                                val countLabel = when {
                                    b.capacity > 0 -> "$displayCount/${b.capacity} 人"
                                    displayCount > 0 -> "$displayCount 人"
                                    loading -> "获取中"
                                    else -> "暂无人在线"
                                }
                                Text(
                                    text = countLabel,
                                    fontSize = 14.sp,
                                    color = secondaryInk,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp)
                                .height(0.5.dp)
                                .background(hairline),
                        )

                        // 行 3：房间号（整行点击一键复制）
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboard.setText(AnnotatedString(b.roomId))
                                    ListenTogetherObject.emitToast("已复制房间号")
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "房间号",
                                fontSize = 14.5.sp,
                                color = secondaryInk,
                            )
                            Spacer(Modifier.width(14.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f, fill = false),
                            ) {
                                Text(
                                    text = b.roomId,
                                    fontSize = 14.sp,
                                    color = secondaryInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "复制房间号",
                                    tint = accent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }

                    if (joinError != null) {
                        Text(
                            text = joinError!!,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    val alreadyInThis = ListenTogetherObject.activeSession?.let {
                        !it.closed && it.roomId == b.roomId
                    } == true

                    // 3. Apple 底部主按钮（全宽 50dp，视觉锚点明确）
                    MochiButton(
                        onClick = {
                            if (entering || loading) return@MochiButton
                            if (alreadyInThis) {
                                onDismiss()
                                onEnterConfirmed(b.roomId, b.name)
                                return@MochiButton
                            }
                            entering = true
                            joinError = null
                            scope.launch {
                                try {
                                    val ok = ListenTogetherObject.enterRoom(b.roomId, b.name)
                                    if (ok) {
                                        onDismiss()
                                        onEnterConfirmed(b.roomId, b.name)
                                    }
                                } catch (e: ListenTogetherApiError) {
                                    joinError = listenTogetherErrorText(e)
                                } catch (_: Exception) {
                                    joinError = "加入房间失败，请稍后重试"
                                } finally {
                                    entering = false
                                }
                            }
                        },
                        enabled = !entering && !loading,
                        colors = primaryBtnColors,
                        minHeight = 50.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (entering) {
                            MochiActivityIndicator(size = 18.dp, color = primaryBtnColors.content)
                            Text("正在进入…", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        } else if (loading) {
                            MochiActivityIndicator(size = 16.dp, color = primaryBtnColors.content)
                            Text("校验房间中…", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        } else {
                            Text(
                                text = if (alreadyInThis) "回到当前房间" else "加入一起听",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ===========================================================================
// 4. 原生播放页房间总控面板（覆盖在 NowPlaying 之上：房号/同步状态/歌单/点歌/成员/退房）
// ===========================================================================

/** 列表分组连体圆角（与一起听页面房间卡片 / 搜索页音乐视频同款：首尾 20dp、中间 5dp）。 */
@Composable
internal fun rememberLtGroupedCardShape(
    isFirst: Boolean,
    isLast: Boolean,
): ContinuousRoundedRectangle {
    val topRadius = if (isFirst) 20.dp else 5.dp
    val bottomRadius = if (isLast) 20.dp else 5.dp
    return remember(topRadius, bottomRadius) {
        ContinuousRoundedRectangle(
            topStart = CornerSize(topRadius),
            topEnd = CornerSize(topRadius),
            bottomEnd = CornerSize(bottomRadius),
            bottomStart = CornerSize(bottomRadius),
        )
    }
}

@Composable
fun RoomHubSheet(
    visible: Boolean,
    session: RoomSession?,
    onDismiss: () -> Unit,
) {
    val active = visible && session != null && !session.closed
    // 单一均衡悬浮档（76% 屏高，四边同心圆角悬浮）：
    // 内部 Column 高度严格等于可见面板高度，列表用 weight(1f) 撑满中段、底部操作栏固定贴底，
    // 彻底消除 Large 档下方留白浪费与 Medium 档底部按钮被裁切的两难。
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.76f,
    )
    LaunchedEffect(active) {
        if (active) sheetState.show() else sheetState.hide()
    }

    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    // 退场动画保活：离开或解散房间时 session 会立即置空/关闭，
    // 保留最近一份会话直到 MochiSheet 弹簧退场彻底收起（composed == false），
    // 避免面板在退场前被直接卸载导致突然消失。
    var retainedSession by remember { mutableStateOf<RoomSession?>(null) }
    if (session != null && !session.closed) {
        retainedSession = session
    }
    var tabIndex by remember(retainedSession?.roomId) { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var showSongPicker by remember { mutableStateOf(false) }
    var confirmOwnerExit by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    val pickerSheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.74f,
    )

    LaunchedEffect(sheetState.composed, active) {
        if (!sheetState.composed && !active) {
            retainedSession = null
            confirmOwnerExit = false
            showSongPicker = false
            exiting = false
        }
    }

    val currentSession = (session?.takeIf { !it.closed } ?: retainedSession) ?: return

    @Suppress("UNUSED_VARIABLE")
    val tick = ListenTogetherObject.sessionTick
    val songs = currentSession.playlist
    val orders = currentSession.songOrders
    val members = currentSession.members
    val currentHash = MediaController.musicPlaying.value?.toRoomSong()?.hash.orEmpty()
    val isDark = isFlamingoInDarkMode()
    val sheetBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFF7F7FA)
    val cardBg = ltCardSurface()
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val subtleText = onSurface.copy(alpha = 0.56f)
    val appleRed = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)

    val tabItems = if (currentSession.isOwner) {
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
    val safeTabIndex = tabIndex.coerceIn(0, tabItems.lastIndex)
    val membersTabIndex = tabItems.lastIndex

    MochiSheet(
        state = sheetState,
        onDismiss = onDismiss,
        nestedPresence = { if (pickerSheetState.composed) pickerSheetState.presence else 0f },
    ) {
        // 1. Apple 对称顶栏：左上角刷新圆钮（与右上角 MochiSheetCloseButton 同款 44dp 尺寸、底色与同心圆角边距）
        MochiSheetHeader(
            title = currentSession.roomName,
            navigationIcon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .mochiPressDeform()
                        .clip(CircleShape)
                        .background(cardBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (refreshing) return@clickable
                            refreshing = true
                            scope.launch {
                                runCatching { currentSession.refreshSongs() }
                                refreshing = false
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (refreshing) {
                        MochiActivityIndicator(size = 19.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "刷新房间",
                            tint = onSurface,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            },
            actions = {
                MochiSheetCloseButton(
                    onClick = onDismiss,
                    contentDescription = "关闭",
                )
            },
        )

        // 2. 紧凑元信息行（叠层头像在线人数 + 点击即复制房号）+ 分段控制器
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val memberSummary = if (currentSession.capacity > 0) {
                    "${members.size}/${currentSession.capacity} 人在线"
                } else {
                    "${members.size} 人在线"
                }
                Row(
                    modifier = Modifier
                        .clip(ContinuousCapsule(Continuity.Default))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { tabIndex = membersTabIndex },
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
                            ringColor = sheetBg,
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
                            clipboard.setText(AnnotatedString(currentSession.roomId))
                            ListenTogetherObject.emitToast("房间号 ${currentSession.roomId} 已复制")
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "房号 ${currentSession.roomId}",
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

            if (currentSession.lastError != null) {
                Text(
                    text = currentSession.lastError!!,
                    fontSize = 12.sp,
                    color = appleRed,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 分段控制器：歌单 / 点歌(房主) / 成员
            MochiSegmentedControl(
                selectedIndex = safeTabIndex,
                onSelect = { tabIndex = it },
                items = tabItems,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(10.dp))

        // 3. 弹性列表内容区（weight(1f) 自动撑满中段，与一起听页面房间卡同款分组连体圆角样式）
        val isPlaylistTab = safeTabIndex == 0
        val isOrdersTab = currentSession.isOwner && safeTabIndex == 1
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            when {
                isPlaylistTab -> {
                    if (songs.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = onSurface.copy(alpha = 0.28f),
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = if (currentSession.isOwner) {
                                        "房间歌单还是空的，点下方加几首歌吧"
                                    } else {
                                        "房主还没有添加歌曲"
                                    },
                                    fontSize = 13.5.sp,
                                    color = subtleText,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        val playlistState = rememberLazyListState()
                        LazyColumn(
                            state = playlistState,
                            modifier = Modifier
                                .fillMaxSize()
                                .overScrollVertical(),
                            flingBehavior = rememberOverscrollFlingBehavior { playlistState },
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.5.dp),
                        ) {
                            itemsIndexed(songs, key = { idx, s -> "ps_${idx}_${s.hash}_${s.mixSongId}" }) { index, song ->
                                val isPlayingThis = currentHash.isNotEmpty() &&
                                    (song.hash.equals(currentHash, ignoreCase = true) ||
                                        song.originalHash.equals(currentHash, ignoreCase = true))
                                RoomSongGroupedRow(
                                    song = song,
                                    isPlayingThis = isPlayingThis,
                                    isOwner = currentSession.isOwner,
                                    isFirst = index == 0,
                                    isLast = index == songs.lastIndex,
                                    surfaceColor = cardBg,
                                    onClick = { currentSession.ownerSwitchSong(song) },
                                )
                            }
                        }
                    }
                }
                isOrdersTab -> {
                    if (orders.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "暂时还没有听众点歌",
                                fontSize = 13.5.sp,
                                color = subtleText,
                            )
                        }
                    } else {
                        val ordersState = rememberLazyListState()
                        LazyColumn(
                            state = ordersState,
                            modifier = Modifier
                                .fillMaxSize()
                                .overScrollVertical(),
                            flingBehavior = rememberOverscrollFlingBehavior { ordersState },
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.5.dp),
                        ) {
                            itemsIndexed(orders, key = { idx, o -> "po_${idx}_${o.orderUserId}_${o.song.hash}" }) { index, entry ->
                                OrderSongRow(
                                    entry = entry,
                                    isFirst = index == 0,
                                    isLast = index == orders.lastIndex,
                                    onApprove = {
                                        scope.launch {
                                            runCatching {
                                                currentSession.ownerAddSongs(listOf(entry.song), orderUserId = entry.orderUserId)
                                            }
                                        }
                                    },
                                    onReject = {
                                        scope.launch { runCatching { currentSession.ownerRemoveOrder(entry) } }
                                    },
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (members.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "成员列表加载中…",
                                fontSize = 13.5.sp,
                                color = subtleText,
                            )
                        }
                    } else {
                        val membersState = rememberLazyListState()
                        LazyColumn(
                            state = membersState,
                            modifier = Modifier
                                .fillMaxSize()
                                .overScrollVertical(),
                            flingBehavior = rememberOverscrollFlingBehavior { membersState },
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.5.dp),
                        ) {
                            itemsIndexed(members, key = { idx, m -> "hm_${idx}_${m.userId}" }) { index, m ->
                                val isOwnerRow = m.userId.isNotEmpty() && m.userId == currentSession.ownerUserId
                                val isSelfRow = m.userId.isNotEmpty() && m.userId == currentSession.selfUserId
                                RoomMemberGroupedRow(
                                    member = m,
                                    isOwnerRow = isOwnerRow,
                                    isSelfRow = isSelfRow,
                                    isFirst = index == 0,
                                    isLast = index == members.lastIndex,
                                    surfaceColor = cardBg,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. 固定贴底的 Apple 风格操作栏（细分隔线 + Mochi 模糊绒球切换 + 长按 1 秒解散）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(onSurface.copy(alpha = if (isDark) 0.10f else 0.07f)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            RoomOwnerActionBar(
                isOwner = currentSession.isOwner,
                confirmOwnerExit = confirmOwnerExit,
                exiting = exiting,
                surfaceBg = sheetBg,
                buttonHeight = 46.dp,
                primaryFontSize = 14.5.sp,
                secondaryFontSize = 14.sp,
                onOpenSongPicker = { showSongPicker = true },
                onRequestExit = {
                    if (exiting) return@RoomOwnerActionBar
                    if (currentSession.isOwner) {
                        confirmOwnerExit = true
                    } else {
                        exiting = true
                        onDismiss()
                        scope.launch {
                            try {
                                ListenTogetherObject.exitRoom(dismiss = false)
                                ListenTogetherObject.emitToast("已离开房间")
                            } finally {
                                exiting = false
                            }
                        }
                    }
                },
                onCancelOwnerExit = { confirmOwnerExit = false },
                onOwnerLeaveOnly = {
                    if (exiting) return@RoomOwnerActionBar
                    exiting = true
                    onDismiss()
                    scope.launch {
                        try {
                            ListenTogetherObject.exitRoom(dismiss = false)
                            ListenTogetherObject.emitToast("已离开房间")
                        } finally {
                            exiting = false
                        }
                    }
                },
                onOwnerDismissRoom = {
                    if (exiting) return@RoomOwnerActionBar
                    exiting = true
                    onDismiss()
                    scope.launch {
                        try {
                            ListenTogetherObject.exitRoom(dismiss = true)
                            ListenTogetherObject.emitToast("已解散房间")
                        } finally {
                            exiting = false
                        }
                    }
                },
            )
        }
    }

    RoomSongPickerSheet(
        visible = showSongPicker && active,
        isOwner = currentSession.isOwner,
        onDismiss = { showSongPicker = false },
        sheetState = pickerSheetState,
        onConfirmSongs = { chosen ->
            if (currentSession.isOwner) {
                currentSession.ownerAddSongs(chosen)
            } else {
                chosen.firstOrNull()?.let { currentSession.orderSong(it) }
            }
        },
    )
}

// ===========================================================================
// 4.5 共享房主退出操作栏（AGSL SDF 融球分裂 + 长按 1 秒液态蓄力解散）
// ===========================================================================

// Android 13+ AGSL 有向距离场（SDF）近距融球着色器：
// 按相邻两颗胶囊的实际间距动态启用平滑并集（proximity smooth-min），
// 仅在两颗圆端头拉开瞬间形成饱满光滑的沙漏液态颈部，绝不挤压变形或切平圆角。
private const val METABALL_CAPSULES_AGSL = """
uniform float4 uCaps0;
uniform float4 uCaps1;
uniform float4 uCaps2;
uniform float uRadius;
uniform float uK01;
uniform float uK12;
uniform float4 uColor0;
uniform float4 uColor1;
uniform float4 uColor2;

float sdCapsule(vec2 p, float4 rect, float r) {
    vec2 c = (rect.xy + rect.zw) * 0.5;
    vec2 b = max((rect.zw - rect.xy) * 0.5, vec2(r));
    vec2 q = abs(p - c) - (b - vec2(r));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

vec2 smin(float a, float b, float k) {
    if (k <= 0.001) {
        return vec2(min(a, b), a < b ? 0.0 : 1.0);
    }
    float h = max(k - abs(a - b), 0.0) / k;
    float m = h * h * 0.5;
    float s = m * k * 0.5;
    return (a < b) ? vec2(a - s, m) : vec2(b - s, 1.0 - m);
}

half4 main(vec2 fragCoord) {
    float d0 = sdCapsule(fragCoord, uCaps0, uRadius);
    float d1 = sdCapsule(fragCoord, uCaps1, uRadius);
    float d2 = sdCapsule(fragCoord, uCaps2, uRadius);

    vec2 m01 = smin(d0, d1, uK01);
    vec4 c01 = mix(uColor0, uColor1, m01.y);

    vec2 m012 = smin(m01.x, d2, uK12);
    vec4 c = mix(c01, uColor2, m012.y);

    float cov = clamp(0.5 - m012.x, 0.0, 1.0);
    return half4(c * cov);
}
"""

private fun metaballSubProgress(t: Float, start: Float, end: Float): Float {
    val u = ((t - start) / (end - start)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

/**
 * 近距融球融合强度：只有当左右相邻两颗胶囊的端头正处于拉开/合拢区间（-14dp..+18dp）时才抬起平滑颈部，
 * 完全叠在一起或已经彻底分开时为 0，确保所有胶囊端头始终保持完美真圆角。
 */
private fun pairFuseK(sepPx: Float, maxKPx: Float, endFade: Float, density: Density): Float {
    val lo = with(density) { (-14).dp.toPx() }
    val peak = with(density) { 1.dp.toPx() }
    val hi = with(density) { 18.dp.toPx() }
    val bell = when {
        sepPx <= lo || sepPx >= hi -> 0f
        sepPx < peak -> {
            val u = (sepPx - lo) / (peak - lo)
            u * u * (3f - 2f * u)
        }
        else -> {
            val u = (hi - sepPx) / (hi - peak)
            u * u * (3f - 2f * u)
        }
    }
    return maxKPx * bell * endFade
}

@Composable
private fun MovingSplitLabel(
    leftPx: Float,
    rightPx: Float,
    buttonHeight: Dp,
    text: String,
    fontSize: TextUnit,
    color: Color,
    weight: FontWeight,
    alpha: Float,
    scale: Float,
    blurProvider: () -> Dp,
    onTap: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx.roundToInt(), 0) }
            .width(with(density) { (rightPx - leftPx).coerceAtLeast(1f).toDp() })
            .height(buttonHeight)
            .then(
                if (onTap != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTap,
                    )
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .mochiBlur(radius = blurProvider),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = weight,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun RoomOwnerActionBar(
    isOwner: Boolean,
    confirmOwnerExit: Boolean,
    exiting: Boolean,
    @Suppress("UNUSED_PARAMETER") surfaceBg: Color = if (isFlamingoInDarkMode()) Color(0xFF1C1C1E) else Color(0xFFF7F7FA),
    buttonHeight: Dp = 46.dp,
    primaryFontSize: TextUnit = 14.5.sp,
    secondaryFontSize: TextUnit = 14.sp,
    onOpenSongPicker: () -> Unit,
    onRequestExit: () -> Unit,
    onCancelOwnerExit: () -> Unit,
    onOwnerLeaveOnly: () -> Unit,
    onOwnerDismissRoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = isFlamingoInDarkMode()
    val appleRed = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = AppAccentColors.onPrimaryFor(primaryColor)
    val onBg = MaterialTheme.colorScheme.onBackground
    val secondaryColor = onBg.copy(alpha = if (isDark) 0.11f else 0.08f)
    val redBaseColor = appleRed.copy(alpha = if (isDark) 0.22f else 0.14f)
    val primaryPillShape = remember { RoundedCornerShape(50) }

    val targetConfirm = confirmOwnerExit && isOwner
    val splitAnim = remember { Animatable(if (targetConfirm) 1f else 0f) }
    LaunchedEffect(targetConfirm) {
        splitAnim.animateTo(
            targetValue = if (targetConfirm) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = MochiMotions.stiffnessFor(0.54f),
                visibilityThreshold = 0.003f,
            ),
        )
    }

    val rawP = splitAnim.value
    val p = rawP.coerceIn(0f, 1f)
    // 严格要求「目标态 == 当前已定格值 && 未在动画中」才切入静止按钮分支，
    // 彻底消灭 targetConfirm 切换第 0 帧（LaunchedEffect 尚未起跑前）按钮在目标位置闪现 1 帧的 Bug。
    val isSettledAtZero = !targetConfirm && !splitAnim.isRunning && splitAnim.value <= 0.001f
    val isSettledAtOne = targetConfirm && !splitAnim.isRunning && splitAnim.value >= 0.999f
    val density = LocalDensity.current

    val metaballShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(METABALL_CAPSULES_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(buttonHeight),
    ) {
        val totalW = with(density) { maxWidth.toPx() }
        val totalH = with(density) { buttonHeight.toPx() }
        val gap2 = with(density) { 10.dp.toPx() }
        val gap3 = with(density) { 8.dp.toPx() }

        // 2 按钮态几何：左侧「加歌到房间」(1.35) + 右侧「离开」(0.90)
        val w2Total = (totalW - gap2).coerceAtLeast(1f)
        val addW = w2Total * (1.35f / 2.25f)
        val leaveLeft = addW + gap2
        val leaveRight = totalW

        // 3 按钮态几何：「取消」(0.82) + 「仅离开」(0.96) + 「解散房间」(1.26)
        val w3Total = (totalW - gap3 * 2f).coerceAtLeast(1f)
        val c0Left = 0f
        val c0Right = w3Total * (0.82f / 3.04f)
        val c1Left = c0Right + gap3
        val c1Right = c1Left + w3Total * (0.96f / 3.04f)
        val c2Left = c1Right + gap3
        val c2Right = totalW

        if (isSettledAtZero) {
            // 静止常规态：加歌到房间 + 离开
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiButton(
                    onClick = onOpenSongPicker,
                    enabled = !exiting,
                    colors = ltApplePrimaryButtonColors(),
                    minHeight = buttonHeight,
                    modifier = Modifier.weight(1.35f),
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(if (buttonHeight >= 44.dp) 18.dp else 17.dp),
                    )
                    Text(
                        text = if (isOwner) "加歌到房间" else "向房主点歌",
                        fontSize = primaryFontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                MochiButton(
                    onClick = onRequestExit,
                    enabled = !exiting,
                    colors = ltAppleSecondaryButtonColors(),
                    minHeight = buttonHeight,
                    modifier = Modifier.weight(0.9f),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = null,
                        tint = appleRed,
                        modifier = Modifier.size(if (buttonHeight >= 44.dp) 17.dp else 16.dp),
                    )
                    Text(
                        text = "离开",
                        fontSize = primaryFontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = appleRed,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        } else if (isSettledAtOne) {
            // 静止确认态：取消 + 仅离开 + 长按 1 秒解散
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiButton(
                    onClick = onCancelOwnerExit,
                    enabled = !exiting,
                    colors = ltAppleSecondaryButtonColors(),
                    minHeight = buttonHeight,
                    modifier = Modifier.weight(0.82f),
                ) {
                    Text(
                        text = "取消",
                        fontSize = secondaryFontSize,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                MochiButton(
                    onClick = onOwnerLeaveOnly,
                    enabled = !exiting,
                    colors = ltAppleSecondaryButtonColors(),
                    minHeight = buttonHeight,
                    modifier = Modifier.weight(0.96f),
                ) {
                    Text(
                        text = "仅离开",
                        fontSize = secondaryFontSize,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                HoldToDismissRoomButton(
                    onConfirmed = onOwnerDismissRoom,
                    enabled = !exiting,
                    minHeight = buttonHeight,
                    fontSize = secondaryFontSize,
                    modifier = Modifier.weight(1.26f),
                )
            }
        } else {
            // 过渡态 1：左侧「加歌到房间」保持原主题色柔焦缩放淡出（lambda 内直接读 splitAnim.value，实时解模糊）
            val addVis = (1f - p / 0.36f).coerceIn(0f, 1f)
            val addAlpha = addVis * addVis * (3f - 2f * addVis)
            if (addAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .width(with(density) { addW.toDp() })
                        .height(buttonHeight)
                        .graphicsLayer {
                            alpha = addAlpha
                            val s = 0.88f + 0.12f * addVis
                            scaleX = s
                            scaleY = s
                        }
                        .mochiBlur {
                            val vis = (1f - splitAnim.value.coerceIn(0f, 1f) / 0.36f).coerceIn(0f, 1f)
                            if (vis > 0.85f) 0.dp else 6.dp * (1f - vis)
                        }
                        .clip(primaryPillShape)
                        .background(primaryColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = onPrimaryColor,
                            modifier = Modifier.size(if (buttonHeight >= 44.dp) 18.dp else 17.dp),
                        )
                        Text(
                            text = if (isOwner) "加歌到房间" else "向房主点歌",
                            fontSize = primaryFontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = onPrimaryColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // 过渡态 2：三颗胶囊从右侧「离开」位置 (leaveLeft..leaveRight) 舒展错峰分离
            val overshoot = (rawP - p) * 0.4f
            val e2 = (metaballSubProgress(p, 0.00f, 0.82f) + overshoot * 0.45f).coerceIn(-0.03f, 1.03f)
            val e1 = (metaballSubProgress(p, 0.06f, 0.92f) + overshoot * 0.72f).coerceIn(-0.03f, 1.03f)
            val e0 = (metaballSubProgress(p, 0.14f, 1.00f) + overshoot).coerceIn(-0.03f, 1.03f)

            val b2L = leaveLeft + (c2Left - leaveLeft) * e2
            val b2R = leaveRight + (c2Right - leaveRight) * e2
            val b1L = leaveLeft + (c1Left - leaveLeft) * e1
            val b1R = leaveRight + (c1Right - leaveRight) * e1
            val b0L = leaveLeft + (c0Left - leaveLeft) * e0
            val b0R = leaveRight + (c0Right - leaveRight) * e0

            // 近距融球：按「取消↔仅离开」与「仅离开↔解散」各自的真实端头间距驱动液态颈部
            val endFade = metaballSubProgress(p, 0.02f, 0.14f) * (1f - metaballSubProgress(p, 0.84f, 0.98f))
            val maxKPx = with(density) { 18.dp.toPx() }
            val k01Px = pairFuseK(sepPx = b1L - b0R, maxKPx = maxKPx, endFade = endFade, density = density)
            val k12Px = pairFuseK(sepPx = b2L - b1R, maxKPx = maxKPx, endFade = endFade, density = density)
            val redBlend = lerp(secondaryColor, redBaseColor, metaballSubProgress(p, 0.28f, 0.88f))

            Canvas(
                modifier = Modifier.fillMaxSize(),
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && metaballShader != null) {
                    metaballShader.setFloatUniform("uCaps0", b0L, 0f, b0R, totalH)
                    metaballShader.setFloatUniform("uCaps1", b1L, 0f, b1R, totalH)
                    metaballShader.setFloatUniform("uCaps2", b2L, 0f, b2R, totalH)
                    metaballShader.setFloatUniform("uRadius", totalH * 0.5f)
                    metaballShader.setFloatUniform("uK01", k01Px)
                    metaballShader.setFloatUniform("uK12", k12Px)
                    // 传入预乘 Alpha 的 RGBA
                    metaballShader.setFloatUniform(
                        "uColor0",
                        secondaryColor.red * secondaryColor.alpha,
                        secondaryColor.green * secondaryColor.alpha,
                        secondaryColor.blue * secondaryColor.alpha,
                        secondaryColor.alpha,
                    )
                    metaballShader.setFloatUniform(
                        "uColor1",
                        secondaryColor.red * secondaryColor.alpha,
                        secondaryColor.green * secondaryColor.alpha,
                        secondaryColor.blue * secondaryColor.alpha,
                        secondaryColor.alpha,
                    )
                    metaballShader.setFloatUniform(
                        "uColor2",
                        redBlend.red * redBlend.alpha,
                        redBlend.green * redBlend.alpha,
                        redBlend.blue * redBlend.alpha,
                        redBlend.alpha,
                    )
                    drawRect(brush = ShaderBrush(metaballShader))
                } else {
                    val radius = CornerRadius(totalH * 0.5f, totalH * 0.5f)
                    drawRoundRect(
                        color = secondaryColor,
                        topLeft = Offset(b0L, 0f),
                        size = Size((b0R - b0L).coerceAtLeast(totalH * 0.7f), totalH),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        color = secondaryColor,
                        topLeft = Offset(b1L, 0f),
                        size = Size((b1R - b1L).coerceAtLeast(totalH * 0.7f), totalH),
                        cornerRadius = radius,
                    )
                    drawRoundRect(
                        color = redBlend,
                        topLeft = Offset(b2L, 0f),
                        size = Size((b2R - b2L).coerceAtLeast(totalH * 0.7f), totalH),
                        cornerRadius = radius,
                    )
                }
            }

            // 过渡态 3：前景清晰文字层（lambda 直接读 splitAnim.value，在落位前即完全清晰至 0dp）
            val leaveLabelVis = (1f - p / 0.34f).coerceIn(0f, 1f)
            if (leaveLabelVis > 0.01f) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(leaveLeft.roundToInt(), 0) }
                        .width(with(density) { (leaveRight - leaveLeft).toDp() })
                        .height(buttonHeight)
                        .graphicsLayer {
                            alpha = leaveLabelVis * leaveLabelVis * (3f - 2f * leaveLabelVis)
                            val s = 0.86f + 0.14f * leaveLabelVis
                            scaleX = s
                            scaleY = s
                        }
                        .mochiBlur {
                            val vis = (1f - splitAnim.value.coerceIn(0f, 1f) / 0.34f).coerceIn(0f, 1f)
                            if (vis > 0.85f) 0.dp else 5.5.dp * (1f - vis)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = null,
                            tint = appleRed,
                            modifier = Modifier.size(if (buttonHeight >= 44.dp) 17.dp else 16.dp),
                        )
                        Text(
                            text = "离开",
                            fontSize = primaryFontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = appleRed,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            val splitLabelVis = metaballSubProgress(p, 0.35f, 0.78f)
            if (splitLabelVis > 0.01f) {
                val labelScale = 0.88f + 0.12f * splitLabelVis
                val splitBlurProvider: () -> Dp = {
                    val vis = metaballSubProgress(splitAnim.value.coerceIn(0f, 1f), 0.35f, 0.78f)
                    if (vis > 0.90f) 0.dp else 5.dp * (1f - vis)
                }
                MovingSplitLabel(
                    leftPx = b0L,
                    rightPx = b0R,
                    buttonHeight = buttonHeight,
                    text = "取消",
                    fontSize = secondaryFontSize,
                    color = onBg,
                    weight = FontWeight.Medium,
                    alpha = splitLabelVis,
                    scale = labelScale,
                    blurProvider = splitBlurProvider,
                    onTap = onCancelOwnerExit,
                )
                MovingSplitLabel(
                    leftPx = b1L,
                    rightPx = b1R,
                    buttonHeight = buttonHeight,
                    text = "仅离开",
                    fontSize = secondaryFontSize,
                    color = onBg,
                    weight = FontWeight.Medium,
                    alpha = splitLabelVis,
                    scale = labelScale,
                    blurProvider = splitBlurProvider,
                )
                MovingSplitLabel(
                    leftPx = b2L,
                    rightPx = b2R,
                    buttonHeight = buttonHeight,
                    text = "解散房间",
                    fontSize = secondaryFontSize,
                    color = appleRed,
                    weight = FontWeight.SemiBold,
                    alpha = splitLabelVis,
                    scale = labelScale,
                    blurProvider = splitBlurProvider,
                )
            }
        }
    }
}

/**
 * 房主「解散房间」长按 1 秒液态蓄力胶囊按钮：
 * - 常规态：柔和通透苹果红胶囊 + 苹果红字，清晰提示破坏性操作；
 * - 按住蓄力（0 -> 1000ms）：实心苹果红浪潮从左向右填满，波浪扫过的每个像素即时反白，
 *   配合弹性微缩→蓄满微鼓与阶梯触感（按下轻点 → 半程提示 → 完成确认）；
 * - 误触轻点（未满 1 秒松手）：红浪弹簧回撤 + 轻微左右微晃 + 文字模糊提示「长按解散」1.5 秒。
 */
@Composable
internal fun HoldToDismissRoomButton(
    onConfirmed: () -> Unit,
    enabled: Boolean = true,
    minHeight: Dp = 44.dp,
    fontSize: TextUnit = 14.sp,
    modifier: Modifier = Modifier,
) {
    val isDark = isFlamingoInDarkMode()
    val appleRed = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)
    val baseBg = appleRed.copy(alpha = if (isDark) 0.22f else 0.14f)
    val borderTint = appleRed.copy(alpha = if (isDark) 0.36f else 0.24f)
    val capsuleShape = remember { RoundedCornerShape(50) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMochiHaptics()
    val latestOnConfirmed by rememberUpdatedState(onConfirmed)

    val progress = remember { Animatable(0f) }
    val shakeOffsetX = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var hintNonce by remember { mutableIntStateOf(0) }
    var showHoldHint by remember { mutableStateOf(false) }

    LaunchedEffect(hintNonce) {
        if (hintNonce == 0) return@LaunchedEffect
        showHoldHint = true
        delay(1500L)
        showHoldHint = false
    }

    val pressScale by animateFloatAsState(
        targetValue = if (holding) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
        label = "hold_dismiss_scale",
    )

    val labelText = if (showHoldHint && !holding) "长按解散" else "解散房间"
    val textStyle = TextStyle(
        fontSize = fontSize,
        fontWeight = FontWeight.SemiBold,
    )

    Box(
        modifier = modifier
            .height(minHeight)
            .graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                // 按下微缩蓄力，随进度逼近 100% 弹性回鼓产生临界张力
                val dynamicScale = if (holding) pressScale + 0.045f * p else pressScale
                scaleX = dynamicScale
                scaleY = dynamicScale
                translationX = shakeOffsetX.value
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(capsuleShape)
            .background(baseBg)
            .border(0.5.dp, borderTint, capsuleShape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val slopPx = with(density) { 24.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    holding = true
                    showHoldHint = false
                    haptics.tick()
                    var completed = false
                    var releasedInside = true
                    val holdJob = scope.launch {
                        var halfwayTicked = false
                        progress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 1000, easing = LinearEasing),
                        ) {
                            if (!halfwayTicked && value >= 0.5f) {
                                halfwayTicked = true
                                haptics.tick()
                            }
                        }
                        if (progress.value >= 0.999f) {
                            completed = true
                            haptics.confirm()
                            latestOnConfirmed()
                        }
                    }
                    try {
                        while (!completed) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val inside = change.position.x in -slopPx..(size.width + slopPx) &&
                                change.position.y in -slopPx..(size.height + slopPx)
                            if (!inside) {
                                releasedInside = false
                                break
                            }
                            if (!change.pressed) {
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        holding = false
                        if (!completed) {
                            holdJob.cancel()
                            val reached = progress.value
                            scope.launch {
                                progress.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
                                )
                            }
                            if (releasedInside && reached < 0.35f) {
                                haptics.tick()
                                hintNonce++
                                scope.launch {
                                    val amp = with(density) { 4.5.dp.toPx() }
                                    shakeOffsetX.snapTo(0f)
                                    shakeOffsetX.animateTo(-amp, tween(45))
                                    shakeOffsetX.animateTo(amp, tween(55))
                                    shakeOffsetX.animateTo(-amp * 0.6f, tween(50))
                                    shakeOffsetX.animateTo(amp * 0.3f, tween(45))
                                    shakeOffsetX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 600f))
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 底层：未扫过部分的苹果红文字
        MochiBlurText(
            text = labelText,
            color = appleRed,
            style = textStyle,
            maxLines = 1,
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        // 顶层：左→右液态红浪 + 按进度像素级裁切的反白文字
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithContent {
                    val p = progress.value.coerceIn(0f, 1f)
                    if (p > 0.002f) {
                        val fillW = size.width * p
                        clipRect(left = 0f, top = 0f, right = fillW, bottom = size.height) {
                            drawRect(color = appleRed)
                            val edgeW = 14.dp.toPx().coerceAtMost(fillW)
                            val edgeStart = (fillW - edgeW).coerceAtLeast(0f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.22f)),
                                    startX = edgeStart,
                                    endX = fillW,
                                ),
                                topLeft = Offset(edgeStart, 0f),
                                size = Size(edgeW, size.height),
                            )
                            this@drawWithContent.drawContent()
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            MochiBlurText(
                text = labelText,
                color = Color.White,
                style = textStyle,
                maxLines = 1,
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

/**
 * Apple Music 风格动态声纹跳动条（无外圈底衬）：
 * 4 根细圆角竖条按错峰周期弹性伸缩，表达曲目正在房间内实时播放。
 */
@Composable
internal fun AnimatedWaveformBars(
    color: Color,
    active: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val barShape = remember { RoundedCornerShape(1.5.dp) }
    val heights = if (active) {
        val transition = rememberInfiniteTransition(label = "lt_eq_bars")
        val b0 by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_b0",
        )
        val b1 by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.24f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_b1",
        )
        val b2 by transition.animateFloat(
            initialValue = 0.36f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_b2",
        )
        val b3 by transition.animateFloat(
            initialValue = 0.78f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 610, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_b3",
        )
        floatArrayOf(b0, b1, b2, b3)
    } else {
        floatArrayOf(0.32f, 0.50f, 0.38f, 0.26f)
    }

    val maxHeight = 15.dp
    Row(
        modifier = modifier.height(maxHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (fraction in heights) {
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(maxHeight * fraction)
                    .clip(barShape)
                    .background(color),
            )
        }
    }
}

@Composable
internal fun RoomSongGroupedRow(
    song: RoomSong,
    isPlayingThis: Boolean,
    isOwner: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    surfaceColor: Color = ltCardSurface(),
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowShape = rememberLtGroupedCardShape(isFirst = isFirst, isLast = isLast)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val subtleText = onSurface.copy(alpha = 0.56f)
    val accent = MaterialTheme.colorScheme.primary
    val isDark = isFlamingoInDarkMode()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isOwner) {
                    Modifier.mochiPressDeform(scale = 0.985f, follow = 1.5.dp)
                } else {
                    Modifier
                }
            )
            .clip(rowShape)
            .background(surfaceColor)
            .clickable(
                enabled = isOwner,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ListenCoverArt(url = song.coverUrl, size = 48.dp, cornerRadius = 11.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 13.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = song.displayName,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = if (isPlayingThis) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isPlayingThis) accent else onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.displaySinger,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = subtleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isPlayingThis) {
            AnimatedWaveformBars(
                color = accent,
                active = true,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    }
}

@Composable
internal fun RoomMemberGroupedRow(
    member: RoomMember,
    isOwnerRow: Boolean,
    isSelfRow: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    surfaceColor: Color = ltCardSurface(),
    modifier: Modifier = Modifier,
) {
    val rowShape = rememberLtGroupedCardShape(isFirst = isFirst, isLast = isLast)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val subtleText = onSurface.copy(alpha = 0.56f)
    val accent = MaterialTheme.colorScheme.primary
    val isDark = isFlamingoInDarkMode()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(surfaceColor)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MochiAvatar(
            url = member.avatar,
            name = member.nickname,
            size = 42.dp,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 13.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = member.nickname,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val roleSubtitle = when {
                isOwnerRow && isSelfRow -> "房主 · 我自己"
                isOwnerRow -> "房主"
                isSelfRow -> "我自己 · 正在收听"
                else -> "正在收听"
            }
            Text(
                text = roleSubtitle,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = if (isOwnerRow || isSelfRow) accent.copy(alpha = 0.88f) else subtleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isOwnerRow) {
            val badgeShape = remember { ContinuousCapsule(Continuity.Default) }
            Box(
                modifier = Modifier
                    .clip(badgeShape)
                    .background(accent.copy(alpha = if (isDark) 0.20f else 0.12f))
                    .padding(horizontal = 9.dp, vertical = 3.5.dp),
            ) {
                Text(
                    text = "控场中",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
        }
    }
}

@Composable
internal fun OrderSongRow(
    entry: OrderSongEntry,
    isFirst: Boolean,
    isLast: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    surfaceColor: Color = ltCardSurface(),
    modifier: Modifier = Modifier,
) {
    val rowShape = rememberLtGroupedCardShape(isFirst = isFirst, isLast = isLast)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val isDark = isFlamingoInDarkMode()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(surfaceColor)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ListenCoverArt(url = entry.song.coverUrl, size = 48.dp, cornerRadius = 11.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 13.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entry.song.displayName,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${entry.song.displaySinger} · ${entry.orderNickname} 点播",
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = onSurface.copy(alpha = 0.56f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val pillShape = remember { ContinuousCapsule(Continuity.Default) }
            Box(
                modifier = Modifier
                    .mochiPressDeform(scale = 0.94f, follow = 1.dp)
                    .clip(pillShape)
                    .background(onSurface.copy(alpha = if (isDark) 0.11f else 0.07f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onReject,
                    )
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "忽略",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = onSurface.copy(alpha = 0.72f),
                )
            }
            Box(
                modifier = Modifier
                    .mochiPressDeform(scale = 0.94f, follow = 1.dp)
                    .clip(pillShape)
                    .background(accent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onApprove,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "通过",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppAccentColors.onPrimaryFor(accent),
                )
            }
        }
    }
}

// ===========================================================================
// 6. 选歌/点歌面板（搜索酷狗曲库 + 当前播放队列快选）
// ===========================================================================

private tailrec fun Context.findPickerHostWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findPickerHostWindow()
    else -> null
}

internal data class RoomSongPickerOwnerLayout(
    val resultsHeightPx: Int,
    val appliedLiftPx: Int,
)

internal fun computeRoomSongPickerOwnerLayout(
    availableHeightPx: Int,
    ownerBarHeightPx: Int,
    desiredClearancePx: Int,
    minResultsHeightPx: Int,
): RoomSongPickerOwnerLayout {
    val maxLiftPx = (availableHeightPx - ownerBarHeightPx - minResultsHeightPx).coerceAtLeast(0)
    val appliedLiftPx = desiredClearancePx.coerceIn(0, maxLiftPx)
    val resultsHeightPx = (availableHeightPx - ownerBarHeightPx - appliedLiftPx).coerceAtLeast(0)
    return RoomSongPickerOwnerLayout(
        resultsHeightPx = resultsHeightPx,
        appliedLiftPx = appliedLiftPx,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomSongPickerSheet(
    visible: Boolean,
    isOwner: Boolean,
    onDismiss: () -> Unit,
    onConfirmSongs: suspend (List<RoomSong>) -> Unit,
    sheetState: MochiSheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.76f,
    ),
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val hostWindow = remember(context) { context.findPickerHostWindow() }
    AcquireWindowSoftInputAdjustNothing(hostWindow, enabled = visible || sheetState.composed)

    var sourceTab by remember { mutableIntStateOf(0) } // 0 = 搜索曲库, 1 = 当前队列
    var query by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var searching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<RoomSong>>(emptyList()) }
    var submitting by remember { mutableStateOf(false) }
    val selectedSongs = remember { mutableStateListOf<RoomSong>() }
    var resetPending by remember { mutableStateOf(false) }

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

    fun resetPickerState() {
        sourceTab = 0
        query = ""
        searchActive = false
        searchFocused = false
        searching = false
        searchResults = emptyList()
        submitting = false
        selectedSongs.clear()
        wasImeVisible = false
        imeSessionArmed = false
    }

    fun hidePickerKeyboard() {
        imeSessionArmed = false
        wasImeVisible = false
        if (imeBottomPxState.value > 0 || imeTargetVisibleState.value) {
            imeHidePending = true
        }
        keyboardController?.hide()
        focusManager.clearFocus()
    }

    LaunchedEffect(visible) {
        if (visible) {
            if (resetPending) {
                resetPickerState()
                searchMorph.snapTo(0f)
                resetPending = false
            }
            sheetState.show()
        } else {
            resetPending = true
            hidePickerKeyboard()
            sheetState.hide()
        }
    }

    LaunchedEffect(sheetState.composed, visible) {
        if (!sheetState.composed && !visible && resetPending) {
            resetPickerState()
            searchMorph.snapTo(0f)
            resetPending = false
        }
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
        if (reopenImeSeq <= 0 || !visible || !searchActive || sourceTab != 0) return@LaunchedEffect
        imeSessionArmed = false
        wasImeVisible = false
        if (imeHidePending) {
            withTimeoutOrNull(450L) {
                snapshotFlow { imeHidePending }.first { !it }
            }
            imeHidePending = false
        }
        withFrameNanos {}
        if (visible && searchActive && sourceTab == 0) {
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
            imeSessionArmed = true
        }
    }

    LaunchedEffect(visible, searchActive, sourceTab) {
        if (!visible || !searchActive || sourceTab != 0) {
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
                    visible &&
                    searchActive &&
                    sourceTab == 0 &&
                    imeBottomPxState.value == 0 &&
                    !imeTargetVisibleState.value
                ) {
                    imeSessionArmed = false
                    wasImeVisible = false
                    focusManager.clearFocus()
                    if (query.isEmpty()) {
                        searchActive = false
                    }
                }
            }
        }
    }

    LaunchedEffect(sheetState, visible) {
        snapshotFlow {
            visible && sheetState.isVisible && (
                (sourceTab == 0 && searchActive) ||
                    imeBottomPxState.value > 0 ||
                    imeTargetVisibleState.value
                )
        }.distinctUntilChanged().collectLatest { expandToLarge ->
            if (!sheetState.isVisible) return@collectLatest
            if (expandToLarge) {
                sheetState.animateTo(MochiSheetDetent.Large)
            } else {
                sheetState.animateTo(MochiSheetDetent.Medium)
            }
        }
    }

    val queueSongs = remember(MediaController.playingMusicList.value) {
        roomAudiosFromQueue(MediaController.playingMusicList.value.orEmpty(), limit = 50)
    }

    LaunchedEffect(query, visible) {
        if (!visible) return@LaunchedEffect
        val q = query.trim()
        if (q.isEmpty()) {
            searchResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(350L)
        searching = true
        searchResults = KugouRepository.searchSongs(q, page = 1, pageSize = 25)
            .getOrDefault(emptyList())
            .map { it.toRoomSong() }
        searching = false
    }

    val isDark = isFlamingoInDarkMode()
    val cardBg = ltCardSurface()
    val accent = MaterialTheme.colorScheme.primary
    val onPrimaryAccent = AppAccentColors.onPrimaryFor(accent)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val subtleText = onSurface.copy(alpha = 0.56f)

    MochiSheet(state = sheetState, onDismiss = onDismiss) {
        BackHandler(enabled = visible && sheetState.isVisible && sourceTab == 0 && searchActive) {
            hidePickerKeyboard()
            query = ""
            searchActive = false
        }

        // 1. 与 RoomHubSheet 同款的 Apple 居中顶栏 + 44dp 同心圆角关闭键
        MochiSheetHeader(
            title = if (isOwner) "添加歌曲到房间" else "向房主点歌",
            actions = {
                MochiSheetCloseButton(
                    onClick = onDismiss,
                    contentDescription = "关闭",
                )
            },
        )

        // 2. 分段控制器 + 搜索页/一起听页同款 AppleSearchField
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MochiSegmentedControl(
                selectedIndex = sourceTab,
                onSelect = { idx ->
                    sourceTab = idx
                    if (idx != 0) {
                        searchActive = false
                        hidePickerKeyboard()
                    }
                },
                items = listOf("搜索曲库", "当前队列 (${queueSongs.size})"),
                modifier = Modifier.fillMaxWidth(),
            )
            if (sourceTab == 0) {
                SearchFieldRow(
                    fraction = searchMorphFraction,
                    modifier = Modifier.fillMaxWidth(),
                    field = {
                        AppleSearchField(
                            text = query,
                            placeholder = "搜索歌名或歌手",
                            onValueChange = { query = it },
                            onSearch = {
                                hidePickerKeyboard()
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
                                } else if (query.isEmpty()) {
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
                            hasText = query.isNotEmpty(),
                            onClick = {
                                if (query.isNotEmpty()) {
                                    query = ""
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
                                    hidePickerKeyboard()
                                    searchActive = false
                                }
                            },
                        )
                    },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3. 弹性滚动列表区 + 4. 房主固定贴底操作栏 + 5. 键盘/导航条让位
        val displayList = if (sourceTab == 0) searchResults else queueSongs
        val mociNavBottomPx = WindowInsets.navigationBarsIgnoringVisibility.getBottom(density)
        val rawNavBottomPx = rawNavigationBarsBottomPx()
        val floatInsetPx = with(density) { 8.dp.roundToPx() }
        val minResultsPx = with(density) { 84.dp.roundToPx() }
        val desiredBottomClearancePx: () -> Int = {
            val largeness = sheetState.largeness
            val sheetBottomGapPx = (floatInsetPx * (1f - largeness)).roundToInt()
            val imeRawBottom = imeBottomPxState.value
            if (imeRawBottom > 0) {
                (imeRawBottom - mociNavBottomPx - sheetBottomGapPx).coerceAtLeast(0)
            } else {
                ((rawNavBottomPx - mociNavBottomPx).coerceAtLeast(0) * largeness).roundToInt()
            }
        }

        val resultsContent: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    sourceTab == 0 && searching -> {
                        Column(Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                MochiActivityIndicator(size = 24.dp)
                            }
                            if (!isOwner) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .layout { m, c ->
                                            val h = desiredBottomClearancePx().coerceAtMost(c.maxHeight)
                                            val p = m.measure(Constraints.fixed(c.maxWidth, h))
                                            layout(c.maxWidth, h) { p.place(0, 0) }
                                        },
                                )
                            }
                        }
                    }
                    displayList.isEmpty() -> {
                        Column(Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 32.dp),
                                ) {
                                    Icon(
                                        imageVector = if (sourceTab == 0) Icons.Rounded.Search else Icons.AutoMirrored.Rounded.QueueMusic,
                                        contentDescription = null,
                                        tint = onSurface.copy(alpha = 0.26f),
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = if (sourceTab == 0) {
                                            if (query.isBlank()) "搜一首想和大家一起听的歌" else "没有找到相关在线歌曲"
                                        } else {
                                            "当前播放队列里没有在线歌曲"
                                        },
                                        fontSize = 13.5.sp,
                                        color = subtleText,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            if (!isOwner) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .layout { m, c ->
                                            val h = desiredBottomClearancePx().coerceAtMost(c.maxHeight)
                                            val p = m.measure(Constraints.fixed(c.maxWidth, h))
                                            layout(c.maxWidth, h) { p.place(0, 0) }
                                        },
                                )
                            }
                        }
                    }
                    else -> {
                        val pickerListState = rememberLazyListState()
                        val orderPillShape = remember { ContinuousCapsule(Continuity.Default) }
                        LazyColumn(
                            state = pickerListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .overScrollVertical(),
                            flingBehavior = rememberOverscrollFlingBehavior { pickerListState },
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.5.dp),
                        ) {
                            itemsIndexed(displayList, key = { idx, s -> "pk_${idx}_${s.hash}_${s.mixSongId}" }) { index, song ->
                                val isSelected = selectedSongs.any { it.sameAs(song) }
                                val rowShape = rememberLtGroupedCardShape(
                                    isFirst = index == 0,
                                    isLast = index == displayList.lastIndex,
                                )
                                val rowBg by animateColorAsState(
                                    targetValue = if (isSelected) accent else cardBg,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "picker_row_bg",
                                )
                                val titleColor by animateColorAsState(
                                    targetValue = if (isSelected) onPrimaryAccent else onSurface,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "picker_row_title",
                                )
                                val artistColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        onPrimaryAccent.copy(alpha = 0.78f)
                                    } else {
                                        onSurface.copy(alpha = 0.52f)
                                    },
                                    animationSpec = tween(durationMillis = 180),
                                    label = "picker_row_artist",
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .mochiPressDeform(scale = 0.985f, follow = 1.5.dp)
                                        .clip(rowShape)
                                        .background(rowBg)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            if (isOwner) {
                                                if (isSelected) {
                                                    selectedSongs.removeAll { it.sameAs(song) }
                                                } else {
                                                    selectedSongs.add(song)
                                                }
                                            } else {
                                                if (submitting) return@clickable
                                                submitting = true
                                                scope.launch {
                                                    runCatching { onConfirmSongs(listOf(song)) }
                                                    submitting = false
                                                    onDismiss()
                                                }
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ListenCoverArt(
                                        url = song.coverUrl,
                                        size = 48.dp,
                                        cornerRadius = 11.dp,
                                        borderColor = if (isSelected) {
                                            onPrimaryAccent.copy(alpha = 0.28f)
                                        } else {
                                            libraryCoverRingColor()
                                        },
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 14.dp, end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = song.displayName,
                                            fontSize = 16.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                            color = titleColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = song.displaySinger,
                                            fontSize = 13.5.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = artistColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (isOwner) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) onPrimaryAccent else Color.Transparent)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (isSelected) {
                                                        onPrimaryAccent
                                                    } else {
                                                        onSurface.copy(alpha = if (isDark) 0.28f else 0.20f)
                                                    },
                                                    shape = CircleShape,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_checkmark),
                                                    contentDescription = null,
                                                    tint = accent,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .clip(orderPillShape)
                                                .background(accent.copy(alpha = if (isDark) 0.20f else 0.12f))
                                                .padding(horizontal = 11.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = "点歌",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = accent,
                                            )
                                        }
                                    }
                                }
                            }
                            if (!isOwner) {
                                item(key = "picker_bottom_clearance") {
                                    Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .layout { m, c ->
                                                val h = desiredBottomClearancePx()
                                                val p = m.measure(Constraints.fixed(c.maxWidth, h))
                                                layout(c.maxWidth, h) { p.place(0, 0) }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isOwner) {
            Layout(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                content = {
                    resultsContent()
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(onSurface.copy(alpha = if (isDark) 0.10f else 0.07f)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            MochiButton(
                                onClick = {
                                    if (submitting || selectedSongs.isEmpty()) return@MochiButton
                                    submitting = true
                                    val chosen = selectedSongs.toList()
                                    scope.launch {
                                        runCatching { onConfirmSongs(chosen) }
                                        submitting = false
                                        onDismiss()
                                    }
                                },
                                enabled = !submitting && selectedSongs.isNotEmpty(),
                                colors = ltApplePrimaryButtonColors(),
                                minHeight = 46.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (submitting) {
                                    MochiActivityIndicator(size = 18.dp, color = onPrimaryAccent)
                                    Text("正在加入…", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                } else {
                                    Text(
                                        text = if (selectedSongs.isEmpty()) "请先选择歌曲" else "加入房间歌单（${selectedSongs.size} 首）",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                },
            ) { measurables, constraints ->
                val ownerPlaceable = measurables[1].measure(
                    constraints.copy(
                        minWidth = constraints.maxWidth,
                        maxWidth = constraints.maxWidth,
                        minHeight = 0,
                    )
                )
                val ownerLayout = computeRoomSongPickerOwnerLayout(
                    availableHeightPx = constraints.maxHeight,
                    ownerBarHeightPx = ownerPlaceable.height,
                    desiredClearancePx = desiredBottomClearancePx(),
                    minResultsHeightPx = minResultsPx,
                )
                val resultsPlaceable = measurables[0].measure(
                    Constraints.fixed(constraints.maxWidth, ownerLayout.resultsHeightPx)
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    resultsPlaceable.place(0, 0)
                    ownerPlaceable.place(0, ownerLayout.resultsHeightPx)
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                resultsContent()
            }
        }
    }
}

// ===========================================================================
// 7. 听众房外切歌二次确认面板（挂在 MainActivity 顶层）
// ===========================================================================

@Composable
fun GuestPlayConfirmSheet(
    request: GuestPlayPromptRequest?,
    onDismiss: () -> Unit,
) {
    val visible = request != null
    val sheetState = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium),
        initial = MochiSheetDetent.Medium,
        mediumFraction = 0.42f,
        fitContent = true,
    )
    LaunchedEffect(visible) {
        if (visible) sheetState.show() else sheetState.hide()
    }

    val scope = rememberCoroutineScope()
    val currentReq = request ?: return

    MochiSheet(state = sheetState, onDismiss = onDismiss) {
        ListenSheetHeader(title = "当前正在一起听", onClose = onDismiss)
        MochiSheetContent(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "播放《${currentReq.title}》将会离开当前一起听房间。",
                fontSize = 14.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
            if (currentReq.orderableSong != null) {
                Text(
                    text = "不想退出？也可以直接把这首歌点播给房主。",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MochiButton(
                    onClick = {
                        val action = currentReq.onConfirmLeaveAndPlay
                        onDismiss()
                        action()
                    },
                    style = MochiButtonStyle.Filled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("离开房间并播放", fontWeight = FontWeight.SemiBold)
                }
                if (currentReq.orderableSong != null) {
                    MochiButton(
                        onClick = {
                            val song = currentReq.orderableSong
                            val session = ListenTogetherObject.activeSession
                            onDismiss()
                            if (session != null && !session.closed) {
                                scope.launch { runCatching { session.orderSong(song) } }
                            }
                        },
                        colors = ltAppleSecondaryButtonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("向房主点播这首歌", fontWeight = FontWeight.Medium)
                    }
                }
                MochiButton(
                    onClick = onDismiss,
                    style = MochiButtonStyle.Text,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("继续留在房间")
                }
            }
        }
    }
}
