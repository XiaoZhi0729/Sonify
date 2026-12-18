package yos.music.player.code.utils.player.automix

import androidx.media3.common.MediaItem

// Session lyrics and artwork change metadata without changing what either deck plays.
internal fun MediaItem.hasSameAutoMixContent(other: MediaItem?): Boolean =
    this === other || other != null && mediaId == other.mediaId &&
        localConfiguration == other.localConfiguration &&
        clippingConfiguration == other.clippingConfiguration &&
        liveConfiguration == other.liveConfiguration && requestMetadata == other.requestMetadata

internal fun List<MediaItem>.hasSameAutoMixQueue(count: Int, itemAt: (Int) -> MediaItem): Boolean =
    size == count && indices.all { get(it).hasSameAutoMixContent(itemAt(it)) }
