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
import yos.music.player.ui.navigation.cirro.CirroRouteTransitionStyle
import yos.music.player.ui.navigation.cirro.composable
import yos.music.player.ui.pages.discovery.Discovery
import yos.music.player.ui.pages.discovery.EverydayRecommendDetail
import yos.music.player.ui.pages.discovery.NewAlbumsDetail
import yos.music.player.ui.pages.discovery.NewSongsDetail
import yos.music.player.ui.pages.discovery.NicheTreasureDetail
import yos.music.player.ui.pages.discovery.PersonalFmDetail
import yos.music.player.ui.pages.discovery.RankDetail
import yos.music.player.ui.pages.discovery.RankListDetail
import yos.music.player.ui.pages.discovery.RecentPlayedDetail
import yos.music.player.ui.pages.discovery.RecommendPlaylistsDetail
import yos.music.player.ui.pages.discovery.VipRecommendDetail
import yos.music.player.ui.pages.gallery.MusicGalleryPage
import yos.music.player.ui.pages.library.albums.AlbumInfo
import yos.music.player.ui.pages.library.playlists.OnlinePlaylistDetail
import yos.music.player.ui.pages.recognition.SongRecognitionPage
import yos.music.player.ui.pages.search.IpZoneDetailPage
import yos.music.player.ui.pages.search.SearchPage

@Composable
fun HomeNavHost(
    navController: NavHostController,
    navigator: AppNavigator,
    modifier: Modifier = Modifier
) {
    CirroNavHost(
        navController = navController,
        startDestination = UI.HomePage,
        modifier = modifier
    ) {
        composable(UI.HomePage) { entry ->
            // 封面取色渐变只作用于本 Tab 根页；同 NavHost 下的二级页不包，
            // 继续用各自的提取色（艺人页 / 专辑页 / 歌单页）。
            // entryId + cirroScrimTransition 用于把本页底色注册进底栏遮罩混合，
            // 使底栏换色与页面过渡同帧同曲线。
            PageGradientRoot(
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            ) {
                Discovery(
                    navController = navController,
                    onOpenSettings = { navigator.openSettings(HouseId.Home) },
                    onOpenSearch = { NavGuard.run { navController.navigate(UI.Search) } },
                    onOpenOnlinePlaylist = { selection -> navController.navigate(selection.toRoute()) }
                )
            }
        }
        // 底栏隐藏「搜索」时由主页顶栏入口推入：保留完整 SearchPage 体验，并通过锚定右上角的
        // OriginDepth 景深弹簧转场实现与主页的连贯过渡。
        composable(
            route = UI.Search,
            transitionStyle = CirroRouteTransitionStyle.OriginDepth(),
        ) { entry ->
            val houseActive = LocalHouseActive.current
            val isAtSearchEntryState = remember(navController, entry.id) {
                mutableStateOf(navController.currentBackStackEntry?.id == entry.id)
            }
            LaunchedEffect(navController, entry.id) {
                navController.currentBackStackEntryFlow.collect { backStackEntry ->
                    isAtSearchEntryState.value = backStackEntry.id == entry.id
                }
            }
            val isSearchEntryVisibleState = remember(houseActive, isAtSearchEntryState) {
                derivedStateOf { houseActive.value && isAtSearchEntryState.value }
            }
            PageGradientRoot(
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            ) {
                SearchPage(
                    navController = navController,
                    onOpenSettings = { navigator.openSettings(HouseId.Home) },
                    onBack = { navController.popBackStackSafely() },
                    visibleState = isSearchEntryVisibleState
                )
            }
        }
        composable(UI.SongRecognition) {
            SongRecognitionPage(navController = navController)
        }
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
        composable(UI.MusicGallery) {
            MusicGalleryPage(navController = navController)
        }
        composable(UI.RecentPlayedDetail) { RecentPlayedDetail(navController) }
        composable(UI.EverydayRecommendDetail) { EverydayRecommendDetail(navController) }
        composable(UI.VipRecommendDetail) { VipRecommendDetail(navController) }
        composable(UI.NicheTreasureDetail) { NicheTreasureDetail(navController) }
        composable(UI.PersonalFmDetail) { PersonalFmDetail(navController) }
        artistGraph(navController)
        // 本地专辑页：播放页「前往该歌曲专辑」会往**当前所在房子**push，本地歌从
        // 主页/搜索/喜爱进来时会抛 "destination cannot be found"，故四张图都要注册
        composable(UI.AlbumInfo) { entry ->
            AlbumInfo(
                navController = navController,
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            )
        }
        composable(UI.RecommendPlaylistsDetail) {
            RecommendPlaylistsDetail(
                navController = navController,
                onOpenOnlinePlaylist = { selection -> navController.navigate(selection.toRoute()) }
            )
        }
        composable(UI.NewSongsDetail) { NewSongsDetail(navController) }
        composable(UI.NewAlbumsDetail) {
            NewAlbumsDetail(navController = navController)
        }
        composable(UI.RankListDetail) {
            RankListDetail(navController = navController)
        }
        composable(UI.RankDetail) { entry ->
            RankDetail(
                navController = navController,
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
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
