package yos.music.player.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import yos.music.player.ui.navigation.cirro.composable
import yos.music.player.ui.UI
import yos.music.player.ui.pages.demo.ProgressiveBlurDemoPage
import yos.music.player.ui.pages.settings.Settings
import yos.music.player.ui.pages.settings.account.KugouLogin
import yos.music.player.ui.pages.settings.account.KugouVipSignIn
import yos.music.player.ui.pages.settings.audio.PlaybackAudioSetting
import yos.music.player.ui.pages.settings.audio.EqualizerSettings
import yos.music.player.ui.pages.settings.audio.UsbExclusiveSettings
import yos.music.player.ui.pages.settings.audio.exoPlayer.MediaCodec
import yos.music.player.ui.pages.settings.extend.statusBarLyric.LyricGetter
import yos.music.player.ui.pages.settings.library.LibraryOverview
import yos.music.player.ui.pages.settings.others.About
import yos.music.player.ui.pages.settings.others.Acknowledgements
import yos.music.player.ui.pages.settings.others.DonateSupport
import yos.music.player.ui.pages.settings.performance.LyricMotionSetting
import yos.music.player.ui.pages.settings.performance.LyricSetting
import yos.music.player.ui.pages.settings.performance.NotificationSetting
import yos.music.player.ui.pages.settings.performance.PlaybackSetting
import yos.music.player.ui.pages.settings.performance.userinterface.AppIconSetting
import yos.music.player.ui.pages.settings.performance.userinterface.GlassEffectSetting
import yos.music.player.ui.pages.settings.performance.userinterface.LayoutCustomTab
import yos.music.player.ui.pages.settings.performance.userinterface.LayoutCustomizationSetting
import yos.music.player.ui.pages.settings.performance.userinterface.LibraryCustomSource
import yos.music.player.ui.pages.settings.performance.userinterface.UserInterfaceSetting
import yos.music.player.ui.pages.settings.storage.CacheDetail
import yos.music.player.ui.pages.settings.storage.DataStorage

fun NavGraphBuilder.settingsGraph(
    navController: NavHostController,
    onOpenLibrarySongs: (folderPath: String?, folderName: String?) -> Unit
) {
    composable(UI.Settings.Main) { Settings(navController) }
    composable(UI.Settings.LibraryOverview) {
        LibraryOverview(navController = navController, onOpenLibrarySongs = onOpenLibrarySongs)
    }
    composable(UI.Settings.LyricGetter) { LyricGetter(navController) }
    composable(UI.Settings.PlaybackAudioSetting) { PlaybackAudioSetting(navController) }
    composable(UI.Settings.Equalizer) { EqualizerSettings(navController) }
    composable(UI.Settings.UsbExclusive) { UsbExclusiveSettings(navController) }
    composable(UI.Settings.ExoplayerSetting) { PlaybackAudioSetting(navController) }
    composable(UI.Settings.OnlineQualitySetting) { PlaybackAudioSetting(navController) }
    composable(UI.Settings.About) { About(navController) }
    composable(UI.Settings.Acknowledgements) { Acknowledgements(navController) }
    composable(UI.Settings.DonateSupport) { DonateSupport(navController) }
    composable(UI.Settings.MediaCodec) { MediaCodec(navController) }
    composable(UI.Settings.LyricSetting) { LyricSetting(navController) }
    composable(UI.Settings.LyricMotion) { LyricMotionSetting(navController) }
    composable(UI.Settings.UserInterfaceSetting) { UserInterfaceSetting(navController) }
    composable(UI.Settings.HomeLayoutSetting) { entry ->
        LayoutCustomizationSetting(navController, LayoutCustomTab.HOME, entryId = entry.id)
    }
    composable(UI.Settings.LibraryLayoutSetting) { entry ->
        LayoutCustomizationSetting(navController, LayoutCustomTab.LIBRARY, entryId = entry.id)
    }
    composable(UI.Settings.BottomBarSetting) { entry ->
        LayoutCustomizationSetting(navController, LayoutCustomTab.BOTTOM_BAR, entryId = entry.id)
    }
    composable(
        route = UI.Settings.LayoutCustomizationPattern,
        arguments = listOf(
            navArgument(UI.Settings.LayoutCustomizationTabArg) {
                type = NavType.StringType
                defaultValue = LayoutCustomTab.BOTTOM_BAR.key
            },
            navArgument(UI.Settings.LayoutCustomizationSourceArg) {
                type = NavType.StringType
                defaultValue = LibraryCustomSource.ONLINE.key
            }
        )
    ) { entry ->
        val tab = LayoutCustomTab.fromKey(
            entry.arguments?.getString(UI.Settings.LayoutCustomizationTabArg)
        )
        val source = LibraryCustomSource.fromKey(
            entry.arguments?.getString(UI.Settings.LayoutCustomizationSourceArg)
        )
        LayoutCustomizationSetting(
            navController = navController,
            initialTab = tab,
            initialLibrarySource = source,
            entryId = entry.id
        )
    }
    composable(UI.Settings.PlaybackSetting) { PlaybackSetting(navController) }
    composable(UI.Settings.GlassEffectSetting) { GlassEffectSetting(navController) }
    composable(UI.Settings.AppIconSetting) { AppIconSetting(navController) }
    composable(UI.Settings.NotificationSetting) { NotificationSetting(navController) }
    composable(UI.Settings.KugouLogin) { KugouLogin(navController) }
    composable(UI.Settings.KugouVipSignIn) { KugouVipSignIn(navController) }
    composable(UI.Settings.DataStorage) { DataStorage(navController) }
    composable(UI.Settings.ProgressiveBlurDemo) { ProgressiveBlurDemoPage(navController) }
    composable(
        route = UI.Settings.CacheDetailPattern,
        arguments = listOf(
            navArgument(UI.Settings.CacheDetailArg) {
                type = NavType.StringType
                defaultValue = "audio"
            }
        )
    ) { entry ->
        CacheDetail(navController, entry.arguments?.getString(UI.Settings.CacheDetailArg) ?: "audio")
    }
    composable("poc_debug") { }
}
