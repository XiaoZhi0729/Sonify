package yos.music.player.code.utils.others

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import yos.music.player.data.libraries.AppIconStyle
import yos.music.player.data.libraries.SettingsLibrary

/**
 * 桌面图标切换：只启用所选样式对应的清单启动入口，其余入口停用。
 */
object LauncherIconManager {
    private const val TAG = "LauncherIconManager"
    private const val PREFS_NAME = "launcher_icon"
    private const val KEY_APPLIED = "applied"
    private const val ALIAS_CLASS_PREFIX = "yos.music.player.AppIcon"

    /**
     * 切换桌面图标。
     *
     * @return 切换成功返回 true
     */
    fun apply(context: Context, style: AppIconStyle): Boolean {
        val pm = context.packageManager
        return try {
            val target = componentName(context, style)
            val targetState = if (style == AppIconStyle.Classic) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            // 先启用新图标，保证桌面始终有一个入口
            if (pm.getComponentEnabledSetting(target) != targetState) {
                pm.setComponentEnabledSetting(target, targetState, PackageManager.DONT_KILL_APP)
            }
            AppIconStyle.entries.forEach { other ->
                if (other != style) {
                    disableAlias(context, pm, other)
                }
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_APPLIED, style.storageValue)
                .apply()
            true
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "apply icon ${style.storageValue} failed", e)
            false
        }
    }

    /**
     * 按已保存的设置校正各启动入口的启用状态，状态一致时不做任何改动。
     */
    fun sync(context: Context) {
        val style = AppIconStyle.fromStorage(SettingsLibrary.AppIcon)
        val applied = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_APPLIED, null)
        if (applied != style.storageValue) {
            apply(context, style)
        }
    }

    private fun componentName(context: Context, style: AppIconStyle): ComponentName =
        ComponentName(context.packageName, "$ALIAS_CLASS_PREFIX${style.aliasName}")

    private fun disableAlias(context: Context, pm: PackageManager, style: AppIconStyle) {
        val component = componentName(context, style)
        val state = pm.getComponentEnabledSetting(component)
        // 清单里只有 Classic 默认启用，其余入口的 DEFAULT 状态即为停用
        val isShown = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && style == AppIconStyle.Classic)
        if (isShown) {
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}
