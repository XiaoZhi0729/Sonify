package yos.music.player.ui.widgets.mochi

import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.objects.MvPlayerState
import yos.music.player.data.repositories.KugouArtistBrief
import yos.music.player.data.repositories.KugouIpZoneHomeData
import yos.music.player.data.repositories.KugouMvItem
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouPlaylistBrief
import yos.music.player.data.repositories.KugouSearchSong
import yos.music.player.ui.navigation.refineZoneTintColor
import yos.music.player.ui.pages.search.IpZoneDetailState
import yos.music.player.ui.pages.search.ZoneContentTab

class MochiAppLaunchTransitionTest {

    private val hostSize = Size(1080f, 2400f)
    private val rawSourceRect = Rect(48f, 680f, 516f, 914f)

    @Test
    fun openUnderScaleShrinksToDepthScaleAndRecoversHalfwayOnSwipe() {
        assertEquals(1f, MochiAppLaunchMath.openUnderScale(0f, 0f), 0.0001f)
        assertEquals(0.94f, MochiAppLaunchMath.openUnderScale(1f, 0f), 0.0001f)
        assertEquals(0.97f, MochiAppLaunchMath.openUnderScale(1f, 1f), 0.0001f)
    }

    @Test
    fun mapUnderAndDimFollowScaleAndBackDrag() {
        val full = Rect(0f, 0f, hostSize.width, hostSize.height)
        assertEquals(rawSourceRect, MochiAppLaunchMath.mapUnder(rawSourceRect, full, 1f))

        val mapped = MochiAppLaunchMath.mapUnder(rawSourceRect, full, 0.94f)
        assertEquals(rawSourceRect.width * 0.94f, mapped.width, 0.05f)
        assertEquals(rawSourceRect.height * 0.94f, mapped.height, 0.05f)

        assertEquals(0f, MochiAppLaunchMath.navUnderDim(0f, 0f), 0.001f)
        assertEquals(1f, MochiAppLaunchMath.navUnderDim(1f, 0f), 0.001f)
        assertEquals(0.5f, MochiAppLaunchMath.navUnderDim(1f, 1f), 0.001f)
    }

    @Test
    fun bottomScrimFadesOutDuringMidFlightAndSwitchesColorWhileHidden() {
        assertEquals(1f, MochiAppLaunchMath.bottomScrimVisibility(0f, 0f), 0.001f)
        assertEquals(0f, MochiAppLaunchMath.bottomScrimVisibility(0.50f, 0f), 0.001f)
        assertEquals(1f, MochiAppLaunchMath.bottomScrimVisibility(1f, 0f), 0.001f)
        assertEquals(0f, MochiAppLaunchMath.bottomScrimVisibility(1f, 0.20f), 0.001f)

        // 搜索页渐隐遮罩在 p <= 0.22 时保持 100% 原色，在 p >= 0.78 详情页渐隐回显前已完成切换
        assertEquals(0f, MochiAppLaunchMath.underScrimCover(0.22f, 0f), 0.001f)
        assertTrue(MochiAppLaunchMath.underScrimCover(0.50f, 0f) in 0.1f..0.99f)
        assertEquals(1f, MochiAppLaunchMath.underScrimCover(0.78f, 0f), 0.001f)
    }

    @Test
    fun gestureRectShrinksAndShiftsHorizontallyOnSwipeBack() {
        val full = Rect(0f, 0f, hostSize.width, hostSize.height)
        assertEquals(full, MochiAppLaunchMath.gestureRect(full, hostSize, 0f, 0f, BackEventCompat.EDGE_LEFT))

        val dragged = MochiAppLaunchMath.gestureRect(full, hostSize, 1f, 120f, BackEventCompat.EDGE_LEFT)
        assertEquals(hostSize.width * 0.86f, dragged.width, 0.5f)
        assertEquals(hostSize.height * 0.86f, dragged.height, 0.5f)
        assertTrue(dragged.center.x > full.center.x)
        assertTrue(dragged.center.y > full.center.y)
    }

    @Test
    fun openCrossfadeDelaysLiftThenFadesSmoothlyThroughMidAndLateFlight() {
        // 起步阶段（0.15）：卡片先抬起放大，保持 100% 不透明，不过早交叉淡化
        val earlyOpen = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.15f,
            moveProgress = 0.20f,
            isDark = false
        )
        assertEquals(1f, earlyOpen.cardAlpha, 0.001f)
        assertEquals(1f, earlyOpen.coverAlpha, 0.001f)

        // 中段（0.55）：卡片已过半淡出，遮罩底色也正在流畅淡出显露详情页
        val midOpen = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.55f,
            moveProgress = 0.60f,
            isDark = false
        )
        assertTrue(midOpen.cardAlpha in 0.01f..0.99f)
        assertTrue(midOpen.coverAlpha in 0.01f..0.99f)

        // 尾段（0.90）：遮罩与卡片画面均已彻底淡净
        val lateOpen = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.90f,
            moveProgress = 0.95f,
            isDark = false
        )
        assertEquals(0f, lateOpen.cardAlpha, 0.001f)
        assertEquals(0f, lateOpen.coverAlpha, 0.001f)
    }

    @Test
    fun computeFrameAtStartAndEndMatchGeometryAndScrim() {
        val start = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0f,
            moveProgress = 0f,
            isDark = false
        )
        assertEquals(rawSourceRect.left, start.rect.left, 0.01f)
        assertEquals(rawSourceRect.top, start.rect.top, 0.01f)
        assertEquals(rawSourceRect.width, start.rect.width, 0.01f)
        assertEquals(rawSourceRect.height, start.rect.height, 0.01f)
        assertEquals(54f, start.cornerPx, 0.01f)
        assertEquals(1f, start.underScale, 0.001f)
        assertEquals(0f, start.scrimAlpha, 0.01f)

        val end = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 1f,
            moveProgress = 1f,
            isDark = true
        )
        assertEquals(0f, end.rect.left, 0.01f)
        assertEquals(0f, end.rect.top, 0.01f)
        assertEquals(hostSize.width, end.rect.width, 0.01f)
        assertEquals(hostSize.height, end.rect.height, 0.01f)
        assertEquals(120f, end.cornerPx, 0.01f)
        assertEquals(1f, end.contentScale, 0.001f)
        assertEquals(0.94f, end.underScale, 0.001f)
        assertEquals(0.60f, end.scrimAlpha, 0.001f)
    }

    @Test
    fun closeCrossfadeAndMidFlightReversalAreSmoothAndContinuous() {
        // 退出前段（fadeClock=0.12）：详情页先明显收缩离开屏幕边界，再开始淡入遮罩
        val closingEarly = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.85f,
            moveProgress = 0.85f,
            fadeClock = 0.12f,
            fadeClosing = true,
            fadeFromCard = 0f,
            fadeFromCover = 0f,
            isDark = false
        )
        assertEquals(0f, closingEarly.coverAlpha, 0.001f)
        assertEquals(0f, closingEarly.cardAlpha, 0.001f)

        // 退出中段（fadeClock=0.55）：遮罩淡入大半，卡片正流畅渐显交接
        val closingMid = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.50f,
            moveProgress = 0.50f,
            fadeClock = 0.55f,
            fadeClosing = true,
            fadeFromCard = 0f,
            fadeFromCover = 0f,
            isDark = false
        )
        assertTrue(closingMid.coverAlpha in 0.5f..0.99f)
        assertTrue(closingMid.cardAlpha in 0.01f..0.3f)

        // 退出接近落地（fadeClock=0.96）：遮罩与原卡片均完全还原
        val closingLate = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.10f,
            moveProgress = 0.10f,
            fadeClock = 0.96f,
            fadeClosing = true,
            fadeFromCard = 0f,
            fadeFromCover = 0f,
            isDark = false
        )
        assertEquals(1f, closingLate.coverAlpha, 0.001f)
        assertEquals(1f, closingLate.cardAlpha, 0.001f)

        // 用户在关闭半途突然再次点击卡片掉头：透明度从当前 snapshot 平滑回到打开曲线
        val turnReopenStart = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = rawSourceRect,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.50f,
            moveProgress = 0.50f,
            fadeClock = 0f,
            fadeClosing = false,
            fadeFromCard = closingMid.cardAlpha,
            fadeFromCover = closingMid.coverAlpha,
            isDark = false
        )
        assertEquals(closingMid.coverAlpha, turnReopenStart.coverAlpha, 0.001f)
        assertEquals(closingMid.cardAlpha, turnReopenStart.cardAlpha, 0.001f)
    }

    @Test
    fun computeFrameFallsBackCleanlyWhenSourceMissing() {
        val frame = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = null,
            sourceCornerPx = 54f,
            screenCornerPx = 120f,
            sizeProgress = 0.5f,
            moveProgress = 0.5f,
            isDark = false
        )
        assertFalse(frame.hasSource)
        assertEquals(0.92f, frame.contentScale, 0.001f)
        assertEquals(0.5f, frame.contentAlpha, 0.001f)
        assertEquals(0f, frame.cardAlpha, 0.001f)
        assertEquals(0f, frame.coverAlpha, 0.001f)
    }

    @Test
    fun refineZoneTintColorDarkensOverbrightColorsForWhiteTextContrast() {
        val pureWhite = 0xFFFFFFFF.toInt()
        val refinedWhite = refineZoneTintColor(pureWhite)
        val r = (refinedWhite ushr 16) and 0xFF
        val g = (refinedWhite ushr 8) and 0xFF
        val b = refinedWhite and 0xFF
        assertTrue("Expected darkened neutral, got ($r,$g,$b)", r < 170 && g < 170 && b < 170)

        val vividOrange = 0xFFB56E2C.toInt()
        val refinedOrange = refineZoneTintColor(vividOrange)
        val ro = (refinedOrange ushr 16) and 0xFF
        val bo = refinedOrange and 0xFF
        assertTrue("Expected warm hue preserved, got R=$ro B=$bo", ro > bo)
    }

    @Test
    fun launchEntryRetainsDetailStateAcrossHostDetachAndDiscardsOnClose() {
        val launchState = MochiZoneLaunchState()
        val target = MochiZoneLaunchTarget(
            zoneId = 42L,
            ipId = 1001L,
            name = "流行",
            coverUrl = ""
        )
        launchState.open(target)
        val entry = launchState.entries.single()

        val initialState = entry.getOrPutRetainedState(listOf(42L, 1001L)) {
            IpZoneDetailState(zoneId = 42L, ipId = 1001L)
        }
        initialState.selectTab(ZoneContentTab.Playlists, currentIndex = 4, currentOffset = 28)

        // 进入二级页（歌单/专辑/歌手）导致宿主离场再返回：entry 仍保留，状态原样在场
        launchState.settleForHostDetach()
        assertSame(entry, launchState.entries.single())
        val afterDetach = launchState.entries.single().getOrPutRetainedState(listOf(42L, 1001L)) {
            IpZoneDetailState(zoneId = 42L, ipId = 1001L)
        }
        assertSame(initialState, afterDetach)
        assertEquals(ZoneContentTab.Playlists, afterDetach.selectedTab.value)
        assertEquals(4 to 28, afterDetach.scrollPositionFor(ZoneContentTab.Songs))

        // 退出途中再次点同一卡片掉头：沿用原 entry 及其中保存的 Tab 状态
        assertTrue(launchState.close())
        launchState.open(target)
        assertSame(entry, launchState.entries.single())

        // 完全关闭退回搜索页后再重新进入：应创建全新 entry 与全新状态
        assertTrue(launchState.close())
        launchState.remove(entry)
        launchState.open(target)
        val freshEntry = launchState.entries.single()
        assertNotSame(entry, freshEntry)
        val freshState = freshEntry.getOrPutRetainedState(listOf(42L, 1001L)) {
            IpZoneDetailState(zoneId = 42L, ipId = 1001L)
        }
        assertNotSame(initialState, freshState)
        assertEquals(ZoneContentTab.Songs, freshState.selectedTab.value)
    }

    @Test
    fun ipZoneDetailStatePreservesSelectedTabAndScrollAcrossRebind() {
        val song = KugouSearchSong(
            hash = "h1",
            mid = "m1",
            name = "Song 1",
            author = "Artist",
            duration = 200L,
            artworkUrl = null
        )
        val playlist = KugouPlaylistBrief(
            specialId = 10L,
            globalCollectionId = "gcid_10",
            name = "Playlist 1",
            cover = null,
            songCount = 20
        )
        val album = KugouNewAlbum(
            albumId = "alb_1",
            name = "Album 1",
            singerName = "Artist",
            coverUrl = "",
            songCount = 10,
            publishTime = null
        )
        val artist = KugouArtistBrief(
            singerId = "art_1",
            name = "Artist 1",
            avatarUrl = null
        )
        val homeWithAll = KugouIpZoneHomeData(
            name = "专区",
            summary = "",
            songs = listOf(song),
            playlists = listOf(playlist),
            albums = listOf(album),
            artists = listOf(artist)
        )

        // 未主动切换 Tab 时，默认落到首个非空 Tab
        val fresh = IpZoneDetailState(zoneId = 7L, ipId = 0L)
        assertEquals(ZoneContentTab.Songs, fresh.resolveZoneHomeTab(homeWithAll))

        // 用户切到“专辑”并滚动到 (3, 45)，selectTab 记录原 Tab 位置并保留选中
        fresh.selectTab(ZoneContentTab.Albums, currentIndex = 2, currentOffset = 16)
        assertEquals(ZoneContentTab.Albums, fresh.selectedTab.value)
        assertTrue(fresh.userSelectedTab)
        assertEquals(2 to 16, fresh.scrollPositionFor(ZoneContentTab.Songs))

        // 若 zone/home 重新回填，不得覆写用户已选的非空 Tab
        assertEquals(ZoneContentTab.Albums, fresh.resolveZoneHomeTab(homeWithAll))

        // 若所选 Tab 在结果中为空（例如退化数据集），回退到首个可用 Tab
        val songsOnlyHome = homeWithAll.copy(albums = emptyList())
        assertEquals(ZoneContentTab.Songs, fresh.resolveZoneHomeTab(songsOnlyHome))
    }

    @Test
    fun computeFrameInterpolatesAsymmetricTopBottomCornersAndDownSwipeRect() {
        val mvCardRect = Rect(54f, 640f, 1026f, 874f)
        val start = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = mvCardRect,
            sourceCornerPx = 37.5f,
            screenCornerPx = 120f,
            sizeProgress = 0f,
            moveProgress = 0f,
            sourceTopCornerPx = 60f,
            sourceBottomCornerPx = 15f
        )
        assertEquals(60f, start.topCornerPx, 0.01f)
        assertEquals(15f, start.bottomCornerPx, 0.01f)

        val end = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = mvCardRect,
            sourceCornerPx = 37.5f,
            screenCornerPx = 120f,
            sizeProgress = 1f,
            moveProgress = 1f,
            sourceTopCornerPx = 60f,
            sourceBottomCornerPx = 15f
        )
        assertEquals(120f, end.topCornerPx, 0.01f)
        assertEquals(120f, end.bottomCornerPx, 0.01f)

        // 预测性返回拖到最底（backProgress = 1f, rect 缩至 0.86x < 卡片宽 0.90x）：
        // 仍应完整保持屏幕物理圆角，不能提前变成胶囊卡片圆角
        val predictiveBackEnd = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = mvCardRect,
            sourceCornerPx = 37.5f,
            screenCornerPx = 120f,
            sizeProgress = 1f,
            moveProgress = 1f,
            backProgress = 1f,
            backEdge = BackEventCompat.EDGE_LEFT,
            sourceTopCornerPx = 60f,
            sourceBottomCornerPx = 15f
        )
        assertEquals(120f, predictiveBackEnd.topCornerPx, 0.01f)
        assertEquals(120f, predictiveBackEnd.bottomCornerPx, 0.01f)

        // 松手进入正式关闭动画后（sizeProgress = 0.25f），圆角才从屏幕圆角平滑过渡回卡片上下圆角
        val formalClosingMid = MochiAppLaunchMath.computeFrame(
            hostSize = hostSize,
            rawSourceRect = mvCardRect,
            sourceCornerPx = 37.5f,
            screenCornerPx = 120f,
            sizeProgress = 0.25f,
            moveProgress = 0.25f,
            sourceTopCornerPx = 60f,
            sourceBottomCornerPx = 15f
        )
        assertTrue(formalClosingMid.topCornerPx in 61f..119f)
        assertTrue(formalClosingMid.bottomCornerPx in 16f..119f)

        // 竖屏下滑返回：保持水平居中、向下偏移并按 BackScale 缩小
        val full = Rect(0f, 0f, hostSize.width, hostSize.height)
        val downDragged = MochiAppLaunchMath.gestureRect(
            base = full,
            hostSize = hostSize,
            back = 1f,
            backDy = 400f,
            backEdge = MochiAppLaunchMath.BackEdgeDown
        )
        assertEquals(full.center.x, downDragged.center.x, 0.01f)
        assertTrue(downDragged.center.y > full.center.y)
        assertEquals(hostSize.width * MochiAppLaunchMath.BackScale, downDragged.width, 0.5f)
    }

    @Test
    fun mochiMvLaunchStateSyncsQueueActiveSourceAndMidFlightReversal() {
        MvPlayerState.close()
        val mv1 = KugouMvItem(1L, "abc123", "MV One", "Singer A", 210, null)
        val mv2 = KugouMvItem(2L, "def456", "MV Two", "Singer B", 195, null)
        val state = MochiMvLaunchState()

        state.open(mv1, listOf(mv1, mv2))
        val entry = state.entries.single()
        assertEquals(mv1, MvPlayerState.activeItem)
        assertEquals(mvSourceKey("ABC123"), entry.sourceKey)
        assertTrue(state.canPop)

        // 播放器内切到下一首 MV：当前条目来源键同步切至新卡片，关闭时缩回新卡片
        assertTrue(MvPlayerState.playNext())
        state.updateActiveItem(mv2)
        assertEquals(mvSourceKey("DEF456"), entry.sourceKey)
        assertEquals(mv2, entry.item)

        // 关闭中途点击掉头：沿用原 entry，不清空播放状态
        assertTrue(state.close())
        assertFalse(state.canPop)
        state.reopenEntry(entry)
        assertSame(entry, state.entries.single())
        assertTrue(state.canPop)
        assertEquals(mv2, MvPlayerState.activeItem)

        // 彻底关闭并移除条目后，同步清理 MvPlayerState
        assertTrue(state.close())
        state.removeEntry(entry)
        assertTrue(state.entries.isEmpty())
        assertNull(MvPlayerState.activeItem)
    }
}
