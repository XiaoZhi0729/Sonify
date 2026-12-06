package yos.music.player.ui.pages.library.albums

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import yos.music.player.ui.widgets.basic.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cormor.overscroll.core.overScrollVertical
import com.cormor.overscroll.core.rememberOverscrollFlingBehavior
import yos.music.player.ui.widgets.basic.navigationBarsHeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import yos.music.player.R
import yos.music.player.code.MediaController
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.ui.navigation.PageScrimTransition
import yos.music.player.ui.navigation.localAlbumPaletteKey
import yos.music.player.ui.navigation.rememberBackdropSecondaryTextStyle
import yos.music.player.ui.navigation.rememberDetailCoverPalette
import yos.music.player.ui.pages.library.AlbumTrackRow
import yos.music.player.ui.pages.library.DetailHeroMetaLine
import yos.music.player.ui.pages.library.DetailHeroTitle
import yos.music.player.ui.pages.library.DetailSongRowWide
import yos.music.player.ui.pages.library.DetailSortMenuItems
import yos.music.player.ui.pages.library.DetailTintedDivider
import yos.music.player.ui.pages.library.FullScreenDetailScaffold
import yos.music.player.ui.pages.library.buildAlphabetIndexedItems
import yos.music.player.ui.pages.library.artists.CompactPlayActionRow
import yos.music.player.data.libraries.artistsList
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultArtists
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.objects.LibraryObject
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.ImageQuality
import yos.music.player.ui.widgets.basic.coverScrollMotion
import yos.music.player.ui.widgets.basic.coverTitleFade
import yos.music.player.ui.widgets.basic.rememberCoverScrollMotion
import yos.music.player.ui.widgets.basic.enterCoverCorner
import yos.music.player.ui.widgets.basic.ShadowImage
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.basic.TitleBar
import yos.music.player.ui.widgets.basic.TitleOverlayHost
import yos.music.player.ui.widgets.basic.TitleOverlayHostSlot
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageBackdrop
import yos.music.player.ui.widgets.basic.YosWrapper
import yos.music.player.ui.widgets.basic.rememberAlpha
import yos.music.player.ui.widgets.basic.rememberBarBackgroundVisible
import yos.music.player.ui.widgets.basic.rememberIndexScrollOffsetPx
import yos.music.player.ui.widgets.basic.rememberShowSmallTitle
import yos.music.player.ui.widgets.basic.rememberTitleBackdrop
import yos.music.player.ui.widgets.basic.scrollToIndexedItem
import com.kyant.backdrop.backdrops.layerBackdrop
import yos.music.player.ui.widgets.dropdown.TitleBarGlassMenu
import yos.music.player.ui.widgets.effects.ShadowType
import yos.music.player.ui.widgets.mochi.IndexedListResult
import yos.music.player.ui.widgets.mochi.MochiIndexBar
import yos.music.player.ui.navigation.popBackStackSafely

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AlbumInfo(
    navController: NavController,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedContentScope: AnimatedContentScope? = null,
    entryId: String = "",
    scrimTransition: PageScrimTransition? = null,
) =
    Box(
        Modifier
            .fillMaxSize()
    ) {
        val albumName = rememberSaveable(key = "AlbumInfo_albumName") {
            mutableStateOf(LibraryObject.getTargetAlbumName())
        }

        val hideMusic = remember("AlbumInfo_showMusic") {
            derivedStateOf {
                albumName.value.isEmpty()
            }
        }
        if (hideMusic.value) {
            val message = stringResource(id = R.string.tip_no_album_info)
            Title(
                title = stringResource(id = R.string.page_library_album_info_title), onBack = {
                    navController.popBackStackSafely()
                }
            ) {
                item("tip_no_song") {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp),
                    ) {
                        Text(text = message, fontSize = 18.sp, modifier = Modifier.alpha(0.6f))
                    }
                }
            }
        } else {
            val albumSongs = MusicLibrary.Album[albumName.value]
            val rawSongs = remember(albumSongs) {
                albumSongs.sortedWith(compareBy<YosMediaItem> { it.trackNumber ?: 0 }.thenBy { it.title })
            }
            val sortOrdinal = SettingsLibrary.AlbumDetailSort
            val descending = SettingsLibrary.AlbumDetailDescending
            val indexedResult = remember(rawSongs, sortOrdinal, descending) {
                if (sortOrdinal == SettingsLibrary.AlbumDetailSortEnum.NAME.ordinal) {
                    buildAlphabetIndexedItems(
                        items = rawSongs,
                        descending = descending,
                        isSearching = false,
                        keySelector = { it.title ?: defaultTitle },
                    )
                } else {
                    val sorted = if (descending) rawSongs.asReversed() else rawSongs
                    IndexedListResult(sorted, emptyList(), emptyList())
                }
            }
            val songs = indexedResult.sortedItems
            val showIndexBar = indexedResult.labels.isNotEmpty()

            val state = rememberLazyListState()
            val topBarHeightPx = rememberIndexScrollOffsetPx()
            val menuOpen = remember { mutableStateOf(false) }

            val mainArtists = rememberSaveable(key = "AlbumInfo_mainArtists") {
                mutableStateOf(rawSongs.firstOrNull()?.artistsList ?: defaultArtists)
            }
            val mainArtistsName = rememberSaveable(key = "AlbumInfo_mainArtistsName") {
                mutableStateOf(rawSongs.firstOrNull()?.artistsName ?: defaultArtistsName)
            }

            val (songCount, totalMinutes) = remember(rawSongs) {
                val totalDuration = rawSongs.sumOf { it.duration }
                val totalMinutes = totalDuration / 60000
                val songCount = rawSongs.size
                songCount to totalMinutes
            }

            val scope = rememberCoroutineScope()
            val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600
            val coverThumb = rawSongs.firstOrNull()?.thumb
            val albumPaletteKey = remember(albumName.value, coverThumb) {
                if (coverThumb != null) localAlbumPaletteKey(albumName.value, coverThumb.toString()) else ""
            }
            val (paletteSeed, detailColors) = rememberDetailCoverPalette(
                entityKey = "local-album:${albumName.value}",
                paletteKey = albumPaletteKey,
                imageData = coverThumb,
            )

            FullScreenDetailScaffold(
                title = albumName.value,
                identityKey = "local-album:${albumName.value}",
                coverModel = coverThumb,
                paletteSeed = paletteSeed,
                resolvedColors = detailColors,
                listState = state,
                entryId = entryId,
                scrimTransition = scrimTransition,
                onBack = { navController.popBackStackSafely() },
                fallbackIconRes = R.drawable.ic_library_link_icon_album,
                rightBarIcon = {
                    val contentColor = LocalContentColor.current
                    TitleBarGlassMenu(
                        expanded = menuOpen.value,
                        onExpand = { menuOpen.value = true },
                        onDismiss = { menuOpen.value = false },
                        triggerIcon = Icons.Rounded.MoreHoriz,
                        modifier = Modifier.padding(end = 10.dp),
                        contentColor = contentColor,
                        idleIconTint = contentColor,
                    ) {
                        DetailSortMenuItems(
                            sortOptions = listOf(
                                SettingsLibrary.AlbumDetailSortEnum.DEFAULT.ordinal to stringResource(id = R.string.list_sort_by_track_number),
                                SettingsLibrary.AlbumDetailSortEnum.NAME.ordinal to stringResource(id = R.string.normal_button_sort_by_name),
                            ),
                            selectedSort = SettingsLibrary.AlbumDetailSort,
                            onSelectSort = { SettingsLibrary.AlbumDetailSort = it },
                            descending = SettingsLibrary.AlbumDetailDescending,
                            onSelectDescending = { SettingsLibrary.AlbumDetailDescending = it },
                        )
                    }
                },
                overlayContent = {
                    if (showIndexBar) {
                        MochiIndexBar(
                            labels = indexedResult.labels,
                            onSelect = { idx ->
                                val target = indexedResult.firstItemIndices.getOrNull(idx) ?: return@MochiIndexBar
                                scope.launch {
                                    state.scrollToIndexedItem(2 + target, topBarHeightPx)
                                }
                            },
                            accentColor = LocalContentColor.current,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(top = 54.dp, bottom = 110.dp, end = 2.dp),
                        )
                    }
                },
                heroOverlayContent = { colors, _, _ ->
                    val contentColor = LocalContentColor.current
                    DetailHeroTitle(title = albumName.value)

                    if (mainArtistsName.value.isNotBlank()) {
                        Text(
                            text = mainArtistsName.value,
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            color = colors.secondaryTextColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    val songUnit = stringResource(id = R.string.online_playlists_song_unit)
                    Spacer(Modifier.height(5.dp))
                    DetailHeroMetaLine(
                        text = "$songCount $songUnit · ALBUM",
                        colors = colors,
                    )

                    CompactPlayActionRow(
                        foregroundColor = contentColor,
                        playEnabled = songs.isNotEmpty(),
                        onShuffle = {
                            if (songs.isNotEmpty()) {
                                MediaController.mediaControl?.shuffleModeEnabled = true
                                scope.launch(Dispatchers.IO) {
                                    MediaController.prepare(songs.random(), songs)
                                }
                            }
                        },
                        onPlayAll = {
                            if (songs.isNotEmpty()) {
                                MediaController.mediaControl?.shuffleModeEnabled = false
                                scope.launch(Dispatchers.IO) {
                                    MediaController.prepare(songs.first(), songs)
                                }
                            }
                        },
                        playPillContainerColor = colors.playPillBg,
                        playPillContentColor = colors.playPillFg,
                        roundContainerColor = colors.roundButtonBg,
                        roundIconTint = colors.roundButtonFg,
                        roundBorderColor = colors.roundButtonBorder,
                        modifier = Modifier.padding(top = 14.dp, bottom = 14.dp),
                    )
                },
                listContent = { colors, _ ->
                    item("TopDivider") {
                        DetailTintedDivider(colors = colors)
                    }

                    itemsIndexed(
                        songs,
                        key = { _, music -> music },
                        contentType = { _, _ -> "AlbumInfo_item" }
                    ) { index, music ->
                        key(music) {
                            Box(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) {
                                if (isWideScreen) {
                                    DetailSongRowWide(music = music) {
                                        scope.launch(Dispatchers.IO) {
                                            MediaController.prepare(music, songs)
                                        }
                                    }
                                } else {
                                    AlbumTrackRow(
                                        music = music,
                                        trackNumber = music.trackNumber,
                                        mainArtists = mainArtists.value
                                    ) {
                                        scope.launch(Dispatchers.IO) {
                                            MediaController.prepare(music, songs)
                                        }
                                    }
                                }
                            }
                        }

                        key(index) {
                            if (index < songs.size - 1) {
                                DetailTintedDivider(
                                    colors = colors,
                                    startPadding = if (isWideScreen) 88.dp else 50.dp,
                                    endPadding = 16.dp,
                                )
                            }
                        }
                    }

                    item("BottomDivider") {
                        DetailTintedDivider(colors = colors)
                    }

                    item("AlbumInfo_others") {
                        val footerColor = rememberBackdropSecondaryTextStyle(
                            defaultColor = LocalContentColor.current.copy(alpha = 0.4f)
                        ).color
                        Text(
                            text = stringResource(
                                id = R.string.page_library_album_info_others,
                                songCount,
                                totalMinutes
                            ),
                            fontSize = 15.sp,
                            color = footerColor,
                            modifier = Modifier
                                .padding(horizontal = 18.dp)
                                .padding(top = 18.dp)
                        )
                    }

                    item("navbar") {
                        Spacer(modifier = Modifier.navigationBarsHeight(134.dp))
                    }
                },
            )
        }
    }

/**
 * 通用动作按钮（图标 + 文案，等宽摆放）。
 *
 * [contentColor] / [containerColor] 默认 null → 保持原观感（主题红字 + 浅/深灰 25% 底）。
 * 页面底色不是主题色的场景（如在线专辑详情的封面色底）传自身文字色与低透明度底色，
 * 避免红字压彩色底发脏。
 */
@Composable
fun NormalButton(
    icon: Painter,
    label: String,
    modifier: Modifier = Modifier,
    contentColor: Color? = null,
    containerColor: Color? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    val tint = contentColor ?: MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .background(
                color = containerColor
                    ?: (Color.LightGray withNight Color.DarkGray).copy(alpha = 0.25f),
                shape = shape
            )
            .clip(shape)
            .clickable(onClick = onClick)
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = tint,
            fontWeight = FontWeight.Medium,
            fontSize = 17.sp
        )
    }
}

/**
 * 专辑页面的横向分割线
 */
@Composable
private fun AlbumDivider(modifier: Modifier = Modifier) =
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 16.dp)
            .alpha(0.2f)
            .height(0.5.dp)
            .background(Color.Black withNight Color.White)
    )