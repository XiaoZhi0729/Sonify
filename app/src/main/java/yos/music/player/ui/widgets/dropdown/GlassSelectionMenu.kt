package yos.music.player.ui.widgets.dropdown

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceBrightness
import io.github.neoruaa.glasmio.glass.LocalGlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.rememberCrossWindowBackdrop
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import yos.music.player.R
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.withNight
import yos.music.player.ui.widgets.basic.LocalTitleBarGlass
import yos.music.player.ui.widgets.basic.LocalTitleOverlayHost
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderActionActive
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderActionCollector
import yos.music.player.ui.widgets.basic.LocalSonifyHeaderBackdrop
import yos.music.player.ui.widgets.basic.SonifyHeaderAction
import yos.music.player.ui.widgets.basic.SonifyHeaderTrailingGroupKey
import yos.music.player.ui.widgets.basic.DismissSonifyHeaderMenuOnOwnerChange

/**
 * One row in a reusable liquid-glass selection menu.
 *
 * The host closes the menu before invoking the item callback, so the callback
 * can safely navigate, collapse the surrounding screen, or update selection
 * state without leaving a popup behind.
 */
data class GlassSelectionMenuItem(
    val title: String,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val icon: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit,
)

/**
 * Shared selection menu matching MeloX 0.8.0's Android 12+ Glasmio branch.
 *
 * Glasmio owns the anchor acquisition/preview/morph timeline, the 232dp menu
 * width, the 34dp corner radius and the open/close alpha tweens. Callers only
 * provide the trigger content and menu rows.
 */
@Composable
fun GlassSelectionMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<GlassSelectionMenuItem>,
    modifier: Modifier = Modifier,
    anchorEnabled: Boolean = true,
    menuAnchorState: GlasmioMenuAnchorState? = null,
    externalAnchorBounds: Rect? = null,
    anchor: @Composable (onClick: () -> Unit) -> Unit,
) {
    val isDark = isFlamingoInDarkMode()
    val accent = MaterialTheme.colorScheme.primary
    val glassColors = remember(isDark, accent) {
        defaultGlassColors(isDark = isDark, accent = accent)
    }
    val glassAppearance = remember { GlassAppearance(liquidGlassEnabled = true) }
    val fallbackBackdrop = rememberCanvasBackdrop(MaterialTheme.colorScheme.background)
    // 菜单是 Popup（独立窗口），同样需要跨窗口坐标换算。
    val pageBackdrop = LocalSonifyHeaderBackdrop.current ?: LocalTitlePageGlasmioBackdrop.current
    val backdrop = rememberCrossWindowBackdrop(pageBackdrop ?: fallbackBackdrop)

    val overlayHost = LocalTitleOverlayHost.current
    // 展开当帧就必须放开整屏采样：若等到 LaunchedEffect 再置位，
    // 首帧 morph 只会采到顶栏条带，收起末帧也会提前收回采样。
    var closing by remember { mutableStateOf(expanded) }
    if (overlayHost != null) {
        val slotKey = remember(overlayHost) { Any() }
        SideEffect {
            if (expanded) closing = true
            overlayHost.set(slotKey, needsFullBackdrop = expanded || closing) { }
        }
        DisposableEffect(slotKey) {
            onDispose { overlayHost.remove(slotKey) }
        }
    }

    CompositionLocalProvider(
        LocalGlassColors provides glassColors,
        LocalGlassAppearance provides glassAppearance,
        LocalGlassBackdrop provides backdrop,
        LocalBlurBackdrop provides backdrop,
    ) {
        GlasmioMenu(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            itemCount = items.size,
            modifier = modifier,
            backdrop = backdrop,
            externalAnchorBounds = externalAnchorBounds,
            // 默认宽度扣掉左侧勾选位与内边距后，文字区只剩 ~120dp（7 个汉字就被省略号）。
            // 给一个更宽的固定值，配合下面的「短标题 + 副标题」写法，长条目也能读全。
            menuWidth = 232.dp,
            exportChildBackdrop = false,
            menuAnchorState = menuAnchorState,
            // The shared wrappers already own the click/long-press gesture for
            // their anchors. Disable Glasmio's built-in hold-to-open gesture so
            // it cannot fire on top of the caller's gesture, while still using
            // the anchor for source capture and morphing.
            anchorEnabled = false,
            onClosed = { closing = false },
            anchor = { _ -> anchor { if (anchorEnabled) onExpandedChange(!expanded) } },
        ) { childBackdrop, close ->
            // ⚠ 不要在这里再套 Column + verticalScroll：Glasmio 的底板高度是按 itemCount
            //   估算的，外层自带的滚动容器会让内容行高与估算不一致，最后一行会被底板切断。
            items.forEach { item ->
                val (title, subtitle) = splitMenuTitle(item.title)
                GlasmioMenuItem(
                    title = title,
                    subtitle = subtitle,
                    onClick = {
                        close()
                        item.onClick()
                    },
                    // 勾选改到右侧、使用强调色（参考 iOS 的菜单位置），
                    // 左侧不再占一整列，文字区也因此变宽。
                    checked = null,
                    enabled = item.enabled,
                    icon = item.icon,
                    backdrop = childBackdrop,
                    trailing = if (item.checked == true) {
                        {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_checkmark),
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = accent,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/**
 * 右上角「⋯」排序/更多入口。
 *
 * - 顶栏液态玻璃开启时：与其它顶栏钮同款 44dp 液态玻璃圆钮（LiquidTopBarButton）；
 * - 关闭时：退回 38dp 半透明圆底 + 22dp 横排三点。
 */
@Composable
fun GlassSelectionMenuButton(
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    items: List<GlassSelectionMenuItem>,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    if (LocalSonifyHeaderActionCollector.current != null) {
        val barGlass = LocalTitleBarGlass.current
        if (barGlass != null) {
            val menuAnchor = rememberGlasmioMenuAnchorState()
            val hapticFeedback = LocalHapticFeedback.current
            val currentExpanded = rememberUpdatedState(expanded)
            val currentOnExpand = rememberUpdatedState(onExpand)
            val currentOnDismiss = rememberUpdatedState(onDismiss)
            val currentItems = rememberUpdatedState(items)
            DismissSonifyHeaderMenuOnOwnerChange(expanded, onDismiss)
            SonifyHeaderAction(
                actionKey = "overflow",
                visualKey = "ellipsis",
                contentDescription = contentDescription,
                groupKey = SonifyHeaderTrailingGroupKey,
                glassHosted = true,
                menuAnchor = menuAnchor,
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                    currentOnExpand.value()
                },
                overlay = {
                    GlassSelectionMenu(
                        expanded = currentExpanded.value,
                        onExpandedChange = {
                            if (it) currentOnExpand.value() else currentOnDismiss.value()
                        },
                        items = currentItems.value,
                        menuAnchorState = menuAnchor,
                        externalAnchorBounds = menuAnchor.bounds,
                        anchor = {},
                    )
                },
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ellipsis),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = LocalGlassColors.current.content,
                )
            }
        } else {
            SonifyHeaderAction(
                actionKey = "overflow",
                visualKey = "ellipsis",
                contentDescription = contentDescription,
                glassHosted = false,
            ) {
                GlassSelectionMenuButton(expanded, onExpand, onDismiss, items, Modifier, contentDescription)
            }
        }
        return
    }
    val actionActive = LocalSonifyHeaderActionActive.current
    val dismiss = rememberUpdatedState(onDismiss)
    DismissSonifyHeaderMenuOnOwnerChange(expanded, onDismiss)
    if (!actionActive) {
        LaunchedEffect(expanded) { if (expanded) dismiss.value() }
        GlassSelectionMenuTrigger(modifier = modifier, onClick = {})
        return
    }
    GlassSelectionMenu(
        expanded = expanded,
        onExpandedChange = { if (it) onExpand() else onDismiss() },
        items = items,
        modifier = modifier,
    ) { openMenu ->
        GlassSelectionMenuTrigger(onClick = openMenu)
    }
}

/** A retained exiting glyph uses the same native surface, without creating a menu window. */
@Composable
private fun GlassSelectionMenuTrigger(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier) {
        val barGlass = LocalTitleBarGlass.current
        if (barGlass != null) {
            // 严格按 Glasmio 示例：锚点槽里直接放 GlasmioIconButton，并使用菜单同一份
            // 跨窗口 backdrop 采样。不要传顶栏专用的 top-band canvas 采样源：
            // 菜单 morph 期间该按钮会被搬到 Popup 里重建材质，画布采样源在独立窗口
            // 里坐标对不上，会在点击展开瞬间整颗按钮闪黑一下。
            val hapticFeedback = LocalHapticFeedback.current
            CompositionLocalProvider(
                LocalGlassSurfaceBrightness provides 1f,
                LocalGlassSurfaceStyle provides GlassSurfaceStyle.Navigation,
            ) {
                GlasmioIconButton(
                    onClick = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                        onClick()
                    },
                    modifier = Modifier.graphicsLayer {
                        alpha = barGlass.backdropAlpha().coerceIn(0f, 1f)
                    },
                    navigationSurfaceAlphaMultiplier = 1.25f,
                    nativeNavigationFlex = false,
                    size = 44.dp,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_ellipsis),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = LocalGlassColors.current.content,
                    )
                }
            }
        } else {
            Box(
                Modifier
                    .size(38.dp)
                    .background(
                        (Color.White withNight Color(0xFF1C1C1E)).copy(alpha = 0.28f),
                        CircleShape,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ellipsis),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = LocalContentColor.current,
                )
            }
        }
    }
}

/**
 * 长标题拆成「短标题 + 副标题」。参考原版 iOS 菜单写法，括号补充与 `· xxx`
 * 这类细节降到副标题，避免整行被省略号吃掉。
 */
private fun splitMenuTitle(title: String): Pair<String, String?> {
    val trimmed = title.trim()
    val markers = listOf("（", " (", " · ")
    for (marker in markers) {
        val index = trimmed.indexOf(marker)
        if (index <= 0) continue
        val head = trimmed.substring(0, index).trim()
        val tail = trimmed.substring(index).trim()
        if (head.length >= 1 && tail.isNotBlank()) return head to tail
    }
    return trimmed to null
}
