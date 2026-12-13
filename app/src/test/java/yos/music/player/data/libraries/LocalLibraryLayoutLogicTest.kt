package yos.music.player.data.libraries

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本地资料库板块与顶部卡片布局的纯逻辑测试。
 */
class LocalLibraryLayoutLogicTest {

    private fun ids(list: List<LibrarySectionConfig>) = list.map { it.id }
    private fun visibleIds(list: List<LibrarySectionConfig>) = list.filter { it.visible }.map { it.id }
    private fun hiddenIds(list: List<LibrarySectionConfig>) = list.filterNot { it.visible }.map { it.id }

    @Test
    fun defaultIsAllVisibleInSourceOrder() {
        val d = LocalLibraryLayoutLogic.default()
        assertEquals(
            listOf(
                "local_hero_widgets",
                "local_quick_nav_pills",
                "local_recent_played",
                "local_artists",
                "local_collections"
            ),
            ids(d)
        )
        assertTrue(d.all { it.visible })
    }

    @Test
    fun normalizeDropsUnknownAndDedupes() {
        val raw = listOf(
            LibrarySectionConfig("bogus", true),
            LibrarySectionConfig("local_collections", true),
            LibrarySectionConfig("local_collections", false)
        )
        val n = LocalLibraryLayoutLogic.normalize(raw)
        assertEquals(5, n.size)
        assertTrue(n.none { it.id == "bogus" })
        assertEquals(1, n.count { it.id == "local_collections" })
        assertTrue(n.first { it.id == "local_collections" }.visible)
    }

    @Test
    fun normalizeAppendsMissingVisibleAndGroups() {
        val raw = listOf(
            LibrarySectionConfig("local_collections", false),
            LibrarySectionConfig("local_quick_nav_pills", true),
            LibrarySectionConfig("local_recent_played", false)
        )
        val n = LocalLibraryLayoutLogic.normalize(raw)
        assertEquals(
            listOf("local_quick_nav_pills", "local_hero_widgets", "local_artists"),
            visibleIds(n)
        )
        assertEquals(listOf("local_collections", "local_recent_played"), hiddenIds(n))
    }

    @Test
    fun normalizeEmptyReturnsDefault() {
        assertEquals(LocalLibraryLayoutLogic.default(), LocalLibraryLayoutLogic.normalize(emptyList()))
    }

    @Test
    fun toggleHideAndShowMaintainsGrouping() {
        val d = LocalLibraryLayoutLogic.default()
        val hidden = LocalLibraryLayoutLogic.toggle(d, LocalLibrarySectionId.QuickNavPills)
        assertEquals(listOf("local_quick_nav_pills"), hiddenIds(hidden))
        assertEquals(4, visibleIds(hidden).size)

        val shown = LocalLibraryLayoutLogic.toggle(hidden, LocalLibrarySectionId.QuickNavPills)
        assertEquals(5, visibleIds(shown).size)
        assertEquals("local_quick_nav_pills", visibleIds(shown).last())
    }

    @Test
    fun reorderVisibleMovesWithinVisibleGroupOnly() {
        val d = LocalLibraryLayoutLogic.default()
        val moved = LocalLibraryLayoutLogic.reorderVisible(d, 0, 3)
        assertEquals(
            listOf(
                "local_quick_nav_pills",
                "local_recent_played",
                "local_artists",
                "local_hero_widgets",
                "local_collections"
            ),
            visibleIds(moved)
        )
        assertEquals(d, LocalLibraryLayoutLogic.reorderVisible(d, 0, 99))
    }

    @Test
    fun dragCommitCrossesGroupsCleanly() {
        val l = LocalLibraryLayoutLogic.default().let {
            LocalLibraryLayoutLogic.toggle(
                LocalLibraryLayoutLogic.toggle(it, LocalLibrarySectionId.LocalArtists),
                LocalLibrarySectionId.Collections
            )
        }
        // visible=[hero, pills, recent], hidden=[artists, collections]
        val hiddenResult = LocalLibraryLayoutLogic.dragCommit(l, 0, 4)
        assertEquals(5, hiddenResult.size)
        assertEquals("local_hero_widgets", hiddenIds(hiddenResult).last())

        val shownResult = LocalLibraryLayoutLogic.dragCommit(l, 4, 0)
        assertEquals("local_collections", shownResult.first().id)
        assertTrue(shownResult.first().visible)
        assertEquals(4, visibleIds(shownResult).size)
    }

    @Test
    fun heroCardsDefaultNormalizeAndReorder() {
        val defaults = LocalLibraryLayoutLogic.defaultHeroCards()
        assertEquals(
            listOf(
                LocalHeroCardId.LocalDaily,
                LocalHeroCardId.LocalRoam,
                LocalHeroCardId.RecentAdded
            ),
            defaults
        )

        val normalized = LocalLibraryLayoutLogic.normalizeHeroCards(
            listOf("unknown", "local_recent_added", "local_recent_added")
        )
        assertEquals(
            listOf(
                LocalHeroCardId.RecentAdded,
                LocalHeroCardId.LocalDaily,
                LocalHeroCardId.LocalRoam
            ),
            normalized
        )

        val reordered = LocalLibraryLayoutLogic.reorderHeroCards(defaults, 2, 0)
        assertEquals(
            listOf(
                LocalHeroCardId.RecentAdded,
                LocalHeroCardId.LocalDaily,
                LocalHeroCardId.LocalRoam
            ),
            reordered
        )
        assertEquals(defaults, LocalLibraryLayoutLogic.reorderHeroCards(defaults, 0, 99))
    }

    @Test
    fun syncSectionsFromOnlinePreservesQuickPillsVisibilityAndAnchor() {
        val online = listOf(
            LibrarySectionConfig(LibrarySectionId.Collections.key, true),
            LibrarySectionConfig(LibrarySectionId.HeroWidgets.key, true),
            LibrarySectionConfig(LibrarySectionId.RecentPlayed.key, false),
            LibrarySectionConfig(LibrarySectionId.FollowedArtists.key, false),
        )
        // 默认本地布局中 QuickNavPills 紧跟在 HeroWidgets 后面且可见
        val syncedVisible = LocalLibraryLayoutLogic.syncSectionsFromOnline(
            onlineSections = online,
            currentLocalSections = LocalLibraryLayoutLogic.default()
        )
        assertEquals(
            listOf(
                LocalLibrarySectionId.Collections.key,
                LocalLibrarySectionId.HeroWidgets.key,
                LocalLibrarySectionId.QuickNavPills.key,
            ),
            visibleIds(syncedVisible)
        )
        assertEquals(
            listOf(
                LocalLibrarySectionId.RecentPlayed.key,
                LocalLibrarySectionId.LocalArtists.key,
            ),
            hiddenIds(syncedVisible)
        )

        // 若 QuickNavPills 在本地原本是隐藏的，同步后仍保持隐藏
        val localWithHiddenPills = LocalLibraryLayoutLogic.toggle(
            LocalLibraryLayoutLogic.default(),
            LocalLibrarySectionId.QuickNavPills
        )
        val syncedHidden = LocalLibraryLayoutLogic.syncSectionsFromOnline(
            onlineSections = online,
            currentLocalSections = localWithHiddenPills
        )
        assertEquals(
            listOf(
                LocalLibrarySectionId.Collections.key,
                LocalLibrarySectionId.HeroWidgets.key,
            ),
            visibleIds(syncedHidden)
        )
        assertTrue(LocalLibrarySectionId.QuickNavPills.key in hiddenIds(syncedHidden))
    }

    @Test
    fun syncSectionsToOnlineIgnoresQuickPillsAndMapsSharedSections() {
        val local = listOf(
            LibrarySectionConfig(LocalLibrarySectionId.QuickNavPills.key, true),
            LibrarySectionConfig(LocalLibrarySectionId.LocalArtists.key, true),
            LibrarySectionConfig(LocalLibrarySectionId.Collections.key, true),
            LibrarySectionConfig(LocalLibrarySectionId.HeroWidgets.key, false),
            LibrarySectionConfig(LocalLibrarySectionId.RecentPlayed.key, false),
        )
        val online = LocalLibraryLayoutLogic.syncSectionsToOnline(local)
        assertEquals(
            listOf(
                LibrarySectionId.FollowedArtists.key,
                LibrarySectionId.Collections.key,
            ),
            visibleIds(online)
        )
        assertEquals(
            listOf(
                LibrarySectionId.HeroWidgets.key,
                LibrarySectionId.RecentPlayed.key,
            ),
            hiddenIds(online)
        )
    }

    @Test
    fun syncHeroCardsRoundTripBetweenOnlineAndLocal() {
        val onlineCards = listOf(
            OnlineHeroCardId.ListenTogether,
            OnlineHeroCardId.DailyRecommend,
            OnlineHeroCardId.PersonalFm,
        )
        val localCards = LocalLibraryLayoutLogic.syncHeroCardsFromOnline(onlineCards)
        assertEquals(
            listOf(
                LocalHeroCardId.RecentAdded,
                LocalHeroCardId.LocalDaily,
                LocalHeroCardId.LocalRoam,
            ),
            localCards
        )
        assertEquals(onlineCards, LocalLibraryLayoutLogic.syncHeroCardsToOnline(localCards))
    }
}
