package yos.music.player.ui.pages.library

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary.LibraryListSortEnum
import yos.music.player.ui.widgets.dropdown.GlassSelectionMenuItem
import yos.music.player.ui.widgets.dropdown.GlassSelectionMenuButton
import yos.music.player.ui.widgets.mochi.AlphabetIndex
import yos.music.player.ui.widgets.mochi.IndexedListResult

@Immutable
data class LibraryMenuAction(
    val text: String,
    val onClick: () -> Unit,
)

/**
 * 资料库列表页统一的右上角「⋯」玻璃排序菜单。
 *
 * - 支持可选 [leadingAction]（如「我的在线歌单」顶部的「新建歌单」入口）；
 * - 排序维度包含「默认」「名称」及可选的「歌曲数量」，后接「升序 / 降序」。
 */
@Composable
fun LibrarySortMenuButton(
    selectedSort: () -> Int,
    onSelectSort: (Int) -> Unit,
    descending: () -> Boolean,
    onSelectDescending: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supportsSongCount: Boolean = true,
    leadingAction: LibraryMenuAction? = null,
) {
    val expanded = remember { mutableStateOf(false) }
    val items = buildList {
        leadingAction?.let { action ->
            add(
                GlassSelectionMenuItem(
                    title = action.text,
                    onClick = { action.onClick() },
                )
            )
        }
        add(
            GlassSelectionMenuItem(
                title = stringResource(id = R.string.list_sort_default),
                checked = selectedSort() == LibraryListSortEnum.DEFAULT.ordinal,
            ) { onSelectSort(LibraryListSortEnum.DEFAULT.ordinal) }
        )
        add(
            GlassSelectionMenuItem(
                title = stringResource(id = R.string.normal_button_sort_by_name),
                checked = selectedSort() == LibraryListSortEnum.NAME.ordinal,
            ) { onSelectSort(LibraryListSortEnum.NAME.ordinal) }
        )
        if (supportsSongCount) {
            add(
                GlassSelectionMenuItem(
                    title = stringResource(id = R.string.list_sort_by_song_count),
                    checked = selectedSort() == LibraryListSortEnum.SONG_COUNT.ordinal,
                ) { onSelectSort(LibraryListSortEnum.SONG_COUNT.ordinal) }
            )
        }
        add(
            GlassSelectionMenuItem(
                title = stringResource(id = R.string.normal_button_sort_ascending),
                checked = !descending(),
            ) { onSelectDescending(false) }
        )
        add(
            GlassSelectionMenuItem(
                title = stringResource(id = R.string.normal_button_sort_descending),
                checked = descending(),
            ) { onSelectDescending(true) }
        )
    }

    GlassSelectionMenuButton(
        expanded = expanded.value,
        onExpand = { expanded.value = true },
        onDismiss = { expanded.value = false },
        items = items,
        modifier = modifier.padding(end = 10.dp),
    )
}

/**
 * 详情页（在线歌单/本地&在线专辑）通用的排序菜单项，供右上角「⋯」菜单复用。
 */
@Composable
fun detailSortMenuItems(
    sortOptions: List<Pair<Int, String>>,
    selectedSort: Int,
    onSelectSort: (Int) -> Unit,
    descending: Boolean,
    onSelectDescending: (Boolean) -> Unit,
): List<GlassSelectionMenuItem> {
    val ascending = stringResource(id = R.string.normal_button_sort_ascending)
    val descendingLabel = stringResource(id = R.string.normal_button_sort_descending)
    return buildList {
        sortOptions.forEach { (ordinal, label) ->
            add(
                GlassSelectionMenuItem(
                    title = label,
                    checked = selectedSort == ordinal,
                ) { onSelectSort(ordinal) }
            )
        }
        add(
            GlassSelectionMenuItem(
                title = ascending,
                checked = !descending,
            ) { onSelectDescending(false) }
        )
        add(
            GlassSelectionMenuItem(
                title = descendingLabel,
                checked = descending,
            ) { onSelectDescending(true) }
        )
    }
}

/**
 * 对任意列表执行「按某名称键多语言排序 + 生成字母索引（搜索态或分组不足 2 时隐藏索引）」。
 */
fun <T> buildAlphabetIndexedItems(
    items: List<T>,
    descending: Boolean,
    isSearching: Boolean,
    keySelector: (T) -> String,
): IndexedListResult<T> {
    if (items.isEmpty()) return IndexedListResult(emptyList(), emptyList(), emptyList())
    val result = AlphabetIndex.build(
        items = items,
        descending = descending,
        nameSelector = keySelector,
    )
    return if (isSearching || result.labels.size < 2) {
        IndexedListResult(result.sortedItems, emptyList(), emptyList())
    } else {
        result
    }
}

/**
 * 统一的列表排序与字母索引生成函数：
 * 仅当 [sortOrdinal] == [LibraryListSortEnum.NAME] 且 [isSearching] == false 时计算字母索引，
 * 若去重后的首字母分组不足 2 个则返回空索引（隐藏索引条）。
 */
fun <T> sortAndIndexLibraryItems(
    items: List<T>,
    sortOrdinal: Int,
    descending: Boolean,
    isSearching: Boolean,
    nameSelector: (T) -> String,
    songCountSelector: ((T) -> Int)? = null,
): IndexedListResult<T> {
    if (items.isEmpty()) return IndexedListResult(emptyList(), emptyList(), emptyList())

    return when (sortOrdinal) {
        LibraryListSortEnum.NAME.ordinal -> {
            buildAlphabetIndexedItems(
                items = items,
                descending = descending,
                isSearching = isSearching,
                keySelector = nameSelector,
            )
        }

        LibraryListSortEnum.SONG_COUNT.ordinal -> {
            val comparator = compareBy<T> { songCountSelector?.invoke(it) ?: 0 }
                .thenBy { AlphabetIndex.sortKeyOf(nameSelector(it)) }
            val sorted = if (descending) {
                items.sortedWith(comparator.reversed())
            } else {
                items.sortedWith(comparator)
            }
            IndexedListResult(sorted, emptyList(), emptyList())
        }

        else -> {
            val sorted = if (descending) items.asReversed() else items
            IndexedListResult(sorted, emptyList(), emptyList())
        }
    }
}
