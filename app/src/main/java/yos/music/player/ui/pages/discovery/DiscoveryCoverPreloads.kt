package yos.music.player.ui.pages.discovery

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import yos.music.player.data.libraries.HomeSectionId
import yos.music.player.data.objects.DiscoveryObject
import yos.music.player.data.objects.PersonalFmObject
import yos.music.player.data.objects.RecommendBlurCache
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.coverCacheKey
import yos.music.player.ui.widgets.basic.hiresCoverUrl
import yos.music.player.ui.widgets.basic.prefetchCover
import yos.music.player.ui.widgets.basic.prefetchCoverLow

// 预热只观察每个板块开头的 URL。补货、排序或另一板块到达时，已提交的请求不重复入队。
@Composable
internal fun DiscoveryCoverPreloads(
    sections: List<HomeSectionId>,
    cardsPerRow: Int,
    coverSizePx: Int
) {
    val context = LocalContext.current
    // 方卡取高清源，预取可见卡及下一张，避免一次拉取三整排高清图。
    val squareCount = (cardsPerRow + 1).coerceAtMost(6)
    sections.forEach { section ->
        key(section) {
            val urls = when (section) {
                HomeSectionId.VipRecommend -> DiscoveryObject.vipRecommendSongs.value.take(4).map { it.artworkUrl }
                HomeSectionId.NicheTreasure -> DiscoveryObject.nicheTreasureSongs.value.take(4).map { it.artworkUrl }
                HomeSectionId.PersonalFm -> PersonalFmObject.songs.value.take(3).map { it.artworkUrl }
                HomeSectionId.NewSongs -> DiscoveryObject.newSongs.value.take(8).map { it.artworkUrl }
                HomeSectionId.EverydayRecommend -> DiscoveryObject.everydayRecommendSongs.value.take(8).map { it.artworkUrl }
                HomeSectionId.RecommendPlaylists -> DiscoveryObject.recommendPlaylists.value.take(squareCount).map { it.artworkUrl }
                HomeSectionId.NewAlbums -> DiscoveryObject.newAlbums.value.take(squareCount).map { it.coverUrl }
                HomeSectionId.Rank -> DiscoveryObject.rankList.value.take(squareCount).map { it.coverUrl }
            }
            val sizePx = when (section) {
                HomeSectionId.RecommendPlaylists, HomeSectionId.NewAlbums, HomeSectionId.Rank -> coverSizePx
                else -> 0
            }
            LaunchedEffect(context, urls, sizePx) {
                val covers = urls.filterNotNull().filter { it.isNotBlank() }.distinct()
                for (url in covers) {
                    when (section) {
                        HomeSectionId.VipRecommend, HomeSectionId.NicheTreasure -> {
                            val request = ImageRequest.Builder(context)
                                .discoveryCardCover(url, story = section == HomeSectionId.NicheTreasure)
                                .build()
                            context.imageLoader.enqueue(request)
                        }
                        HomeSectionId.PersonalFm -> prefetchCover(context, url)
                        HomeSectionId.NewSongs, HomeSectionId.EverydayRecommend -> prefetchCoverLow(context, url)
                        HomeSectionId.RecommendPlaylists, HomeSectionId.NewAlbums, HomeSectionId.Rank ->
                            prefetchSquareCover(context, url, sizePx)
                    }
                }
                if (section == HomeSectionId.VipRecommend) RecommendBlurCache.warmUp(context, covers)
            }
        }
    }
}

/** 与两种大卡共用请求参数。保留它们各自的缓存键和显示侧的淡入配置。 */
internal fun ImageRequest.Builder.discoveryCardCover(artwork: Any?, story: Boolean): ImageRequest.Builder =
    data(artwork).size(440).precision(Precision.INEXACT).apply {
        if (artwork != null) {
            memoryCacheKey(if (story) "music-story-cover:$artwork" else "recommend-card-cover:$artwork")
        }
    }

/** 与 ShadowImage(matchDisplaySize = true) 使用相同的源图、像素档位和缓存键。 */
private fun prefetchSquareCover(context: Context, url: String, sizePx: Int) {
    val source = hiresCoverUrl(url) ?: return
    val request = ImageRequest.Builder(context)
        .data(source)
        .size(sizePx)
        .precision(Precision.INEXACT)
        .memoryCacheKey(coverCacheKey(source, ImageQuality.HIGH))
        .diskCacheKey(source.toString())
        .allowHardware(true)
        .build()
    context.imageLoader.enqueue(request)
}
