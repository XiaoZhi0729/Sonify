package yos.music.player.ui.pages.settings.performance.userinterface

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.ui.UI

class LayoutCustomizationTabTest {
    @Test
    fun fromKeyResolvesKnownTabsAndFallsBackToBottomBar() {
        assertEquals(LayoutCustomTab.BOTTOM_BAR, LayoutCustomTab.fromKey("bottom_bar"))
        assertEquals(LayoutCustomTab.HOME, LayoutCustomTab.fromKey("home"))
        assertEquals(LayoutCustomTab.LIBRARY, LayoutCustomTab.fromKey("library"))
        assertEquals(LayoutCustomTab.BOTTOM_BAR, LayoutCustomTab.fromKey(null))
        assertEquals(LayoutCustomTab.BOTTOM_BAR, LayoutCustomTab.fromKey("unknown"))
    }

    @Test
    fun librarySourceFromKeyResolvesKnownSourcesAndFallsBackToOnline() {
        assertEquals(LibraryCustomSource.ONLINE, LibraryCustomSource.fromKey("online"))
        assertEquals(LibraryCustomSource.LOCAL, LibraryCustomSource.fromKey("local"))
        assertEquals(LibraryCustomSource.ONLINE, LibraryCustomSource.fromKey(null))
        assertEquals(LibraryCustomSource.ONLINE, LibraryCustomSource.fromKey("unknown"))
    }

    @Test
    fun shouldHideBottomBarIsolatesEntriesAndHandlesLegacyRoutes() {
        val entryHomeHouse = "entry_home"
        val entryLibraryHouse = "entry_library"
        try {
            LayoutCustomizationTabState.set(entryHomeHouse, LayoutCustomTab.HOME)
            LayoutCustomizationTabState.set(entryLibraryHouse, LayoutCustomTab.BOTTOM_BAR)

            // House A stays on HOME -> bottom bar stays visible even after House B closes
            LayoutCustomizationTabState.clear(entryLibraryHouse)
            assertFalse(
                LayoutCustomizationTabState.shouldHideBottomBar(
                    route = UI.Settings.LayoutCustomizationPattern,
                    entryId = entryHomeHouse,
                )
            )

            // Switching House A to BOTTOM_BAR hides bottom bar even when entered via legacy LibraryLayoutSetting
            LayoutCustomizationTabState.set(entryHomeHouse, LayoutCustomTab.BOTTOM_BAR)
            assertTrue(
                LayoutCustomizationTabState.shouldHideBottomBar(
                    route = UI.Settings.LibraryLayoutSetting,
                    entryId = entryHomeHouse,
                )
            )

            // Entering via legacy BottomBarSetting and switching to LIBRARY restores bottom bar
            LayoutCustomizationTabState.set(entryHomeHouse, LayoutCustomTab.LIBRARY)
            assertFalse(
                LayoutCustomizationTabState.shouldHideBottomBar(
                    route = UI.Settings.BottomBarSetting,
                    entryId = entryHomeHouse,
                )
            )

            // Unrelated routes never hide the bottom bar
            assertFalse(
                LayoutCustomizationTabState.shouldHideBottomBar(
                    route = UI.Settings.Main,
                    entryId = entryHomeHouse,
                )
            )
        } finally {
            LayoutCustomizationTabState.clear(entryHomeHouse)
            LayoutCustomizationTabState.clear(entryLibraryHouse)
        }
    }
}
