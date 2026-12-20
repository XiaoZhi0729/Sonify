package yos.music.player.ui.pages

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.ui.widgets.basic.SongNameField
import yos.music.player.ui.widgets.basic.rememberArtistPickerTrigger
import yos.music.player.ui.widgets.basic.rememberSongNameCopyTrigger

@Composable
internal fun NowPlayingMetadata(
    track: YosMediaItem?,
    page: String,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    artistModifier: Modifier = Modifier,
    titleFontSize: TextUnit = 19.5.sp,
    artistFontSize: TextUnit = 18.5.sp,
    leftFadeWidth: Dp = 14.dp,
    rightFadeWidth: Dp = 20.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    interactive: Boolean = true,
    marqueeEnabled: Boolean = true,
) {
    val title = track?.title
    val artists = track?.artistsName
    val sourceKey = remember(track?.mediaId, track?.uri, title, artists, page) { Any() }
    val titleCopy = rememberSongNameCopyTrigger(title, SongNameField.Title, interactive, sourceKey)
    val artistCopy = rememberSongNameCopyTrigger(artists, SongNameField.Artist, interactive, sourceKey)
    val artistPicker = rememberArtistPickerTrigger(track, interactive, sourceKey, onArtistClick)

    Column(modifier = modifier, verticalArrangement = verticalArrangement) {
        FadingMarqueeText(
            text = title ?: defaultTitle,
            fontSize = titleFontSize,
            modifier = titleModifier.then(titleCopy?.viewportModifier ?: Modifier),
            fontWeight = FontWeight.Medium,
            marqueeEnabled = marqueeEnabled,
            leftFadeWidth = leftFadeWidth,
            rightFadeWidth = rightFadeWidth,
            textModifier = if (titleCopy != null) {
                titleCopy.anchorModifier.pointerInput(titleCopy) {
                    detectTapGestures(onLongPress = { titleCopy.open() })
                }
            } else Modifier,
        )
        ArtistsTapText(
            artistsName = artists,
            placeholder = defaultArtistsName,
            fontSize = artistFontSize,
            modifier = artistModifier
                .then(artistCopy?.viewportModifier ?: Modifier)
                .then(artistPicker?.viewportModifier ?: Modifier),
            marqueeEnabled = marqueeEnabled,
            leftFadeWidth = leftFadeWidth,
            rightFadeWidth = rightFadeWidth,
            enabled = interactive,
            textModifier = (artistCopy?.anchorModifier ?: Modifier)
                .then(artistPicker?.anchorModifier ?: Modifier),
            onLongPress = artistCopy?.let { { it.open() } },
            onWholeTap = artistPicker?.let { picker -> { picker.handleTap() } },
            gestureKey = sourceKey,
            onArtistClick = onArtistClick,
        )
    }
}
