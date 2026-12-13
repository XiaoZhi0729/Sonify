/*
 * Copyright 2025 Kyant
 * Copyright 2026 Glasmio contributors
 * SPDX-License-Identifier: Apache-2.0
 *
 * Adapted from AndroidLiquidGlass 2.0.1 generic capture/effect infrastructure.
 * Modified for Glasmio's owned namespace and Android material renderer.
 */

package yos.music.player.liquidmenu.render.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import yos.music.player.liquidmenu.render.Backdrop

@Composable
fun rememberCanvasBackdrop(
    onDraw: DrawScope.() -> Unit
): Backdrop {
    return remember(onDraw) {
        CanvasBackdrop(onDraw)
    }
}

/** Draw the same local fill as drawRect while exposing its finite support to native filters. */
@Composable
fun rememberCanvasBackdrop(color: Color): Backdrop = remember(color) { CanvasBackdrop({ drawRect(color) }, true) }

internal fun Backdrop.isLocalColorFill(): Boolean = this is CanvasBackdrop && fillsLocalSize

/** Only these private built-in implementations ignore the supplied coordinates argument. */
internal fun Backdrop.hasBuiltInCoordinateIndependentSource(): Boolean =
    this is CanvasBackdrop || this === emptyBackdrop()

@Immutable
private class CanvasBackdrop(
    val onDraw: DrawScope.() -> Unit,
    val fillsLocalSize: Boolean = false,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        onDraw()
    }
}
