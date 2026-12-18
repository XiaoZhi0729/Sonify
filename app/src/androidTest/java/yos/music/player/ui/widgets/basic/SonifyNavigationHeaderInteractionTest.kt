package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import org.junit.Assert.assertEquals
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
