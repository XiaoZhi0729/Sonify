package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Exercises real page registration and the persistent host, without network or player state. */
class SonifyNavigationHeaderInteractionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun retainedBackUsesCurrentOwnerAndHiddenHouseCannotReceiveClicks() {
        val host = SonifyHeaderHostState()
        val first = SonifyHeaderOwner("active", "first", "first-entry")
        val second = SonifyHeaderOwner("active", "second", "second-entry")
        val hidden = SonifyHeaderOwner("hidden", "hidden", "hidden-entry")
        val navigating = mutableStateOf(false)
        val progress = mutableFloatStateOf(1f)
        var firstClicks = 0
        var secondClicks = 0
        var hiddenClicks = 0
        compose.setContent {
            val backdrop = rememberLayerBackdrop()
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalSonifyHeaderHost provides host) {
                    TestPage(first, "first-menu", { firstClicks++ })
                    TestPage(second, "second-menu", { secondClicks++ })
                    TestPage(hidden, "hidden-menu", { hiddenClicks++ })
                }
                SideEffect {
                    host.publishFrame(
                        "active",
                        if (navigating.value) SonifyHeaderFrame(first, second, progress)
                        else SonifyHeaderFrame(first, first, progress),
                    )
                    host.publishFrame("hidden", SonifyHeaderFrame(hidden, hidden, progress))
                }
                SonifyNavigationHeader(host, listOf("active"), backdrop)
            }
        }
        compose.onAllNodesWithTag("back").assertCountEquals(1)
        compose.onNodeWithTag("back").performClick()
        compose.runOnIdle {
            assertEquals(1, firstClicks)
            navigating.value = true
            progress.floatValue = .5f
        }
        compose.onAllNodesWithTag("back").assertCountEquals(1)
        compose.onNodeWithTag("back").performClick()
        compose.onNodeWithTag("first-menu").assertDoesNotExist()
        compose.onNodeWithTag("hidden-menu").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, firstClicks)
            assertEquals(1, secondClicks)
            assertEquals(0, hiddenClicks)
        }
    }

    @Test
    fun canceledPreviewKeepsSourceCallbackAndRestoresSourceActions() {
        val host = SonifyHeaderHostState()
        val source = SonifyHeaderOwner("active", "source", "source-entry")
        val target = SonifyHeaderOwner("active", "target", "target-entry")
        val progress = mutableFloatStateOf(.65f)
        val tracking = mutableStateOf(true)
        var sourceClicks = 0
        var targetClicks = 0
        compose.setContent {
            val backdrop = rememberLayerBackdrop()
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalSonifyHeaderHost provides host) {
                    TestPage(source, "source-menu", { sourceClicks++ })
                    TestPage(target, "target-menu", { targetClicks++ })
                }
                SideEffect {
                    host.publishFrame(
                        "active",
                        SonifyHeaderFrame(source, target, progress, returning = true, tracking = { tracking.value }),
                    )
                }
                SonifyNavigationHeader(host, listOf("active"), backdrop)
            }
        }
        compose.onNodeWithTag("target-menu").assertDoesNotExist()
        compose.onNodeWithTag("back").performClick()
        compose.runOnIdle { progress.floatValue = 0f }
        compose.onAllNodesWithTag("back").assertCountEquals(1)
        compose.onNodeWithTag("source-menu").performClick()
        compose.runOnIdle {
            assertEquals(2, sourceClicks)
            assertEquals(0, targetClicks)
        }
    }

    @Test
    fun glassHostedSingleIconUsesSquare44dpBoundsAndFusedCapsuleMorphsTrailingAnchor() {
        val host = SonifyHeaderHostState()
        val owner = SonifyHeaderOwner("house", "page", "entry")
        val progress = mutableFloatStateOf(1f)
        val count = mutableIntStateOf(1)
        var clicks = 0

        compose.setContent {
            GlasmioTheme(appearance = GlassAppearance(reduceTransparency = true)) {
                val backdrop = rememberLayerBackdrop()
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    CompositionLocalProvider(
                        LocalSonifyHeaderHost provides host,
                        LocalSonifyHeaderOwner provides owner,
                    ) {
                        RegisterSonifyHeader(
                            trailing = {
                                if (count.intValue >= 2) {
                                    SonifyHeaderAction(
                                        actionKey = "search",
                                        visualKey = "search",
                                        contentDescription = "Search",
                                        glassHosted = true,
                                        onClick = { clicks++ },
                                    ) {
                                        Box(Modifier.size(20.dp))
                                    }
                                }
                                SonifyHeaderAction(
                                    actionKey = "more",
                                    visualKey = "more",
                                    contentDescription = "More",
                                    glassHosted = true,
                                    onClick = { clicks++ },
                                ) {
                                    Box(Modifier.size(20.dp))
                                }
                            },
                        )
                    }
                    SideEffect {
                        host.publishFrame("house", SonifyHeaderFrame(owner, owner, progress))
                    }
                    SonifyNavigationHeader(host, listOf("house"), backdrop)
                }
            }
        }
        compose.waitForIdle()
        val singleBounds = compose.onNodeWithTag("SonifyHeaderGroup:primary")
            .fetchSemanticsNode().boundsInRoot
        val expected44 = with(compose.density) { 44.dp.toPx() }
        assertEquals("Single glass button must be square", singleBounds.height, singleBounds.width, 1f)
        assertEquals(expected44, singleBounds.width, 1f)

        compose.runOnIdle { count.intValue = 2 }
        compose.waitForIdle()
        val fusedBounds = compose.onNodeWithTag("SonifyHeaderGroup:primary")
            .fetchSemanticsNode().boundsInRoot
        val expected96 = with(compose.density) { (44.dp + 8.dp + 44.dp).toPx() }
        assertEquals("Two buttons must fuse into one 96dp capsule", expected96, fusedBounds.width, 1.5f)
        assertEquals("Trailing edge must remain pinned during morph", singleBounds.right, fusedBounds.right, 1f)

        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNodeWithContentDescription("More").performClick()
        compose.runOnIdle { assertEquals(2, clicks) }
    }

    @Test
    fun fusedGlassGroupPreservesPressPhysicsAndWholeCapsuleMenuPortal() {
        val host = SonifyHeaderHostState()
        val owner = SonifyHeaderOwner("house", "page", "entry")
        val progress = mutableFloatStateOf(1f)
        val anchor = GlasmioMenuAnchorState()

        compose.setContent {
            GlasmioTheme(appearance = GlassAppearance(reduceTransparency = true)) {
                val backdrop = rememberLayerBackdrop()
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    CompositionLocalProvider(
                        LocalSonifyHeaderHost provides host,
                        LocalSonifyHeaderOwner provides owner,
                    ) {
                        RegisterSonifyHeader(
                            trailing = {
                                SonifyHeaderAction(
                                    actionKey = "refresh",
                                    visualKey = "refresh",
                                    contentDescription = "Refresh",
                                    glassHosted = true,
                                    onClick = {},
                                ) { Text("R") }
                                SonifyHeaderAction(
                                    actionKey = "overflow",
                                    visualKey = "ellipsis",
                                    contentDescription = "Menu",
                                    glassHosted = true,
                                    menuAnchor = anchor,
                                    onClick = {},
                                ) { Text("M") }
                            },
                        )
                    }
                    SideEffect {
                        host.publishFrame("house", SonifyHeaderFrame(owner, owner, progress))
                    }
                    SonifyNavigationHeader(host, listOf("house"), backdrop)
                }
            }
        }
        compose.waitForIdle()
        val group = compose.onNodeWithTag("SonifyHeaderGroup:primary").fetchSemanticsNode().boundsInRoot
        val before = requireNotNull(anchor.liveBounds)
        assertEquals(group.width, before.width, 1f)

        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("Menu").performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(160)
            val pressed = requireNotNull(anchor.liveBounds)
            assertTrue("Pressing must deform the fused capsule", kotlin.math.abs(before.width - pressed.width) > .5f)
            compose.onNodeWithContentDescription("Menu").performTouchInput { up() }
            compose.mainClock.advanceTimeBy(1000)
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.runOnIdle {
            val acquired = requireNotNull(anchor.acquire())
            assertTrue("Menu must acquire the complete fused capsule", anchor.isGroupedSource)
            assertTrue(anchor.sourceHasGlassBackground)
            assertEquals(group.width, acquired.width, 1f)
            anchor.release()
        }
        compose.onNodeWithContentDescription("Refresh").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Menu").assertCountEquals(1)
    }

    @Composable
    private fun TestPage(owner: SonifyHeaderOwner, menuTag: String, onClick: () -> Unit) {
        CompositionLocalProvider(LocalSonifyHeaderOwner provides owner) {
            RegisterSonifyHeader(
                leading = {
                    SonifyHeaderAction("navigation-back", "navigation-back", "Back") {
                        Box(Modifier.size(44.dp).testTag("back").clickable(onClick = onClick))
                    }
                },
                trailing = {
                    SonifyHeaderAction("menu", menuTag, menuTag) {
                        Box(Modifier.size(44.dp).testTag(menuTag).clickable(onClick = onClick))
                    }
                },
            )
        }
    }
}
