package yos.music.player.ui.navigation

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import yos.music.player.ui.UI
import yos.music.player.ui.pages.library.albums.AlbumInfo
import yos.music.player.ui.pages.library.playlists.FavoriteSongsPage
import yos.music.player.ui.pages.library.playlists.OnlinePlaylistDetail

@OptIn(ExperimentalAnimationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun FavoritesNavHost(
    navController: NavHostController,
    navigator: AppNavigator,
    modifier: Modifier = Modifier
) {
    SharedTransitionLayout(modifier = modifier) {
        NavHost(
            navController = navController,
            startDestination = UI.Favorites,
            modifier = Modifier,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
            popEnterTransition = { fadeIn() },
            popExitTransition = { fadeOut() }
        ) {
            composable(UI.Favorites) { entry ->
                // 封面取色渐变只作用于本 Tab 根页；同 NavHost 下的二级页不包，
                // 继续用各自的提取色。entryId + scrimTransition 让底栏换色与页面淡入淡出同帧同曲线。
                PageGradientRoot(
                    entryId = entry.id,
                    scrimTransition = scrimTransition()
                ) {
                    FavoriteSongsPage(
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@composable,
                        entryId = entry.id,
                        scrimTransition = scrimTransition()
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
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    entryId = entry.id,
                    scrimTransition = scrimTransition()
                )
            }
            // 艺人域路由（歌手详情 + 子页 + 在线专辑详情）：播放页歌手名等入口在
            // 当前房子内 push，缺注册即抛 "destination cannot be found"。
            artistGraph(navController, this@SharedTransitionLayout)
            // 本地专辑页：播放页「前往该歌曲专辑」会往当前所在房子 push
            // （本地歌从「喜爱」Tab 进来时若缺注册即抛 "destination cannot be found"）。
            composable(UI.AlbumInfo) {
                AlbumInfo(
                    navController = navController,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedContentScope = this@composable
                )
            }
            settingsGraph(
                navController = navController,
                onOpenLibrarySongs = navigator::openLibrarySongs
            )
        }
    }
}
