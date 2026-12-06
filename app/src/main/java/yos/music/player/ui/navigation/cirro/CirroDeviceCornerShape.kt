package yos.music.player.ui.navigation.cirro

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import yos.music.player.ui.theme.rememberScreenCornerRadius

private data class DeviceCornerRadiiPx(
    val topLeft: Int = 0,
    val topRight: Int = 0,
    val bottomRight: Int = 0,
    val bottomLeft: Int = 0,
) {
    val anyPositive: Boolean
        get() = topLeft > 0 || topRight > 0 || bottomRight > 0 || bottomLeft > 0
}

/**
 * 读取当前设备的四角物理屏幕圆角（`CirroCornerSpec`）。
 *
 * - Android 12+ 通过增量式 `ViewTreeObserver.OnPreDrawListener` 读取四角真实 `WindowInsets.getRoundedCorner`，
 *   不覆写 `setOnApplyWindowInsetsListener`（避免破坏 Compose/Accompanist insets）。
 * - 若系统版本 < 31 或设备谎报直角（如 ColorOS/OPPO 平板返回 0），自动回落到 Sonify 现有的
 *   [rememberScreenCornerRadius]（含手动校准值），确保手机和平板全屏圆角都严丝合缝。
 */
@Composable
internal fun rememberCirroDeviceCornerSpec(): CirroCornerSpec {
    val fallbackRadius = rememberScreenCornerRadius()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return remember(fallbackRadius) { CirroCornerSpec(fallbackRadius) }
    }

    val view = LocalView.current
    var radii by remember(view) { mutableStateOf(readDeviceCornersPx(view) ?: DeviceCornerRadiiPx()) }

    DisposableEffect(view) {
        fun sample() {
            val next = readDeviceCornersPx(view) ?: return
            if (next != radii) radii = next
        }
        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            sample()
        }
        view.addOnLayoutChangeListener(layoutListener)
        sample()
        onDispose {
            view.removeOnLayoutChangeListener(layoutListener)
        }
    }

    return remember(radii, fallbackRadius, density, layoutDirection) {
        if (!radii.anyPositive) {
            CirroCornerSpec(fallbackRadius)
        } else {
            with(density) {
                val tl = radii.topLeft.toDp()
                val tr = radii.topRight.toDp()
                val br = radii.bottomRight.toDp()
                val bl = radii.bottomLeft.toDp()
                if (layoutDirection == LayoutDirection.Ltr) {
                    CirroCornerSpec(topStart = tl, topEnd = tr, bottomEnd = br, bottomStart = bl)
                } else {
                    CirroCornerSpec(topStart = tr, topEnd = tl, bottomEnd = bl, bottomStart = br)
                }
            }
        }
    }
}

private fun readDeviceCornersPx(view: View): DeviceCornerRadiiPx? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val insets = view.rootWindowInsets ?: return null
    return DeviceCornerRadiiPx(
        topLeft = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0,
        topRight = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0,
        bottomRight = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0,
        bottomLeft = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0,
    )
}
