package com.kyant.backdrop.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.BackdropEffectScopeImpl
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Test

class InverseLayerScopeTest {

    private class FakeBackdropEffectScope(
        density: Float = 3f,
        fontScale: Float = 1f,
        size: Size = Size.Unspecified,
        padding: Float = 0f,
        downsampleScale: Float = 0.38f,
        override val shape: Shape = RectangleShape,
    ) : BackdropEffectScopeImpl() {
        init {
            this.density = density
            this.fontScale = fontScale
            this.size = size
            this.padding = padding
            this.downsampleScale = downsampleScale
        }
    }

    private class RecordingDrawTransform(
        override val size: Size,
    ) : DrawTransform {
        var recordedScaleX: Float = 1f
        var recordedScaleY: Float = 1f
        var recordedPivot: Offset = Offset.Unspecified

        override fun inset(left: Float, top: Float, right: Float, bottom: Float) = Unit
        override fun clipRect(left: Float, top: Float, right: Float, bottom: Float, clipOp: ClipOp) = Unit
        override fun clipPath(path: Path, clipOp: ClipOp) = Unit
        override fun translate(left: Float, top: Float) = Unit
        override fun rotate(degrees: Float, pivot: Offset) = Unit
        override fun scale(scaleX: Float, scaleY: Float, pivot: Offset) {
            recordedScaleX = scaleX
            recordedScaleY = scaleY
            recordedPivot = pivot
        }

        override fun transform(matrix: Matrix) = Unit
    }

    @Test
    fun downsampledBufferUsesRealNodeSizeForSizeDependentScale() {
        val nodeSize = Size(1004f, 174f)
        val downsampleScale = 0.38f
        val bufferSize = Size(
            ceil(nodeSize.width * downsampleScale),
            ceil(nodeSize.height * downsampleScale),
        )
        val effectScope = FakeBackdropEffectScope(
            density = 3f,
            fontScale = 1f,
            size = nodeSize,
            padding = 0f,
            downsampleScale = downsampleScale,
        )
        val transform = RecordingDrawTransform(bufferSize)
        val inverseScope = InverseLayerScope()

        var observedWidth = Float.NaN
        with(inverseScope) {
            transform.inverseTransform(effectScope) {
                observedWidth = size.width
                val scale = 1f + 16f.dp.toPx() / size.width
                scaleX = scale
                scaleY = scale
            }
        }

        val expectedRealScale = 1f + (16f * 3f) / nodeSize.width
        assertEquals(nodeSize.width, observedWidth, 1e-4f)
        assertEquals(1f / expectedRealScale, transform.recordedScaleX, 1e-6f)
        assertEquals(1f / expectedRealScale, transform.recordedScaleY, 1e-6f)
        assertEquals(Offset.Zero, transform.recordedPivot)
    }

    @Test
    fun downsampledPaddedBufferStillMatchesRealNodeSize() {
        val nodeSize = Size(1004f, 174f)
        val paddingPx = 36f
        val downsampleScale = 0.38f
        val bufferSize = Size(
            ceil((nodeSize.width + 2f * paddingPx) * downsampleScale),
            ceil((nodeSize.height + 2f * paddingPx) * downsampleScale),
        )
        val effectScope = FakeBackdropEffectScope(
            density = 3f,
            fontScale = 1f,
            size = nodeSize,
            padding = paddingPx,
            downsampleScale = downsampleScale,
        )
        val transform = RecordingDrawTransform(bufferSize)
        val inverseScope = InverseLayerScope()

        var observedSize = Size.Unspecified
        with(inverseScope) {
            transform.inverseTransform(effectScope) {
                observedSize = size
                val scale = 1f + 16f.dp.toPx() / size.width
                scaleX = scale
                scaleY = scale
            }
        }

        val expectedRealScale = 1f + 48f / nodeSize.width
        assertEquals(nodeSize, observedSize)
        assertEquals(1f / expectedRealScale, transform.recordedScaleX, 1e-6f)
        assertEquals(1f / expectedRealScale, transform.recordedScaleY, 1e-6f)
    }

    @Test
    fun unspecifiedEffectScopeSizeFallsBackWithDownsampleAndPadding() {
        val nodeSize = Size(1000f, 160f)
        val paddingPx = 20f
        val downsampleScale = 0.5f
        val bufferSize = Size(
            (nodeSize.width + 2f * paddingPx) * downsampleScale,
            (nodeSize.height + 2f * paddingPx) * downsampleScale,
        )
        val effectScope = FakeBackdropEffectScope(
            density = 3f,
            fontScale = 1f,
            size = Size.Unspecified,
            padding = paddingPx,
            downsampleScale = downsampleScale,
        )
        val transform = RecordingDrawTransform(bufferSize)
        val inverseScope = InverseLayerScope()

        var observedSize = Size.Unspecified
        with(inverseScope) {
            transform.inverseTransform(effectScope) {
                observedSize = size
                scaleX = 1.05f
                scaleY = 1.05f
            }
        }

        assertEquals(nodeSize.width, observedSize.width, 1e-3f)
        assertEquals(nodeSize.height, observedSize.height, 1e-3f)
        assertEquals(1f / 1.05f, transform.recordedScaleX, 1e-6f)
    }

    @Test
    fun plainDensityUsesDrawTransformSizeDirectly() {
        val transformSize = Size(400f, 120f)
        val transform = RecordingDrawTransform(transformSize)
        val inverseScope = InverseLayerScope()

        var observedSize = Size.Unspecified
        with(inverseScope) {
            transform.inverseTransform(Density(2f)) {
                observedSize = size
                scaleX = 1.1f
                scaleY = 1.1f
            }
        }

        assertEquals(transformSize, observedSize)
        assertEquals(1f / 1.1f, transform.recordedScaleX, 1e-6f)
    }
}
