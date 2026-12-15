package yos.music.player.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import yos.music.player.R
import yos.music.player.data.libraries.FavPlayListLibrary
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.PlayListLibrary
import yos.music.player.data.libraries.BottomBarLayoutStore
import yos.music.player.data.libraries.BottomBarTabId
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.cirro.CirroNavHost
import yos.music.player.ui.navigation.cirro.composable
import yos.music.player.ui.pages.discovery.EverydayRecommendDetail
import yos.music.player.ui.pages.discovery.PersonalFmDetail
import yos.music.player.ui.pages.discovery.RecentPlayedDetail
import yos.music.player.ui.pages.gallery.MusicGalleryPage
import yos.music.player.ui.pages.library.Library
import yos.music.player.ui.pages.library.NormalMusic
import yos.music.player.ui.pages.library.albums.AlbumInfo
import yos.music.player.ui.pages.library.albums.CollectedAlbums
import yos.music.player.ui.pages.library.albums.LocalAlbums
import yos.music.player.ui.pages.library.artists.LocalArtists
import yos.music.player.ui.pages.library.artists.OnlineArtists
import yos.music.player.ui.pages.library.playlists.OnlinePlaylistDetail
import yos.music.player.ui.pages.library.playlists.OnlinePlaylists
import yos.music.player.ui.pages.library.playlists.PlayLists
import yos.music.player.ui.pages.listentogether.ListenTogetherPage

@Composable
fun LibraryNavHost(
    navController: NavHostController,
    navigator: AppNavigator,
    modifier: Modifier = Modifier
) {
    CirroNavHost(
        navController = navController,
        startDestination = UI.Library,
        modifier = modifier
    ) {
        composable(UI.Library) { entry ->
            // 封面取色渐变只作用于本 Tab 根页；二级页不包，继续用各自提取色。
            // entryId + cirroScrimTransition 让底栏换色与本页过渡同帧同曲线。
            PageGradientRoot(
                entryId = entry.id,
                scrimTransition = cirroScrimTransition()
            ) {
                Library(
                    navController = navController,
                    onOpenSettings = { navigator.openSettings(HouseId.Library) },
                    onOpenGallery = {
                        if (BottomBarLayoutStore.isTabVisible(BottomBarTabId.Gallery)) {
                            navigator.openGallery()
                        } else {
                            navController.navigate(UI.MusicGallery) { launchSingleTop = true }
                        }
                    },
                    onOpenOnlinePlaylist = { selection -> navController.navigate(selection.toRoute()) }
                )
            }
        }
        composable(UI.PlayLists) { PlayLists(navController) }
        composable(UI.NormalMusic) {
            NormalMusic(
                navController = navController,
                overrideTitle = stringResource(id = R.string.page_library_songs),
                overrideList = MusicLibrary.songs,
            )
        }
        composable(
            route = UI.LocalFolderSongsPattern,
            arguments = listOf(
                navArgument(UI.LocalFolderPathArg) {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument(UI.LocalFolderNameArg) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { entry ->
            val folderPath = entry.arguments?.getString(UI.LocalFolderPathArg).orEmpty()
            val folderName = entry.arguments?.getString(UI.LocalFolderNameArg).orEmpty()
            val folder = MusicLibrary.folders.firstOrNull {
                it.path == folderPath && (folderName.isEmpty() || it.name == folderName)
            } ?: MusicLibrary.folders.firstOrNull { it.path == folderPath }
                ?: MusicLibrary.folders.firstOrNull { folderName.isNotEmpty() && it.name == folderName }
            NormalMusic(
                navController = navController,
                overrideTitle = folder?.name ?: folderName.ifEmpty { folderPath.substringAfterLast('/') },
                overrideList = folder?.songs.orEmpty(),
            )
        }
        composable(
            route = UI.LocalArtistSongsPattern,
            arguments = listOf(
                navArgument(UI.LocalArtistSongsArg) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { entry ->
            val artistName = entry.arguments?.getString(UI.LocalArtistSongsArg).orEmpty()
            NormalMusic(
                navController = navController,
                overrideTitle = artistName,
                overrideList = MusicLibrary.Artist[artistName],
            )
        }
        composable(UI.LocalFavorites) {
            NormalMusic(
                navController = navController,
                overrideTitle = stringResource(id = R.string.page_library_playlists_fav_title),
                overrideList = FavPlayListLibrary.favPlayList,
                showFavoriteStar = false,
            )
        }
        composable(
            route = UI.LocalPlaylistDetailPattern,
            arguments = listOf(
                navArgument(UI.LocalPlaylistIdArg) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { entry ->
            val playlistId = entry.arguments?.getString(UI.LocalPlaylistIdArg).orEmpty()
            val target = PlayListLibrary.playList.firstOrNull { it.listID == playlistId }
            val byUri = MusicLibrary.songs.associateBy { it.uri }
            val resolvedSongs = target?.songDataList?.mapNotNull { byUri[it] }.orEmpty()
            NormalMusic(
                navController = navController,
                overrideTitle = target?.name.orEmpty(),
                overrideList = resolvedSongs,
                localPlaylistId = target?.listID,
            )
        }
        composable(UI.EverydayRecommendDetail) { EverydayRecommendDetail(navController) }
        composable(UI.LocalEverydayRecommendDetail) {
            yos.music.player.ui.pages.library.LocalEverydayRecommendDetail(navController)
        }
        composable(UI.PersonalFmDetail) { PersonalFmDetail(navController) }
        composable(UI.RecentPlayedDetail) { RecentPlayedDetail(navController) }
        composable(UI.MusicGallery) { MusicGalleryPage(navController) }
        composable(
            route = UI.ListenTogetherPattern,
            arguments = listOf(
                navArgument(UI.ListenTogetherActionArg) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { entry ->
            val action = entry.arguments?.getString(UI.ListenTogetherActionArg).orEmpty()
            ListenTogetherPage(navController = navController, initialAction = action)
        }
        composable(UI.OnlinePlaylists) {
            OnlinePlaylists(
                navController = navController,
                onOpenOnlinePlaylist = { selection -> navController.navigate(selection.toRoute()) }
            )
        }
        composable(UI.LocalAlbums) {
            LocalAlbums(navController = navController)
        }
        composable(UI.LocalArtists) { LocalArtists(navController) }
        composable(UI.OnlineArtists) { OnlineArtists(navController) }
        composable(UI.CollectedAlbums) {
            CollectedAlbums(navController = navController)
        }
        // 艺人域路由：与各 house 共享同一张图（漏注册即 "destination cannot be found"）
        artistGraph(navController)
        composable(UI.AlbumInfo) { entry ->
            AlbumInfo(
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
