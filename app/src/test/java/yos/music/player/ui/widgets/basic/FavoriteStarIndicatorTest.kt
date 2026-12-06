package yos.music.player.ui.widgets.basic

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.repositories.FavoriteRepository
import yos.music.player.data.repositories.MusicSource

class FavoriteStarIndicatorTest {

    private fun testSong(mediaId: String?): YosMediaItem = YosMediaItem(
        uri = null,
        mediaId = mediaId,
        mimeType = null,
        title = "Test Song",
        writer = null,
        compilation = null,
        composer = null,
        artists = "Test Artist",
        album = null,
        albumArtists = null,
        thumb = null,
        trackNumber = 1,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = null,
        addDate = null,
        duration = 200_000L,
        modifiedDate = null,
        cdTrackNumber = null,
    )

    @Test
    fun resolveColorUsesBackdropSecondaryWhenPresent() {
        val backdropColor = Color(0xCC9AB8FF)
        val primaryColor = Color(0xFFFA2D48)

        assertEquals(
            backdropColor,
            resolveFavoriteStarColor(
                backdropSecondaryColor = backdropColor,
                primaryColor = primaryColor,
            ),
        )
    }

    @Test
    fun resolveColorFallsBackToPrimaryOnNeutralPages() {
        val primaryColor = Color(0xFFFA2D48)

        assertEquals(
            primaryColor,
            resolveFavoriteStarColor(
                backdropSecondaryColor = null,
                primaryColor = primaryColor,
            ),
        )
    }

    @Test
    fun starAnimationScaleAndAlphaHandleBoundsAndSpringOvershoot() {
        assertEquals(0.45f, favoriteStarScale(0f), 1e-4f)
        assertEquals(1f, favoriteStarScale(1f), 1e-4f)
        assertTrue(favoriteStarScale(1.12f) > 1f)
        assertEquals(0f, favoriteStarScale(-2f), 1e-4f)

        assertEquals(0f, favoriteStarAlpha(0f), 1e-4f)
        assertEquals(1f, favoriteStarAlpha(1f), 1e-4f)
        assertEquals(1f, favoriteStarAlpha(1.15f), 1e-4f)
        assertEquals(0f, favoriteStarAlpha(-0.2f), 1e-4f)
    }

    @Test
    fun favoriteKeyNormalizesKugouHashToLowercase() {
        val song = testSong(mediaId = "kugou-online-AbCdEf123456")

        assertEquals(MusicSource.KUGOU, FavoriteRepository.sourceOf(song))
        assertEquals("abcdef123456", FavoriteRepository.favoriteKey(song))
    }

    @Test
    fun favoriteKeyReturnsNullForEmptyKugouHashOrMissingLocalUri() {
        assertNull(FavoriteRepository.favoriteKey(testSong(mediaId = "kugou-online-")))
        assertNull(FavoriteRepository.favoriteKey(testSong(mediaId = "local-1")))
    }

    @Test
    fun swipeLeftActionKeepsRemoveWhenRemovable() {
        assertEquals(
            SwipeLeftActionMode.Remove,
            resolveSwipeLeftActionMode(
                hasRemoveAction = true,
                enableSwipeRight = true,
                hasFavoriteKey = true,
                isFavorite = false,
            ),
        )
        assertEquals(
            SwipeLeftActionMode.Remove,
            resolveSwipeLeftActionMode(
                hasRemoveAction = true,
                enableSwipeRight = true,
                hasFavoriteKey = true,
                isFavorite = true,
            ),
        )
    }

    @Test
    fun swipeLeftActionBecomesFavoriteOrUnfavoriteWhenNotRemovable() {
        assertEquals(
            SwipeLeftActionMode.Favorite,
            resolveSwipeLeftActionMode(
                hasRemoveAction = false,
                enableSwipeRight = true,
                hasFavoriteKey = true,
                isFavorite = false,
            ),
        )
        assertEquals(
            SwipeLeftActionMode.Unfavorite,
            resolveSwipeLeftActionMode(
                hasRemoveAction = false,
                enableSwipeRight = true,
                hasFavoriteKey = true,
                isFavorite = true,
            ),
        )
    }

    @Test
    fun swipeLeftActionDisabledInHorizontalPagersOrWithoutKey() {
        assertNull(
            resolveSwipeLeftActionMode(
                hasRemoveAction = false,
                enableSwipeRight = false,
                hasFavoriteKey = true,
                isFavorite = false,
            ),
        )
        assertNull(
            resolveSwipeLeftActionMode(
                hasRemoveAction = false,
                enableSwipeRight = true,
                hasFavoriteKey = false,
                isFavorite = false,
            ),
        )
    }
}
