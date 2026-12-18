package yos.music.player.ui.pages.discovery

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import yos.music.player.ui.widgets.basic.LocalSonifySidebarMorphing
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/** 不依赖 FM 接口或封面加载，直接验证采样源 → 材质 → 内容的真实像素链。 */
class PersonalFmGlassStageTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun glassSamplesCoversBelowItsSurfaceAndText() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        compose.setContent {
            val backdrop = rememberLayerBackdrop()
            val effects = remember<BackdropEffectScope.() -> Unit> {
                { blur(12.dp.toPx()) }
            }
            val surface = remember<DrawScope.() -> Unit> {
                { drawRect(Color.White.copy(alpha = 0.40f)) }
            }
            PersonalFmGlassStage(
                backdrop = backdrop,
                glassOn = true,
                shape = ContinuousRoundedRectangle(14.dp),
                frostedEffects = effects,
                frostedSurface = surface,
                modifier = Modifier.size(width = 280.dp, height = FmStageHeight),
                glassModifier = Modifier.testTag("glass"),
                backdropContent = {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    0f to Color.Red,
                                    0.49f to Color.Red,
                                    0.51f to Color.Blue,
                                    1f to Color.Blue,
                                    start = Offset.Zero,
                                    end = Offset.Infinite
                                )
                            )
                    )
                }
            ) {
                Text("电台", color = Color.Black)
            }
        }

        val image = compose.onNodeWithTag("glass").captureToImage()
        val center = image.toPixelMap()[image.width / 2, image.height / 2]
        assertTrue(
            "玻璃必须采样背后红蓝封面，而不是纯色或另一张图：$center",
            center.red > 0.15f && center.blue > 0.15f
        )
    }

    @Test
    fun staticSampleReusesItsPixelsUntilTheCaptureVersionChanges() {
        val scene = StaticCaptureScene()
        installStaticScene(scene)
        assertSample(Color.Red)
        val initialRecords = scene.records.get()

        compose.runOnIdle { scene.color.value = Color.Blue }
        assertSample(Color.Red)
        assertEquals(initialRecords, scene.records.get())

        compose.runOnIdle { scene.version.longValue++ }
        assertSample(Color.Blue)
        assertTrue(scene.records.get() > initialRecords)
    }

    @Test
    fun liveCaptureKeepsTheFinalPixelsAfterScrollingEnds() {
        val scene = StaticCaptureScene()
        installStaticScene(scene)
        assertSample(Color.Red)

        compose.runOnIdle {
            scene.live.value = true
            scene.color.value = Color.Blue
        }
        assertSample(Color.Blue)

        compose.runOnIdle {
            scene.live.value = false
            scene.color.value = Color.Green
        }
        assertSample(Color.Green)
        val settledRecords = scene.records.get()

        compose.runOnIdle { scene.redraw.intValue++ }
        assertSample(Color.Green)
        assertEquals(settledRecords, scene.records.get())
    }

    @Test
    fun morphingDefersChangedPixelsWithoutConsumingThePendingCapture() {
        val scene = StaticCaptureScene()
        installStaticScene(scene)
        assertSample(Color.Red)
        val initialRecords = scene.records.get()

        compose.runOnIdle {
            scene.morphing.value = true
            scene.color.value = Color.Blue
            scene.version.longValue++
        }
        assertSample(Color.Red)
        assertEquals(initialRecords, scene.records.get())

        compose.runOnIdle { scene.morphing.value = false }
        assertSample(Color.Blue)
        assertTrue(scene.records.get() > initialRecords)
    }

    private fun installStaticScene(scene: StaticCaptureScene) {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        compose.setContent {
            val backdrop = rememberLayerBackdrop()
            val capture = remember<ContentDrawScope.() -> Unit> {
                {
                    drawRect(Color.Black)
                    drawContent()
                    scene.records.incrementAndGet()
                }
            }
            CompositionLocalProvider(LocalSonifySidebarMorphing provides { scene.morphing.value }) {
                PersonalFmGlassStage(
                    backdrop = backdrop,
                    glassOn = false,
                    shape = ContinuousRoundedRectangle(FmGlassCorner),
                    frostedEffects = {},
                    frostedSurface = {},
                    modifier = Modifier.size(width = 280.dp, height = FmStageHeight),
                    glassModifier = Modifier.testTag("static_glass"),
                    staticBackdropOnDraw = capture,
                    staticCaptureActive = { scene.live.value },
                    staticCaptureKey = FmCaptureVersion { scene.version.longValue },
                    backdropContent = {
                        Box(
                            Modifier.fillMaxSize().drawBehind {
                                // 强制源重绘，但保持采样输入不变，验证真正的纹理复用。
                                scene.redraw.intValue
                                drawRect(scene.color.value)
                            }
                        )
                    },
                    content = {}
                )
            }
        }
    }

    private fun assertSample(expected: Color) {
        compose.waitForIdle()
        val image = compose.onNodeWithTag("static_glass").captureToImage()
        val actual = image.toPixelMap()[image.width / 2, image.height / 2]
        assertTrue(
            "采样像素应为 $expected，实际为 $actual",
            abs(expected.red - actual.red) < 0.06f &&
                abs(expected.green - actual.green) < 0.06f &&
                abs(expected.blue - actual.blue) < 0.06f && actual.alpha > 0.95f
        )
    }

    private class StaticCaptureScene {
        val color = mutableStateOf(Color.Red)
        val version = mutableLongStateOf(0L)
        val live = mutableStateOf(false)
        val morphing = mutableStateOf(false)
        val redraw = mutableIntStateOf(0)
        val records = AtomicInteger()
    }
}
