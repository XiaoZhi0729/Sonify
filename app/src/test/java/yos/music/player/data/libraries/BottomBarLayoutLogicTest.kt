package yos.music.player.data.libraries

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底栏自定义布局纯逻辑单元测试。
 *
 * 与 [HomeLayoutLogicTest] 一样刻意硬编码 5 个底栏标签（home / favorites / library / gallery / search）
 * 以及最小可见数 2 的不变量，确保任何默认值或顺序变动都能被测试即时捕获。
 */
class BottomBarLayoutLogicTest {

    private fun ids(list: List<BottomBarTabConfig>) = list.map { it.id }
    private fun visibleIds(list: List<BottomBarTabConfig>) = list.filter { it.visible }.map { it.id }
    private fun hiddenIds(list: List<BottomBarTabConfig>) = list.filterNot { it.visible }.map { it.id }

    @Test
    fun defaultIsAllVisibleInSourceOrder() {
        val d = BottomBarLayoutLogic.default()
        assertEquals(listOf("home", "favorites", "library", "gallery", "search"), ids(d))
        assertTrue(d.all { it.visible })
        assertTrue(BottomBarLayoutLogic.isDefault(d, null))
        assertTrue(BottomBarLayoutLogic.isDefault(d, ""))
    }

    @Test
    fun normalizeDropsUnknownDedupesAndAppendsMissing() {
        val raw = listOf(
            BottomBarTabConfig("unknown_tab", true),
            BottomBarTabConfig("search", true),
            BottomBarTabConfig("search", false) // duplicate
        )
        val n = BottomBarLayoutLogic.normalize(raw)
        assertEquals(5, n.size)
        assertTrue(n.none { it.id == "unknown_tab" })
        assertEquals(1, n.count { it.id == "search" })
        assertTrue(n.first { it.id == "search" }.visible) // keep first
        assertEquals(listOf("search", "home", "favorites", "library", "gallery"), visibleIds(n))
    }

    @Test
    fun upgradesFourTabsWithoutChangingExistingOrderOrVisibility() {
        val original = listOf("home", "favorites", "library", "search").map { BottomBarTabConfig(it) }
        assertEquals(BottomBarLayoutLogic.default(), BottomBarLayoutLogic.normalize(original))
        val custom = listOf("library", "home", "search", "favorites").map { BottomBarTabConfig(it, it != "favorites") }
        val migrated = BottomBarLayoutLogic.normalize(custom)
        assertEquals(listOf("library", "home", "gallery", "search"), visibleIds(migrated))
        assertEquals(listOf("favorites"), hiddenIds(migrated))
        assertEquals(migrated, BottomBarLayoutLogic.normalize(migrated))
        assertEquals(BottomBarTabId.Gallery, BottomBarLayoutLogic.resolveLaunchTab(migrated, "gallery"))
        assertEquals(BottomBarLaunchTarget.Gallery, BottomBarLaunchTarget.fromTabId(BottomBarTabId.Gallery))
        val hidden = BottomBarLayoutLogic.toggle(migrated, BottomBarTabId.Gallery)
        assertNull(BottomBarLayoutLogic.sanitizeLaunchTabKey(hidden, "gallery"))
        assertEquals(hidden, BottomBarLayoutLogic.normalize(hidden))
    }

    @Test
    fun normalizeEmptyReturnsDefault() {
        assertEquals(BottomBarLayoutLogic.default(), BottomBarLayoutLogic.normalize(emptyList()))
    }

    @Test
    fun normalizeGroupsVisibleBeforeHidden() {
        val raw = listOf(
            BottomBarTabConfig("search", false),
            BottomBarTabConfig("library", true),
            BottomBarTabConfig("favorites", false),
            BottomBarTabConfig("home", true),
            BottomBarTabConfig("gallery", true)
        )
        val n = BottomBarLayoutLogic.normalize(raw)
        assertEquals(listOf("library", "home", "gallery"), visibleIds(n))
        assertEquals(listOf("search", "favorites"), hiddenIds(n))
    }

    @Test
    fun normalizeEnforcesMinimumTwoVisibleTabs() {
        val allHidden = listOf(
            BottomBarTabConfig("home", false),
            BottomBarTabConfig("favorites", false),
            BottomBarTabConfig("library", false),
            BottomBarTabConfig("gallery", false),
            BottomBarTabConfig("search", false)
        )
        val n1 = BottomBarLayoutLogic.normalize(allHidden)
        assertEquals(listOf("home", "favorites"), visibleIds(n1))
        assertEquals(listOf("library", "gallery", "search"), hiddenIds(n1))

        val onlyOneVisible = listOf(
            BottomBarTabConfig("home", false),
            BottomBarTabConfig("favorites", false),
            BottomBarTabConfig("library", true),
            BottomBarTabConfig("gallery", false),
            BottomBarTabConfig("search", false)
        )
        val n2 = BottomBarLayoutLogic.normalize(onlyOneVisible)
        assertEquals(listOf("library", "home"), visibleIds(n2))
        assertEquals(listOf("favorites", "gallery", "search"), hiddenIds(n2))
    }

    @Test
    fun toggleHideMovesToHiddenEndAndBlocksAtMinTwo() {
        val d = BottomBarLayoutLogic.default()
        assertTrue(BottomBarLayoutLogic.canHide(d, BottomBarTabId.Search))

        val s1 = BottomBarLayoutLogic.toggle(d, BottomBarTabId.Search)
        assertEquals(listOf("home", "favorites", "library", "gallery"), visibleIds(s1))
        assertEquals(listOf("search"), hiddenIds(s1))

        val s2 = BottomBarLayoutLogic.toggle(s1, BottomBarTabId.Favorites)
            .let { BottomBarLayoutLogic.toggle(it, BottomBarTabId.Gallery) }
        assertEquals(listOf("home", "library"), visibleIds(s2))
        assertEquals(listOf("search", "favorites", "gallery"), hiddenIds(s2))

        // At 2 visible tabs, hiding any remaining visible tab must be rejected
        assertFalse(BottomBarLayoutLogic.canHide(s2, BottomBarTabId.Home))
        assertFalse(BottomBarLayoutLogic.canHide(s2, BottomBarTabId.Library))
        assertEquals(s2, BottomBarLayoutLogic.toggle(s2, BottomBarTabId.Home))
        assertEquals(s2, BottomBarLayoutLogic.toggle(s2, BottomBarTabId.Library))
    }

    @Test
    fun toggleShowAppendsToVisibleEnd() {
        val d = BottomBarLayoutLogic.default()
        val hidden = BottomBarLayoutLogic.toggle(d, BottomBarTabId.Home)
        assertEquals(listOf("favorites", "library", "gallery", "search"), visibleIds(hidden))

        val restored = BottomBarLayoutLogic.toggle(hidden, BottomBarTabId.Home)
        assertEquals(listOf("favorites", "library", "gallery", "search", "home"), visibleIds(restored))
        assertTrue(hiddenIds(restored).isEmpty())
    }

    @Test
    fun reorderVisibleMovesWithinVisibleGroupOnly() {
        val d = BottomBarLayoutLogic.default()
        val moved = BottomBarLayoutLogic.reorderVisible(d, 0, 2)
        assertEquals(listOf("favorites", "library", "home", "gallery", "search"), visibleIds(moved))
        assertEquals(d, BottomBarLayoutLogic.reorderVisible(d, 0, 99))
        assertEquals(d, BottomBarLayoutLogic.reorderVisible(d, 1, 1))
    }

    @Test
    fun dragCommitReordersAndCrossesGroups() {
        val start = BottomBarLayoutLogic.toggle(BottomBarLayoutLogic.default(), BottomBarTabId.Search)
        val hiddenGallery = BottomBarLayoutLogic.dragCommit(start, 3, 4)
        assertEquals(listOf("home", "favorites", "library"), visibleIds(hiddenGallery))
        assertEquals(listOf("search", "gallery"), hiddenIds(hiddenGallery))
        val restored = BottomBarLayoutLogic.dragCommit(hiddenGallery, 4, 0)
        assertEquals(listOf("gallery", "home", "favorites", "library"), visibleIds(restored))
        assertEquals(listOf("search"), hiddenIds(restored))
    }

    @Test
    fun dragCommitPreventsDroppingBelowMinTwoVisible() {
        val twoVisible = BottomBarLayoutLogic.default()
            .let { BottomBarLayoutLogic.toggle(it, BottomBarTabId.Library) }
            .let { BottomBarLayoutLogic.toggle(it, BottomBarTabId.Gallery) }
            .let { BottomBarLayoutLogic.toggle(it, BottomBarTabId.Search) }
        val attempt = BottomBarLayoutLogic.dragCommit(twoVisible, 0, 4)
        assertEquals(listOf("favorites", "home"), visibleIds(attempt))
        assertEquals(listOf("library", "gallery", "search"), hiddenIds(attempt))
    }

    @Test
    fun resolveLaunchTabDefaultsToFirstVisibleAndFallsBackWhenHidden() {
        val reordered = BottomBarLayoutLogic.reorderVisible(BottomBarLayoutLogic.default(), 2, 0)
        // [library(V), home(V), favorites(V), gallery(V), search(V)]
        assertEquals(
            BottomBarTabId.Library,
            BottomBarLayoutLogic.resolveLaunchTab(reordered, null)
        )
        assertEquals(
            BottomBarTabId.Search,
            BottomBarLayoutLogic.resolveLaunchTab(reordered, "search")
        )

        val searchHidden = BottomBarLayoutLogic.toggle(reordered, BottomBarTabId.Search)
        assertEquals(
            BottomBarTabId.Library,
            BottomBarLayoutLogic.resolveLaunchTab(searchHidden, "search")
        )
    }

    @Test
    fun sanitizeLaunchTabKeyClearsHiddenOrUnknownTab() {
        val d = BottomBarLayoutLogic.default()
        assertEquals("favorites", BottomBarLayoutLogic.sanitizeLaunchTabKey(d, "favorites"))
        assertNull(BottomBarLayoutLogic.sanitizeLaunchTabKey(d, ""))
        assertNull(BottomBarLayoutLogic.sanitizeLaunchTabKey(d, "bogus"))

        val favHidden = BottomBarLayoutLogic.toggle(d, BottomBarTabId.Favorites)
        assertNull(BottomBarLayoutLogic.sanitizeLaunchTabKey(favHidden, "favorites"))

        // Library sub-targets resolve to Library and clear when Library tab is hidden
        assertEquals("library_local", BottomBarLayoutLogic.sanitizeLaunchTabKey(d, "library_local"))
        assertEquals("library_online", BottomBarLayoutLogic.sanitizeLaunchTabKey(d, "library_online"))
        assertEquals(BottomBarTabId.Library, BottomBarLayoutLogic.resolveLaunchTab(d, "library_local"))
        assertEquals(BottomBarTabId.Library, BottomBarLayoutLogic.resolveLaunchTab(d, "library_online"))

        val libHidden = BottomBarLayoutLogic.toggle(d, BottomBarTabId.Library)
        assertNull(BottomBarLayoutLogic.sanitizeLaunchTabKey(libHidden, "library_local"))
        assertNull(BottomBarLayoutLogic.sanitizeLaunchTabKey(libHidden, "library_online"))
        assertEquals(BottomBarTabId.Home, BottomBarLayoutLogic.resolveLaunchTab(libHidden, "library_local"))
    }

    @Test
    fun resolveLaunchLibrarySourceHonorsExplicitSubTargetDisplayModeAndDefault() {
        assertEquals(
            LibrarySourceChoice.LOCAL,
            BottomBarLayoutLogic.resolveLaunchLibrarySource(
                launchTabKey = BottomBarLaunchTarget.LibraryLocal.key,
                displayMode = LibraryDisplayMode.BOTH,
                defaultSource = LibrarySourceChoice.ONLINE,
            )
        )
        assertEquals(
            LibrarySourceChoice.ONLINE,
            BottomBarLayoutLogic.resolveLaunchLibrarySource(
                launchTabKey = BottomBarLaunchTarget.LibraryOnline.key,
                displayMode = LibraryDisplayMode.BOTH,
                defaultSource = LibrarySourceChoice.LOCAL,
            )
        )
        assertEquals(
            LibrarySourceChoice.LOCAL,
            BottomBarLayoutLogic.resolveLaunchLibrarySource(
                launchTabKey = null,
                displayMode = LibraryDisplayMode.BOTH,
                defaultSource = LibrarySourceChoice.LOCAL,
            )
        )
        assertEquals(
            LibrarySourceChoice.LOCAL,
            BottomBarLayoutLogic.resolveLaunchLibrarySource(
                launchTabKey = BottomBarLaunchTarget.LibraryOnline.key,
                displayMode = LibraryDisplayMode.LOCAL_ONLY,
                defaultSource = LibrarySourceChoice.ONLINE,
            )
        )
        assertEquals(
            LibrarySourceChoice.ONLINE,
            BottomBarLayoutLogic.resolveLaunchLibrarySource(
                launchTabKey = BottomBarLaunchTarget.LibraryLocal.key,
                displayMode = LibraryDisplayMode.ONLINE_ONLY,
                defaultSource = LibrarySourceChoice.LOCAL,
            )
        )
    }

    @Test
    fun isLaunchTargetSelectedHandlesSubTargetsLegacyKeyAndModeChanges() {
        // BOTH + NewLibrary: separate online and local targets; legacy "library" maps to online
        assertTrue(
            BottomBarLayoutLogic.isLaunchTargetSelected(
                launchTabKey = "library",
                optionTarget = BottomBarLaunchTarget.LibraryOnline,
                displayMode = LibraryDisplayMode.BOTH,
                useNewLibrary = true,
            )
        )
        assertFalse(
            BottomBarLayoutLogic.isLaunchTargetSelected(
                launchTabKey = "library",
                optionTarget = BottomBarLaunchTarget.LibraryLocal,
                displayMode = LibraryDisplayMode.BOTH,
                useNewLibrary = true,
            )
        )
        assertTrue(
            BottomBarLayoutLogic.isLaunchTargetSelected(
                launchTabKey = "library_local",
                optionTarget = BottomBarLaunchTarget.LibraryLocal,
                displayMode = LibraryDisplayMode.BOTH,
                useNewLibrary = true,
            )
        )
        assertFalse(
            BottomBarLayoutLogic.isLaunchTargetSelected(
                launchTabKey = "library_local",
                optionTarget = BottomBarLaunchTarget.LibraryOnline,
                displayMode = LibraryDisplayMode.BOTH,
                useNewLibrary = true,
            )
        )

        // LOCAL_ONLY: any library launch key highlights the single local library option
        assertTrue(
            BottomBarLayoutLogic.isLaunchTargetSelected(
                launchTabKey = "library_online",
                optionTarget = BottomBarLaunchTarget.LibraryLocal,
                displayMode = LibraryDisplayMode.LOCAL_ONLY,
                useNewLibrary = true,
            )
        )

        // Classic Library: any library launch key highlights the single Library option
        assertTrue(
            BottomBarLayoutLogic.isLaunchTargetSelected(
                launchTabKey = "library_local",
                optionTarget = BottomBarLaunchTarget.Library,
                displayMode = LibraryDisplayMode.BOTH,
                useNewLibrary = false,
            )
        )
    }

    @Test
    fun homeSearchShortcutAppearsOnlyWhenSearchTabIsHidden() {
        val defaultTabs = BottomBarLayoutLogic.default()
        assertTrue(BottomBarLayoutLogic.isTabVisible(defaultTabs, BottomBarTabId.Search))
        assertFalse(BottomBarLayoutLogic.shouldShowHomeSearchShortcut(defaultTabs))

        // 隐藏搜索标签后，主页顶栏自动出现搜索入口
        val searchHidden = BottomBarLayoutLogic.toggle(defaultTabs, BottomBarTabId.Search)
        assertFalse(BottomBarLayoutLogic.isTabVisible(searchHidden, BottomBarTabId.Search))
        assertTrue(BottomBarLayoutLogic.shouldShowHomeSearchShortcut(searchHidden))

        // 隐藏其他标签但保留搜索标签时，主页顶栏不重复显示搜索入口
        val favoritesHidden = BottomBarLayoutLogic.toggle(defaultTabs, BottomBarTabId.Favorites)
        assertTrue(BottomBarLayoutLogic.isTabVisible(favoritesHidden, BottomBarTabId.Search))
        assertFalse(BottomBarLayoutLogic.shouldShowHomeSearchShortcut(favoritesHidden))

        // 重新开启搜索标签（切换或拖拽回可见组）后，主页顶栏搜索入口自动关闭
        val restoredByToggle = BottomBarLayoutLogic.toggle(searchHidden, BottomBarTabId.Search)
        assertFalse(BottomBarLayoutLogic.shouldShowHomeSearchShortcut(restoredByToggle))

        val restoredByDrag = BottomBarLayoutLogic.dragCommit(searchHidden, fromIndex = 4, toIndex = 1)
        assertFalse(BottomBarLayoutLogic.shouldShowHomeSearchShortcut(restoredByDrag))
    }
}
