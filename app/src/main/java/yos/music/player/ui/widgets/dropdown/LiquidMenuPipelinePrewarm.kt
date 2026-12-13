package yos.music.player.ui.widgets.dropdown

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LiquidMenuMorphMotion
import io.github.neoruaa.glasmio.glass.LiquidMenuMorphSurface
import io.github.neoruaa.glasmio.glass.LiquidMenuNativeField
import io.github.neoruaa.glasmio.glass.LiquidMenuShaderPrograms
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.navigation.cirro.CirroTransitionTracker
import yos.music.player.ui.theme.isFlamingoInDarkMode

/**
 * 进程级共享的 Glasmio 液态菜单着色器程序包：后台解析编译一次，所有下拉共用同一份 RuntimeShader 源码缓存。
 */
internal object LiquidMenuSharedPrograms {
    @Volatile
    private var cached: LiquidMenuShaderPrograms? = null

    fun obtain(): LiquidMenuShaderPrograms? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        cached?.let { return it }
        return synchronized(this) {
            cached ?: LiquidMenuShaderPrograms().also { cached = it }
        }
    }
}

/**
 * 主窗口 Glasmio 液态菜单管线静默预热（治首次点击下拉 ~100ms Skia/Adreno 着色器冷编译卡顿）。
 *
 * - 后台线程提前加载 Glasmio 内置 `libglasmio_liquid_menu_sdf.so` 与编译 [LiquidMenuShaderPrograms]；
 * - 首屏落定 600ms 后（若页面正在转场则礼让等待），在主窗口同一个 `GrDirectContext` 下
 *   以肉眼不可见的 48dp 生产路径绘制 3 帧，把 GPU 驱动管线编译提前完成，随即彻底移除组合。
 */
@Composable
fun LiquidMenuPipelinePrewarm() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (!SettingsLibrary.BarBlurEffect) return

    val isDark = isFlamingoInDarkMode()
    var prewarmTrigger by remember { mutableStateOf(0) }
    var hasCompletedColdPrewarm by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var programs by remember { mutableStateOf<LiquidMenuShaderPrograms?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (hasCompletedColdPrewarm) {
            prewarmTrigger++
        }
    }

    LaunchedEffect(prewarmTrigger) {
        val delayMs = if (prewarmTrigger == 0) 600L else 500L
        withFrameNanos { }
        val loadedPrograms = withContext(Dispatchers.Default) {
            LiquidMenuNativeField.warmUp()
            LiquidMenuSharedPrograms.obtain()
        }
        programs = loadedPrograms
        delay(delayMs)
        var waited = 0L
        while (CirroTransitionTracker.isCallerTransitioning && waited < 1500L) {
            delay(100L)
            waited += 100L
        }
        if (CirroTransitionTracker.isCallerTransitioning) return@LaunchedEffect

        running = true
        repeat(4) { withFrameNanos { } }
        running = false
        hasCompletedColdPrewarm = true
    }

    if (!running) return

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val highlight = remember(scope) { InteractiveHighlight(scope) }
    val prewarmBackdrop = rememberCanvasBackdrop(if (isDark) Color(0xFF121214) else Color(0xFFF4F4F6))
    val colors = remember(isDark) { defaultGlassColors(isDark = isDark) }
    val appearance = remember { GlassAppearance(liquidGlassEnabled = true) }
    val motion = remember(density) {
        val px = with(density) { 48.dp.toPx() }
        val r = with(density) { 16.dp.toPx() }
        LiquidMenuMorphMotion().apply {
            initialize(
                source = Rect(0f, 0f, px * 0.5f, px * 0.5f),
                target = Rect(0f, 0f, px, px),
                targetRadius = r,
                density = density.density,
            )
            retarget(expanded = true)
            // 推进到 mid-morph 瞬间：同时触发双水滴高斯场、融合完成着色器与前景 Portal 扭曲管线
            advanceBy(0.05f)
        }
    }

    CompositionLocalProvider(
        LocalGlassColors provides colors,
        LocalGlassAppearance provides appearance,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                // 极低 alpha (1/255) 肉眼完全不可见，但确保 HWUI/Skia 真正提交绘制触发 GPU 管线编译
                .graphicsLayer { alpha = 0.004f },
        ) {
            LiquidMenuMorphSurface(
                motion = motion,
                screenOrigin = Offset.Zero,
                backdrop = prewarmBackdrop,
                exportChildBackdrop = false,
                sourcePortal = null,
                shaderPrograms = programs,
                menuScale = { 1f },
                transformOrigin = TransformOrigin(1f, 0f),
                highlight = highlight,
                sourceHasGlassBackground = true,
            ) {
                Box(Modifier.size(16.dp))
            }
        }
    }
}
