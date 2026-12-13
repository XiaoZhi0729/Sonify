package yos.music.player.ui.pages.settings.performance.userinterface

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.HomeLayoutLogic
import yos.music.player.data.libraries.HomeLayoutStore
import yos.music.player.data.libraries.LibraryDisplayMode
import yos.music.player.data.libraries.LibraryLayoutLogic
import yos.music.player.data.libraries.LibraryLayoutStore
import yos.music.player.data.libraries.LibrarySectionId
import yos.music.player.data.libraries.LocalLibraryLayoutLogic
import yos.music.player.data.libraries.LocalLibraryLayoutStore
import yos.music.player.data.libraries.LocalLibrarySectionId
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.UI
import yos.music.player.ui.navigation.popBackStackSafely
import yos.music.player.ui.pages.discovery.HomeEditDragHolder
import yos.music.player.ui.pages.discovery.SectionEditEntry
import yos.music.player.ui.pages.discovery.homeEditDragGesture
import yos.music.player.ui.pages.discovery.homeEditItems
import yos.music.player.ui.pages.discovery.homeEditKey
import yos.music.player.ui.pages.discovery.sectionEditItems
import yos.music.player.ui.pages.settings.GroupSpacer
import yos.music.player.ui.pages.settings.GroupSpacerMedium
import yos.music.player.ui.pages.settings.LabelItem
import yos.music.player.ui.pages.settings.ListHeader
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.pages.settings.SwitchItem
import yos.music.player.ui.theme.AppAccentColors
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.mochi.MochiSegmentedControl
import yos.music.player.ui.widgets.mochi.mochiPressDeform

/**
 * 三合一自定义布局页签枚举（底栏 / 主页 / 资料库）。
 */
enum class LayoutCustomTab(val key: String) {
    BOTTOM_BAR("bottom_bar"),
    HOME("home"),
    LIBRARY("library");

    companion object {
        fun fromKey(key: String?): LayoutCustomTab =
            entries.firstOrNull { it.key == key } ?: BOTTOM_BAR
    }
}

/**
 * 资料库自定义子页签（在线音乐 / 本地音乐）。
 */
enum class LibraryCustomSource(val key: String) {
    ONLINE("online"),
    LOCAL("local");

    companion object {
        fun fromKey(key: String?): LibraryCustomSource =
            entries.firstOrNull { it.key == key } ?: ONLINE
    }
}

/**
 * 按 NavBackStackEntry.id 隔离记录每个「自定义布局」页面实例当前所在的页签，
 * 供 MainActivity 精确判断仅在当前焦点栈顶处于「底栏」页签时隐藏全局真底栏，
 * 避免多 Tab 并存或传统路由跳转时出现状态串台。
 */
@Stable
object LayoutCustomizationTabState {
    private val tabsByEntryId = mutableStateMapOf<String, LayoutCustomTab>()

    fun set(entryId: String, tab: LayoutCustomTab) {
        tabsByEntryId[entryId] = tab
    }

    fun clear(entryId: String) {
        tabsByEntryId.remove(entryId)
    }

    fun shouldHideBottomBar(route: String?, entryId: String?): Boolean {
        if (route == null) return false
        val isLayoutRoute = route == UI.Settings.LayoutCustomizationPattern ||
            route == UI.Settings.BottomBarSetting ||
            route == UI.Settings.HomeLayoutSetting ||
            route == UI.Settings.LibraryLayoutSetting
        if (!isLayoutRoute) return false
        val activeTab = entryId?.let { tabsByEntryId[it] }
            ?: when (route) {
                UI.Settings.HomeLayoutSetting -> LayoutCustomTab.HOME
                UI.Settings.LibraryLayoutSetting -> LayoutCustomTab.LIBRARY
                else -> LayoutCustomTab.BOTTOM_BAR
            }
        return activeTab == LayoutCustomTab.BOTTOM_BAR
    }
}

/**
 * 统一的「自定义布局」页面：顶部 MochiSegmentedControl 在 底栏 | 主页 | 资料库 之间切换，
 * 资料库下支持在「在线音乐 / 本地音乐」之间切换并分别调节板块顺序、显隐及顶部卡片顺序。
 */
@Composable
fun LayoutCustomizationSetting(
    navController: NavController,
    initialTab: LayoutCustomTab = LayoutCustomTab.BOTTOM_BAR,
    initialLibrarySource: LibraryCustomSource = LibraryCustomSource.ONLINE,
    entryId: String = "default",
) {
    val context = LocalContext.current
    val displayMode = SettingsLibrary.libraryDisplayMode
    val showOnlineLibrary = displayMode.showsOnline
    var activeTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var librarySource by rememberSaveable(initialLibrarySource) { mutableStateOf(initialLibrarySource) }
    val effectiveLibrarySource = when (displayMode) {
        LibraryDisplayMode.BOTH -> librarySource
        LibraryDisplayMode.ONLINE_ONLY -> LibraryCustomSource.ONLINE
        LibraryDisplayMode.LOCAL_ONLY -> LibraryCustomSource.LOCAL
    }

    LaunchedEffect(entryId, activeTab) {
        LayoutCustomizationTabState.set(entryId, activeTab)
    }
    DisposableEffect(entryId) {
        onDispose {
            LayoutCustomizationTabState.clear(entryId)
        }
    }

    val homeLayout by HomeLayoutStore.sections
    val homeKeys = remember(homeLayout) { homeLayout.map { homeEditKey(it.id) } }
    val isHomeDefault = homeLayout == HomeLayoutLogic.default()

    val onlineLibraryLayout by LibraryLayoutStore.sections
    val onlineHeroCards by LibraryLayoutStore.heroCards
    val onlineLibraryKeys = remember(onlineLibraryLayout) { onlineLibraryLayout.map { homeEditKey(it.id) } }
    val isOnlineLibraryDefault =
        onlineLibraryLayout == LibraryLayoutLogic.default() &&
            onlineHeroCards == LibraryLayoutLogic.defaultHeroCards()

    val localLibraryLayout by LocalLibraryLayoutStore.sections
    val localHeroCards by LocalLibraryLayoutStore.heroCards
    val localLibraryKeys = remember(localLibraryLayout) { localLibraryLayout.map { homeEditKey(it.id) } }
    val isLocalLibraryDefault =
        localLibraryLayout == LocalLibraryLayoutLogic.default() &&
            localHeroCards == LocalLibraryLayoutLogic.defaultHeroCards()

    val listState = rememberLazyListState()
    val dragHolder = remember { HomeEditDragHolder() }
    val resetAnimating = remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    // 切换主页签或资料库子页签时重置滚动与拖拽状态，防止偏移/拖拽句柄串台
    LaunchedEffect(activeTab, effectiveLibrarySource) {
        dragHolder.clear()
        resetAnimating.value = false
        showResetConfirm = false
        listState.scrollToItem(0)
    }

    LaunchedEffect(resetAnimating.value, activeTab, effectiveLibrarySource) {
        if (resetAnimating.value) {
            val itemCount = when (activeTab) {
                LayoutCustomTab.LIBRARY -> when (effectiveLibrarySource) {
                    LibraryCustomSource.ONLINE -> LibrarySectionId.entries.size
                    LibraryCustomSource.LOCAL -> LocalLibrarySectionId.entries.size
                }
                else -> 5
            }
            delay(30L * itemCount + 320L)
            resetAnimating.value = false
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(dragHolder.latched) {
        if (!dragHolder.latched && dragHolder.geometry != null) {
            delay(800)
            dragHolder.clear()
        }
    }

    val activeKeys = when (activeTab) {
        LayoutCustomTab.BOTTOM_BAR -> emptyList()
        LayoutCustomTab.HOME -> homeKeys
        LayoutCustomTab.LIBRARY -> when (effectiveLibrarySource) {
            LibraryCustomSource.ONLINE -> onlineLibraryKeys
            LibraryCustomSource.LOCAL -> localLibraryKeys
        }
    }

    val tabLabels = listOf(
        stringResource(id = R.string.settings_performance_ui_customize_tab_bottom_bar),
        stringResource(id = R.string.settings_performance_ui_customize_tab_home),
        stringResource(id = R.string.settings_performance_ui_customize_tab_library),
    )

    SettingBackground {
        Box(
            Modifier
                .fillMaxSize()
                .homeEditDragGesture(
                    enabled = activeTab != LayoutCustomTab.BOTTOM_BAR && !resetAnimating.value,
                    listState = listState,
                    dragHolder = dragHolder,
                    allKeys = activeKeys,
                    onCommit = { from, to ->
                        when (activeTab) {
                            LayoutCustomTab.HOME -> HomeLayoutStore.update(
                                HomeLayoutLogic.dragCommit(HomeLayoutStore.sections.value, from, to)
                            )
                            LayoutCustomTab.LIBRARY -> when (effectiveLibrarySource) {
                                LibraryCustomSource.ONLINE -> LibraryLayoutStore.update(
                                    LibraryLayoutLogic.dragCommit(LibraryLayoutStore.sections.value, from, to)
                                )
                                LibraryCustomSource.LOCAL -> LocalLibraryLayoutStore.update(
                                    LocalLibraryLayoutLogic.dragCommit(LocalLibraryLayoutStore.sections.value, from, to)
                                )
                            }
                            LayoutCustomTab.BOTTOM_BAR -> Unit
                        }
                    }
                )
        ) {
            if (showResetConfirm && activeTab != LayoutCustomTab.BOTTOM_BAR) {
                val resetTitleRes = if (activeTab == LayoutCustomTab.HOME) {
                    R.string.home_edit_reset_title
                } else {
                    R.string.library_edit_reset_title
                }
                SonifyDialog(
                    title = stringResource(id = resetTitleRes),
                    message = stringResource(id = R.string.home_edit_reset_message),
                    onDismissRequest = { showResetConfirm = false },
                    positiveContent = stringResource(id = R.string.home_edit_reset_confirm),
                    onPositive = {
                        showResetConfirm = false
                        Vibrator.click(context)
                        resetAnimating.value = true
                        when (activeTab) {
                            LayoutCustomTab.HOME -> HomeLayoutStore.reset()
                            LayoutCustomTab.LIBRARY -> when (effectiveLibrarySource) {
                                LibraryCustomSource.ONLINE -> LibraryLayoutStore.reset()
                                LibraryCustomSource.LOCAL -> LocalLibraryLayoutStore.reset()
                            }
                            LayoutCustomTab.BOTTOM_BAR -> Unit
                        }
                    },
                    negativeContent = stringResource(id = R.string.common_cancel),
                    onNegative = { showResetConfirm = false },
                    dismissOnClickOutside = true,
                    dismissOnBackPress = true
                )
            }

            Title(
                title = stringResource(id = R.string.settings_performance_ui_customize_title),
                onBack = { navController.popBackStackSafely() },
                titleHorizontalPadding = 34.5.dp,
                listState = listState,
            ) {
                item("tab_switcher") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        GroupSpacerMedium()
                        MochiSegmentedControl(
                            selectedIndex = activeTab.ordinal,
                            onSelect = { index ->
                                LayoutCustomTab.entries.getOrNull(index)?.let {
                                    activeTab = it
                                }
                            },
                            items = tabLabels,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                when (activeTab) {
                    LayoutCustomTab.BOTTOM_BAR -> {
                        item("bottom_bar") {
                            BottomBarSettingContent()
                        }
                    }

                    LayoutCustomTab.HOME -> {
                        item("home_top_spacer") {
                            GroupSpacerMedium()
                        }

                        homeEditItems(
                            layout = homeLayout,
                            listState = listState,
                            dragHolder = dragHolder,
                            resetAnimating = resetAnimating.value,
                            onToggle = { id ->
                                Vibrator.click(context)
                                HomeLayoutStore.toggle(id)
                            }
                        )

                        item("home_reset_footer") {
                            Column {
                                GroupSpacer()
                                RoundColumn {
                                    LabelItem(
                                        title = stringResource(id = R.string.bottom_bar_setting_reset),
                                        superLink = true,
                                        enabled = !isHomeDefault && !dragHolder.active && !resetAnimating.value
                                    ) {
                                        Vibrator.click(context)
                                        showResetConfirm = true
                                    }
                                }
                                GroupSpacer()
                            }
                        }
                    }

                    LayoutCustomTab.LIBRARY -> {
                        if (displayMode.showsSwitcher) {
                            item("library_source_switcher") {
                                LibrarySourcePillSwitcher(
                                    selected = effectiveLibrarySource,
                                    onSelect = { next ->
                                        if (next != librarySource) {
                                            Vibrator.click(context)
                                            librarySource = next
                                        }
                                    }
                                )
                            }
                        }

                        item("library_top_spacer") {
                            GroupSpacerMedium()
                        }

                        when (effectiveLibrarySource) {
                            LibraryCustomSource.ONLINE -> {
                                sectionEditItems(
                                    layout = onlineLibraryLayout.map { SectionEditEntry(it.id, it.visible) },
                                    listState = listState,
                                    dragHolder = dragHolder,
                                    resetAnimating = resetAnimating.value,
                                    titleFor = { id ->
                                        LibrarySectionId.fromKey(id)?.let { librarySectionTitle(it) } ?: id
                                    },
                                    onToggle = { id ->
                                        LibrarySectionId.fromKey(id)?.let {
                                            Vibrator.click(context)
                                            LibraryLayoutStore.toggle(it)
                                        }
                                    }
                                )

                                val isOnlineHeroVisible = onlineLibraryLayout.any {
                                    it.id == LibrarySectionId.HeroWidgets.key && it.visible
                                }
                                if (isOnlineHeroVisible) {
                                    item("online_hero_cards_order") {
                                        Column {
                                            GroupSpacer()
                                            ListHeader(
                                                content = stringResource(id = R.string.library_hero_cards_order_header)
                                            )
                                            HeroCardReorderList(
                                                items = onlineHeroCards.map { card ->
                                                    HeroCardOrderItem(
                                                        id = card.key,
                                                        title = onlineHeroCardTitle(card)
                                                    )
                                                },
                                                resetKey = LibraryCustomSource.ONLINE,
                                                enabled = !dragHolder.active && !resetAnimating.value,
                                                onReorder = { from, to ->
                                                    LibraryLayoutStore.reorderHeroCards(from, to)
                                                }
                                            )
                                        }
                                    }
                                }

                                item("online_library_reset_footer") {
                                    Column {
                                        GroupSpacer()
                                        RoundColumn {
                                            LabelItem(
                                                title = stringResource(id = R.string.bottom_bar_setting_reset),
                                                superLink = true,
                                                enabled = !isOnlineLibraryDefault && !dragHolder.active && !resetAnimating.value
                                            ) {
                                                Vibrator.click(context)
                                                showResetConfirm = true
                                            }
                                        }
                                        GroupSpacer()
                                    }
                                }
                            }

                            LibraryCustomSource.LOCAL -> {
                                if (showOnlineLibrary) {
                                    item("local_library_sync_switch") {
                                        Column {
                                            RoundColumn {
                                                SwitchItem(
                                                    title = stringResource(id = R.string.library_local_sync_online_title),
                                                    desc = stringResource(id = R.string.library_local_sync_online_desc),
                                                    onClick = {
                                                        LocalLibraryLayoutStore.setSyncWithOnline(
                                                            !LocalLibraryLayoutStore.syncWithOnline.value
                                                        )
                                                    },
                                                    checkedLambda = {
                                                        LocalLibraryLayoutStore.syncWithOnline.value
                                                    }
                                                )
                                            }
                                            GroupSpacer()
                                        }
                                    }
                                }

                                sectionEditItems(
                                    layout = localLibraryLayout.map { SectionEditEntry(it.id, it.visible) },
                                    listState = listState,
                                    dragHolder = dragHolder,
                                    resetAnimating = resetAnimating.value,
                                    titleFor = { id ->
                                        LocalLibrarySectionId.fromKey(id)?.let { localLibrarySectionTitle(it) } ?: id
                                    },
                                    onToggle = { id ->
                                        LocalLibrarySectionId.fromKey(id)?.let {
                                            Vibrator.click(context)
                                            LocalLibraryLayoutStore.toggle(it)
                                        }
                                    }
                                )

                                val isLocalHeroVisible = localLibraryLayout.any {
                                    it.id == LocalLibrarySectionId.HeroWidgets.key && it.visible
                                }
                                if (isLocalHeroVisible) {
                                    item("local_hero_cards_order") {
                                        Column {
                                            GroupSpacer()
                                            ListHeader(
                                                content = stringResource(id = R.string.library_hero_cards_order_header)
                                            )
                                            HeroCardReorderList(
                                                items = localHeroCards.map { card ->
                                                    HeroCardOrderItem(
                                                        id = card.key,
                                                        title = localHeroCardTitle(card)
                                                    )
                                                },
                                                resetKey = LibraryCustomSource.LOCAL,
                                                enabled = !dragHolder.active && !resetAnimating.value,
                                                onReorder = { from, to ->
                                                    LocalLibraryLayoutStore.reorderHeroCards(from, to)
                                                }
                                            )
                                        }
                                    }
                                }

                                item("local_library_reset_footer") {
                                    Column {
                                        GroupSpacer()
                                        RoundColumn {
                                            LabelItem(
                                                title = stringResource(id = R.string.bottom_bar_setting_reset),
                                                superLink = true,
                                                enabled = !isLocalLibraryDefault && !dragHolder.active && !resetAnimating.value
                                            ) {
                                                Vibrator.click(context)
                                                showResetConfirm = true
                                            }
                                        }
                                        GroupSpacer()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 资料库自定义页的二级轻量胶囊切换（在线音乐 / 本地音乐），
 * 与主分段选择器在视觉层级上清晰区隔，遵循 Sonify Apple 风格中性/强调配色。
 */
@Composable
private fun LibrarySourcePillSwitcher(
    selected: LibraryCustomSource,
    onSelect: (LibraryCustomSource) -> Unit,
) {
    val isDark = isFlamingoInDarkMode()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = AppAccentColors.onPrimaryFor(primary)
    val onBackground = MaterialTheme.colorScheme.onBackground
    val unselectedBg = onBackground.copy(alpha = if (isDark) 0.11f else 0.08f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryCustomSource.entries.forEach { source ->
                val isSelected = source == selected
                val bg by animateColorAsState(
                    targetValue = if (isSelected) primary else unselectedBg,
                    animationSpec = tween(durationMillis = 180),
                    label = "libSourcePillBg_${source.key}"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) onPrimary else onBackground.copy(alpha = 0.85f),
                    animationSpec = tween(durationMillis = 180),
                    label = "libSourcePillFg_${source.key}"
                )
                val label = stringResource(
                    id = when (source) {
                        LibraryCustomSource.ONLINE -> R.string.library_tab_online
                        LibraryCustomSource.LOCAL -> R.string.library_tab_local
                    }
                )
                Box(
                    modifier = Modifier
                        .mochiPressDeform(scale = 0.96f, follow = 1.dp)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .semantics {
                            role = Role.Tab
                            this.selected = isSelected
                        }
                        .clickable { onSelect(source) }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
