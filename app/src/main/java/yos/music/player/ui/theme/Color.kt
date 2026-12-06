package yos.music.player.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import yos.music.player.R
import yos.music.player.data.libraries.SettingsLibrary

val primary = Color(0xFFF54047)
val primaryDark = Color(0xFFE64366)
val headline = Color(0xFF88878e)
val headlineDark = Color(0xFF8e8d93)
val background = Color.White
val backgroundDark = Color.Black

val settingBack = Color(0xfff2f1f6)
val settingBackDark = Color(0xFF000002)
val settingContainerBack = Color.White
val settingContainerBackDark = Color(0xFF1c1c1e)

@Composable
infix fun Color.withNight(nightColor: Color): Color {
    return if (isFlamingoInDarkMode()) nightColor else this
}

@Composable
fun isFlamingoInDarkMode(): Boolean {
    return if (SettingsLibrary.CustomTheme == "Auto") isSystemInDarkTheme() else SettingsLibrary.CustomTheme == "Dark"
}

fun isFlamingoInDarkMode(context: Context): Boolean {
    return when (SettingsLibrary.CustomTheme) {
        "Dark" -> true
        "Light" -> false
        else -> (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}

@Composable
@DrawableRes
fun placeholderMusicArtworkRes(): Int =
    placeholderMusicArtworkRes(isFlamingoInDarkMode())

@DrawableRes
fun placeholderMusicArtworkRes(isDark: Boolean): Int =
    if (isDark) R.drawable.placeholder_music_default_artwork_dark
    else R.drawable.placeholder_music_default_artwork

@Composable
@DrawableRes
fun placeholderPlaylistDefaultRes(): Int =
    if (isFlamingoInDarkMode()) R.drawable.placeholder_playlist_default_dark
    else R.drawable.placeholder_playlist_default

@Composable
@DrawableRes
fun placeholderPlaylistNewRes(): Int =
    if (isFlamingoInDarkMode()) R.drawable.placeholder_playlist_new_dark
    else R.drawable.placeholder_playlist_new

@Composable
@DrawableRes
fun placeholderFolderRes(): Int =
    if (isFlamingoInDarkMode()) R.drawable.placeholder_folder_dark
    else R.drawable.placeholder_folder