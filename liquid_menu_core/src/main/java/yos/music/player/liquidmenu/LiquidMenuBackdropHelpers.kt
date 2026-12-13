/*
 * Adapted from Glasmio (https://github.com/NEORUAA/Glasmio), Apache-2.0 License.
 */
package yos.music.player.liquidmenu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import yos.music.player.liquidmenu.render.Backdrop
import yos.music.player.liquidmenu.render.BackdropLuminance
import yos.music.player.liquidmenu.render.backdrops.LayerBackdrop
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Optional fast-path viewport sampler implemented by backdrops that know how to crop-draw. */
interface ViewportBackdrop : Backdrop {
    fun DrawScope.drawViewport(density: Density, coordinates: LayoutCoordinates, viewport: Rect)
}

private val backdropSourcePositions = WeakHashMap<LayerBackdrop, WeakReference<LayoutCoordinates>>()
private val backdropSourceFrames = WeakHashMap<LayerBackdrop, State<Int>>()

fun Modifier.trackBackdropPosition(backdrop: LayerBackdrop, frameVersion: State<Int>? = null): Modifier {
    frameVersion?.let { backdropSourceFrames[backdrop] = it }
    return onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            backdropSourcePositions[backdrop] = WeakReference(coordinates)
        }
    }
}

class CrossWindowBackdrop(
    private val source: LayerBackdrop,
    private val sourceFrame: State<Int>? = null,
) : Backdrop {
    private val sourceToGlass = Matrix()
    private val screenToGlass = Matrix()

    override val isCoordinatesDependent: Boolean get() = true

    override fun observeSourceChanges(observer: () -> Unit): () -> Unit = source.observeSourceChanges(observer)

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val glassCoordinates = coordinates ?: return
        if (!glassCoordinates.isAttached) return
        val sourceCoordinates = backdropSourcePositions[source]?.get()?.takeIf { it.isAttached } ?: return
        val crossWindow = glassCoordinates.findRootCoordinates() !== sourceCoordinates.findRootCoordinates()
        if (crossWindow) {
            (sourceFrame ?: backdropSourceFrames[source])?.value
        }
        sourceToGlass.reset()
        sourceCoordinates.transformToScreen(sourceToGlass)
        screenToGlass.reset()
        glassCoordinates.transformToScreen(screenToGlass)
        screenToGlass.invert()
        sourceToGlass *= screenToGlass
        withTransform({
            transform(sourceToGlass)
        }) {
            drawLayer(source.graphicsLayer)
        }
    }
}

@Composable
fun rememberCrossWindowBackdrop(backdrop: Backdrop): Backdrop = remember(backdrop) {
    if (backdrop is LayerBackdrop) CrossWindowBackdrop(backdrop) else backdrop
}

/** Luminance readback is disabled on menus (no GPU->CPU readback stall). */
fun Modifier.sampleBackdropLuminance(
    backdrop: Backdrop,
    luminanceState: BackdropLuminance,
    sampleBounds: (() -> Rect)? = null,
): Modifier = this
