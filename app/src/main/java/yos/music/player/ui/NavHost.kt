package yos.music.player.ui

import androidx.compose.runtime.Stable
import androidx.navigation.NavController
import yos.music.player.ui.navigation.routeEncode

/*object UI {
    const val HomePage = "HomePage"

    const val Settings = "Settings"

    object Settings {
        const val LyricGetter = "LyricGetter"
    }
}*/

@Stable
interface UI {
    companion object {
        // 一级 Tab（四 Tab 导航）：主页 / 资料库 / 搜索 / 喜爱
        const val HomePage = "HomePage"
        const val Library = "Library"
        const val Search = "Search"
        // 喜爱：酷狗系统「我喜欢」歌单的直接歌曲页（复用 OnlinePlaylistDetail）
        const val Favorites = "Favorites"

        const val NormalMusic = "NormalMusic"
        const val LocalFolderSongs = "LocalFolderSongs"
        const val LocalFolderPathArg = "folderPath"
        const val LocalFolderNameArg = "folderName"
        const val LocalFolderSongsPattern =
            "$LocalFolderSongs?$LocalFolderPathArg={$LocalFolderPathArg}&$LocalFolderNameArg={$LocalFolderNameArg}"

        fun localFolderSongsRoute(folderPath: String, folderName: String): String =
            "$LocalFolderSongs?$LocalFolderPathArg=${routeEncode(folderPath)}&$LocalFolderNameArg=${routeEncode(folderName)}"

        const val LocalArtistSongs = "LocalArtistSongs"
        const val LocalArtistSongsArg = "artistName"
        const val LocalArtistSongsPattern =
            "$LocalArtistSongs?$LocalArtistSongsArg={$LocalArtistSongsArg}"

        fun localArtistSongsRoute(artistName: String): String =
            "$LocalArtistSongs?$LocalArtistSongsArg=${routeEncode(artistName)}"

        const val LocalFavorites = "LocalFavorites"
        const val LocalPlaylistDetail = "LocalPlaylistDetail"
        const val LocalPlaylistIdArg = "playlistId"
        const val LocalPlaylistDetailPattern =
            "$LocalPlaylistDetail?$LocalPlaylistIdArg={$LocalPlaylistIdArg}"

        fun localPlaylistDetailRoute(playlistId: String): String =
            "$LocalPlaylistDetail?$LocalPlaylistIdArg=${routeEncode(playlistId)}"

        const val PlayLists = "PlayLists"
        const val LocalArtists = "LocalArtists"
        const val OnlineArtists = "OnlineArtists"
        const val LocalAlbums = "LocalAlbums"
        // 资料库›专辑：酷狗账号下收藏的在线专辑（/user/playlist 过滤 source=2）
        const val CollectedAlbums = "CollectedAlbums"

        // 在线歌单（酷狗 Rust 链路，第二阶段；入口在 Library）
        const val OnlinePlaylists = "OnlinePlaylists"
        const val OnlinePlaylistDetail = "OnlinePlaylistDetail"
        const val OnlinePlaylistSourceArg = "source"
        const val OnlinePlaylistIdArg = "playlistId"
        const val OnlinePlaylistNameArg = "name"
        const val OnlinePlaylistCoverArg = "cover"
        const val OnlinePlaylistCountArg = "count"
        const val OnlinePlaylistIntroArg = "intro"
        const val OnlinePlaylistSourceGidArg = "sourceGid"
        const val OnlinePlaylistCanEditArg = "canEditTracks"
        const val OnlinePlaylistOwnerArg = "ownerUserid"
        const val OnlinePlaylistDetailPattern =
            "$OnlinePlaylistDetail?$OnlinePlaylistSourceArg={$OnlinePlaylistSourceArg}" +
                    "&$OnlinePlaylistIdArg={$OnlinePlaylistIdArg}" +
                    "&$OnlinePlaylistNameArg={$OnlinePlaylistNameArg}" +
                    "&$OnlinePlaylistCoverArg={$OnlinePlaylistCoverArg}" +
                    "&$OnlinePlaylistCountArg={$OnlinePlaylistCountArg}" +
                    "&$OnlinePlaylistIntroArg={$OnlinePlaylistIntroArg}" +
                    "&$OnlinePlaylistSourceGidArg={$OnlinePlaylistSourceGidArg}" +
                    "&$OnlinePlaylistCanEditArg={$OnlinePlaylistCanEditArg}" +
                    "&$OnlinePlaylistOwnerArg={$OnlinePlaylistOwnerArg}"

        fun onlinePlaylistDetailRoute(
            source: String,
            playlistId: String,
            name: String,
            cover: String,
            count: Int?,
            intro: String? = null,
            sourceGid: String? = null,
            canEditTracks: Boolean? = null,
            ownerUserid: String? = null
        ): String = buildString {
            append(OnlinePlaylistDetail)
            append("?")
            // routeEncode（%XX）与 Navigation Compose query 参数解码配对；
            // URLEncoder 的空格→"+" 不会被 NavController 还原，带空格的歌单名会变成 "A+B"
            append(OnlinePlaylistSourceArg).append("=").append(routeEncode(source))
            append("&").append(OnlinePlaylistIdArg).append("=").append(routeEncode(playlistId))
            append("&").append(OnlinePlaylistNameArg).append("=").append(routeEncode(name))
            append("&").append(OnlinePlaylistCoverArg).append("=").append(routeEncode(cover))
            count?.let {
                append("&").append(OnlinePlaylistCountArg).append("=").append(it)
            }
            intro?.let {
                append("&").append(OnlinePlaylistIntroArg).append("=").append(routeEncode(it))
            }
            sourceGid?.let {
                append("&").append(OnlinePlaylistSourceGidArg).append("=").append(routeEncode(it))
            }
            canEditTracks?.let {
                append("&").append(OnlinePlaylistCanEditArg).append("=").append(it)
            }
            ownerUserid?.let {
                append("&").append(OnlinePlaylistOwnerArg).append("=").append(routeEncode(it))
            }
        }

        // 榜单详情（Discovery 排行榜；入口在主页 Tab）
        const val RankDetail = "RankDetail"

        // 排行榜大全（主页「排行榜」标题/箭头 → 查看全部）
        const val RankListDetail = "RankListDetail"

        // 新专辑大全（主页「本周新发行」标题/箭头 → 查看全部，滚动分页）
        const val NewAlbumsDetail = "NewAlbumsDetail"

        // 精选歌单大全（主页「精选歌单」标题/箭头 → 查看全部，滚动分页）
        const val RecommendPlaylistsDetail = "RecommendPlaylistsDetail"

        // 在线专辑详情（Discovery 新专辑 / 艺人页推荐卡与专辑横排等）。
        // 带 albumId 让多层堆叠的详情页各自解析自己的专辑；带来源 artistId 让背景
        // 精确取该歌手的配色（非艺人来源时 artistId 为空）。
        const val OnlineAlbumDetail = "OnlineAlbumDetail"
        const val OnlineAlbumIdArg = "albumId"
        const val OnlineAlbumSourceArtistArg = "sourceArtistId"
        const val OnlineAlbumDetailPattern =
            "$OnlineAlbumDetail?$OnlineAlbumIdArg={$OnlineAlbumIdArg}" +
                    "&$OnlineAlbumSourceArtistArg={$OnlineAlbumSourceArtistArg}"

        fun onlineAlbumRoute(albumId: String, sourceArtistId: String? = null): String = buildString {
            append(OnlineAlbumDetail)
            append("?").append(OnlineAlbumIdArg).append("=")
                .append(routeEncode(albumId))
            append("&").append(OnlineAlbumSourceArtistArg).append("=")
                .append(routeEncode(sourceArtistId ?: ""))
        }

        // 新歌精选完整列表（Discovery「新歌精选」查看全部；入口在主页 Tab）
        const val NewSongsDetail = "NewSongsDetail"

        // 最近播放完整列表（主页「最近播放」查看全部；入口在主页 Tab）
        const val RecentPlayedDetail = "RecentPlayedDetail"

        // 听歌识曲（搜索页搜索框右侧麦克风入口；只注册在 Search house 图里）
        const val SongRecognition = "SongRecognition"

        // 编辑精选专区详情（搜索页浏览态点击专区卡片进入；支持 /ip 与 /ip/zone/home 双模式）
        const val IpZoneDetail = "IpZoneDetail"
        const val IpZoneIdArg = "zoneId"
        const val IpZoneIpIdArg = "ipId"
        const val IpZoneNameArg = "name"
        const val IpZoneCoverArg = "cover"
        const val IpZoneDetailPattern =
            "$IpZoneDetail?$IpZoneIdArg={$IpZoneIdArg}" +
                    "&$IpZoneIpIdArg={$IpZoneIpIdArg}" +
                    "&$IpZoneNameArg={$IpZoneNameArg}" +
                    "&$IpZoneCoverArg={$IpZoneCoverArg}"

        fun ipZoneDetailRoute(
            zoneId: Long,
            ipId: Long,
            name: String,
            cover: String
        ): String = buildString {
            append(IpZoneDetail)
            append("?").append(IpZoneIdArg).append("=").append(zoneId)
            append("&").append(IpZoneIpIdArg).append("=").append(ipId)
            append("&").append(IpZoneNameArg).append("=").append(routeEncode(name))
            append("&").append(IpZoneCoverArg).append("=").append(routeEncode(cover))
        }

        // 每日推荐（主页顶部入口卡；登录可见，未登录走通用推荐）
        const val EverydayRecommendDetail = "EverydayRecommendDetail"

        // 本地每日推荐（资料库›本地音乐顶部首卡进入；基于本地曲库按日生成）
        const val LocalEverydayRecommendDetail = "LocalEverydayRecommendDetail"

        // 一起听广场页（入口位于资料库顶部第 3 张大卡；房间播放由原生 NowPlaying 直接接管）
        const val ListenTogether = "ListenTogether"
        const val ListenTogetherActionArg = "action"
        const val ListenTogetherPattern =
            "$ListenTogether?$ListenTogetherActionArg={$ListenTogetherActionArg}"

        fun listenTogetherRoute(action: String = ""): String =
            "$ListenTogether?$ListenTogetherActionArg=${routeEncode(action)}"

        // VIP 专属推荐（主页顶部大卡；/top/card/youth?card_id=3006）
        const val VipRecommendDetail = "VipRecommendDetail"

        // 小众宝藏佳作（主页 Music Story；/top/card/youth?card_id=3004）
        const val NicheTreasureDetail = "NicheTreasureDetail"

        // 私人FM（主页顶部入口卡；需登录）
        const val PersonalFmDetail = "PersonalFmDetail"

        // 音乐画廊（私人FM 封面的手势翻页画廊；入口在 Library›在线音乐）。
        // 全屏沉浸页：MainActivity 按本路由隐藏全局底栏 / 迷你播放条、把底部渐隐遮罩
        // 归零，并强制状态栏图标为纯白（见 MainActivity 的 hideAppChrome）。
        // 因此它仍留在 Library house 的栈内（保住"资料库→画廊→返回"语义），
        // 但视觉上不经过任何全局 chrome。
        const val MusicGallery = "MusicGallery"

        // 歌手详情（本地歌手列表点击 / 在线场景入口；artistId 可空，为空时按 artistName 搜索解析）
        const val ArtistDetail = "ArtistDetail"
        const val ArtistDetailIdArg = "artistId"
        const val ArtistDetailNameArg = "artistName"
        const val ArtistDetailPattern =
            "$ArtistDetail?$ArtistDetailIdArg={$ArtistDetailIdArg}" +
                    "&$ArtistDetailNameArg={$ArtistDetailNameArg}"

        fun artistDetailRoute(artistId: String?, artistName: String): String = buildString {
            append(ArtistDetail)
            append("?")
            append(ArtistDetailIdArg).append("=")
                .append(routeEncode(artistId ?: ""))
            append("&").append(ArtistDetailNameArg).append("=")
                .append(routeEncode(artistName))
        }

        // 艺人全部歌曲整页列表（艺人详情页「歌曲」区块标题 → 查看全部；复用 artistId/artistName 参数）
        const val ArtistSongsDetail = "ArtistSongsDetail"
        const val ArtistSongsPattern =
            "$ArtistSongsDetail?$ArtistDetailIdArg={$ArtistDetailIdArg}" +
                    "&$ArtistDetailNameArg={$ArtistDetailNameArg}"

        fun artistSongsRoute(artistId: String, artistName: String): String = buildString {
            append(ArtistSongsDetail)
            append("?")
            append(ArtistDetailIdArg).append("=")
                // routeEncode（%XX）与 Navigation Compose query 参数解码配对；
                // URLEncoder 的空格→"+" 不会被 NavController 还原，带空格的歌手名会变成 "A+B"
                .append(routeEncode(artistId))
            append("&").append(ArtistDetailNameArg).append("=")
                .append(routeEncode(artistName))
        }

        const val AlbumInfo = "AlbumInfo"

        // 艺人热门歌曲整页列表（艺人详情页「热门歌曲」区块标题 → 查看全部；复用 artistId/artistName）
        const val ArtistHotSongsDetail = "ArtistHotSongsDetail"
        const val ArtistHotSongsPattern =
            "$ArtistHotSongsDetail?$ArtistDetailIdArg={$ArtistDetailIdArg}" +
                    "&$ArtistDetailNameArg={$ArtistDetailNameArg}"

        fun artistHotSongsRoute(artistId: String, artistName: String): String = buildString {
            append(ArtistHotSongsDetail)
            append("?")
            append(ArtistDetailIdArg).append("=")
                // routeEncode（%XX）与 Navigation Compose query 参数解码配对；
                // URLEncoder 的空格→"+" 不会被 NavController 还原，带空格的歌手名会变成 "A+B"
                .append(routeEncode(artistId))
            append("&").append(ArtistDetailNameArg).append("=")
                .append(routeEncode(artistName))
        }

        // 艺人专辑整页网格列表（艺人详情页「专辑」区块标题 → 查看全部；复用 artistId/artistName）
        const val ArtistAlbumsDetail = "ArtistAlbumsDetail"
        const val ArtistAlbumsPattern =
            "$ArtistAlbumsDetail?$ArtistDetailIdArg={$ArtistDetailIdArg}" +
                    "&$ArtistDetailNameArg={$ArtistDetailNameArg}"

        fun artistAlbumsRoute(artistId: String, artistName: String): String = buildString {
            append(ArtistAlbumsDetail)
            append("?")
            append(ArtistDetailIdArg).append("=")
                // routeEncode（%XX）与 Navigation Compose query 参数解码配对；
                // URLEncoder 的空格→"+" 不会被 NavController 还原，带空格的歌手名会变成 "A+B"
                .append(routeEncode(artistId))
            append("&").append(ArtistDetailNameArg).append("=")
                .append(routeEncode(artistName))
        }
    }

    @Stable
    interface Settings {
        companion object {
            const val Main = "Main"
            const val LibraryOverview = "LibraryOverview"

            const val LyricGetter = "LyricGetter"
            const val ExoplayerSetting = "ExoplayerSetting"
            const val OnlineQualitySetting = "OnlineQualitySetting"
            const val PlaybackAudioSetting = "PlaybackAudioSetting"
            const val About = "About"
            const val Acknowledgements = "Acknowledgements"
            const val DonateSupport = "DonateSupport"
            const val MediaCodec = "MediaCodec"

            const val LyricSetting = "LyricSetting"
            const val LyricMotion = "LyricMotion"
            const val UserInterfaceSetting = "UserInterfaceSetting"
            const val HomeLayoutSetting = "HomeLayoutSetting"
            const val LibraryLayoutSetting = "LibraryLayoutSetting"
            const val BottomBarSetting = "BottomBarSetting"
            const val LayoutCustomizationSetting = "LayoutCustomizationSetting"
            const val LayoutCustomizationTabArg = "tab"
            const val LayoutCustomizationSourceArg = "source"
            const val LayoutCustomizationPattern =
                "$LayoutCustomizationSetting?$LayoutCustomizationTabArg={$LayoutCustomizationTabArg}&$LayoutCustomizationSourceArg={$LayoutCustomizationSourceArg}"

            fun layoutCustomizationRoute(
                tab: String = "bottom_bar",
                source: String? = null
            ): String = if (source.isNullOrBlank()) {
                "$LayoutCustomizationSetting?$LayoutCustomizationTabArg=${routeEncode(tab)}"
            } else {
                "$LayoutCustomizationSetting?$LayoutCustomizationTabArg=${routeEncode(tab)}&$LayoutCustomizationSourceArg=${routeEncode(source)}"
            }
            // 播放页专属设置的独立二级页（音量条/评论入口/高潮片段/全屏封面/背景）
            const val PlaybackSetting = "PlaybackSetting"
            const val GlassEffectSetting = "GlassEffectSetting"
            const val AppIconSetting = "AppIconSetting"
            const val NotificationSetting = "NotificationSetting"
            const val KugouLogin = "KugouLogin"
            const val KugouVipSignIn = "KugouVipSignIn"
            const val DataStorage = "DataStorage"
            const val ProgressiveBlurDemo = "ProgressiveBlurDemo"

            // 缓存分类详情（按歌曲挑选清理；category = audio / lyric）
            const val CacheDetail = "CacheDetail"
            const val CacheDetailArg = "category"
            const val CacheDetailPattern = "$CacheDetail?$CacheDetailArg={$CacheDetailArg}"

            fun cacheDetailRoute(category: String): String =
                "$CacheDetail?$CacheDetailArg=${routeEncode(category)}"
        }
    }
}


fun NavController.toUI(route: String, data: String? = null) {
    if (data.isNullOrEmpty()) {
        this.navigate(route)
    } else {
        this.navigate(getNavUri(route, data))
    }
}

fun getNavUri(route: String, data: String? = null): String {
    return if (data == null) {
        route
    } else {
        "$route/$data"
    }
}