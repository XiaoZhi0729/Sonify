package yos.music.player.ui.pages.library

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.FavPlayListLibrary
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.objects.LocalDailyRecommendObject
import yos.music.player.ui.lazyItemKeys
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.library.albums.NormalButton
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon

/**
 * 本地每日推荐详情页（资料库›本地音乐顶部「每日推荐」卡片进入）。
 *
 * 与在线版 [yos.music.player.ui.pages.discovery.EverydayRecommendDetail] 保持同构体验，
 * 额外提供右上角刷新与下拉刷新「换一批」入口，实时基于本地曲库重新编排今日歌单。
 */
@Composable
fun LocalEverydayRecommendDetail(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val refreshing = remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        LocalDailyRecommendObject.ensureToday()
    }

    val day = LocalDailyRecommendObject.dayStamp.intValue
    val salt = LocalDailyRecommendObject.refreshSalt.intValue
    val rev = LocalDailyRecommendObject.revision.value
    val allLocalSongs = MusicLibrary.songs
    val favorites = FavPlayListLibrary.favPlayList
    val recentlyPlayed = MusicLibrary.recentlyPlayed

    val songItems = remember(allLocalSongs, favorites, recentlyPlayed, day, salt, rev) {
        LocalDailyRecommendObject.generate(
            allLocalSongs = allLocalSongs,
            favorites = favorites,
            recentlyPlayed = recentlyPlayed,
            day = day,
            salt = salt
        )
    }
    val songKeys = remember(songItems) { lazyItemKeys(songItems, ::localSongIdentity) }

    fun refreshBatch() {
        if (refreshing.value || allLocalSongs.isEmpty()) return
        refreshing.value = true
        scope.launch {
            LocalDailyRecommendObject.shuffleNewBatch()
            delay(260)
            refreshing.value = false
            Toast.makeText(context, R.string.library_local_daily_refreshed, Toast.LENGTH_SHORT).show()
        }
    }

    fun playAt(index: Int) {
        if (index !in songItems.indices) return
        val queue = songItems
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(queue[index], queue, queueTitle = "每日推荐")
        }
    }

    Title(
        title = stringResource(id = R.string.library_local_daily_title),
        subTitle = stringResource(id = R.string.library_local_daily_subtitle, songItems.size),
        refreshing = refreshing.value,
        onRefresh = ::refreshBatch,
        rightBarIcon = {
            if (allLocalSongs.isNotEmpty()) {
                TitleBarIcon(
                    icon = Icons.Rounded.Refresh,
                    onBack = ::refreshBatch
                )
            }
        },
        onBack = { navController.popBackStackSafely() }
    ) {
        if (songItems.isEmpty()) {
            item("Empty") {
                Text(
                    text = stringResource(id = R.string.library_local_daily_empty),
                    fontSize = 18.sp,
                    modifier = Modifier
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .alpha(0.6f)
                )
            }
            return@Title
        }

        item("Actions") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 15.dp)
                    .padding(horizontal = 22.dp)
            ) {
                NormalButton(
                    icon = painterResource(id = R.drawable.button_icon_play),
                    label = stringResource(id = R.string.normal_button_play),
                    modifier = Modifier.weight(1f)
                ) {
                    MediaController.mediaControl?.shuffleModeEnabled = false
                    playAt(0)
                }
                Spacer(modifier = Modifier.width(15.dp))
                NormalButton(
                    icon = painterResource(id = R.drawable.button_icon_shuffle),
                    label = stringResource(id = R.string.normal_button_shuffle),
                    modifier = Modifier.weight(1f)
                ) {
                    if (songItems.isNotEmpty()) {
                        MediaController.mediaControl?.shuffleModeEnabled = true
                        playAt(songItems.indices.random())
                    }
                }
            }
        }

        item("DividerTop") {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 16.dp)
                    .alpha(0.15f)
                    .height(0.5.dp)
                    .background(Color.Black withNight Color.White)
            )
        }

        itemsIndexed(
            songItems,
            key = { index, _ -> songKeys.getOrElse(index) { "oob_$index" } },
            contentType = { _, _ -> "local_daily_song" }
        ) { index, song ->
            key(songKeys.getOrElse(index) { "oob_$index" }) {
                MusicList(song) {
                    playAt(index)
                }
            }

            key("divider_$index") {
                if (index < songItems.size - 1) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 88.dp, end = 16.dp)
                            .alpha(0.15f)
                            .height(0.5.dp)
                            .background(Color.Black withNight Color.White)
                    )
                }
            }
        }
    }
}
