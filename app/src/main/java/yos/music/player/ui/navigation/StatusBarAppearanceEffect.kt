package yos.music.player.ui.navigation

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import yos.music.player.ui.theme.isFlamingoInDarkMode

/**
 * 全屏详情页状态栏黑白图标注册表。
 *
 * 应用存在四个常驻 Tab house（Home/Library/Search/Favorites），离屏保留的详情页不能覆盖
 * 当前可见页的状态栏图标外观。每个全屏详情页按 [entryId] 登记自己期望的 `darkIcons`，
 * 仅当 [ArtistPageAppearance.activeEntryId] 匹配本页时生效；离开本页或切回普通页时立即
 * 恢复当前活跃页的覆盖值或 App 主题默认外观。
 */
internal object DetailStatusBarRegistry {
    private val overrides = mutableStateMapOf<String, Boolean>()

    fun put(entryId: String, darkIcons: Boolean) {
        if (entryId.isNotBlank()) overrides[entryId] = darkIcons
    }

    fun remove(entryId: String) {
        if (entryId.isNotBlank()) overrides.remove(entryId)
    }

    fun overrideFor(entryId: String?): Boolean? =
        entryId?.takeIf { it.isNotBlank() }?.let { overrides[it] }
}

@Composable
internal fun DetailStatusBarAppearanceEffect(
    entryId: String,
    darkIcons: Boolean,
) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val isAppDark = isFlamingoInDarkMode()
    val activeEntryId = ArtistPageAppearance.activeEntryId.value
    val pageTransition = yos.music.player.ui.navigation.cirro.LocalPageTransitionState.current

    fun applyLightStatusBars(lightStatusBars: Boolean) {
        val window = (view.context as? Activity)?.window ?: return
        runCatching {
            val controller = WindowCompat.getInsetsController(window, view)
            // 仅在状态栏图标明暗确实发生变化时才下发系统调用，避免每次打开/关闭详情页触发冗余 Binder IPC
            if (controller.isAppearanceLightStatusBars != lightStatusBars) {
                controller.isAppearanceLightStatusBars = lightStatusBars
            }
        }
    }

    DisposableEffect(entryId) {
        onDispose {
            DetailStatusBarRegistry.remove(entryId)
            val currentActive = ArtistPageAppearance.activeEntryId.value
            val next = DetailStatusBarRegistry.overrideFor(currentActive) ?: !isAppDark
            applyLightStatusBars(next)
        }
    }

    LaunchedEffect(entryId, darkIcons, activeEntryId, isAppDark, pageTransition) {
        if (entryId.isNotBlank()) {
            DetailStatusBarRegistry.put(entryId, darkIcons)
            if (activeEntryId == entryId) {
                if (pageTransition?.isTransitioning?.value == true) {
                    pageTransition.awaitNearlySettled()
                }
                applyLightStatusBars(darkIcons)
            } else {
                val activeOverride = DetailStatusBarRegistry.overrideFor(activeEntryId)
                if (activeOverride == null) {
                    applyLightStatusBars(!isAppDark)
                }
            }
        } else {
            if (pageTransition?.isTransitioning?.value == true) {
                pageTransition.awaitNearlySettled()
            }
            applyLightStatusBars(darkIcons)
        }
    }
}
