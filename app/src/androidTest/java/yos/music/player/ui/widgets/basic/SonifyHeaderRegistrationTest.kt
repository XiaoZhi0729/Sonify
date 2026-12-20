package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private val LocalHeaderTestLabel = staticCompositionLocalOf { "root" }

class SonifyHeaderRegistrationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun destinationWaitsUntilItsHeaderDeclarationsAreCollected() {
        val nav = Any()
        val source = SonifyHeaderOwner(nav, "source", "source-entry")
        val target = SonifyHeaderOwner(nav, "target", "target-entry")
        val showTarget = mutableStateOf(false)
        lateinit var host: SonifyHeaderHostState

        compose.mainClock.autoAdvance = false
        compose.setContent {
            host = rememberSonifyHeaderHostState()
            val progress = remember { mutableStateOf(.1f) }
            CompositionLocalProvider(
                LocalSonifyHeaderHost provides host,
                LocalSonifyHeaderOwner provides source,
            ) {
                RegisterSonifyHeader(leading = {
                    SonifyHeaderAction("navigation-back", "navigation-back", "source back") { Text("Back") }
                })
            }
            if (showTarget.value) {
                CompositionLocalProvider(
                    LocalSonifyHeaderHost provides host,
                    LocalSonifyHeaderOwner provides target,
                ) {
                    RegisterSonifyHeader(leading = {
                        SonifyHeaderAction("navigation-back", "navigation-back", "target back") { Text("Back") }
                    })
                }
            }
            SideEffect {
                host.publishFrame(
                    nav,
                    if (showTarget.value) SonifyHeaderFrame(source, target, progress)
                    else SonifyHeaderFrame(source, source, progress),
                )
            }
        }

        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        assertEquals("source back", host.resolve(listOf(nav))!!.to.leadingActions.single().contentDescription)

        compose.runOnIdle { showTarget.value = true }
        compose.waitForIdle()
        assertEquals("source back", host.resolve(listOf(nav))!!.to.leadingActions.single().contentDescription)

        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        assertEquals("target back", host.resolve(listOf(nav))!!.to.leadingActions.single().contentDescription)
    }

    @Test
    fun declarationHasOneVisualAndUsesLatestPageContextAndCallback() {
        val version = mutableStateOf(1)
        var clickedVersion = 0
        compose.setContent {
            MaterialTheme {
                val host = rememberSonifyHeaderHostState()
                val owner = remember { SonifyHeaderOwner("house", "slot", "entry") }
                val progress = remember { mutableStateOf(1f) }
                val backdrop = rememberCanvasBackdrop(Color.White)
                SideEffect { host.publishFrame("house", SonifyHeaderFrame(owner, owner, progress)) }
                Box {
                    val callbackVersion = version.value
                    CompositionLocalProvider(
                        LocalSonifyHeaderHost provides host,
                        LocalSonifyHeaderOwner provides owner,
                        LocalHeaderTestLabel provides "page action",
                    ) {
                        RegisterSonifyHeader(trailing = {
                            SonifyHeaderAction(actionKey = "action", visualKey = "same-icon") {
                                Button(onClick = { clickedVersion = callbackVersion }) {
                                    Text(LocalHeaderTestLabel.current)
                                }
                            }
                        })
                    }
                    SonifyNavigationHeader(host, listOf("house"), backdrop)
                }
            }
        }

        compose.onAllNodesWithText("page action").assertCountEquals(1)
        compose.onNodeWithText("page action").performClick()
        compose.runOnIdle {
            assertEquals(1, clickedVersion)
            version.value = 2
        }
        compose.onAllNodesWithText("page action").assertCountEquals(1)
        compose.onNodeWithText("page action").performClick()
        compose.runOnIdle { assertEquals(2, clickedVersion) }
    }

    @Test
    fun conditionalActionInsertionKeepsSourceOrder() {
        val showFirst = mutableStateOf(false)
        lateinit var host: SonifyHeaderHostState
        compose.setContent {
            host = rememberSonifyHeaderHostState()
            val owner = remember { SonifyHeaderOwner("house", "slot", "entry") }
            val progress = remember { mutableStateOf(1f) }
            SideEffect { host.publishFrame("house", SonifyHeaderFrame(owner, owner, progress)) }
            CompositionLocalProvider(
                LocalSonifyHeaderHost provides host,
                LocalSonifyHeaderOwner provides owner,
            ) {
                RegisterSonifyHeader(trailing = {
                    if (showFirst.value) {
                        SonifyHeaderAction("first", "first") { Text("first") }
                    }
                    SonifyHeaderAction("second", "second") { Text("second") }
                })
            }
        }

        compose.runOnIdle {
            assertEquals(listOf("second"), host.resolve(listOf("house"))!!.to.trailingActions.map { it.key })
            showFirst.value = true
        }
        compose.runOnIdle {
            assertEquals(listOf("first", "second"), host.resolve(listOf("house"))!!.to.trailingActions.map { it.key })
        }
    }

    @Test
    fun persistentOverflowDismissesSourceOwnerWithoutDismissingDestination() {
        val source = SonifyHeaderOwner("house", "source", "source-entry")
        val destination = SonifyHeaderOwner("house", "destination", "destination-entry")
        val owner = mutableStateOf(source)
        val sourceExpanded = mutableStateOf(true)
        val destinationExpanded = mutableStateOf(false)
        var sourceDismissals = 0
        var destinationDismissals = 0
        compose.setContent {
            val currentOwner = owner.value
            CompositionLocalProvider(LocalSonifyHeaderOwner provides currentOwner) {
                DismissSonifyHeaderMenuOnOwnerChange(
                    expanded = if (currentOwner == source) sourceExpanded.value else destinationExpanded.value,
                    onDismiss = {
                        if (currentOwner == source) {
                            sourceExpanded.value = false
                            sourceDismissals++
                        } else {
                            destinationExpanded.value = false
                            destinationDismissals++
                        }
                    },
                )
            }
        }

        compose.runOnIdle { owner.value = destination }
        compose.runOnIdle {
            assertEquals(false, sourceExpanded.value)
            assertEquals(1, sourceDismissals)
            assertEquals(0, destinationDismissals)
        }
    }
}
