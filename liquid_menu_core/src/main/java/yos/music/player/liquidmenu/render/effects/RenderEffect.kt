/*
 * Copyright 2025 Kyant
 * Copyright 2026 Glasmio contributors
 * SPDX-License-Identifier: Apache-2.0
 *
 * Adapted from AndroidLiquidGlass 2.0.1 generic capture/effect infrastructure.
 * Modified for Glasmio's owned namespace and Android material renderer.
 */

package yos.music.player.liquidmenu.render.effects

import androidx.compose.ui.graphics.RenderEffect
import yos.music.player.liquidmenu.render.BackdropEffectScope
import yos.music.player.liquidmenu.render.RuntimeShader
import yos.music.player.liquidmenu.render.internal.RuntimeShaderEffect
import yos.music.player.liquidmenu.render.internal.chain
import yos.music.player.liquidmenu.render.isRenderEffectSupported
import yos.music.player.liquidmenu.render.isRuntimeShaderSupported

fun BackdropEffectScope.effect(effect: RenderEffect) {
    if (!isRenderEffectSupported()) return

    renderEffect = renderEffect.chain(effect)
}

fun BackdropEffectScope.runtimeShaderEffect(
    key: String,
    shaderString: String,
    uniformShaderName: String,
    block: RuntimeShader.() -> Unit
) {
    if (!isRuntimeShaderSupported()) return

    val effect =
        RuntimeShaderEffect(
            runtimeShader = obtainRuntimeShader(key, shaderString).apply(block),
            uniformShaderName = uniformShaderName
        )
    renderEffect = renderEffect.chain(effect)
}
