package yos.music.player.ui.pages.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.objects.DiscoveryObject
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.lazyItemKeys
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.pages.library.albums.NormalButton
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.DetailSongsSkeleton
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.rememberContentFadeAlpha
import yos.music.player.ui.widgets.basic.rememberSkeletonShimmerForPage
import yos.music.player.ui.navigation.popBackStackSafely

/**
 * 新歌精选完整列表页（Discovery「新歌精选」→ 查看全部）。
 *
 * 数据链：直接复用 DiscoveryObject.newSongs（新发现 Tab 已加载的全量数据），
 * 进入本页不重新请求接口；进程重建后 holder 为空时展示空态并引导返回。
 * 播放链（整列表）：与 Discovery.playNewSongsAt 同款 —— 全部歌曲映射为队列用
 * YosMediaItem（uri 为占位符，真实 URL 由播放器惰性解析）→ MediaController.prepare。
 */
@Composable
fun NewSongsDetail(navController: NavController) {
    val songs = DiscoveryObject.newSongs.value
    val status = DiscoveryObject.newSongsStatus.value
    val scope = rememberCoroutineScope()
    // 酷狗接口可能返回重复 FileHash，item key 按出现序号唯一化
    val songKeys = remember(songs) { lazyItemKeys(songs) { it.hash } }

    // 整列表播放：全部歌曲进 Media3 队列，从 index 处开始；URL 由播放器惰性解析
    fun playAt(index: Int) {
        if (index !in songs.indices) return
        val queue = songs.map { KugouRepository.toQueueMediaItem(it) }
        scope.launch(Dispatchers.IO) {
            MediaController.prepare(queue[index], queue, queueTitle = "新歌速递")
        }
    }

    // ---------- 骨架与内容淡入 ----------
    // 本页数据来自 DiscoveryObject（主页已加载好），正常进入时 holder 非空、直接呈现内容。
    // 只有进程重建后 holder 为空、且上游仍在加载时才有骨架可显示。
    // 判据与主页 sectionShowsSkeleton 一致：error / empty 不出骨架（那些走状态行）。
    val showSkeleton = songs.isEmpty() &&
        status != "empty" &&
        !status.startsWith("error:")
    val shimmer = rememberSkeletonShimmerForPage(pending = showSkeleton)
    val contentAlpha = rememberContentFadeAlpha(hasData = songs.isNotEmpty())

    Title(
        title = stringResource(id = R.string.discovery_new_songs_title),
        onBack = { navController.popBackStackSafely() }
    ) {
        // 骨架优先于空态：还在加载时不能先说"没有数据"
        if (showSkeleton) {
            item("Skeleton") {
                DetailSongsSkeleton(shimmer = shimmer, rows = 8)
            }
            return@Title
        }
        if (songs.isEmpty()) {
            // 边界：进程重建后 holder 丢失（与 RankDetail 空态规范一致：18sp / α0.6）
            item("Empty") {
                Text(
                    text = stringResource(id = R.string.new_songs_detail_empty),
                    fontSize = 18.sp,
                    modifier = Modifier
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .alpha(0.6f)
                )
            }
            return@Title
        }

        item("Actions") {
            // 播放 / 随机：与 RankDetail 同款操作行（播放全部 / 随机播放）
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
                    // 「播放」= 顺序播放：显式关闭随机（随机为进程级粘性，必须关）
                    MediaController.mediaControl?.shuffleModeEnabled = false
                    playAt(0)
                }
                Spacer(modifier = Modifier.width(15.dp))
                NormalButton(
                    icon = painterResource(id = R.drawable.button_icon_shuffle),
                    label = stringResource(id = R.string.normal_button_shuffle),
                    modifier = Modifier.weight(1f)
                ) {
                    val list = songs
                    if (list.isNotEmpty()) {
                        MediaController.mediaControl?.shuffleModeEnabled = true
                        playAt(list.indices.random())
                    }
                }
            }
        }

        item("DividerTop") {
            // 操作行与歌曲列表之间的细分隔（对齐 RankDetail 分割线规范）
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
            songs,
            key = { index, _ -> songKeys[index] },
            contentType = { _, _ -> "new_song_item" }
        ) { index, song ->
            key(songKeys[index]) {
                // 统一歌曲 Item：与本地/榜单列表同款 MusicList 视觉规范；
                // 点击 → 全部歌曲进队列，从被点击歌曲开始播放。
                // alpha 走页面级共享曲线：所有可见行同时渐入（进程重建后来数据时生效）。
                Box(
                    Modifier.graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = contentAlpha()
                    }
                ) {
                    MusicList(KugouRepository.toDisplayMediaItem(song)) {
                        playAt(index)
                    }
                }
            }

            key("divider_$index") {
                if (index < songs.size - 1) {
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
