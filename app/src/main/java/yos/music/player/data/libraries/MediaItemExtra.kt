package yos.music.player.data.libraries

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem

const val defaultArtistsName = "Unknown Artist"
val defaultArtists = listOf(defaultArtistsName)
const val defaultTitle = "Unknown Work"
const val defaultAlbum = "Unknown Album"

val MediaItem.uri: Uri?
    get() = this.localConfiguration?.uri

val MediaItem.title: String?
    get() = this.mediaMetadata.title?.toString()

val MediaItem.writer: String?
    get() = this.mediaMetadata.writer?.toString()

val MediaItem.compilation: String?
    get() = this.mediaMetadata.compilation?.toString()

val MediaItem.composer: String?
    get() = this.mediaMetadata.composer?.toString()

val MediaItem.artists: List<String>?
    get() = this.mediaMetadata.artist?.toString()?.toMultipleArtists()

val MediaItem.artistsName: String?
    get() = this.mediaMetadata.artist?.toString()?.toMultipleArtists()?.toArtistsString()

val MediaItem.album: String?
    get() = this.mediaMetadata.albumTitle?.toString()

val MediaItem.albumArtists: String?
    get() = this.mediaMetadata.albumArtist?.toString()

val MediaItem.thumb: Uri?
    get() = this.mediaMetadata.artworkUri

val MediaItem.trackNumber: Int?
    get() = this.mediaMetadata.trackNumber

val MediaItem.discNumber: Int?
    get() = this.mediaMetadata.discNumber

val MediaItem.genre: String?
    get() = this.mediaMetadata.genre?.toString()

val MediaItem.recordingDay: Int?
    get() = this.mediaMetadata.recordingDay

val MediaItem.recordingMonth: Int?
    get() = this.mediaMetadata.recordingMonth

val MediaItem.recordingYear: Int?
    get() = this.mediaMetadata.recordingYear

val MediaItem.releaseYear: Int?
    get() = this.mediaMetadata.releaseYear

val MediaItem.extras: Bundle?
    get() = this.mediaMetadata.extras

val MediaItem.artistId: Long?
    get() = this.mediaMetadata.extras?.getLong("ArtistId")

val MediaItem.albumId: Long?
    get() = this.mediaMetadata.extras?.getLong("AlbumId")

val MediaItem.genreId: Long?
    get() = this.mediaMetadata.extras?.getLong("GenreId")

val MediaItem.author: String?
    get() = this.mediaMetadata.extras?.getString("Author")

val MediaItem.addDate: Long?
    get() = this.mediaMetadata.extras?.getLong("AddDate")

val MediaItem.duration: Long
    get() = this.mediaMetadata.extras?.getLong("Duration") ?: 0

val MediaItem.modifiedDate: Long?
    get() = this.mediaMetadata.extras?.getLong("ModifiedDate")

val MediaItem.cdTrackNumber: Int?
    get() = this.mediaMetadata.extras?.getInt("CdTrackNumber")

/*val MediaItem.samplingRate: Int
    get() = this.mediaMetadata.extras?.getInt("SamplingRate")?:0*/

/*
val MediaItem.bitrate: Int
    get() = this.mediaMetadata.extras?.getInt("Bitrate")?:0
*/

fun String.toMultipleArtists(): List<String> {
    // 列表行绑定时只扫描计数，不为六种候选分隔符分别 split 出临时列表。
    // 无分隔符的常见独唱署名不分配计数数组；并列时仍按原来的分隔符优先级选择。
    val delimiters = "、/&;；,"
    var counts: IntArray? = null
    for (char in this) {
        val index = when (char) {
            '、' -> 0
            '/' -> 1
            '&' -> 2
            ';' -> 3
            '；' -> 4
            ',' -> 5
            else -> -1
        }
        if (index >= 0) {
            val separatorCounts = counts ?: IntArray(delimiters.length).also { counts = it }
            separatorCounts[index]++
        }
    }
    val separatorCounts = counts ?: return listOf(this.trim())
    var mostFrequentIndex = 0
    for (index in 1 until separatorCounts.size) {
        if (separatorCounts[index] > separatorCounts[mostFrequentIndex]) {
            mostFrequentIndex = index
        }
    }
    return this.split(delimiters[mostFrequentIndex]).map { it.trim() }
}

fun List<String>.toArtistsString(): String {
    return this.joinToString("、")
}
