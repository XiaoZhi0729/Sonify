package yos.music.player.data.libraries

import androidx.annotation.DrawableRes
import yos.music.player.R

/**
 * 桌面图标样式。每一项对应清单里的一个同名启动入口（类名 `AppIcon` + [aliasName]）。
 *
 * @param storageValue 持久化存储值
 * @param aliasName 清单中 activity-alias 的类名后缀
 * @param nameRes 名称字符串资源
 * @param previewBackRes 预览底图层，0 表示没有底图层
 * @param previewFrontRes 预览前景图层
 * @param previewScale 预览图在裁剪框内的放大倍率，图层自带自适应图标留白时取 108 / 72
 */
enum class AppIconStyle(
    val storageValue: String,
    val aliasName: String,
    val nameRes: Int,
    @DrawableRes val previewBackRes: Int,
    @DrawableRes val previewFrontRes: Int,
    val previewScale: Float
) {
    Classic(
        storageValue = "classic",
        aliasName = "Classic",
        nameRes = R.string.app_icon_style_classic,
        previewBackRes = R.drawable.ic_launcher_adaptive_back,
        previewFrontRes = R.drawable.ic_launcher_adaptive_fg,
        previewScale = 108f / 72f
    ),
    Gold(
        storageValue = "gold",
        aliasName = "Gold",
        nameRes = R.string.app_icon_style_gold,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_gold_preview,
        previewScale = 1f
    ),
    Green(
        storageValue = "green",
        aliasName = "Green",
        nameRes = R.string.app_icon_style_green,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_green_preview,
        previewScale = 1f
    ),
    Amber(
        storageValue = "amber",
        aliasName = "Amber",
        nameRes = R.string.app_icon_style_amber,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_amber_preview,
        previewScale = 1f
    ),
    Graphite(
        storageValue = "graphite",
        aliasName = "Graphite",
        nameRes = R.string.app_icon_style_graphite,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_graphite_preview,
        previewScale = 1f
    ),
    Obsidian(
        storageValue = "obsidian",
        aliasName = "Obsidian",
        nameRes = R.string.app_icon_style_obsidian,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_obsidian_preview,
        previewScale = 1f
    ),
    Neon(
        storageValue = "neon",
        aliasName = "Neon",
        nameRes = R.string.app_icon_style_neon,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_neon_preview,
        previewScale = 1f
    ),
    Indigo(
        storageValue = "indigo",
        aliasName = "Indigo",
        nameRes = R.string.app_icon_style_indigo,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_indigo_preview,
        previewScale = 1f
    ),
    Violet(
        storageValue = "violet",
        aliasName = "Violet",
        nameRes = R.string.app_icon_style_violet,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_violet_preview,
        previewScale = 1f
    ),
    Taupe(
        storageValue = "taupe",
        aliasName = "Taupe",
        nameRes = R.string.app_icon_style_taupe,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_taupe_preview,
        previewScale = 1f
    ),
    Sakura(
        storageValue = "sakura",
        aliasName = "Sakura",
        nameRes = R.string.app_icon_style_sakura,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_sakura_preview,
        previewScale = 1f
    ),
    Rainbow(
        storageValue = "rainbow",
        aliasName = "Rainbow",
        nameRes = R.string.app_icon_style_rainbow,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_rainbow_preview,
        previewScale = 1f
    ),
    Vinyl(
        storageValue = "vinyl",
        aliasName = "Vinyl",
        nameRes = R.string.app_icon_style_vinyl,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_vinyl_preview,
        previewScale = 1f
    ),
    Blueprint(
        storageValue = "blueprint",
        aliasName = "Blueprint",
        nameRes = R.string.app_icon_style_blueprint,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_blueprint_preview,
        previewScale = 1f
    ),
    DotsLight(
        storageValue = "dots_light",
        aliasName = "DotsLight",
        nameRes = R.string.app_icon_style_dots_light,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_dots_light_preview,
        previewScale = 1f
    ),
    DotsDark(
        storageValue = "dots_dark",
        aliasName = "DotsDark",
        nameRes = R.string.app_icon_style_dots_dark,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_dots_dark_preview,
        previewScale = 1f
    ),
    DotsRed(
        storageValue = "dots_red",
        aliasName = "DotsRed",
        nameRes = R.string.app_icon_style_dots_red,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_dots_red_preview,
        previewScale = 1f
    ),
    Prism(
        storageValue = "prism",
        aliasName = "Prism",
        nameRes = R.string.app_icon_style_prism,
        previewBackRes = 0,
        previewFrontRes = R.drawable.launcher_icon_prism_preview,
        previewScale = 1f
    );

    companion object {
        /** 按存储值取样式，未知的存储值回退为 [Classic]。 */
        fun fromStorage(raw: String?): AppIconStyle =
            entries.firstOrNull { it.storageValue == raw } ?: Classic
    }
}
