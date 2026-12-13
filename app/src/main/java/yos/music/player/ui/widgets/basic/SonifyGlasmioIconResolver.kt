package yos.music.player.ui.widgets.basic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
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
    HouseId.Search -> SfSymbol.Search
}

internal fun houseGlasmioTabItem(
    house: HouseId,
    defaultHome: String,
    defaultFavorites: String,
    defaultLibrary: String,
    defaultSearch: String,
): GlasmioTabItem<HouseId> {
    val label = when (house) {
        HouseId.Home -> defaultHome
        HouseId.Favorites -> defaultFavorites
        HouseId.Library -> defaultLibrary
        HouseId.Search -> defaultSearch
    }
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
    val homeIcon = ImageVector.vectorResource(R.drawable.ic_uitabbar_home)
    val favoritesIcon = ImageVector.vectorResource(R.drawable.ic_uitabbar_favorites)
    val libraryIcon = ImageVector.vectorResource(R.drawable.ic_uitabbar_library)
    val searchIcon = ImageVector.vectorResource(R.drawable.ic_uitabbar_search)
    val resolver = remember(homeIcon, favoritesIcon, libraryIcon, searchIcon) {
        GlasmioIconResolver { systemName ->
            when (systemName) {
                SfSymbol.House.systemName,
                SfSymbol.HouseFilled.systemName -> homeIcon
                SfSymbol.Heart.systemName -> favoritesIcon
                SfSymbol.MusicNoteList.systemName -> libraryIcon
                SfSymbol.Search.systemName -> searchIcon
                else -> null
            }
        }
    }
    CompositionLocalProvider(LocalGlasmioIconResolver provides resolver) {
        content()
    }
}
