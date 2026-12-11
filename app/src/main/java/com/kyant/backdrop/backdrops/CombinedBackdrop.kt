package com.kyant.backdrop.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop

@Composable
fun rememberCombinedBackdrop(
    backdrop1: Backdrop,
    backdrop2: Backdrop
): Backdrop {
    return remember(backdrop1, backdrop2) {
        Combined2Backdrops(backdrop1, backdrop2)
    }
}

@Composable
fun rememberCombinedBackdrop(
    backdrop1: Backdrop,
    backdrop2: Backdrop,
    backdrop3: Backdrop
): Backdrop {
    return remember(backdrop1, backdrop2, backdrop3) {
        Combined3Backdrops(backdrop1, backdrop2, backdrop3)
    }
}

@Composable
fun rememberCombinedBackdrop(vararg backdrops: Backdrop): Backdrop {
    return remember(*backdrops) {
        CombinedBackdrops(*backdrops)
    }
}

@Immutable
private class Combined2Backdrops(
    val backdrop1: Backdrop,
    val backdrop2: Backdrop
) : Backdrop {

    override val isCoordinatesDependent: Boolean =
        backdrop1.isCoordinatesDependent || backdrop2.isCoordinatesDependent

    // 采样侧靠 contentVersion 判断是否可跳过重录；组合源必须汇总子源版本，
    // 否则任一子层重录后组合侧仍显示旧版（底栏滑块长按会“冻住”）。
    override val contentVersion: Int
        get() = backdrop1.contentVersion * 31 + backdrop2.contentVersion

    override fun sampleBoundsTopLeft(coordinates: LayoutCoordinates?): Offset =
        when {
            backdrop1.isCoordinatesDependent -> backdrop1.sampleBoundsTopLeft(coordinates)
            backdrop2.isCoordinatesDependent -> backdrop2.sampleBoundsTopLeft(coordinates)
            else -> Offset.Zero
        }

    override fun sampleBoundsBottomRight(coordinates: LayoutCoordinates?, size: Size): Offset =
        when {
            backdrop1.isCoordinatesDependent -> backdrop1.sampleBoundsBottomRight(coordinates, size)
            backdrop2.isCoordinatesDependent -> backdrop2.sampleBoundsBottomRight(coordinates, size)
            else -> Offset.Zero
        }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        with(backdrop1) { drawBackdrop(density, coordinates, layerBlock) }
        with(backdrop2) { drawBackdrop(density, coordinates, layerBlock) }
    }
}

@Immutable
private class Combined3Backdrops(
    val backdrop1: Backdrop,
    val backdrop2: Backdrop,
    val backdrop3: Backdrop
) : Backdrop {

    override val isCoordinatesDependent: Boolean =
        backdrop1.isCoordinatesDependent ||
                backdrop2.isCoordinatesDependent ||
                backdrop3.isCoordinatesDependent

    override val contentVersion: Int
        get() = (backdrop1.contentVersion * 31 + backdrop2.contentVersion) * 31 +
            backdrop3.contentVersion

    override fun sampleBoundsTopLeft(coordinates: LayoutCoordinates?): Offset =
        when {
            backdrop1.isCoordinatesDependent -> backdrop1.sampleBoundsTopLeft(coordinates)
            backdrop2.isCoordinatesDependent -> backdrop2.sampleBoundsTopLeft(coordinates)
            backdrop3.isCoordinatesDependent -> backdrop3.sampleBoundsTopLeft(coordinates)
            else -> Offset.Zero
        }

    override fun sampleBoundsBottomRight(coordinates: LayoutCoordinates?, size: Size): Offset =
        when {
            backdrop1.isCoordinatesDependent -> backdrop1.sampleBoundsBottomRight(coordinates, size)
            backdrop2.isCoordinatesDependent -> backdrop2.sampleBoundsBottomRight(coordinates, size)
            backdrop3.isCoordinatesDependent -> backdrop3.sampleBoundsBottomRight(coordinates, size)
            else -> Offset.Zero
        }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        with(backdrop1) { drawBackdrop(density, coordinates, layerBlock) }
        with(backdrop2) { drawBackdrop(density, coordinates, layerBlock) }
        with(backdrop3) { drawBackdrop(density, coordinates, layerBlock) }
    }
}

@Immutable
private class CombinedBackdrops(
    vararg val backdrops: Backdrop
) : Backdrop {

    override val isCoordinatesDependent: Boolean =
        backdrops.any { it.isCoordinatesDependent }

    override val contentVersion: Int
        get() {
            var v = 1
            for (b in backdrops) v = v * 31 + b.contentVersion
            return v
        }

    override fun sampleBoundsTopLeft(coordinates: LayoutCoordinates?): Offset {
        for (b in backdrops) {
            if (b.isCoordinatesDependent) return b.sampleBoundsTopLeft(coordinates)
        }
        return Offset.Zero
    }

    override fun sampleBoundsBottomRight(coordinates: LayoutCoordinates?, size: Size): Offset {
        for (b in backdrops) {
            if (b.isCoordinatesDependent) return b.sampleBoundsBottomRight(coordinates, size)
        }
        return Offset.Zero
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        backdrops.forEach { backdrop ->
            with(backdrop) { drawBackdrop(density, coordinates, layerBlock) }
        }
    }
}
