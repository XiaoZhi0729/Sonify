package yos.music.player.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlasmioShapes
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.LocalGlasmioDisplayCutoutFixEnabled
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.core.normalizeGlassDiffusion
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.ui.widgets.basic.ArtistPickerPopoverHost
import yos.music.player.ui.widgets.basic.SongNameCopyPopoverHost
import yos.music.player.ui.widgets.basic.SonifyDialogHost
import yos.music.player.ui.widgets.basic.YosWrapper
import kotlin.math.roundToInt

private val DarkColorScheme = darkColorScheme(
    primary = primaryDark,
    background = backgroundDark,
    onBackground = background,
    surface = backgroundDark,
    onSurface = background,
    onSurfaceVariant = headlineDark,
    surfaceVariant = Color(0xFF3A3A3C),
    surfaceContainerLowest = Color(0xFF141416),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF242424),
    surfaceContainerHigh = settingContainerBackDark,
    surfaceContainerHighest = Color(0xFF2C2C2E),
    secondary = settingBackDark,
    onSecondary = settingContainerBackDark,
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = background,
    outline = headlineDark,
    outlineVariant = Color(0xFF2E2E32),
)

private val LightColorScheme = lightColorScheme(
    primary = primary,
    background = background,
    onBackground = backgroundDark,
    surface = background,
    onSurface = backgroundDark,
    onSurfaceVariant = Color(0xFF7C7C82),
    surfaceVariant = Color(0xFFE5E5EA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F7FA),
    surfaceContainer = Color(0xFFFAFAFA),
    surfaceContainerHigh = settingContainerBack,
    surfaceContainerHighest = Color(0xFFE6E5EA),
    secondary = settingBack,
    onSecondary = settingContainerBack,
    secondaryContainer = Color(0xFFEAEAF0),
    onSecondaryContainer = backgroundDark,
    outline = headline,
    outlineVariant = Color(0xFFE6E6EA),
)

// 光标/选择手柄由 Compose 画在独立 Popup 窗口里，层级永远压过页面内容，
// 而 MaterialTheme 默认把 handleColor 设为 colorScheme.primary（主题强调色），
// 导致输入框里出现一块盖住一切的彩色水滴。这里统一改成透明，手柄不再绘制；
// 拖拽选择手势本身不受影响。选中文字的高亮底色也一并去掉 primary 的染色。
private val TransparentSelectionColors = TextSelectionColors(
    handleColor = Color.Transparent,
    backgroundColor = Color(0x33808080)
)

private const val ThemeTransitionDurationMs = 280
private const val ThemeTransitionSteps = 10
private val ThemeTransitionSpec = tween<Float>(
    durationMillis = ThemeTransitionDurationMs,
    easing = FastOutSlowInEasing,
)

@Immutable
private data class ThemeColorBundle(
    val primary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val background: Color,
    val onBackground: Color,
    val onSurfaceVariant: Color,
    val surfaceVariant: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val outline: Color,
    val outlineVariant: Color,
) {
    fun applyTo(base: ColorScheme): ColorScheme = base.copy(
        primary = primary,
        onPrimary = AppAccentColors.onPrimaryFor(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        background = background,
        surface = background,
        onBackground = onBackground,
        onSurface = onBackground,
        onSurfaceVariant = onSurfaceVariant,
        surfaceVariant = surfaceVariant,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        outline = outline,
        outlineVariant = outlineVariant,
    )

    companion object {
        fun lerp(from: ThemeColorBundle, to: ThemeColorBundle, fraction: Float): ThemeColorBundle {
            if (fraction <= 0f) return from
            if (fraction >= 1f) return to
            return ThemeColorBundle(
                primary = lerp(from.primary, to.primary, fraction),
                primaryContainer = lerp(from.primaryContainer, to.primaryContainer, fraction),
                onPrimaryContainer = lerp(from.onPrimaryContainer, to.onPrimaryContainer, fraction),
                background = lerp(from.background, to.background, fraction),
                onBackground = lerp(from.onBackground, to.onBackground, fraction),
                onSurfaceVariant = lerp(from.onSurfaceVariant, to.onSurfaceVariant, fraction),
                surfaceVariant = lerp(from.surfaceVariant, to.surfaceVariant, fraction),
                surfaceContainerLowest = lerp(from.surfaceContainerLowest, to.surfaceContainerLowest, fraction),
                surfaceContainerLow = lerp(from.surfaceContainerLow, to.surfaceContainerLow, fraction),
                surfaceContainer = lerp(from.surfaceContainer, to.surfaceContainer, fraction),
                surfaceContainerHigh = lerp(from.surfaceContainerHigh, to.surfaceContainerHigh, fraction),
                surfaceContainerHighest = lerp(from.surfaceContainerHighest, to.surfaceContainerHighest, fraction),
                secondary = lerp(from.secondary, to.secondary, fraction),
                onSecondary = lerp(from.onSecondary, to.onSecondary, fraction),
                secondaryContainer = lerp(from.secondaryContainer, to.secondaryContainer, fraction),
                onSecondaryContainer = lerp(from.onSecondaryContainer, to.onSecondaryContainer, fraction),
                outline = lerp(from.outline, to.outline, fraction),
                outlineVariant = lerp(from.outlineVariant, to.outlineVariant, fraction),
            )
        }
    }
}

/**
 * 单路量化主题色过渡：
 * 用 1 个 Animatable 替代 7 路并行 animateColorAsState，并量化为 [ThemeTransitionSteps] 档，
 * 既保持丝滑过渡，又把 120Hz 屏幕下的根部 MaterialTheme 重组与顶栏模糊重录次数压低约 75%。
 */
@Composable
private fun rememberAnimatedThemeColors(target: ThemeColorBundle): ThemeColorBundle {
    val displayed = remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(target) {
        val start = displayed.value
        if (start == target) return@LaunchedEffect
        progress.snapTo(0f)
        var lastStep = 0
        progress.animateTo(1f, ThemeTransitionSpec) {
            val step = (value * ThemeTransitionSteps).roundToInt()
            if (step != lastStep) {
                lastStep = step
                displayed.value = ThemeColorBundle.lerp(
                    start,
                    target,
                    step.toFloat() / ThemeTransitionSteps,
                )
            }
        }
        displayed.value = target
    }

    return displayed.value
}

@Composable
fun YosMusicTheme(
    darkTheme: Boolean = isFlamingoInDarkMode(),
    dynamicColor: Boolean = false,
    accentColor: Color? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configuredSource = AccentColorSource.fromId(SettingsLibrary.AccentColorSource)
    val effectiveSource = if (dynamicColor) AccentColorSource.Wallpaper else configuredSource
    val manualPrimary = AppAccentColors.resolve(SettingsLibrary.AccentColor, darkTheme)
    val coverSeed = rememberNowPlayingMonetSeed(
        enabled = accentColor == null && effectiveSource == AccentColorSource.Cover
    )

    val (targetPrimary, isUsingFallback) = when {
        accentColor != null -> accentColor to false
        effectiveSource == AccentColorSource.Wallpaper -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sysPrimary = if (darkTheme) {
                    dynamicDarkColorScheme(context).primary
                } else {
                    dynamicLightColorScheme(context).primary
                }
                sysPrimary to false
            } else {
                manualPrimary to true
            }
        }
        effectiveSource == AccentColorSource.Cover -> {
            if (coverSeed != null) {
                MonetThemeEngine.resolveCoverAccent(coverSeed, darkTheme) to false
            } else {
                manualPrimary to true
            }
        }
        else -> manualPrimary to false
    }

    val baseScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val monetSurfaceTint = SettingsLibrary.MonetSurfaceTint
    val targetBundle = remember(targetPrimary, darkTheme, monetSurfaceTint) {
        val surfaces = if (monetSurfaceTint) {
            MonetThemeEngine.resolveMonetSurfaces(targetPrimary, darkTheme)
        } else {
            null
        }
        ThemeColorBundle(
            primary = targetPrimary,
            primaryContainer = surfaces?.primaryContainer ?: baseScheme.primaryContainer,
            onPrimaryContainer = surfaces?.onPrimaryContainer ?: baseScheme.onPrimaryContainer,
            background = surfaces?.background ?: baseScheme.background,
            onBackground = surfaces?.onBackground ?: baseScheme.onBackground,
            onSurfaceVariant = surfaces?.onSurfaceVariant ?: baseScheme.onSurfaceVariant,
            surfaceVariant = surfaces?.surfaceVariant ?: baseScheme.surfaceVariant,
            surfaceContainerLowest = surfaces?.surfaceContainerLowest ?: baseScheme.surfaceContainerLowest,
            surfaceContainerLow = surfaces?.surfaceContainerLow ?: baseScheme.surfaceContainerLow,
            surfaceContainer = surfaces?.surfaceContainer ?: baseScheme.surfaceContainer,
            surfaceContainerHigh = surfaces?.surfaceContainerHigh ?: baseScheme.surfaceContainerHigh,
            surfaceContainerHighest = surfaces?.surfaceContainerHighest ?: baseScheme.surfaceContainerHighest,
            secondary = surfaces?.secondary ?: baseScheme.secondary,
            onSecondary = surfaces?.onSecondary ?: baseScheme.onSecondary,
            secondaryContainer = surfaces?.secondaryContainer ?: baseScheme.secondaryContainer,
            onSecondaryContainer = surfaces?.onSecondaryContainer ?: baseScheme.onSecondaryContainer,
            outline = surfaces?.outline ?: baseScheme.outline,
            outlineVariant = surfaces?.outlineVariant ?: baseScheme.outlineVariant,
        )
    }

    val activeBundle = rememberAnimatedThemeColors(targetBundle)
    val colorScheme = remember(baseScheme, activeBundle) {
        activeBundle.applyTo(baseScheme)
    }
    val monetStatus = remember(effectiveSource, targetPrimary, isUsingFallback, monetSurfaceTint) {
        MonetThemeStatus(
            source = effectiveSource,
            livePrimary = targetPrimary,
            isUsingFallback = isUsingFallback,
            isSurfaceTintEnabled = monetSurfaceTint,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        YosWrapper {
            LaunchedEffect(darkTheme) {
                val window = (view.context as Activity).window
                window.statusBarColor = Color.Transparent.toArgb()
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars =
                    !darkTheme
            }
        }
    }

    val glassColors = remember(darkTheme, colorScheme) {
        defaultGlassColors(isDark = darkTheme, accent = colorScheme.primary).copy(
            content = colorScheme.onBackground,
            secondaryContent = colorScheme.onSurfaceVariant,
            groupedBackground = colorScheme.secondary,
            elevatedBackground = colorScheme.onSecondary,
            separator = colorScheme.outlineVariant,
        )
    }
    val liquidGlassEnabled = SettingsLibrary.BarBlurEffect
    val resolvedGlassDiffusion = normalizeGlassDiffusion(yos.music.player.ui.widgets.liquid.glassDiffusion)
    val glassAppearance = remember(liquidGlassEnabled, resolvedGlassDiffusion) {
        GlassAppearance(
            liquidGlassEnabled = liquidGlassEnabled,
            reduceTransparency = false,
            adaptiveColorScheme = false,
            glassDiffusion = resolvedGlassDiffusion,
        )
    }
    val glasmioShapes = remember { GlasmioShapes() }
    val baseHapticFeedback = LocalHapticFeedback.current
    val gatedHapticFeedback = remember(baseHapticFeedback) {
        GatedHapticFeedback(
            delegate = baseHapticFeedback,
            isEnabled = { SettingsLibrary.HapticsEnabled },
        )
    }

    // 关闭 Glasmio 自动刘海/Insets 修复：Sonify 已由 MainActivity.enableEdgeToEdge() +
    // ProvideRawWindowInsets + StatusBarTopPin 统一接管，避免覆盖宿主 WindowInsetsAnimation 回调。
    CompositionLocalProvider(LocalGlasmioDisplayCutoutFixEnabled provides false) {
        GlasmioTheme(
            isDark = darkTheme,
            colorScheme = colorScheme,
            typography = Typography,
            colors = glassColors,
            appearance = glassAppearance,
            shapes = glasmioShapes,
            // 必须挂在 GlasmioTheme（其内部调用 MaterialTheme）内部：MaterialTheme 自身会 provide
            // LocalTextSelectionColors（handleColor = colorScheme.primary），
            // 写在外部会被它覆盖回红色。
            content = {
                CompositionLocalProvider(
                    LocalTextSelectionColors provides TransparentSelectionColors,
                    LocalOverscrollFactory provides null,
                    LocalMonetThemeStatus provides monetStatus,
                    LocalHapticFeedback provides gatedHapticFeedback,
                ) {
                    SonifyDialogHost {
                        SongNameCopyPopoverHost {
                            ArtistPickerPopoverHost(content)
                        }
                    }
                }
            }
        )
    }
}

internal class GatedHapticFeedback(
    private val delegate: HapticFeedback,
    private val isEnabled: () -> Boolean,
) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (!isEnabled()) return
        delegate.performHapticFeedback(hapticFeedbackType)
    }
}
