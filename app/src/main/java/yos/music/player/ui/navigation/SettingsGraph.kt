package yos.music.player.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import yos.music.player.ui.UI
import yos.music.player.ui.pages.demo.ProgressiveBlurDemoPage
import yos.music.player.ui.pages.settings.Settings
import yos.music.player.ui.pages.settings.account.KugouLogin
import yos.music.player.ui.pages.settings.account.KugouVipSignIn
import yos.music.player.ui.pages.settings.audio.exoPlayer.ExoPlayerSettings
import yos.music.player.ui.pages.settings.audio.exoPlayer.MediaCodec
import yos.music.player.ui.pages.settings.audio.onlineQuality.OnlineQualitySettings
import yos.music.player.ui.pages.settings.extend.statusBarLyric.LyricGetter
import yos.music.player.ui.pages.settings.library.LibraryOverview
import yos.music.player.ui.pages.settings.others.About
import yos.music.player.ui.pages.settings.others.Acknowledgements
import yos.music.player.ui.pages.settings.others.DonateSupport
import yos.music.player.ui.pages.settings.performance.LyricSetting
import yos.music.player.ui.pages.settings.performance.NotificationSetting
import yos.music.player.ui.pages.settings.performance.PlaybackSetting
import yos.music.player.ui.pages.settings.performance.userinterface.BottomBarSetting
import yos.music.player.ui.pages.settings.performance.userinterface.GlassEffectSetting
import yos.music.player.ui.pages.settings.performance.userinterface.HomeLayoutSetting
import yos.music.player.ui.pages.settings.performance.userinterface.LibraryLayoutSetting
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
    composable(UI.Settings.ExoplayerSetting) { ExoPlayerSettings(navController) }
    composable(UI.Settings.OnlineQualitySetting) { OnlineQualitySettings(navController) }
    composable(UI.Settings.About) { About(navController) }
    composable(UI.Settings.Acknowledgements) { Acknowledgements(navController) }
    composable(UI.Settings.DonateSupport) { DonateSupport(navController) }
    composable(UI.Settings.MediaCodec) { MediaCodec(navController) }
    composable(UI.Settings.LyricSetting) { LyricSetting(navController) }
    composable(UI.Settings.UserInterfaceSetting) { UserInterfaceSetting(navController) }
    composable(UI.Settings.HomeLayoutSetting) { HomeLayoutSetting(navController) }
    composable(UI.Settings.LibraryLayoutSetting) { LibraryLayoutSetting(navController) }
    composable(UI.Settings.BottomBarSetting) { BottomBarSetting(navController) }
    composable(UI.Settings.PlaybackSetting) { PlaybackSetting(navController) }
    composable(UI.Settings.GlassEffectSetting) { GlassEffectSetting(navController) }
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
