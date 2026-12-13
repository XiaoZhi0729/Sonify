package yos.music.player.ui.widgets.dropdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import yos.music.player.liquidmenu.render.Backdrop as LiquidMenuBackdrop
import yos.music.player.liquidmenu.render.backdrops.emptyBackdrop

/**
 * 零重复录屏桥接：把 Sonify 现有的 [com.kyant.backdrop.Backdrop]（如 LocalTitlePageBackdrop /
 * LocalTitleBarGlass.backdrop）直接适配为 `:liquid_menu_core` 的 [LiquidMenuBackdrop]。
 *
 * 两者渲染契约完全同构（均是 `DrawScope.drawBackdrop(density, coordinates, layerBlock)`），
 * 因此无需为整页增加第二套录屏宿主，同窗口下零拷贝直采页面背景。
 */
@Composable
internal fun rememberLiquidMenuBackdrop(
    backdrop: com.kyant.backdrop.Backdrop?,
): LiquidMenuBackdrop = remember(backdrop) {
    if (backdrop == null) {
        emptyBackdrop()
    } else {
        object : LiquidMenuBackdrop {
            override val isCoordinatesDependent: Boolean get() = backdrop.isCoordinatesDependent

            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?,
            ) {
                with(backdrop) {
                    drawBackdrop(density, coordinates, layerBlock)
                }
            }
        }
    }
}
