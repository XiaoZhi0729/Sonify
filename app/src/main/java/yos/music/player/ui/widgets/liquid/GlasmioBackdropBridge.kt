package yos.music.player.ui.widgets.liquid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop as LegacyBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop as legacyEmptyBackdrop
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop as glasmioEmptyBackdrop

/**
 * 迁移过渡期零拷贝双向桥接（Phase 6 移除 `com.kyant.backdrop` 时一并删除）：
 *
 * 旧库 [LegacyBackdrop] 与 Glasmio [GlasmioBackdrop] 的核心绘制契约完全同构
 * （均为 `DrawScope.drawBackdrop(density, coordinates, layerBlock)`）。
 * 通过本文件实现双向零拷贝适配与自动拆包，使“已迁 Glasmio 的控件”与“尚未迁移的旧页面”
 * （以及反向组合）在 Phase 1~5 期间无缝共存，每改 1~2 个文件即可独立编译与真机验证。
 */
fun LegacyBackdrop.asGlasmioBackdrop(): GlasmioBackdrop = when (this) {
    is GlasmioToLegacyBackdropAdapter -> glasmio
    else -> LegacyToGlasmioBackdropAdapter(this)
}

fun GlasmioBackdrop.asLegacyBackdrop(): LegacyBackdrop = when (this) {
    is LegacyToGlasmioBackdropAdapter -> legacy
    else -> GlasmioToLegacyBackdropAdapter(this)
}

@Composable
fun rememberGlasmioBackdrop(legacy: LegacyBackdrop?): GlasmioBackdrop = remember(legacy) {
    legacy?.asGlasmioBackdrop() ?: glasmioEmptyBackdrop()
}

@Composable
fun rememberLegacyBackdrop(glasmio: GlasmioBackdrop?): LegacyBackdrop = remember(glasmio) {
    glasmio?.asLegacyBackdrop() ?: legacyEmptyBackdrop()
}

@Composable
fun ProvideGlasmioBackdropFromLegacy(
    legacy: LegacyBackdrop?,
    content: @Composable () -> Unit,
) {
    GlasmioBackdropProvider(
        backdrop = rememberGlasmioBackdrop(legacy),
        content = content,
    )
}

@Immutable
private class LegacyToGlasmioBackdropAdapter(
    val legacy: LegacyBackdrop,
) : GlasmioBackdrop {
    override val isCoordinatesDependent: Boolean
        get() = legacy.isCoordinatesDependent

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(legacy) {
            drawBackdrop(density, coordinates, layerBlock)
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is LegacyToGlasmioBackdropAdapter && legacy == other.legacy)

    override fun hashCode(): Int = legacy.hashCode()
}

@Immutable
private class GlasmioToLegacyBackdropAdapter(
    val glasmio: GlasmioBackdrop,
) : LegacyBackdrop {
    override val isCoordinatesDependent: Boolean
        get() = glasmio.isCoordinatesDependent

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(glasmio) {
            drawBackdrop(density, coordinates, layerBlock)
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is GlasmioToLegacyBackdropAdapter && glasmio == other.glasmio)

    override fun hashCode(): Int = glasmio.hashCode()
}
