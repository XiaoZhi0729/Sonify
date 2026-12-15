package yos.music.player.ui.widgets.basic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import yos.music.player.data.libraries.BottomBarTabId
import io.github.neoruaa.glasmio.icons.GlasmioIconResolver
import io.github.neoruaa.glasmio.icons.LocalGlasmioIconResolver
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import yos.music.player.R
import yos.music.player.ui.navigation.HouseId

internal fun houseSfSymbol(house: HouseId): SfSymbol = when (house) {
    HouseId.Home -> SfSymbol.House
    HouseId.Favorites -> SfSymbol.Heart
    HouseId.Library -> SfSymbol.MusicNoteList
    HouseId.Gallery -> SfSymbol.MusicNoteSquareStackFilled
    HouseId.Search -> SfSymbol.Search
}

internal val BottomBarTabId.labelRes: Int get() = when (this) {
    BottomBarTabId.Home -> R.string.page_home_title
    BottomBarTabId.Favorites -> R.string.page_favorites_title
    BottomBarTabId.Library -> R.string.page_library_title
    BottomBarTabId.Gallery -> R.string.tab_music_gallery
    BottomBarTabId.Search -> R.string.page_search_title
}

internal val BottomBarTabId.iconRes: Int get() = when (this) {
    BottomBarTabId.Home -> R.drawable.ic_uitabbar_home
    BottomBarTabId.Favorites -> R.drawable.ic_uitabbar_favorites
    BottomBarTabId.Library -> R.drawable.ic_uitabbar_library
    BottomBarTabId.Gallery -> R.drawable.ic_uitabbar_gallery
    BottomBarTabId.Search -> R.drawable.ic_uitabbar_search
}

// 手机、平板和设置预览共用同一份本地化标签和图标。
@Composable
internal fun rememberHouseNavItems(): Map<HouseId, NavItem> {
    val resources = LocalResources.current
    return remember(resources, LocalConfiguration.current) {
        HouseId.entries.associateWith { house ->
            NavItem(resources.getString(house.tabId.labelRes), house.tabId.iconRes)
        }
    }
}

internal fun Map<HouseId, NavItem>.houseGlasmioTabItem(house: HouseId): GlasmioTabItem<HouseId> {
    val label = getValue(house).label
    return GlasmioTabItem(
        key = house,
        label = label,
        symbol = houseSfSymbol(house),
        contentDescription = label,
    )
}

/**
 * 将 Glasmio 导航栏 / 顶部 Tab 栏的主 Tab 符号无损映射回 Sonify 原生矢量图标（D6/D9），
 * 其余系统符号（如 `sidebar.left`、展开箭头等）返回 null 交由 Glasmio 内置 SFCompose 矢量渲染。
 */
@Composable
fun ProvideSonifyNavigationIcons(
    content: @Composable () -> Unit,
) {
    val homeIcon = ImageVector.vectorResource(BottomBarTabId.Home.iconRes)
    val favoritesIcon = ImageVector.vectorResource(BottomBarTabId.Favorites.iconRes)
    val libraryIcon = ImageVector.vectorResource(BottomBarTabId.Library.iconRes)
    val galleryIcon = ImageVector.vectorResource(BottomBarTabId.Gallery.iconRes)
    val searchIcon = ImageVector.vectorResource(BottomBarTabId.Search.iconRes)
    val resolver = remember(homeIcon, favoritesIcon, libraryIcon, galleryIcon, searchIcon) {
        GlasmioIconResolver { systemName ->
            when (systemName) {
                SfSymbol.House.systemName,
                SfSymbol.HouseFilled.systemName -> homeIcon
                SfSymbol.Heart.systemName -> favoritesIcon
                SfSymbol.MusicNoteList.systemName -> libraryIcon
                SfSymbol.MusicNoteSquareStackFilled.systemName -> galleryIcon
                SfSymbol.Search.systemName -> searchIcon
                else -> null
            }
        }
    }
    CompositionLocalProvider(LocalGlasmioIconResolver provides resolver) {
        content()
    }
}
