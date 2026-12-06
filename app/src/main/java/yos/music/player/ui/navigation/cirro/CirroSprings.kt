package yos.music.player.ui.navigation.cirro

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.compositionLocalOf
import kotlin.math.PI

/**
 * 全局开关：是否启用 Cirro 同款连续卡片缩放转场（默认开启）。
 */
val LocalContinuousTransitionsEnabled = compositionLocalOf { true }

/**
 * 1:1 移植自 Cirro (`com.nevoit.material.core.animation.spring`)。
 * 以 Apple SwiftUI 风格 `(durationMillis, bounce)` 参数推导弹簧刚度与阻尼比：
 * - `stiffness = (2π / duration)²`
 * - `bounce >= 0`: `dampingRatio = 1 - bounce`
 * - `bounce < 0`: `dampingRatio = 1 / (1 + bounce)`
 */
fun <T> cirroSpring(
    durationMillis: Int = 500,
    bounce: Double = 0.0,
    visibilityThreshold: T? = null,
): SpringSpec<T> {
    require(durationMillis > 0) { "Duration must be positive" }

    val safeBounce = bounce.coerceIn(-0.99999, 1.0)
    val duration = durationMillis / 1000.0
    val stiffness = (2.0 * PI / duration).let { it * it }.toFloat()
    val dampingRatio = if (safeBounce >= 0.0) {
        (1.0 - safeBounce).toFloat()
    } else {
        (1.0 / (1.0 + safeBounce)).toFloat()
    }

    return spring(
        dampingRatio = dampingRatio,
        stiffness = stiffness,
        visibilityThreshold = visibilityThreshold,
    )
}

/**
 * 1:1 移植自 Cirro (`com.nevoit.material.theme.tokens.Springs`)。
 */
object CirroSprings {
    fun <T> smooth(
        durationMillis: Int = 500,
        extraBounce: Double = 0.0,
        visibilityThreshold: T? = null,
    ): SpringSpec<T> = cirroSpring(
        durationMillis = durationMillis,
        bounce = 0.0 + extraBounce,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> crisp(
        durationMillis: Int = 300,
        extraBounce: Double = 0.0,
        visibilityThreshold: T? = null,
    ): SpringSpec<T> = cirroSpring(
        durationMillis = durationMillis,
        bounce = 0.1 + extraBounce,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> snappy(
        durationMillis: Int = 500,
        extraBounce: Double = 0.0,
        visibilityThreshold: T? = null,
    ): SpringSpec<T> = cirroSpring(
        durationMillis = durationMillis,
        bounce = 0.15 + extraBounce,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> bouncy(
        durationMillis: Int = 500,
        extraBounce: Double = 0.0,
        visibilityThreshold: T? = null,
    ): SpringSpec<T> = cirroSpring(
        durationMillis = durationMillis,
        bounce = 0.3 + extraBounce,
        visibilityThreshold = visibilityThreshold,
    )
}
