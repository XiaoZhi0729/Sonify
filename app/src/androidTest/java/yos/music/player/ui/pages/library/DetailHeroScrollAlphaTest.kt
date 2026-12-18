package yos.music.player.ui.pages.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Exercise the production alpha state with actual lazy-list measurement and draw observation. */
class DetailHeroScrollAlphaTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun rawScrollReadsInvalidateArtworkEvenWhileAlphaStaysOpaque() {
        val probe = showHeroProbe(isolateScrollAlpha = false)
        var previousDraws = compose.runOnIdle { probe.draws }
        for (fraction in listOf(0.1f, 0.2f, 0.4f)) {
            val offset = (probe.heroHeightPx * fraction).toInt()
            compose.runOnIdle { probe.listState.requestScrollToItem(0, offset) }
            compose.runOnIdle {
                assertEquals(1f, probe.drawnAlpha, 0f)
                assertTrue(probe.draws > previousDraws)
                previousDraws = probe.draws
            }
        }
    }

    @Test
    fun opaqueScrollMovesLayerWithoutRecordingArtworkAgain() {
        val probe = showHeroProbe()
        val initialDraws = compose.runOnIdle {
            assertEquals(1f, probe.alpha.value, 0f)
            assertTrue(probe.draws > 0)
            probe.draws
        }
        val initialLayerUpdates = compose.runOnIdle { probe.layerUpdates }

        for (fraction in listOf(0.1f, 0.2f, 0.4f)) {
            val offset = (probe.heroHeightPx * fraction).toInt()
            compose.runOnIdle { probe.listState.requestScrollToItem(0, offset) }
            compose.runOnIdle {
                assertEquals(-offset.toFloat(), probe.translationY, 0f)
                assertEquals(1f, probe.alpha.value, 0f)
                assertEquals(initialDraws, probe.draws)
            }
        }
        compose.runOnIdle { assertTrue(probe.layerUpdates > initialLayerUpdates) }
    }

    @Test
    fun fadeAndOverscrollKeepOriginalAlphaAndHideAfterHeroLeaves() {
        val probe = showHeroProbe()
        val offset = (probe.heroHeightPx - probe.bandHeightPx * 0.5f).toInt()
        compose.runOnIdle { probe.listState.requestScrollToItem(0, offset) }
        val expected = (probe.heroHeightPx - offset) / probe.bandHeightPx
        compose.runOnIdle {
            assertEquals(expected, probe.alpha.value, 1e-6f)
            assertEquals(expected, probe.drawnAlpha, 1e-6f)
            probe.overscroll.floatValue = -probe.bandHeightPx * 0.25f
        }
        compose.runOnIdle {
            assertEquals(expected - 0.25f, probe.drawnAlpha, 1e-6f)
            probe.overscroll.floatValue = probe.bandHeightPx
        }
        compose.runOnIdle {
            // Positive pull-down stretches the layer but never changes the fade calculation.
            assertEquals(expected, probe.drawnAlpha, 1e-6f)
            probe.listState.requestScrollToItem(0, probe.heroHeightPx.toInt())
        }
        compose.runOnIdle {
            assertEquals(0f, probe.alpha.value, 0f)
            assertEquals(0f, probe.drawnAlpha, 0f)
            probe.listState.requestScrollToItem(1)
        }
        compose.runOnIdle {
            assertEquals(0f, probe.alpha.value, 0f)
            probe.overscroll.floatValue = 0f
            probe.listState.requestScrollToItem(0)
        }
        compose.runOnIdle {
            assertEquals(1f, probe.alpha.value, 0f)
            assertEquals(1f, probe.drawnAlpha, 0f)
        }
    }

    private fun showHeroProbe(isolateScrollAlpha: Boolean = true): HeroProbe {
        val probe = HeroProbe()
        compose.setContent {
            probe.listState = rememberLazyListState()
            probe.overscroll = remember { mutableFloatStateOf(0f) }
            with(LocalDensity.current) {
                probe.heroHeightPx = 300.dp.roundToPx().toFloat()
                probe.bandHeightPx = 100.dp.roundToPx().toFloat()
            }
            probe.alpha = if (isolateScrollAlpha) {
                rememberDetailHeroScrollAlpha(
                    listState = probe.listState,
                    overscrollYState = probe.overscroll,
                    heroHeightPx = probe.heroHeightPx,
                    bandHeightPx = probe.bandHeightPx,
                )
            } else {
                // The former production pipeline: the draw scope observes raw scroll reads.
                remember {
                    object : State<Float> {
                        override val value: Float
                            get() = detailHeroScrollAlpha(
                                probe.listState, probe.overscroll,
                                probe.heroHeightPx, probe.bandHeightPx,
                            )
                    }
                }
            }
            Box(Modifier.size(width = 240.dp, height = 400.dp)) {
                LazyColumn(state = probe.listState, modifier = Modifier.fillMaxSize()) {
                    item(DetailHeroItemKey) { Spacer(Modifier.height(400.dp)) }
                    items(20) { Spacer(Modifier.height(64.dp)) }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(400.dp)
                        .graphicsLayer {
                            val hero = probe.listState.layoutInfo.visibleItemsInfo
                                .firstOrNull()?.takeIf { it.key == DetailHeroItemKey }
                            translationY = hero?.offset?.toFloat() ?: -probe.heroHeightPx
                            probe.translationY = translationY
                            probe.layerUpdates++
                        }
                        .drawWithCache {
                            onDrawWithContent {
                                probe.draws++
                                probe.drawnAlpha = probe.alpha.value
                                drawRect(Color.Red, alpha = probe.drawnAlpha)
                            }
                        }
                )
            }
        }
        compose.waitForIdle()
        return probe
    }

    private class HeroProbe {
        lateinit var listState: LazyListState
        lateinit var overscroll: MutableFloatState
        lateinit var alpha: State<Float>
        var heroHeightPx = 0f
        var bandHeightPx = 0f
        var draws = 0
        var layerUpdates = 0
        var translationY = 0f
        var drawnAlpha = 0f
    }
}
