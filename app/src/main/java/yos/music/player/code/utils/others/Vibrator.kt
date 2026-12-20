@file:Suppress("DEPRECATION")

package yos.music.player.code.utils.others

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Stable
import yos.music.player.data.libraries.SettingsLibrary

@Stable
class Vibrator {
    companion object {
        fun tick(context: Context) {
            if (!SettingsLibrary.HapticsEnabled) return
            runCatching {
                val vibrator =
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vibrator.vibrate(
                        VibrationEffect.createPredefined(
                            VibrationEffect.EFFECT_TICK
                        )
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(10L, 48)
                    )
                } else {
                    vibrator.vibrate(10)
                }
            }
        }

        fun click(context: Context) {
            if (!SettingsLibrary.HapticsEnabled) return
            val vibrator =
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(
                    VibrationEffect.createPredefined(
                        VibrationEffect.EFFECT_CLICK
                    )
                )
            } else {
                vibrator.vibrate(30)
            }
        }

        fun longClick(context: Context) {
            if (!SettingsLibrary.HapticsEnabled) return
            val vibrator =
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(
                    VibrationEffect.createPredefined(
                        VibrationEffect.EFFECT_HEAVY_CLICK
                    )
                )
            } else {
                vibrator.vibrate(30)
            }
        }

        fun doubleClick(context: Context) {
            if (!SettingsLibrary.HapticsEnabled) return
            val vibrator =
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(
                    VibrationEffect.createPredefined(
                        VibrationEffect.EFFECT_DOUBLE_CLICK
                    )
                )
            } else {
                vibrator.vibrate(30)
            }
        }
    }
}