package yos.music.player.ui.widgets.liquid

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import yos.music.player.data.libraries.SettingsLibrary

/**
 * 玻璃材质参数集中口径（按 D5 决议对齐 Glasmio `GlassAppearance.glassDiffusion`）。
 *
 * - **液态玻璃模式**（`SettingsLibrary.BarBlurEffect == true`）：
 *   对齐 Glasmio 原生扩散度 [glassDiffusion]（`0f..1f`，`0f` = Clear 通透，
 *   `0.5f` = [DefaultLiquidGlassDiffusion] 原生默认，`1f` = Tinted 柔和着底）。
 *   持久化复用既有 [SettingsLibrary.GlassBlurScale]（`0f..2f`，默认 `1.0f` ↔ 扩散度 `0.5f`），
 *   确保老用户配置平滑无损升级，并在迁移过渡期内兼容尚未切换至 `GlassSurface` 的旧控件。
 * - **混色模糊（磨砂）模式**（`SettingsLibrary.BarBlurEffect == false`）：
 *   使用独立的 [frostedBlurScale]（`0f..2f`，默认 `1.0f` = [DefaultFrostedBlurScale]），
 *   乘在 [TitleBarFrostedBlurDp]（14dp）及各磨砂面板的模糊半径上，与液态玻璃互不覆盖。
 *
 * **不乘**：`TitleBarProgressiveBlur` 的渐进模糊、艺人页倒影、静态封面/浮光位图模糊。
 */
val TitleBarFrostedBlurDp = 14.dp
val TitleBarFrostedBorderWidth = 0.75.dp

/** 与 Glasmio `DefaultGlassDiffusion`（0.5f）对齐，保持纯常量以免 JVM 单测加载 Java 21 字节码。 */
const val DefaultLiquidGlassDiffusion: Float = 0.5f

/** 混色模糊（磨砂）默认模糊倍率（100%）。 */
const val DefaultFrostedBlurScale: Float = 1.0f

fun frostedTopBarSurfaceColor(isLightTheme: Boolean): Color =
    if (isLightTheme) Color.White.copy(alpha = 0.72f)
    else Color(0xFF1E1E24).copy(alpha = 0.66f)

fun frostedTopBarBorderColor(isLightTheme: Boolean): Color =
    if (isLightTheme) Color.Black.copy(alpha = 0.08f)
    else Color.White.copy(alpha = 0.16f)

fun frostedTopBarIconTint(isLightTheme: Boolean): Color =
    if (isLightTheme) Color.Black.copy(alpha = 0.85f)
    else Color.White.copy(alpha = 0.85f)

/** 将持久化存储的 `GlassBlurScale`（0f..2f，默认 1.0f）映射为 Glasmio `glassDiffusion`（0f..1f，默认 0.5f）。 */
fun glassBlurScaleToDiffusion(scale: Float): Float =
    (scale / 2f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: DefaultLiquidGlassDiffusion

/** 将 Glasmio `glassDiffusion`（0f..1f，默认 0.5f）映射回持久化存储 `GlassBlurScale`（0f..2f，默认 1.0f）。 */
fun glassDiffusionToBlurScale(diffusion: Float): Float =
    (diffusion.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: DefaultLiquidGlassDiffusion) * 2f

/**
 * 液态玻璃扩散度（`0f..1f`，`0.5f` = Glasmio 原生默认），映射到 `GlassAppearance.glassDiffusion`。
 */
var glassDiffusion: Float
    get() = glassBlurScaleToDiffusion(SettingsLibrary.GlassBlurScale)
    set(value) {
        SettingsLibrary.GlassBlurScale = glassDiffusionToBlurScale(value)
    }

/**
 * 过渡期兼容读口（`0f..2f`，1f = 原样）：供尚未迁移到 Glasmio `GlassSurface` 的页面读取。
 * 随 Phase 2~5 完成迁移后于 Phase 6 移除。
 */
val glassBlurScale: Float
    get() = SettingsLibrary.GlassBlurScale

/**
 * 混色模糊（磨砂）强度倍率（`0f..2f`，1f = 原样），与 [glassDiffusion] 相互独立，互不覆盖。
 */
val frostedBlurScale: Float
    get() = SettingsLibrary.FrostedBlurScale

/** 当前材质对应的滑块值域：液态玻璃为 `0f..1f`（扩散度），混色模糊为 `0f..2f`（模糊倍率）。 */
fun activeGlassControlRange(liquid: Boolean = SettingsLibrary.BarBlurEffect): ClosedFloatingPointRange<Float> =
    if (liquid) 0f..1f else 0f..2f

/** 当前材质对应的默认值：液态玻璃为 `0.5f`（50% 扩散度），混色模糊为 `1.0f`（100% 模糊）。 */
fun defaultGlassControlValue(liquid: Boolean = SettingsLibrary.BarBlurEffect): Float =
    if (liquid) DefaultLiquidGlassDiffusion else DefaultFrostedBlurScale

/** 读取当前材质对应的调节值（液态玻璃返回 `glassDiffusion` 0f..1f，混色模糊返回 `frostedBlurScale` 0f..2f）。 */
fun activeGlassTuningValue(liquid: Boolean = SettingsLibrary.BarBlurEffect): Float =
    if (liquid) glassDiffusion else frostedBlurScale.coerceIn(0f, 2f)

/** 写入当前材质对应的调节值（液态玻璃写入 `glassDiffusion`，混色模糊写入 `FrostedBlurScale`）。 */
fun setActiveGlassTuningValue(liquid: Boolean, value: Float) {
    if (liquid) {
        glassDiffusion = value
    } else {
        SettingsLibrary.FrostedBlurScale = value.coerceIn(0f, 2f)
    }
}

/** 过渡期兼容方法，保留以防旧调用点/测试引用。 */
fun activeBlurScale(liquid: Boolean = SettingsLibrary.BarBlurEffect): Float =
    (if (liquid) glassBlurScale else frostedBlurScale).coerceIn(0f, 2f)

/** 过渡期兼容方法，保留以防旧调用点/测试引用。 */
fun setActiveBlurScale(liquid: Boolean, value: Float) {
    val clamped = value.coerceIn(0f, 2f)
    if (liquid) {
        SettingsLibrary.GlassBlurScale = clamped
    } else {
        SettingsLibrary.FrostedBlurScale = clamped
    }
}
