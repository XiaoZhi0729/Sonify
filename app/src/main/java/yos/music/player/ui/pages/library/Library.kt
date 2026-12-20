package yos.music.player.ui.pages.library

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import io.github.alexzhirkevich.cupertino.icons.CupertinoIcons
import io.github.alexzhirkevich.cupertino.icons.outlined.PersonCropCircle
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.KugouProfileState
import yos.music.player.data.objects.KugouVipState
import yos.music.player.data.repositories.KugouProfileRepository
import yos.music.player.data.libraries.BottomBarLayoutStore
import yos.music.player.data.libraries.BottomBarTabId
import yos.music.player.ui.UI
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.toUI
import yos.music.player.ui.navigation.PlaylistSelection
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBarIcon
import yos.music.player.ui.widgets.basic.YosWrapper

/**
 * 资料库枢纽（本地 / 在线两分区）。
 *
 * 信息架构：本地音乐（歌曲/专辑/歌手/播放列表）+ 在线音乐（在线艺人/我的在线歌单）。
 * 酷狗账号入口保留在 Settings（在线音乐分组，带登录状态），此处不重复制造入口。
 * 分区标题复用 Settings 的 ListHeader；条目沿用原版 SmallLabelItem + LibraryDivider
 * 平铺语言（Library 原生即为无边距卡片平铺，与 Settings 的 RoundColumn 卡片语言区分）。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Library(
    navController: NavController,
    onOpenSettings: (() -> Unit)? = null,
    onOpenGallery: () -> Unit = { navController.toUI(UI.MusicGallery) },
    onOpenOnlinePlaylist: ((PlaylistSelection) -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val openSettings = onOpenSettings ?: { navController.toUI(UI.Settings.Main) }
    val openOnlinePlaylist = onOpenOnlinePlaylist ?: { selection: PlaylistSelection -> navController.navigate(selection.toRoute()) }
    if (SettingsLibrary.UseNewLibrary) {
        NewLibrary(
            navController = navController,
            onOpenSettings = openSettings,
            onOpenGallery = onOpenGallery,
            onOpenOnlinePlaylist = openOnlinePlaylist,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
        )
    } else {
        ClassicLibrary(
            navController = navController,
            onOpenSettings = openSettings,
            onOpenGallery = onOpenGallery,
            onOpenOnlinePlaylist = openOnlinePlaylist
        )
    }
}

@Composable
private fun ClassicLibrary(
    navController: NavController,
    onOpenSettings: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenOnlinePlaylist: (PlaylistSelection) -> Unit
) {
    val displayMode = SettingsLibrary.libraryDisplayMode
    // 顶栏右上角头像：与新版资料库保持一致（头像 + 更多）。
    val isLoggedIn = KugouAccountState.isLoggedIn
    val vipDetail = KugouVipState.vipDetail
    val isVip = KugouAccountState.hasVipToken || (vipDetail?.isVip == true)
    LaunchedEffect(isLoggedIn, KugouAccountState.userid) {
        if (isLoggedIn) KugouProfileRepository.ensureLoaded()
    }

    Column(
        Modifier
            .fillMaxSize()
        /*.statusBarsPadding()*/
    ) {
        Title(
            title = stringResource(id = R.string.page_library_title),
            extraTopPadding = 37.dp,
            leftBarIcon = {
                yos.music.player.ui.widgets.basic.SonifyHeaderAction(
                    actionKey = "profile",
                    visualKey = listOf(KugouProfileState.avatarUrl, KugouAccountState.userid, isLoggedIn, isVip),
                    groupKey = "profile",
                    glassHosted = false,
                ) {
                KugouProfileAvatarButton(
                    isLoggedIn = isLoggedIn,
                    nickname = KugouProfileState.nickname ?: vipDetail?.nickname,
                    userid = KugouAccountState.userid,
                    isVip = isVip,
                    onClick = { navController.toUI(UI.Settings.KugouLogin) },
                    avatarUrl = KugouProfileState.avatarUrl
                )
                }
            },
            rightBarIcon = {
                TitleBarIcon(
                    icon = Icons.Filled.MoreVert,
                    onBack = onOpenSettings,
                    actionKey = "more",
                    visualKey = Icons.Filled.MoreVert.name,
                )
            }
        ) {
            item("Library") {
                Column(
                    Modifier
                        .fillMaxSize(),
                ) {
                    // ---------- 本地音乐 ----------
                    if (displayMode.showsLocal) {
                        ListHeader(
                            content = stringResource(id = R.string.library_section_local),
                            horizontalPadding = 20.dp
                        )

                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_songs),
                            label = stringResource(id = R.string.page_library_songs)
                        ) {
                            navController.toUI(UI.NormalMusic)
                        }

                        LibraryDivider()

                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_album),
                            label = stringResource(
                                id = R.string.page_library_albums
                            )
                        ) {
                            navController.toUI(UI.LocalAlbums)
                        }

                        LibraryDivider()

                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_artists),
                            label = stringResource(
                                id = R.string.page_library_artists
                            )
                        ) {
                            navController.toUI(UI.LocalArtists)
                        }

                        LibraryDivider()

                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_playlists),
                            label = stringResource(
                                id = R.string.page_library_playlists
                            )
                        ) {
                            navController.toUI(UI.PlayLists)
                        }
                    }

                    // ---------- 在线音乐 ----------
                    if (displayMode.showsOnline) {
                        if (displayMode.showsSwitcher) {
                            GroupSpacer()
                        }
                        ListHeader(
                            content = stringResource(id = R.string.settings_online_title),
                            horizontalPadding = 20.dp
                        )

                        // 在线艺人：选择 UI 与本地艺人一致，点击走酷狗歌手详情（artistId 空按名解析）
                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_artists),
                            label = stringResource(id = R.string.page_library_artists)
                        ) {
                            navController.toUI(UI.OnlineArtists)
                        }

                        LibraryDivider()

                        // 我的在线歌单（酷狗 Rust 链路，第二阶段：歌单 → 歌曲 → /song/url → Media3）；
                        // 在线搜索已迁移至一级 Search Tab
                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_album),
                            label = stringResource(id = R.string.page_library_online_playlists)
                        ) {
                            navController.toUI(UI.OnlinePlaylists)
                        }

                        LibraryDivider()

                        // 图标着色走 SmallLabelItem 的默认值（MaterialTheme.colorScheme.primary），
                        // 与同分区其他条目一致。曾硬编码 Color(0xFFF54047)：浅色主题下恰好等于 primary
                        // 看不出问题，深色主题（primary = primaryDark = 0xFFE64366）就只有这一行色相偏红。
                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_heart),
                            label = stringResource(id = R.string.home_everyday_recommend_title)
                        ) {
                            navController.toUI(UI.EverydayRecommendDetail)
                        }

                        LibraryDivider()

                        // 资料库›专辑：酷狗账号下收藏的在线专辑（样式对齐本地专辑网格）。
                        // 收藏入口在在线专辑详情页操作行右侧的「+」（点后变「✓」）。
                        SmallLabelItem(
                            icon = painterResource(id = R.drawable.ic_library_link_icon_album),
                            label = stringResource(id = R.string.page_library_albums)
                        ) {
                            navController.toUI(UI.CollectedAlbums)
                        }

                        if (!BottomBarLayoutStore.isTabVisible(BottomBarTabId.Gallery)) {
                            LibraryDivider()
                            SmallLabelItem(
                                icon = painterResource(id = R.drawable.ic_photo),
                                // 原图的留白比资料库专用图标少，保持 40dp 栏宽，图形宽约 22dp。
                                iconPadding = 7.dp,
                                label = stringResource(id = R.string.page_music_gallery_title)
                            ) { onOpenGallery() }
                        }
                    }

                    // 私人电台入口暂时隐藏（加载体验待优化）。恢复时取消注释即可，
                    // 分隔线需随入口一起回位，否则 EverydayRecommend 之后会留下悬空分隔线。
                    /*
                    LibraryDivider()

                    SmallLabelItem(
                        icon = rememberVectorPainter(Icons.Outlined.Radio),
                        label = stringResource(id = R.string.home_personal_fm_title),
                        iconPadding = 8.dp
                    ) {
                        navController.toUI(UI.PersonalFmDetail)
                    }
                    */
                }
            }
        }
    }
}
