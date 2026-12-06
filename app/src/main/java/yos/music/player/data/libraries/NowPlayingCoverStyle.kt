package yos.music.player.data.libraries

enum class NowPlayingCoverStyle {
    Card,
    FullScreen,
    Vinyl,
}

internal fun resolveNowPlayingCoverStyle(
    fullScreen: Boolean,
    vinyl: Boolean,
): NowPlayingCoverStyle = when {
    vinyl -> NowPlayingCoverStyle.Vinyl
    fullScreen -> NowPlayingCoverStyle.FullScreen
    else -> NowPlayingCoverStyle.Card
}

internal fun coverStyleFlagsFor(style: NowPlayingCoverStyle): Pair<Boolean, Boolean> = when (style) {
    NowPlayingCoverStyle.Card -> false to false
    NowPlayingCoverStyle.FullScreen -> true to false
    NowPlayingCoverStyle.Vinyl -> false to true
}
