package yos.music.player

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints

/** Keep measured coordinates while hidden and retire the fade layer when settled opaque. */
internal fun Modifier.bottomChromeFade(
    strategy: CompositingStrategy = CompositingStrategy.Auto,
    opacity: () -> Float,
): Modifier = this then BottomChromeFadeElement(strategy, opacity)

private class BottomChromeFadeElement(
    private val strategy: CompositingStrategy,
    private val opacity: () -> Float,
) : ModifierNodeElement<BottomChromeFadeNode>() {
    override fun create() = BottomChromeFadeNode(strategy, opacity)

    override fun update(node: BottomChromeFadeNode) {
        node.strategy = strategy
        node.opacity = opacity
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "bottomChromeFade"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BottomChromeFadeElement) return false
        return strategy == other.strategy && opacity == other.opacity
    }

    override fun hashCode(): Int = 31 * strategy.hashCode() + opacity.hashCode()
}

private class BottomChromeFadeNode(
    strategy: CompositingStrategy,
    opacity: () -> Float,
) : Modifier.Node(), LayoutModifierNode {
    var strategy by mutableStateOf(strategy)
    var opacity by mutableStateOf(opacity)
    private val opaque = derivedStateOf(structuralEqualityPolicy()) { this.opacity() >= 1f }
    private val layer: GraphicsLayerScope.() -> Unit = {
        compositingStrategy = this@BottomChromeFadeNode.strategy
        alpha = this@BottomChromeFadeNode.opacity()
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val child = measurable.measure(constraints)
        return layout(child.width, child.height) {
            if (!opaque.value) {
                child.placeWithLayer(0, 0, layerBlock = layer)
            } else {
                child.place(0, 0)
            }
        }
    }
}
