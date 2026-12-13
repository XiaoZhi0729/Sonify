/*
 * Copyright 2025 Kyant
 * Copyright 2026 Glasmio contributors
 * SPDX-License-Identifier: Apache-2.0
 *
 * Adapted from AndroidLiquidGlass 2.0.1 generic capture/effect infrastructure.
 * Modified for Glasmio's owned namespace and Android material renderer.
 */

package yos.music.player.liquidmenu.render.effects

import androidx.annotation.FloatRange
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import yos.music.player.liquidmenu.render.BackdropEffectScope
import yos.music.player.liquidmenu.render.BackdropEffectScopeImpl
import yos.music.player.liquidmenu.render.isRenderEffectSupported

fun BackdropEffectScope.blur(
    @FloatRange(from = 0.0) radius: Float,
    edgeTreatment: TileMode = TileMode.Clamp
) {
    if (!isRenderEffectSupported()) return
    if (!radius.isFinite() || radius <= 0f) return

    if (edgeTreatment != TileMode.Clamp || renderEffect != null) {
        if (radius > padding) {
            padding = radius
        }
    }

    val input = renderEffect
    renderEffect = if (this is BackdropEffectScopeImpl) {
        cachedResource("Glasmio.PlatformBlur") { LastBlur() }.get(input, radius, edgeTreatment)
    } else {
        BlurEffect(input, radius, radius, edgeTreatment)
    }
}

/** Keep a single entry per attached node, including when the radius is animated. */
private class LastBlur {
    private var input: RenderEffect? = null
    private var radius = Float.NaN
    private var tileMode = TileMode.Clamp
    private var effect: RenderEffect? = null

    fun get(input: RenderEffect?, radius: Float, tileMode: TileMode): RenderEffect {
        val previous = effect
        if (previous != null && this.input === input && this.radius == radius && this.tileMode == tileMode) {
            return previous
        }
        val updated = BlurEffect(input, radius, radius, tileMode)
        this.input = input
        this.radius = radius
        this.tileMode = tileMode
        effect = updated
        return updated
    }
}
