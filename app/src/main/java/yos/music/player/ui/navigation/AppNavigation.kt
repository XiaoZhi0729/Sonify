package yos.music.player.ui.navigation

import android.os.Bundle
import androidx.compose.runtime.Immutable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.navArgument
import yos.music.player.data.libraries.BottomBarLayoutStore
import yos.music.player.data.libraries.BottomBarTabId
import yos.music.player.ui.UI

@Immutable
data class PlaylistSelection(
    val source: Source,
    val id: String,
    val name: String,
    val cover: String,
    val songCount: Int,
    /** 歌单简介：仅精选歌单列表接口携带；null/空表示无简介（详情页不显示） */
    val intro: String? = null,
    /** 原始 collection gid；与账号内 listid/gid 分开传递。 */
    val sourceGid: String? = null,
    /** null 保持旧路由兼容，详情页会从当前账号完整列表解析权限。 */
    val canEditTracks: Boolean? = null,
    val ownerUserid: String? = null
) {
    enum class Source { User, Recommend }

    fun toRoute(): String = UI.onlinePlaylistDetailRoute(
        source = source.name,
        playlistId = id,
        name = name,
        cover = cover,
        count = songCount,
        intro = intro,
        sourceGid = sourceGid,
        canEditTracks = canEditTracks,
        ownerUserid = ownerUserid
    )

    fun toArguments(): Bundle = Bundle().apply {
        putString(UI.OnlinePlaylistSourceArg, source.name)
        putString(UI.OnlinePlaylistIdArg, id)
        putString(UI.OnlinePlaylistNameArg, name)
        putString(UI.OnlinePlaylistCoverArg, cover)
        putInt(UI.OnlinePlaylistCountArg, songCount)
        intro?.let { putString(UI.OnlinePlaylistIntroArg, it) }
        sourceGid?.let { putString(UI.OnlinePlaylistSourceGidArg, it) }
        canEditTracks?.let { putString(UI.OnlinePlaylistCanEditArg, it.toString()) }
        ownerUserid?.let { putString(UI.OnlinePlaylistOwnerArg, it) }
    }

    companion object {
        fun fromRoute(route: String?): PlaylistSelection? {
            val query = route?.substringAfter('?', missingDelimiterValue = "") ?: return null
            if (query.isEmpty()) return null
            val values = query.split('&').mapNotNull { part ->
                val key = part.substringBefore('=', missingDelimiterValue = "")
                val value = part.substringAfter('=', missingDelimiterValue = "")
                if (key.isEmpty()) null else key to java.net.URLDecoder.decode(value, "UTF-8")
            }.toMap()
            return fromValues(
                source = values[UI.OnlinePlaylistSourceArg],
                id = values[UI.OnlinePlaylistIdArg],
                name = values[UI.OnlinePlaylistNameArg],
                cover = values[UI.OnlinePlaylistCoverArg],
                count = values[UI.OnlinePlaylistCountArg]?.toIntOrNull(),
                intro = values[UI.OnlinePlaylistIntroArg],
                sourceGid = values[UI.OnlinePlaylistSourceGidArg],
                canEditTracks = values[UI.OnlinePlaylistCanEditArg]?.toBooleanStrictOrNull(),
                ownerUserid = values[UI.OnlinePlaylistOwnerArg]
            )
        }

        fun fromArguments(arguments: Bundle?): PlaylistSelection? = arguments?.let {
            fromValues(
                source = it.getString(UI.OnlinePlaylistSourceArg),
                id = it.getString(UI.OnlinePlaylistIdArg),
                name = it.getString(UI.OnlinePlaylistNameArg),
                cover = it.getString(UI.OnlinePlaylistCoverArg),
                count = it.getInt(UI.OnlinePlaylistCountArg, 0),
                intro = it.getString(UI.OnlinePlaylistIntroArg),
                sourceGid = it.getString(UI.OnlinePlaylistSourceGidArg),
                canEditTracks = it.getString(UI.OnlinePlaylistCanEditArg)?.toBooleanStrictOrNull(),
                ownerUserid = it.getString(UI.OnlinePlaylistOwnerArg)
            )
        }

        private fun fromValues(
            source: String?,
            id: String?,
            name: String?,
            cover: String?,
            count: Int?,
            intro: String? = null,
            sourceGid: String? = null,
            canEditTracks: Boolean? = null,
            ownerUserid: String? = null
        ): PlaylistSelection? {
            val parsedSource = source?.let { runCatching { Source.valueOf(it) }.getOrNull() }
            val parsedId = id.orEmpty()
            if (parsedSource == null || parsedId.isEmpty()) return null
            return PlaylistSelection(
                source = parsedSource,
                id = parsedId,
                name = name.orEmpty(),
                cover = cover.orEmpty(),
                songCount = count ?: 0,
                intro = intro?.takeIf { it.isNotBlank() },
                sourceGid = sourceGid?.takeIf { it.isNotBlank() },
                canEditTracks = canEditTracks,
                ownerUserid = ownerUserid?.takeIf { it.isNotBlank() }
            )
        }
    }
}

fun playlistArguments() = listOf(
    navArgument(UI.OnlinePlaylistSourceArg) { type = NavType.StringType },
    navArgument(UI.OnlinePlaylistIdArg) { type = NavType.StringType },
    navArgument(UI.OnlinePlaylistNameArg) { type = NavType.StringType },
    navArgument(UI.OnlinePlaylistCoverArg) { type = NavType.StringType },
    navArgument(UI.OnlinePlaylistCountArg) { type = NavType.IntType },
    // intro 必须声明为可选：toRoute() 在 intro 为 null（User 歌单）时不拼该参数，
    // 若视为必填，NavDeepLink 匹配会因"缺必填参数"失败并抛 destination cannot be found
    navArgument(UI.OnlinePlaylistIntroArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    },
    navArgument(UI.OnlinePlaylistSourceGidArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    },
    // NavType.BoolType 不支持 nullable，字符串保留 unknown / false / true 三态。
    navArgument(UI.OnlinePlaylistCanEditArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    },
    navArgument(UI.OnlinePlaylistOwnerArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    }
)

fun NavBackStackEntry.playlistSelection(): PlaylistSelection? =
    PlaylistSelection.fromArguments(arguments)

/** 歌手详情路由参数：artistName 必带；artistId 可空（空 = 进页后按名字搜索解析）。 */
fun artistDetailArguments() = listOf(
    navArgument(UI.ArtistDetailIdArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = ""
    },
    navArgument(UI.ArtistDetailNameArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = ""
    }
)

/** 在线专辑详情路由参数：albumId 定位专辑；sourceArtistId 为来源歌手（可空 = 非艺人来源）。 */
fun onlineAlbumArguments() = listOf(
    navArgument(UI.OnlineAlbumIdArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = ""
    },
    navArgument(UI.OnlineAlbumSourceArtistArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = ""
    }
)

/** 编辑精选专区详情路由参数：zoneId 定位 /ip/zone/home，ipId > 0 时走 /ip & /ip/playlist。 */
fun ipZoneDetailArguments() = listOf(
    navArgument(UI.IpZoneIdArg) {
        type = NavType.LongType
        defaultValue = 0L
    },
    navArgument(UI.IpZoneIpIdArg) {
        type = NavType.LongType
        defaultValue = 0L
    },
    navArgument(UI.IpZoneNameArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = ""
    },
    navArgument(UI.IpZoneCoverArg) {
        type = NavType.StringType
        nullable = true
        defaultValue = ""
    }
)

@Immutable
enum class HouseId(
    val rootRoute: String,
    val tabIndex: Int,
    val tabId: BottomBarTabId
) {
    Home(UI.HomePage, 0, BottomBarTabId.Home),
    Favorites(UI.Favorites, 1, BottomBarTabId.Favorites),
    Library(UI.Library, 2, BottomBarTabId.Library),
    Gallery(UI.MusicGallery, 3, BottomBarTabId.Gallery),
    Search(UI.Search, 4, BottomBarTabId.Search)
}

fun BottomBarTabId.toHouseId(): HouseId = when (this) {
    BottomBarTabId.Home -> HouseId.Home
    BottomBarTabId.Favorites -> HouseId.Favorites
    BottomBarTabId.Library -> HouseId.Library
    BottomBarTabId.Gallery -> HouseId.Gallery
    BottomBarTabId.Search -> HouseId.Search
}

fun BottomBarLayoutStore.visibleHouses(): List<HouseId> =
    visibleTabIds().map { it.toHouseId() }

fun BottomBarLayoutStore.resolveLaunchHouse(): HouseId =
    resolveLaunchTab().toHouseId()

fun houseForTabIndex(index: Int): HouseId? = HouseId.entries.firstOrNull { it.tabIndex == index }

fun houseForRootRoute(route: String?): HouseId? =
    HouseId.entries.firstOrNull { it.rootRoute == route }

class AppNavigator(
    private val switchHouseAction: (HouseId) -> Unit,
    private val openGalleryAction: () -> Unit,
    private val openSettingsAction: (HouseId) -> Unit,
    private val openLibrarySongsAction: (folderPath: String?, folderName: String?) -> Unit
) {
    fun switchHouse(house: HouseId) = switchHouseAction(house)
    fun openGallery() = openGalleryAction()
    fun openSettings(house: HouseId) = openSettingsAction(house)
    fun openLibrarySongs(folderPath: String? = null, folderName: String? = null) =
        openLibrarySongsAction(folderPath, folderName)
}
