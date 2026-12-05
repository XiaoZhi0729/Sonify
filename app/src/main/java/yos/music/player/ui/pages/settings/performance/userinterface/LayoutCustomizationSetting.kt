package yos.music.player.ui.pages.settings.performance.userinterface

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import yos.music.player.R
import yos.music.player.code.utils.others.Vibrator
import yos.music.player.data.libraries.HomeLayoutLogic
import yos.music.player.data.libraries.HomeLayoutStore
import yos.music.player.data.libraries.LibraryLayoutLogic
import yos.music.player.data.libraries.LibraryLayoutStore
import yos.music.player.data.libraries.LibrarySectionId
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
import yos.music.player.ui.pages.settings.SettingBackground
import yos.music.player.ui.widgets.basic.RoundColumn
import yos.music.player.ui.widgets.basic.SonifyDialog
import yos.music.player.ui.widgets.basic.Title
import yos.music.player.ui.widgets.mochi.MochiSegmentedControl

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
 * 将原本分散的三个同构编辑器收拢进同一处完成。
 */
@Composable
fun LayoutCustomizationSetting(
    navController: NavController,
    initialTab: LayoutCustomTab = LayoutCustomTab.BOTTOM_BAR,
    entryId: String = "default",
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }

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

    val libraryLayout by LibraryLayoutStore.sections
    val libraryKeys = remember(libraryLayout) { libraryLayout.map { homeEditKey(it.id) } }
    val isLibraryDefault = libraryLayout == LibraryLayoutLogic.default()

    val listState = rememberLazyListState()
    val dragHolder = remember { HomeEditDragHolder() }
    val resetAnimating = remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    // 切换页签时重置滚动与拖拽状态，防止上一页签的偏移/拖拽句柄串台
    LaunchedEffect(activeTab) {
        dragHolder.clear()
        resetAnimating.value = false
        showResetConfirm = false
        listState.scrollToItem(0)
    }

    LaunchedEffect(resetAnimating.value, activeTab) {
        if (resetAnimating.value) {
            val itemCount = if (activeTab == LayoutCustomTab.LIBRARY) {
                LibrarySectionId.entries.size
            } else {
                5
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
        LayoutCustomTab.LIBRARY -> libraryKeys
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
                            LayoutCustomTab.LIBRARY -> LibraryLayoutStore.update(
                                LibraryLayoutLogic.dragCommit(LibraryLayoutStore.sections.value, from, to)
                            )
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
                        if (activeTab == LayoutCustomTab.HOME) {
                            HomeLayoutStore.reset()
                        } else {
                            LibraryLayoutStore.reset()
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
                        item("library_top_spacer") {
                            GroupSpacerMedium()
                        }

                        sectionEditItems(
                            layout = libraryLayout.map { SectionEditEntry(it.id, it.visible) },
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

                        item("library_reset_footer") {
                            Column {
                                GroupSpacer()
                                RoundColumn {
                                    LabelItem(
                                        title = stringResource(id = R.string.bottom_bar_setting_reset),
                                        superLink = true,
                                        enabled = !isLibraryDefault && !dragHolder.active && !resetAnimating.value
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
