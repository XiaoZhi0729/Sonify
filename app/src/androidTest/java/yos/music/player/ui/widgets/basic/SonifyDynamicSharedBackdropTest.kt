package yos.music.player.ui.widgets.basic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SonifyDynamicSharedBackdropTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun bottomSampleFollowsPageHeightAfterRotation() {
        val landscape = mutableStateOf(true)
        compose.setContent {
            val source = rememberLayerBackdrop()
            val backdrop = rememberSonifyDynamicSharedBackdrop(source, activeCleanSource = source)
            Box(
                Modifier.size(
                    width = if (landscape.value) 304.dp else 256.dp,
                    height = if (landscape.value) 256.dp else 352.dp,
                )
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .conditionalLayerBackdrop(source, captureEnabled = true, reuseContent = true)
                        .trackBackdropPosition(source)
                        .drawBehind {
                            drawRect(Color.Red)
                            val stripHeight = 48.dp.toPx()
                            drawRect(
                                color = Color.Blue,
                                topLeft = Offset(0f, size.height - stripHeight),
                                size = Size(size.width, stripHeight),
                            )
                        }
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .size(width = 96.dp, height = 32.dp)
                        .background(Color.Black)
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { RectangleShape },
                            effects = {},
                            highlight = { null },
                            shadow = { null },
                            innerShadow = { null },
                        )
                        .testTag("bottom_sample")
                )
            }
        }

        assertBottomSample(Color.Blue)
        compose.runOnIdle { landscape.value = false }
        assertBottomSample(Color.Blue)
        compose.runOnIdle { landscape.value = true }
        assertBottomSample(Color.Blue)
    }

    private fun assertBottomSample(color: Color) {
        val image = compose.onNodeWithTag("bottom_sample").captureToImage()
        assertEquals(color, image.toPixelMap()[image.width / 2, image.height / 2])
    }
}
