/*
 * Adapted from Glasmio (https://github.com/NEORUAA/Glasmio), Apache-2.0 License.
 */
package yos.music.player.liquidmenu

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath

fun DrawScope.clipGlassShape(
    bounds: Rect,
    radius: Float,
    shape: Shape,
    outline: Path,
    draw: DrawScope.() -> Unit,
) {
    if (bounds.isEmpty) return
    clipPath(outline, block = draw)
}
