package yos.music.player.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.cirro.CirroNavHost
import yos.music.player.ui.navigation.cirro.composable
import yos.music.player.ui.pages.library.albums.AlbumInfo
import yos.music.player.ui.pages.gallery.MusicGalleryPage
import yos.music.player.ui.pages.library.playlists.OnlinePlaylistDetail

@Composable
fun GalleryNavHost(
    navController: NavHostController,
    navigator: AppNavigator,
    modifier: Modifier = Modifier
) {
    CirroNavHost(
        navController = navController,
        startDestination = UI.MusicGallery,
        modifier = modifier
    ) {
        composable(UI.MusicGallery) {
            MusicGalleryPage(navController, isTabRoot = true)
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
        artistGraph(navController)
        composable(UI.AlbumInfo) { entry ->
            AlbumInfo(
                navController = navController,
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
