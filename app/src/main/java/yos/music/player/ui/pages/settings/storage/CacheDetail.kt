package yos.music.player.ui.pages.settings.storage

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.objects.AppStorage
import yos.music.player.data.objects.CachedSongs
import yos.music.player.ui.navigation.LocalPageGradient
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.library.libraryCoverRingColor
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.headline
import yos.music.player.ui.theme.headlineDark
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.AppleSearchField
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.OptionDialog
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.SearchCancelButton
import yos.music.player.ui.widgets.basic.SearchFieldRow
import yos.music.player.ui.widgets.basic.ShadowImageWithCache
import yos.music.player.ui.widgets.basic.SkeletonShimmer
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.rememberSkeletonShimmer
import yos.music.player.ui.widgets.basic.skeleton
import yos.music.player.ui.widgets.dropdown.LiquidGlassDropdownMenuItem
import yos.music.player.ui.widgets.dropdown.TitleBarGlassMenu
import yos.music.player.ui.widgets.mochi.MochiButton
import yos.music.player.ui.widgets.mochi.MochiButtonDefaults
import yos.music.player.ui.widgets.mochi.MochiButtonStyle
import yos.music.player.ui.widgets.mochi.mochiPressDeform

/** 选中后进度条的「可释放空间」高亮绿，与 [DataStorage] 的缓存段色彩呼应。 */
private val ReclaimHighlightColor = Color(0xFF00D492)

/**
 * 缓存分类的「按歌曲挑选清理」三级页（category = "lyric" / "audio"）。
 *
 * 设计对齐 Sonify Apple-Style 体系（[DonateSupport]、`MvResultCard`、[AppleSearchField]）：
 * - 顶部总览英雄卡：总占用体积、音频容量条（含选中释放预览）、Bento 指标与全选/清理主操作区；
 * - 顶栏双圆形玻璃按钮：未选时刷新 / 选中时一键清理（滑到列表底部也能随时操作，不被迷你播放条遮挡）+ `⋯` 排序与更多菜单；
 * - 内联搜索过滤 + 20dp/5dp 连续圆角分组歌曲卡片（带按压形变、自适应浅/深色勾选环、1:1 封面与等宽体积胶囊）。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CacheDetail(navController: NavController, category: String) {
    val appCategory = when (category) {
        "lyric" -> AppStorage.Category.LYRIC
        else -> AppStorage.Category.AUDIO
    }
    val isAudio = appCategory == AppStorage.Category.AUDIO
    val titleRes = if (isAudio) {
        R.string.settings_storage_cache_audio
    } else {
        R.string.settings_storage_cache_lyric
    }

    SettingBackground {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val listState = rememberLazyListState()
        val isDark = isFlamingoInDarkMode()
        val shimmer = rememberSkeletonShimmer()
        val focusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current
        val searchFocusRequester = remember { FocusRequester() }

        val titleText = stringResource(id = titleRes)
        val cacheCleared = stringResource(id = R.string.settings_storage_cache_cleared)
        val unknown = stringResource(id = R.string.settings_storage_unknown_song)
        val unindexedLabel = stringResource(id = R.string.settings_storage_detail_unindexed)
        val selectAllLabel = stringResource(id = R.string.settings_storage_select_all)
        val selectNoneLabel = stringResource(id = R.string.settings_storage_select_none)

        var songs by remember { mutableStateOf<List<CachedSongs.CachedSong>>(emptyList()) }
        var initialLoading by remember { mutableStateOf(true) }
        var refreshing by remember { mutableStateOf(false) }
        var selectedHashes by remember { mutableStateOf<Set<String>>(emptySet()) }
        var searchQuery by remember { mutableStateOf("") }
        var searchFocused by remember { mutableStateOf(false) }
        var sortMode by remember { mutableStateOf(CacheSortMode.SIZE_DESC) }
        var menuExpanded by remember { mutableStateOf(false) }
        var confirmClearSelected by remember { mutableStateOf(false) }
        var confirmClearAll by remember { mutableStateOf(false) }
        var loadJob by remember { mutableStateOf<Job?>(null) }

        fun reload(manual: Boolean) {
            loadJob?.cancel()
            loadJob = scope.launch {
                if (manual) {
                    refreshing = true
                } else if (songs.isEmpty()) {
                    initialLoading = true
                }
                val list = withContext(Dispatchers.IO) { CachedSongs.build(context, appCategory) }
                val validHashes = list.mapTo(HashSet(list.size)) { it.hash }
                songs = list
                selectedHashes = selectedHashes.intersect(validHashes)
                initialLoading = false
                refreshing = false
            }
        }

        LaunchedEffect(appCategory) { reload(manual = false) }
        DisposableEffect(Unit) {
            onDispose { loadJob?.cancel() }
        }

        val visibleSongs by remember(songs, searchQuery, sortMode, unknown) {
            derivedStateOf {
                filterAndSortCachedSongs(
                    songs = songs,
                    query = searchQuery,
                    sortMode = sortMode,
                    unknownFallback = unknown,
                )
            }
        }
        val totalBytes by remember(songs) {
            derivedStateOf { songs.sumOf { it.sizeBytes } }
        }
        val selectionSummary by remember(songs, visibleSongs, selectedHashes) {
            derivedStateOf {
                computeSelectionSummary(
                    allSongs = songs,
                    visibleSongs = visibleSongs,
                    selectedHashes = selectedHashes,
                )
            }
        }
        val audioCapBytes = if (isAudio) AppStorage.audioCapBytes() else 0L

        fun toggleSelectAllVisible() {
            Vibrator.click(context)
            selectedHashes = if (selectionSummary.allVisibleSelected) {
                selectedHashes - visibleSongs.map { it.hash }.toSet()
            } else {
                selectedHashes + visibleSongs.map { it.hash }
            }
        }

        fun toggleSong(hash: String) {
            Vibrator.click(context)
            selectedHashes = if (hash in selectedHashes) {
                selectedHashes - hash
            } else {
                selectedHashes + hash
            }
        }

        val searchCancelFraction by animateFloatAsState(
            targetValue = if (searchFocused || searchQuery.isNotEmpty()) 1f else 0f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "cache_search_cancel_fraction",
        )

        val primary = MaterialTheme.colorScheme.primary
        val sortLabel = when (sortMode) {
            CacheSortMode.SIZE_DESC -> stringResource(id = R.string.settings_storage_detail_sort_size_desc)
            CacheSortMode.SIZE_ASC -> stringResource(id = R.string.settings_storage_detail_sort_size_asc)
            CacheSortMode.NAME_ASC -> stringResource(id = R.string.settings_storage_detail_sort_name)
        }

        Title(
            title = titleText,
            onBack = { navController.popBackStackSafely() },
            titleHorizontalPadding = 34.5.dp,
            listState = listState,
            onRefresh = { reload(manual = true) },
            refreshing = refreshing,
            rightBarIcon = {
                if (selectionSummary.selectedCount > 0) {
                    TitleBarIcon(
                        icon = Icons.Rounded.DeleteOutline,
                        contentColor = primary,
                        onBack = {
                            Vibrator.click(context)
                            confirmClearSelected = true
                        },
                    )
                } else {
                    TitleBarIcon(
                        icon = Icons.Rounded.Refresh,
                        onBack = { reload(manual = true) },
                    )
                }
                TitleBarGlassMenu(
                    expanded = menuExpanded,
                    onExpand = { menuExpanded = true },
                    onDismiss = { menuExpanded = false },
                    triggerIcon = Icons.Rounded.MoreHoriz,
                    modifier = Modifier.padding(end = 10.dp),
                ) {
                    LiquidGlassDropdownMenuItem(
                        text = stringResource(id = R.string.settings_storage_detail_sort_size_desc),
                        selected = sortMode == CacheSortMode.SIZE_DESC,
                        onClick = {
                            sortMode = CacheSortMode.SIZE_DESC
                            menuExpanded = false
                        },
                    )
                    LiquidGlassDropdownMenuItem(
                        text = stringResource(id = R.string.settings_storage_detail_sort_size_asc),
                        selected = sortMode == CacheSortMode.SIZE_ASC,
                        onClick = {
                            sortMode = CacheSortMode.SIZE_ASC
                            menuExpanded = false
                        },
                    )
                    LiquidGlassDropdownMenuItem(
                        text = stringResource(id = R.string.settings_storage_detail_sort_name),
                        selected = sortMode == CacheSortMode.NAME_ASC,
                        onClick = {
                            sortMode = CacheSortMode.NAME_ASC
                            menuExpanded = false
                        },
                    )
                    CacheMenuDivider()
                    LiquidGlassDropdownMenuItem(
                        text = if (selectionSummary.allVisibleSelected) selectNoneLabel else selectAllLabel,
                        enabled = visibleSongs.isNotEmpty(),
                        onClick = {
                            menuExpanded = false
                            toggleSelectAllVisible()
                        },
                    )
                    LiquidGlassDropdownMenuItem(
                        text = stringResource(id = R.string.settings_storage_detail_refresh),
                        onClick = {
                            menuExpanded = false
                            reload(manual = true)
                        },
                    )
                    if (songs.isNotEmpty()) {
                        CacheMenuDivider()
                        LiquidGlassDropdownMenuItem(
                            text = stringResource(id = R.string.settings_storage_detail_clear_all),
                            onClick = {
                                menuExpanded = false
                                confirmClearAll = true
                            },
                        )
                    }
                }
            },
            content = {
                if (initialLoading) {
                    item(key = "skeleton") {
                        CacheDetailSkeleton(shimmer = shimmer, isAudio = isAudio)
                    }
                } else {
                    item(key = "hero") {
                        CacheOverviewHeroCard(
                            isAudio = isAudio,
                            totalBytes = totalBytes,
                            songCount = songs.size,
                            audioCapBytes = audioCapBytes,
                            selection = selectionSummary,
                            canSelectAny = visibleSongs.isNotEmpty(),
                            isDark = isDark,
                            onToggleSelectAll = { toggleSelectAllVisible() },
                            onClearSelected = {
                                Vibrator.click(context)
                                confirmClearSelected = true
                            },
                        )
                    }

                    if (songs.isEmpty()) {
                        item(key = "empty_cache") {
                            Spacer(modifier = Modifier.height(18.dp))
                            CacheStateCard(
                                icon = if (isAudio) Icons.Rounded.GraphicEq else Icons.Rounded.Lyrics,
                                title = stringResource(id = R.string.settings_storage_empty),
                                desc = stringResource(
                                    id = if (isAudio) {
                                        R.string.settings_storage_detail_empty_audio_desc
                                    } else {
                                        R.string.settings_storage_detail_empty_lyric_desc
                                    }
                                ),
                                actionText = null,
                                onAction = null,
                            )
                        }
                    } else {
                        item(key = "search_bar") {
                            Spacer(modifier = Modifier.height(14.dp))
                            SearchFieldRow(
                                fraction = { searchCancelFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                field = {
                                    AppleSearchField(
                                        text = searchQuery,
                                        placeholder = stringResource(
                                            id = R.string.settings_storage_detail_search_placeholder
                                        ),
                                        onValueChange = { searchQuery = it },
                                        onSearch = {
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                        },
                                        fraction = { searchCancelFraction },
                                        focusRequester = searchFocusRequester,
                                        onFocusChanged = { searchFocused = it },
                                    )
                                },
                                cancel = {
                                    SearchCancelButton(
                                        fraction = { searchCancelFraction },
                                        hasText = searchQuery.isNotEmpty(),
                                        onClick = {
                                            if (searchQuery.isNotEmpty()) {
                                                searchQuery = ""
                                            } else {
                                                keyboardController?.hide()
                                                focusManager.clearFocus()
                                            }
                                        },
                                    )
                                },
                            )
                        }

                        item(key = "list_header") {
                            Spacer(modifier = Modifier.height(18.dp))
                            val headerTitle = stringResource(
                                id = if (searchQuery.isBlank()) {
                                    R.string.settings_storage_detail_list_header
                                } else {
                                    R.string.settings_storage_detail_search_header
                                }
                            )
                            val countText = stringResource(
                                id = R.string.settings_storage_detail_song_count,
                                visibleSongs.size
                            )
                            CacheListHeaderWithTrailing(
                                title = headerTitle,
                                trailing = "$sortLabel · $countText",
                            )
                        }

                        if (visibleSongs.isEmpty()) {
                            item(key = "no_match") {
                                CacheStateCard(
                                    icon = Icons.Rounded.SearchOff,
                                    title = stringResource(id = R.string.settings_storage_detail_no_match_title),
                                    desc = stringResource(id = R.string.settings_storage_detail_no_match_desc),
                                    actionText = stringResource(id = R.string.settings_storage_detail_clear_search),
                                    onAction = {
                                        searchQuery = ""
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                    },
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = visibleSongs,
                                key = { _, song -> song.hash },
                                contentType = { _, _ -> "cache_song_card" },
                            ) { index, song ->
                                val rawTitle = song.title
                                val isUnknownTitle = rawTitle.isNullOrBlank()
                                val displayTitle = if (isUnknownTitle) {
                                    "$unknown · ${song.hash.take(8)}"
                                } else {
                                    rawTitle
                                }
                                val displaySubtitle = when {
                                    !song.artist.isNullOrBlank() -> song.artist
                                    isUnknownTitle -> unindexedLabel
                                    else -> ""
                                }
                                CacheSongCard(
                                    title = displayTitle,
                                    subtitle = displaySubtitle,
                                    thumb = song.thumb,
                                    sizeText = AppStorage.format(context, song.sizeBytes),
                                    isAudio = isAudio,
                                    selected = song.hash in selectedHashes,
                                    isFirst = index == 0,
                                    isLast = index == visibleSongs.lastIndex,
                                    isDark = isDark,
                                    suppressPressDeform = { listState.isScrollInProgress },
                                    onClick = { toggleSong(song.hash) },
                                )
                                if (index < visibleSongs.lastIndex) {
                                    Spacer(modifier = Modifier.height(3.5.dp))
                                }
                            }
                        }
                    }
                }
            },
        )

        // 确认弹窗放在 LazyList 外部，保证滚动到任意位置都能正常组合并弹出。
        if (confirmClearSelected) {
            val count = selectionSummary.selectedCount
            val freedText = AppStorage.format(context, selectionSummary.selectedBytes)
            OptionDialog(
                icon = {},
                title = stringResource(id = R.string.settings_storage_clear_selected),
                subTitle = stringResource(
                    id = R.string.settings_storage_detail_clear_selected_confirm_size,
                    count,
                    freedText,
                ),
                content = null,
                positiveContent = stringResource(id = R.string.common_ok),
                negativeContent = stringResource(id = R.string.common_cancel),
                destructive = true,
                onPositive = {
                    confirmClearSelected = false
                    val hashesToDelete = selectedHashes.toList()
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            CachedSongs.delete(context, appCategory, hashesToDelete)
                        }
                        selectedHashes = emptySet()
                        reload(manual = false)
                        Toast.makeText(context, cacheCleared, Toast.LENGTH_SHORT).show()
                    }
                },
                onNegative = { confirmClearSelected = false },
                onDismissRequest = { confirmClearSelected = false },
            )
        }

        if (confirmClearAll) {
            OptionDialog(
                icon = {},
                title = stringResource(id = R.string.settings_storage_detail_clear_all),
                subTitle = stringResource(
                    id = R.string.settings_storage_clear_category_confirm,
                    titleText,
                ),
                content = null,
                positiveContent = stringResource(id = R.string.common_ok),
                negativeContent = stringResource(id = R.string.common_cancel),
                destructive = true,
                onPositive = {
                    confirmClearAll = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            AppStorage.clearCategory(context, appCategory)
                        }
                        selectedHashes = emptySet()
                        searchQuery = ""
                        reload(manual = false)
                        Toast.makeText(context, cacheCleared, Toast.LENGTH_SHORT).show()
                    }
                },
                onNegative = { confirmClearAll = false },
                onDismissRequest = { confirmClearAll = false },
            )
        }
    }
}

@Composable
private fun CacheMenuDivider() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 14.dp)
            .padding(vertical = 5.dp)
            .height(0.65.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun CacheListHeaderWithTrailing(title: String, trailing: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 34.5.dp, end = 34.5.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.outline,
        )
        if (trailing.isNotEmpty()) {
            Text(
                text = trailing,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.82f),
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

@Composable
private fun CacheOverviewHeroCard(
    isAudio: Boolean,
    totalBytes: Long,
    songCount: Int,
    audioCapBytes: Long,
    selection: CacheSelectionSummary,
    canSelectAny: Boolean,
    isDark: Boolean,
    onToggleSelectAll: () -> Unit,
    onClearSelected: () -> Unit,
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)
    val pageGradient = LocalPageGradient.current?.current()
    val cardBg = pageGradient?.cardSurface ?: MaterialTheme.colorScheme.onSecondary
    val ink1 = MaterialTheme.colorScheme.onSurface
    val ink2 = pageGradient?.cardSecondaryText ?: MaterialTheme.colorScheme.onSurfaceVariant
    val ink3 = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    val hairline = if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFF3C3C43).copy(alpha = 0.12f)
    val bentoBg = if (isDark) Color.White.copy(alpha = 0.065f) else Color(0xFF787880).copy(alpha = 0.075f)
    val glowSecondary = if (isAudio) Color(0xFF6491FF) else ReclaimHighlightColor
    val cardShape = remember { ContinuousRoundedRectangle(24.dp) }

    val totalText = AppStorage.format(context, totalBytes)
    val avgBytes = if (songCount > 0) totalBytes / songCount else 0L
    val avgSub = if (songCount > 0) {
        stringResource(id = R.string.settings_storage_detail_metric_avg, AppStorage.format(context, avgBytes))
    } else {
        "—"
    }
    val selectedBytesText = AppStorage.format(context, selection.selectedBytes)
    val selectedSub = if (selection.selectedCount > 0) {
        stringResource(id = R.string.settings_storage_selected_count, selection.selectedCount)
    } else {
        stringResource(id = R.string.settings_storage_detail_tap_to_select)
    }
    val badgeText = when {
        isAudio && audioCapBytes > 0L -> stringResource(
            id = R.string.settings_storage_detail_cap_badge,
            AppStorage.format(context, audioCapBytes),
        )
        isAudio -> stringResource(id = R.string.settings_storage_cap_unlimited)
        else -> stringResource(id = R.string.settings_storage_detail_song_count, songCount)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(cardShape)
            .background(cardBg)
            .border(0.5.dp, hairline, cardShape)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (isDark) 0.20f else 0.12f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.16f, size.height * 0.06f),
                        radius = size.width * 0.68f,
                    ),
                    radius = size.width * 0.68f,
                    center = Offset(size.width * 0.16f, size.height * 0.06f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowSecondary.copy(alpha = if (isDark) 0.13f else 0.10f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.86f, size.height * 0.08f),
                        radius = size.width * 0.60f,
                    ),
                    radius = size.width * 0.60f,
                    center = Offset(size.width * 0.86f, size.height * 0.08f),
                )
            }
            .padding(20.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (isAudio) Icons.Rounded.GraphicEq else Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(
                            id = if (isAudio) {
                                R.string.settings_storage_detail_audio_label
                            } else {
                                R.string.settings_storage_detail_lyric_label
                            }
                        ),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ink2,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bentoBg)
                        .border(0.5.dp, hairline, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.5.dp),
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ink2,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = totalText,
                fontSize = 38.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.1).sp,
                color = ink1,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )

            if (isAudio && audioCapBytes > 0L) {
                Spacer(modifier = Modifier.height(14.dp))
                CacheCapProgressBar(
                    totalBytes = totalBytes,
                    selectedBytes = selection.selectedBytes,
                    capBytes = audioCapBytes,
                    trackColor = bentoBg,
                    usedColor = primary,
                    reclaimColor = ReclaimHighlightColor,
                    separatorColor = cardBg,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(ContinuousRoundedRectangle(16.dp))
                    .background(bentoBg)
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CacheBentoMetricCell(
                    label = stringResource(id = R.string.settings_storage_detail_metric_songs),
                    value = stringResource(id = R.string.settings_storage_detail_song_count, songCount),
                    sub = avgSub,
                    valueColor = ink1,
                    ink2 = ink2,
                    ink3 = ink3,
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 4.dp)
                        .width(0.5.dp)
                        .background(hairline),
                )
                CacheBentoMetricCell(
                    label = stringResource(id = R.string.settings_storage_detail_metric_reclaim),
                    value = selectedBytesText,
                    sub = selectedSub,
                    valueColor = if (selection.selectedCount > 0) primary else ink1,
                    ink2 = ink2,
                    ink3 = ink3,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val secondaryColors = MochiButtonDefaults.colors(MochiButtonStyle.Tonal).copy(
                container = MaterialTheme.colorScheme.onBackground.copy(
                    alpha = if (isDark) 0.11f else 0.08f
                ),
                content = MaterialTheme.colorScheme.onBackground,
            )
            val primaryColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
                container = primary,
                content = onPrimary,
            )
            val clearLabel = if (selection.selectedCount > 0) {
                stringResource(
                    id = R.string.settings_storage_detail_clear_with_count,
                    selection.selectedCount,
                )
            } else {
                stringResource(id = R.string.settings_storage_clear_selected)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MochiButton(
                    onClick = onToggleSelectAll,
                    enabled = canSelectAny,
                    colors = secondaryColors,
                    minHeight = 46.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(
                            id = if (selection.allVisibleSelected) {
                                R.string.settings_storage_select_none
                            } else {
                                R.string.settings_storage_select_all
                            }
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MochiButton(
                    onClick = onClearSelected,
                    enabled = selection.selectedCount > 0,
                    colors = primaryColors,
                    minHeight = 46.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = clearLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

@Composable
private fun CacheCapProgressBar(
    totalBytes: Long,
    selectedBytes: Long,
    capBytes: Long,
    trackColor: Color,
    usedColor: Color,
    reclaimColor: Color,
    separatorColor: Color,
) {
    val safeCap = capBytes.coerceAtLeast(1L).toFloat()
    val rawUsed = (totalBytes / safeCap).coerceIn(0f, 1f)
    val effectiveUsed = if (totalBytes > 0L) rawUsed.coerceAtLeast(0.025f) else 0f
    val clampedSelected = selectedBytes.coerceIn(0L, totalBytes)
    val rawReclaim = if (totalBytes > 0L && clampedSelected > 0L) {
        (clampedSelected.toFloat() / totalBytes.toFloat()) * effectiveUsed
    } else {
        0f
    }
    val targetRemain = (effectiveUsed - rawReclaim).coerceAtLeast(0f)

    val animatedRemain by animateFloatAsState(
        targetValue = targetRemain,
        animationSpec = tween(durationMillis = 220),
        label = "cache_bar_remain",
    )
    val animatedReclaim by animateFloatAsState(
        targetValue = rawReclaim,
        animationSpec = tween(durationMillis = 220),
        label = "cache_bar_reclaim",
    )
    val remainingTrack = (1f - animatedRemain - animatedReclaim).coerceAtLeast(0f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(trackColor),
    ) {
        if (animatedRemain > 0.001f) {
            Box(
                modifier = Modifier
                    .weight(animatedRemain)
                    .fillMaxHeight()
                    .background(usedColor),
            )
        }
        if (animatedRemain > 0.001f && animatedReclaim > 0.001f) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(separatorColor),
            )
        }
        if (animatedReclaim > 0.001f) {
            Box(
                modifier = Modifier
                    .weight(animatedReclaim)
                    .fillMaxHeight()
                    .background(reclaimColor),
            )
        }
        if (remainingTrack > 0.001f) {
            Spacer(modifier = Modifier.weight(remainingTrack))
        }
    }
}

@Composable
private fun RowScope.CacheBentoMetricCell(
    label: String,
    value: String,
    sub: String,
    valueColor: Color,
    ink2: Color,
    ink3: Color,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 12.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontSize = 16.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = sub,
            fontSize = 11.sp,
            color = ink3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/** 分组歌曲缓存卡片：20dp/5dp 连续圆角、mochi 按压形变、自适应勾选圆点 + 1:1 封面 + 体积胶囊。 */
@Composable
private fun CacheSongCard(
    title: String,
    subtitle: String,
    thumb: Uri?,
    sizeText: String,
    isAudio: Boolean,
    selected: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    isDark: Boolean,
    suppressPressDeform: () -> Boolean,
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
    val coverShape = remember { ContinuousRoundedRectangle(11.dp) }
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)
    val pageGradient = LocalPageGradient.current?.current()
    val baseCardBg = pageGradient?.cardSurface ?: MaterialTheme.colorScheme.onSecondary
    val ink1 = MaterialTheme.colorScheme.onBackground
    val ink2 = pageGradient?.cardSecondaryText ?: MaterialTheme.colorScheme.onSurfaceVariant

    val rowBg by animateColorAsState(
        targetValue = if (selected) {
            lerp(baseCardBg, primary, if (isDark) 0.16f else 0.08f)
        } else {
            baseCardBg
        },
        animationSpec = tween(durationMillis = 160),
        label = "cache_row_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            primary.copy(alpha = if (isDark) 0.42f else 0.30f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 160),
        label = "cache_row_border",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "cache_check_scale",
    )
    val checkBorderColor = if (selected) {
        primary
    } else {
        ink1.copy(alpha = if (isDark) 0.28f else 0.20f)
    }
    val sizePillBg by animateColorAsState(
        targetValue = if (selected) {
            primary.copy(alpha = if (isDark) 0.22f else 0.12f)
        } else {
            ink1.copy(alpha = if (isDark) 0.08f else 0.055f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "cache_size_pill_bg",
    )
    val sizePillText by animateColorAsState(
        targetValue = if (selected) primary else ink2,
        animationSpec = tween(durationMillis = 160),
        label = "cache_size_pill_text",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .mochiPressDeform(scale = 0.985f, follow = 1.5.dp, suppress = suppressPressDeform)
            .clip(cardShape)
            .background(rowBg)
            .border(width = 1.dp, color = borderColor, shape = cardShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = checkScale
                    scaleY = checkScale
                }
                .clip(CircleShape)
                .background(if (selected) primary else Color.Transparent, CircleShape)
                .border(width = 1.5.dp, color = checkBorderColor, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_checkmark),
                    contentDescription = null,
                    tint = onPrimary,
                    modifier = Modifier.size(12.5.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(coverShape)
                .background(ink1.copy(alpha = if (isDark) 0.08f else 0.055f))
                .border(0.5.dp, libraryCoverRingColor(), coverShape),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) {
                ShadowImageWithCache(
                    dataLambda = { thumb },
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 11.dp,
                    shadowAlpha = 0f,
                    imageQuality = ImageQuality.LOW,
                )
            } else {
                Icon(
                    imageVector = if (isAudio) Icons.Rounded.MusicNote else Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = ink2,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 13.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = ink1.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    color = ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(sizePillBg)
                .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
            Text(
                text = sizeText,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                color = sizePillText,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

@Composable
private fun CacheStateCard(
    icon: ImageVector,
    title: String,
    desc: String,
    actionText: String?,
    onAction: (() -> Unit)?,
) {
    val ink1 = MaterialTheme.colorScheme.onBackground
    val ink2 = ink1.copy(alpha = 0.56f)
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)
    val buttonColors = MochiButtonDefaults.colors(MochiButtonStyle.Filled).copy(
        container = primary,
        content = onPrimary,
    )

    RoundColumn {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(ink1.copy(alpha = 0.065f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ink2,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ink1,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = desc,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = ink2,
                textAlign = TextAlign.Center,
            )
            if (actionText != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                MochiButton(
                    onClick = onAction,
                    colors = buttonColors,
                    minHeight = 42.dp,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = actionText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun CacheDetailSkeleton(
    shimmer: SkeletonShimmer,
    isAudio: Boolean,
) {
    val cardBg = MaterialTheme.colorScheme.onSecondary
    val heroShape = remember { ContinuousRoundedRectangle(24.dp) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(heroShape)
                .background(cardBg)
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(13.dp)
                        .skeleton(shimmer, cornerRadius = 6.dp),
                )
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(20.dp)
                        .skeleton(shimmer, cornerRadius = 10.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .width(142.dp)
                    .height(36.dp)
                    .skeleton(shimmer, cornerRadius = 10.dp),
            )
            if (isAudio) {
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .skeleton(shimmer, cornerRadius = 4.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .skeleton(shimmer, cornerRadius = 16.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .skeleton(shimmer, cornerRadius = 23.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .skeleton(shimmer, cornerRadius = 23.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(44.dp)
                .skeleton(shimmer, cornerRadius = 22.dp),
        )

        Spacer(modifier = Modifier.height(24.dp))
        repeat(6) { index ->
            val topR = if (index == 0) 20.dp else 5.dp
            val bottomR = if (index == 5) 20.dp else 5.dp
            val shape = ContinuousRoundedRectangle(
                topStart = CornerSize(topR),
                topEnd = CornerSize(topR),
                bottomEnd = CornerSize(bottomR),
                bottomStart = CornerSize(bottomR),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(shape)
                    .background(cardBg)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .skeleton(shimmer, cornerRadius = 11.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .skeleton(shimmer, cornerRadius = 11.dp),
                )
                Spacer(modifier = Modifier.width(13.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.58f else 0.46f)
                            .height(15.dp)
                            .skeleton(shimmer, cornerRadius = 5.dp),
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.36f else 0.48f)
                            .height(12.dp)
                            .skeleton(shimmer, cornerRadius = 5.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .width(52.dp)
                        .height(22.dp)
                        .skeleton(shimmer, cornerRadius = 11.dp),
                )
            }
            if (index < 5) {
                Spacer(modifier = Modifier.height(3.5.dp))
            }
        }
    }
}
