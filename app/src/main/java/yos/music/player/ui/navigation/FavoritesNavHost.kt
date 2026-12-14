package yos.music.player.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.cirro.CirroNavHost
import yos.music.player.ui.navigation.cirro.composable
import yos.music.player.ui.pages.library.albums.AlbumInfo
import yos.music.player.ui.pages.library.playlists.FavoriteSongsPage
import yos.music.player.ui.pages.library.playlists.OnlinePlaylistDetail

@Composable
fun FavoritesNavHost(
    navController: NavHostController,
    navigator: AppNavigator,
    modifier: Modifier = Modifier
) {
    CirroNavHost(
        navController = navController,
        startDestination = UI.Favorites,
        modifier = modifier
    ) {
        composable(UI.Favorites) { entry ->
            // 封面取色渐变只作用于本 Tab 根页；同 NavHost 下的二级页不包，
            // 继续用各自的提取色。entryId + cirroScrimTransition 让底栏换色与页面过渡同帧同曲线。
            PageGradientRoot(
                entryId = entry.id,
                scrimTransition = cirroScrimTransition(),
                applyTrackGradient = true
            ) {
                FavoriteSongsPage(
                    navController = navController,
                    entryId = entry.id,
                    scrimTransition = cirroScrimTransition()
                )
            }
        }
        // 保留歌单详情路由：与其它 house 一致，页内后续跳转有落点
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
        // 艺人域路由（歌手详情 + 子页 + 在线专辑详情）：播放页歌手名等入口在
        // 当前房子内 push，缺注册即抛 "destination cannot be found"。
        artistGraph(navController)
        // 本地专辑页：播放页「前往该歌曲专辑」会往当前所在房子 push
        // （本地歌从「喜爱」Tab 进来时若缺注册即抛 "destination cannot be found"）。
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
