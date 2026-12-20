package yos.music.player.ui.widgets.basic

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import yos.music.player.data.libraries.SettingsLibrary

private const val TabBarStepGapMillis = 55L

private class TabBarVibratorCaps(
    val vibrator: Vibrator?,
    val primitiveClickOk: Boolean,
    val primitiveTickOk: Boolean,
) {
    companion object {
        @Volatile
        private var cached: TabBarVibratorCaps? = null

        @Suppress("DEPRECATION")
        fun get(context: Context): TabBarVibratorCaps {
            cached?.let { return it }
            val appCtx = context.applicationContext ?: context
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appCtx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val canCompose =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    vibrator?.hasVibrator() == true &&
                    appCtx.checkSelfPermission(Manifest.permission.VIBRATE) == PackageManager.PERMISSION_GRANTED
            fun supports(primitive: Int): Boolean =
                canCompose && runCatching { vibrator.areAllPrimitivesSupported(primitive) }.getOrDefault(false)
            val caps = TabBarVibratorCaps(
                vibrator = vibrator,
                primitiveClickOk = supports(VibrationEffect.Composition.PRIMITIVE_CLICK),
                primitiveTickOk = supports(VibrationEffect.Composition.PRIMITIVE_TICK),
            )
            cached = caps
            return caps
        }
    }
}

@Composable
internal fun rememberTabBarHaptics(): TabBarHaptics {
    val view = LocalView.current
    return remember(view) { TabBarHaptics(view) }
}

/**
 * 底栏专用的清脆触感：
 * - 支持原语的设备使用高力度 PRIMITIVE_CLICK / PRIMITIVE_TICK；
 * - 不支持原语的设备（如部分小米/HyperOS 机型）直接走厂商调优的 EFFECT_CLICK，
 *   避免落回偏软的 SEGMENT_TICK（Prebaked=TICK），并对滑动跨格加 55ms 冷却防止波形互相打断发闷。
 */
internal class TabBarHaptics(private val view: View) {
    private var lastStepAt = 0L

    fun click() {
        if (!SettingsLibrary.HapticsEnabled) return
        lastStepAt = SystemClock.uptimeMillis()
        play(preferTickPrimitive = false)
    }

    fun step() {
        if (!SettingsLibrary.HapticsEnabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastStepAt < TabBarStepGapMillis) return
        lastStepAt = now
        play(preferTickPrimitive = true)
    }

    @Suppress("DEPRECATION")
    private fun play(preferTickPrimitive: Boolean) {
        val caps = TabBarVibratorCaps.get(view.context)
        val vibrator = caps.vibrator
        if (vibrator != null && vibrator.hasVibrator()) {
            val effect = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    preferTickPrimitive && caps.primitiveTickOk ->
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 1.0f)
                        .compose()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    caps.primitiveClickOk ->
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f)
                        .compose()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
                    VibrationEffect.createOneShot(12L, VibrationEffect.DEFAULT_AMPLITUDE)
                else -> null
            }
            val played = runCatching {
                if (effect != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        vibrator.vibrate(
                            effect,
                            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH),
                        )
                    } else {
                        vibrator.vibrate(effect)
                    }
                } else {
                    vibrator.vibrate(12L)
                }
                true
            }.getOrDefault(false)
            if (played) return
        }
        view.performHapticFeedback(
            HapticFeedbackConstants.VIRTUAL_KEY,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
        )
    }
}
