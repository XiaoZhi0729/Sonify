package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioSidebarRow
import io.github.neoruaa.glasmio.ui.GlasmioSidebarSearchField
import io.github.neoruaa.glasmio.ui.GlasmioSidebarSectionHeader
import io.github.neoruaa.glasmio.ui.GlasmioSidebarToggleIcon
import io.github.neoruaa.glasmio.ui.GlasmioSidebarToolbar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import yos.music.player.R
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.HouseId

private data class SidebarLibraryShortcut(
    val route: String,
    val title: String,
    val symbol: SfSymbol,
)

/**
 * 平板端 1:1 Glasmio Demo 左侧侧边栏内容（`GlasmioSidebarToolbar` / `GlasmioSidebarSearchField` /
 * `GlasmioSidebarRow` / `GlasmioSidebarSectionHeader`）：
 * - 顶部栏：Sonify 标题 + 原生 `GlasmioSidebarToggleIcon` 折叠按钮；
 * - 搜索框：实时过滤侧栏入口，回车直达站内搜索页；
 * - 主导航：当前可见的主 Tab（首页/收藏/资料库/搜索），复用 Sonify 矢量图标；
 * - 资料库快捷区：歌曲、专辑、艺人、歌单、我喜欢的音乐；
 * - 底部设置快捷入口。
 */
@Composable
fun SonifyTabletSidebarContent(
    state: SonifyAdaptiveSidebarState,
    tabs: List<GlasmioTabItem<HouseId>>,
    selectedHouse: HouseId,
    activeRoute: String?,
    onSelectHouse: (HouseId) -> Unit,
    onReselectHouse: (HouseId) -> Unit,
    onOpenLibraryRoute: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var libraryExpanded by rememberSaveable { mutableStateOf(true) }

    val appTitle = stringResource(R.string.app_name)
    val searchPlaceholder = stringResource(R.string.onboarding_glass_tab_search)
    val libraryTitle = stringResource(R.string.page_library_title)
    val settingsTitle = stringResource(R.string.page_settings_title)
    val songsLabel = stringResource(R.string.page_library_songs)
    val albumsLabel = stringResource(R.string.page_library_albums)
    val artistsLabel = stringResource(R.string.page_library_artists)
    val playlistsLabel = stringResource(R.string.page_library_playlists)
    val favSongsLabel = stringResource(R.string.page_library_playlists_fav_title)

    val libraryShortcuts = remember(
        songsLabel,
        albumsLabel,
        artistsLabel,
        playlistsLabel,
        favSongsLabel,
    ) {
        listOf(
            SidebarLibraryShortcut(UI.NormalMusic, songsLabel, SfSymbol.MusicNote),
            SidebarLibraryShortcut(UI.LocalAlbums, albumsLabel, SfSymbol.SquareStack),
            SidebarLibraryShortcut(UI.LocalArtists, artistsLabel, SfSymbol.PersonFilled),
            SidebarLibraryShortcut(UI.PlayLists, playlistsLabel, SfSymbol.Layers),
            SidebarLibraryShortcut(UI.LocalFavorites, favSongsLabel, SfSymbol.Heart),
        )
    }

    val filteredTabs = remember(tabs, query) {
        if (query.isBlank()) tabs else tabs.filter { it.label.contains(query, ignoreCase = true) }
    }
    val filteredShortcuts = remember(libraryShortcuts, query) {
        if (query.isBlank()) {
            libraryShortcuts
        } else {
            libraryShortcuts.filter { it.title.contains(query, ignoreCase = true) }
        }
    }
    val showSettings = query.isBlank() || settingsTitle.contains(query, ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.captionBar.only(WindowInsetsSides.Top))
            .padding(horizontal = 10.dp),
    ) {
        GlasmioSidebarToolbar(
            leading = {
                Text(
                    text = appTitle,
                    style = IosTypography.headline,
                    modifier = Modifier.padding(start = 12.dp),
                )
            },
            trailing = {
                // 折叠圆钮位于静态纯色/柔雾侧栏顶角，采样侧栏底色即可 100% 保持视觉一致，
                // 避免右栏每次滚动触发 6 层 230×230 玻璃 Mip 重建。
                val staticButtonBackdrop = rememberCanvasBackdrop(LocalGlassColors.current.elevatedBackground)
                GlasmioIconButton(
                    onClick = { state.sidebarExpanded = false },
                    backdrop = staticButtonBackdrop,
                    modifier = Modifier.semantics { contentDescription = "Hide Sidebar" },
                ) {
                    GlasmioSidebarToggleIcon()
                }
            },
        )
        // 将静止态侧栏搜索框与导航列表缓存在单张 Offscreen GPU 纹理内：
        // 彻底消除右栏滚动期每帧 20 次 CPU 字形/图标/Capsule 路径 Texture upload（~1.3ms/帧）。
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    compositingStrategy = if (!state.isMorphing) {
                        CompositingStrategy.Offscreen
                    } else {
                        CompositingStrategy.Auto
                    }
                },
        ) {
            GlasmioSidebarSearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = onOpenSearch,
                placeholder = searchPlaceholder,
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(filteredTabs, key = { "house_${it.key.name}" }) { tab ->
                    val isRootOfHouse = selectedHouse == tab.key &&
                        (activeRoute == null || activeRoute == tab.key.rootRoute)
                    GlasmioSidebarRow(
                        title = tab.label,
                        symbol = tab.symbol,
                        selected = isRootOfHouse,
                        onClick = {
                            if (selectedHouse == tab.key) {
                                onReselectHouse(tab.key)
                            } else {
                                onSelectHouse(tab.key)
                            }
                        },
                    )
                }
                if (filteredShortcuts.isNotEmpty()) {
                    item(key = "header_library") {
                        GlasmioSidebarSectionHeader(
                            title = libraryTitle,
                            expanded = libraryExpanded,
                            onExpandedChange = { libraryExpanded = it },
                        )
                    }
                    if (libraryExpanded) {
                        items(filteredShortcuts, key = { "lib_${it.route}" }) { item ->
                            GlasmioSidebarRow(
                                title = item.title,
                                symbol = item.symbol,
                                selected = selectedHouse == HouseId.Library && activeRoute == item.route,
                                onClick = { onOpenLibraryRoute(item.route) },
                            )
                        }
                    }
                }
                if (showSettings) {
                    item(key = "header_other") {
                        GlasmioSidebarSectionHeader(title = settingsTitle)
                    }
                    item(key = "row_settings") {
                        GlasmioSidebarRow(
                            title = settingsTitle,
                            symbol = SfSymbol.Gearshape,
                            selected = activeRoute == UI.Settings.Main,
                            onClick = onOpenSettings,
                        )
                    }
                }
            }
        }
    }
}
