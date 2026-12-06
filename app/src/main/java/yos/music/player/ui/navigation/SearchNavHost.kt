package yos.music.player.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.cirro.CirroNavHost
import yos.music.player.ui.navigation.cirro.composable
import yos.music.player.ui.pages.discovery.EverydayRecommendDetail
import yos.music.player.ui.pages.discovery.NewAlbumsDetail
import yos.music.player.ui.pages.discovery.NewSongsDetail
import yos.music.player.ui.pages.discovery.PersonalFmDetail
import yos.music.player.ui.pages.discovery.RankDetail
import yos.music.player.ui.pages.discovery.RankListDetail
import yos.music.player.ui.pages.discovery.RecommendPlaylistsDetail
import yos.music.player.ui.pages.gallery.MusicGalleryPage
import yos.music.player.ui.pages.library.albums.AlbumInfo
import yos.music.player.ui.pages.library.playlists.OnlinePlaylistDetail
import yos.music.player.ui.pages.recognition.SongRecognitionPage
import yos.music.player.ui.pages.search.IpZoneDetailPage
import yos.music.player.ui.pages.search.SearchPage

@Composable
fun SearchNavHost(
    navController: NavHostController,
    navigator: AppNavigator,
    modifier: Modifier = Modifier
) {
    CirroNavHost(
        navController = navController,
        startDestination = UI.Search,
        modifier = modifier
    ) {
        composable(UI.Search) { entry ->
            val houseActive = LocalHouseActive.current
            val isAtSearchRootState = remember(navController) {
                mutableStateOf((navController.currentBackStackEntry?.destination?.route ?: UI.Search) == UI.Search)
            }
            LaunchedEffect(navController) {
                navController.currentBackStackEntryFlow.collect { backStackEntry ->
                    isAtSearchRootState.value = (backStackEntry.destination.route ?: UI.Search) == UI.Search
                }
            }
            val isSearchRootVisibleState = remember(houseActive, isAtSearchRootState) {
                derivedStateOf { houseActive.value && isAtSearchRootState.value }
            }
            // 封面取色渐变只作用于本 Tab 根页；二级页不包，继续用各自提取色。
            // cirroScrimTransition 让底栏渐隐遮罩同时跟随 Tab 切换与 Cirro 卡片展开/缩回同帧换色。
            PageGradientRoot(
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            ) {
                SearchPage(
                    navController = navController,
                    onOpenSettings = { navigator.openSettings(HouseId.Search) },
                    visibleState = isSearchRootVisibleState
                )
            }
        }
        // 艺人域路由：与各 house 共享同一张图（漏注册即 "destination cannot be found"）
        artistGraph(navController)
        // 本地专辑页：播放页「前往该歌曲专辑」会往当前所在房子 push，
        // 本地歌从本 Tab 进来时必须能找到该目的地
        composable(UI.AlbumInfo) { entry ->
            AlbumInfo(
                navController = navController,
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            )
        }
        // 听歌识曲：只从搜索页进入，故只在本 house 注册
        composable(UI.SongRecognition) {
            SongRecognitionPage(navController = navController)
        }
        // 编辑精选专区详情：通过 CirroNavHost + NavigationCaller 实现卡片连续缩放展开与返回
        composable(
            route = UI.IpZoneDetailPattern,
            arguments = ipZoneDetailArguments()
        ) { entry ->
            val args = entry.arguments
            IpZoneDetailPage(
                navController = navController,
                zoneId = args?.getLong(UI.IpZoneIdArg) ?: 0L,
                ipId = args?.getLong(UI.IpZoneIpIdArg) ?: 0L,
                zoneName = args?.getString(UI.IpZoneNameArg).orEmpty(),
                coverUrl = args?.getString(UI.IpZoneCoverArg).orEmpty()
            )
        }
        // ---------- 搜索页「浏览分类」砖块的目标 ----------
        composable(UI.NewSongsDetail) { NewSongsDetail(navController) }
        composable(UI.EverydayRecommendDetail) { EverydayRecommendDetail(navController) }
        composable(UI.PersonalFmDetail) { PersonalFmDetail(navController) }
        composable(UI.MusicGallery) { MusicGalleryPage(navController) }
        composable(UI.RankDetail) { entry ->
            RankDetail(
                navController = navController,
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            )
        }
        composable(UI.RankListDetail) {
            RankListDetail(navController = navController)
        }
        composable(UI.NewAlbumsDetail) {
            NewAlbumsDetail(navController = navController)
        }
        composable(UI.RecommendPlaylistsDetail) {
            RecommendPlaylistsDetail(
                navController = navController,
                onOpenOnlinePlaylist = { selection -> navController.navigate(selection.toRoute()) }
            )
        }
        composable(
            route = UI.OnlinePlaylistDetailPattern,
            arguments = playlistArguments()
        ) { entry ->
            OnlinePlaylistDetail(
                navController = navController,
                selection = entry.playlistSelection(),
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            )
        }
        settingsGraph(
            navController = navController,
            onOpenLibrarySongs = navigator::openLibrarySongs
        )
    }
}
