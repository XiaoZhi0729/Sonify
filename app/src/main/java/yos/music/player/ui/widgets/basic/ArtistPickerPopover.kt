package yos.music.player.ui.widgets.basic

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.cormor.overscroll.core.overScrollVertical
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioPopover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.toMultipleArtists
import yos.music.player.data.objects.ArtistPresentationCache
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.widgets.mochi.mochiScrollFadeMask

private const val ArtistPopoverDarkThreshold = 0.52f
private const val CoverPolarityCacheSize = 64

/**
 * 依据封面亮度预判弹窗玻璃的明暗极性；无采样值时默认深色（与播放页白字暗底一致）。
 */
internal fun resolveArtistPopoverDarkPolarity(luminance: Float?): Boolean =
    luminance == null || luminance < ArtistPopoverDarkThreshold

private val coverDarkPolarityCache =
    object : LinkedHashMap<String, Boolean>(CoverPolarityCacheSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
            size > CoverPolarityCacheSize
    }

@Synchronized
private fun cachedCoverIsDark(key: String?): Boolean? =
    if (key.isNullOrBlank()) null else coverDarkPolarityCache[key]

@Synchronized
private fun cacheCoverIsDark(key: String, isDark: Boolean) {
    coverDarkPolarityCache[key] = isDark
}

/**
 * 切歌时在后台用 16×16 缩略图预先计算一次封面亮度并缓存，
 * 让弹窗打开首帧即使用正确明暗极性，避免每次点击重新触发 GPU 亮度采样与闪变。
 */
private suspend fun sampleCoverIsDark(context: Context, coverUri: Uri): Boolean? =
    withContext(Dispatchers.Default) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(coverUri)
                .size(16, 16)
                .allowHardware(false)
                .build()
            val drawable = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
                ?: return@runCatching null
            val bitmap = drawable.toBitmap(width = 16, height = 16)
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            resolveArtistPopoverDarkPolarity(liquidBackdropLuminance(pixels))
        }.getOrNull()
    }

/**
 * 回收 GlasmioPopover 内部写死的 16dp×14dp 内边距中的一半，让列表贴近玻璃边缘，
 * 同时完整保留其内置指向箭头、折射材质与弹簧进出场动画。
 */
private fun Modifier.reclaimPopoverPadding(
    horizontal: Dp,
    vertical: Dp,
): Modifier = layout { measurable, constraints ->
    val dx = horizontal.roundToPx()
    val dy = vertical.roundToPx()
    val expandedConstraints = constraints.copy(
        minWidth = if (constraints.minWidth > 0) (constraints.minWidth + dx * 2).coerceAtLeast(0) else 0,
        maxWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth + dx * 2).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        },
        minHeight = if (constraints.minHeight > 0) (constraints.minHeight + dy * 2).coerceAtLeast(0) else 0,
        maxHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight + dy * 2).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        },
    )
    val placeable = measurable.measure(expandedConstraints)
    layout(
        width = (placeable.width - dx * 2).coerceAtLeast(0),
        height = (placeable.height - dy * 2).coerceAtLeast(0),
    ) {
        placeable.placeRelative(-dx, -dy)
    }
}

/**
 * 解析歌曲的歌手候选列表：拆分、去空白、过滤占位名并按大小写不敏感顺序去重。
 */
internal fun resolveArtistChoices(artistsName: String?): List<String> {
    if (artistsName.isNullOrBlank() || artistsName.trim() == defaultArtistsName) return emptyList()
    val seen = HashSet<String>()
    val result = ArrayList<String>()
    for (raw in artistsName.toMultipleArtists()) {
        val name = raw.trim()
        if (name.isEmpty() || name == defaultArtistsName) continue
        if (seen.add(name.lowercase())) result.add(name)
    }
    return result
}

internal data class ArtistPickerItem(
    val name: String,
    val performerId: String?,
    val initialAvatarUrl: String?,
)

/**
 * 为歌手选择器同步构建候选条目：优先读内存/MMKV 缓存或本地专辑封面，避免弹出前阻塞网络。
 */
internal fun buildArtistPickerItems(
    track: YosMediaItem?,
    choices: List<String>,
): List<ArtistPickerItem> {
    val hash = track?.kugouHash()
    return choices.map { name ->
        val performerId = hash?.let { KugouRepository.performerIdFor(it, name)?.toString() }
        val cachedAvatar = ArtistPresentationCache.peek(performerId, name)?.avatarUrl
            ?.takeIf { it.isNotBlank() }
        val localThumb = if (cachedAvatar == null && hash == null) {
            MusicLibrary.Artist[name].firstOrNull()?.thumb?.toString()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        ArtistPickerItem(
            name = name,
            performerId = performerId,
            initialAvatarUrl = cachedAvatar ?: localThumb,
        )
    }
}

/**
 * 歌手圆形头像：有缓存秒出，无缓存时按 performerId 或按名异步补拉（空 accountId 不污染关注态），
 * 加载中/失败统一回退至 [R.drawable.songcredits_monogram_person]。
 */
@Composable
internal fun ArtistPickerAvatar(
    item: ArtistPickerItem,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var avatarUrl by remember(item.name, item.performerId, item.initialAvatarUrl) {
        mutableStateOf(item.initialAvatarUrl)
    }
    LaunchedEffect(item.name, item.performerId) {
        if (!avatarUrl.isNullOrBlank()) return@LaunchedEffect
        val resolved = runCatching {
            val id = item.performerId
            if (!id.isNullOrBlank()) {
                ArtistPresentationCache.loadDetail(id, item.name, "").avatarUrl
            } else {
                val results = KugouRepository.searchArtists(item.name).getOrNull().orEmpty()
                val brief = results.firstOrNull { it.name.equals(item.name, ignoreCase = true) }
                    ?: results.firstOrNull()
                    ?: KugouRepository.searchArtistBySongSearch(item.name)
                when {
                    brief == null -> null
                    !brief.avatarUrl.isNullOrBlank() -> brief.avatarUrl
                    brief.singerId.isNotBlank() ->
                        ArtistPresentationCache.loadDetail(brief.singerId, item.name, "").avatarUrl
                    else -> null
                }
            }
        }.getOrNull()
        if (avatarUrl.isNullOrBlank() && !resolved.isNullOrBlank()) {
            avatarUrl = resolved
        }
    }

    AsyncImage(
        model = remember(avatarUrl) {
            ImageRequest.Builder(context)
                .data(avatarUrl)
                .crossfade(true)
                .placeholder(R.drawable.songcredits_monogram_person)
                .error(R.drawable.songcredits_monogram_person)
                .fallback(R.drawable.songcredits_monogram_person)
                .allowHardware(true)
                .precision(Precision.INEXACT)
                .size(128)
                .build()
        },
        contentDescription = item.name,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape),
    )
}

internal data class ArtistPickerRequest(
    val owner: Any,
    val items: List<ArtistPickerItem>,
    val bounds: Rect,
    val preferBelowAnchor: Boolean,
    val isDark: Boolean,
    val backdrop: Backdrop?,
    val onSelect: (ArtistPickerItem) -> Unit,
)

internal class ArtistPickerState {
    var active by mutableStateOf<ArtistPickerRequest?>(null)
        private set
    var displayed by mutableStateOf<ArtistPickerRequest?>(null)
        private set

    fun open(request: ArtistPickerRequest) {
        displayed = request
        active = request
    }

    fun dismiss(owner: Any) {
        if (active?.owner === owner) active = null
    }

    fun clearDismissed(request: ArtistPickerRequest) {
        if (active == null && displayed === request) displayed = null
    }
}

private val LocalArtistPickerState = staticCompositionLocalOf<ArtistPickerState?> { null }

@Composable
internal fun ArtistPickerPopoverHost(content: @Composable () -> Unit) {
    val state = remember { ArtistPickerState() }
    CompositionLocalProvider(LocalArtistPickerState provides state) {
        androidx.compose.foundation.layout.Box(propagateMinConstraints = true) {
            content()
            ArtistPickerPopover(state)
        }
    }
}

@Composable
private fun ArtistPickerPopover(state: ArtistPickerState) {
    val request = state.displayed ?: return
    val visible = state.active === request
    LaunchedEffect(request, visible) {
        if (!visible) {
            // 与 SongNameCopyPopover 一致：等 Glasmio 退场弹簧结束后再清空内容源。
            delay(600)
            state.clearDismissed(request)
        }
    }

    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val appearance = LocalGlassAppearance.current
    val backdrop = request.backdrop ?: rememberCanvasBackdrop(MaterialTheme.colorScheme.background)

    CompositionLocalProvider(
        // 关闭每次弹出时的实时 GPU 亮度重采样，直接复用切歌时预计算好的明暗极性。
        LocalGlassAppearance provides appearance.copy(adaptiveColorScheme = false),
        LocalGlassColors provides defaultGlassColors(isDark = request.isDark, accent = colors.accent),
    ) {
        GlasmioPopover(
            visible = visible,
            onDismissRequest = { state.dismiss(request.owner) },
            preferBelowAnchor = request.preferBelowAnchor,
            adaptToSheet = false,
            title = "",
            backdrop = backdrop,
            anchorBoundsInWindow = request.bounds,
            anchor = {},
        ) {
            val ink = LocalContentColor.current
            val scrollState = rememberScrollState()
            val canScroll by remember(scrollState) {
                derivedStateOf { scrollState.maxValue > 0 }
            }
            // 将渐变遮罩固定在静止的外层 Box 上，与内层滚动/越界位移彻底解耦。
            Box(
                modifier = Modifier
                    // 回收 Glasmio 内置 16dp×14dp 中的一半（8dp×7dp），叠加行内边距后整体约减半。
                    .reclaimPopoverPadding(horizontal = 8.dp, vertical = 7.dp)
                    .widthIn(min = 184.dp, max = 240.dp)
                    .heightIn(max = 264.dp)
                    .clipToBounds()
                    .mochiScrollFadeMask(state = scrollState, extent = 36.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (canScroll) Modifier.overScrollVertical(nestedScrollToParent = false)
                            else Modifier
                        )
                        .verticalScroll(scrollState, enabled = canScroll),
                ) {
                    request.items.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    enabled = visible,
                                    role = Role.Button,
                                ) rowClick@{
                                    if (state.active !== request) return@rowClick
                                    Vibrator.click(context)
                                    state.dismiss(request.owner)
                                    request.onSelect(item)
                                }
                                .padding(start = 3.dp, end = 9.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ArtistPickerAvatar(item = item, size = 36.dp)
                            Text(
                                text = item.name,
                                color = ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                painter = painterResource(id = R.drawable.ic_action_next),
                                contentDescription = null,
                                modifier = Modifier.height(11.dp),
                                tint = ink.copy(alpha = 0.45f),
                            )
                        }
                        if (index < request.items.lastIndex) {
                            HorizontalDivider(
                                color = ink.copy(alpha = 0.10f),
                                modifier = Modifier.padding(start = 51.dp, end = 9.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberArtistPickerTrigger(
    track: YosMediaItem?,
    enabled: Boolean,
    sourceKey: Any?,
    onArtistClick: (String) -> Unit,
): ArtistPickerTrigger? {
    val state = LocalArtistPickerState.current ?: return null
    val choices = remember(track?.mediaId, track?.artistsName) {
        resolveArtistChoices(track?.artistsName)
    }
    if (!enabled || choices.isEmpty()) return null
    val context = LocalContext.current
    val coverUri = MediaViewModelObject.bitmap.value ?: track?.thumb
    val coverKey = coverUri?.toString()
    // 仅在切歌/封面变更且缓存未命中时异步预计算一次明暗极性（多歌手才需要弹窗）。
    LaunchedEffect(coverKey, choices.size > 1) {
        if (choices.size <= 1 || coverUri == null || coverKey.isNullOrBlank()) return@LaunchedEffect
        if (cachedCoverIsDark(coverKey) != null) return@LaunchedEffect
        sampleCoverIsDark(context, coverUri)?.let { isDark ->
            cacheCoverIsDark(coverKey, isDark)
        }
    }

    val backdrop = LocalTitlePageGlasmioBackdrop.current
    val screenHeightPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenHeightDp.dp.toPx()
    }
    val latestOnArtistClick by rememberUpdatedState(onArtistClick)
    val latestCoverKey by rememberUpdatedState(coverKey)
    val trigger = remember(state, track, choices, backdrop, screenHeightPx, sourceKey) {
        ArtistPickerTrigger(
            state = state,
            track = track,
            choices = choices,
            coverKeyProvider = { latestCoverKey },
            backdrop = backdrop,
            screenHeightPx = screenHeightPx,
            onArtistClick = { latestOnArtistClick(it) },
        )
    }
    DisposableEffect(trigger) {
        onDispose(trigger::dismiss)
    }
    return trigger
}

internal class ArtistPickerTrigger(
    private val state: ArtistPickerState,
    private val track: YosMediaItem?,
    private val choices: List<String>,
    private val coverKeyProvider: () -> String?,
    private val backdrop: Backdrop?,
    private val screenHeightPx: Float,
    private val onArtistClick: (String) -> Unit,
) {
    private val owner = Any()
    private var coordinates: LayoutCoordinates? = null
    private var viewport: LayoutCoordinates? = null

    val viewportModifier = Modifier.onGloballyPositioned { viewport = it }
    val anchorModifier = Modifier.onGloballyPositioned { coordinates = it }

    fun handleTap() {
        if (choices.size == 1) {
            onArtistClick(choices.first())
            return
        }
        val textBounds = coordinates?.takeIf { it.isAttached }?.boundsInWindow()
        val viewportBounds = viewport?.takeIf { it.isAttached }?.boundsInWindow()
        val bounds = if (textBounds != null) {
            viewportBounds?.intersect(textBounds) ?: textBounds
        } else {
            null
        }
        if (bounds == null || bounds.isEmpty) {
            onArtistClick(choices.first())
            return
        }
        val items = buildArtistPickerItems(track, choices)
        val preferBelow = bounds.center.y < screenHeightPx * 0.4f
        val isDark = resolveArtistPopoverDarkPolarity(
            luminance = null
        ).let { fallback ->
            cachedCoverIsDark(coverKeyProvider()) ?: fallback
        }
        state.open(
            ArtistPickerRequest(
                owner = owner,
                items = items,
                bounds = bounds,
                preferBelowAnchor = preferBelow,
                isDark = isDark,
                backdrop = backdrop,
                onSelect = { onArtistClick(it.name) },
            )
        )
    }

    fun dismiss() = state.dismiss(owner)
}
