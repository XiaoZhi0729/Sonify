// Adapted from MeiloX 2.0.1 (GPL-3.0). See assets/licenses/automix-NOTICE.txt.
package yos.music.player.code.utils.player.automix

import android.content.Context
import android.net.Uri
import android.media.MediaDataSource
import androidx.media3.common.C
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import yos.music.player.code.OnlineAudioCache
import yos.music.player.code.cachedUpgradeFor
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.PlaybackRequestPurpose
import yos.music.player.data.repositories.QualityIntentResolver
import java.io.IOException

internal data class AnalysisSource(
    val uri: Uri,
    val cacheKey: String? = null,
    val cache: Cache? = null,
    val upstream: DataSource.Factory? = null,
)

private fun httpFactory() = DefaultHttpDataSource.Factory()
    .setConnectTimeoutMs(5_000)
    .setReadTimeoutMs(5_000)

internal fun analysisSource(context: Context, uri: Uri): AnalysisSource {
    if (uri.scheme != KugouRepository.PLACEHOLDER_SCHEME) return AnalysisSource(uri)
    val hash = requireNotNull(uri.lastPathSegment)
    val decision = QualityIntentResolver.resolve(hash, context)
    val choice = cachedUpgradeFor(context, hash, decision)
    val tier = choice?.tier ?: decision.tier
    val cache = OnlineAudioCache.get(context)
    val requestedKey = OnlineAudioCache.keyOf(hash, tier)
    if (cache != null && (choice?.fullyCached == true ||
            tier in OnlineAudioCache.cacheFactsOf(context, hash).fullyCached)) {
        return AnalysisSource(uri, requestedKey, cache)
    }
    val resolved = KugouRepository.resolvePlayUrlDetailedBlocking(
        hash, tier, decision.source, PlaybackRequestPurpose.CROSSFADE_PREFETCH,
    )
    val actualTier = KugouRepository.factOf(hash)?.stampedTier ?: tier
    return AnalysisSource(Uri.parse(resolved.url), OnlineAudioCache.keyOf(hash, actualTier), cache, httpFactory())
}

internal class CacheMediaDataSource(
    private val source: AnalysisSource,
    private val checkActive: () -> Unit,
) : MediaDataSource() {
    private val cacheKey = source.cacheKey ?: source.uri.toString()
    private val readAhead = ByteArray(READ_AHEAD_SIZE)
    private var bufferedStart = 0L
    private var bufferedLength = 0

    @Volatile
    private var closed = false

    private val readerFactory = source.cache?.let { cache ->
        val readerCache = object : Cache by cache {
            override fun startReadWrite(key: String, position: Long, length: Long): CacheSpan {
                // The extractor may call back from another thread. Do not block indefinitely
                // on a range that the main player is still writing.
                while (true) {
                    checkActive()
                    if (closed) throw IOException("Analysis data source is closed")
                    cache.startReadWriteNonBlocking(key, position, length)?.let { return it }
                    Thread.sleep(CACHE_WAIT_INTERVAL_MS)
                }
            }
        }
        CacheDataSource.Factory().setCache(readerCache)
            .apply { source.upstream?.let { setUpstreamDataSourceFactory(it) } }
    }

    override fun getSize(): Long = source.cache?.let {
        ContentMetadata.getContentLength(it.getContentMetadata(cacheKey))
    } ?: C.LENGTH_UNSET.toLong()

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        require(position >= 0 && offset >= 0 && size >= 0 && offset <= buffer.size - size)
        checkActive()
        if (closed) throw IOException("Analysis data source is closed")
        if (size == 0) return 0
        var totalRead = 0
        while (totalRead < size) {
            checkActive()
            if (closed) throw IOException("Analysis data source is closed")
            val readPosition = position + totalRead
            val contentLength = getSize()
            if (contentLength >= 0 && readPosition >= contentLength) break
            if (readPosition < bufferedStart || readPosition - bufferedStart >= bufferedLength) {
                bufferedLength = 0
                bufferedStart = readPosition
                bufferedLength = fillReadAhead(readPosition, contentLength)
                if (bufferedLength == 0) break
            }
            checkActive()
            if (closed) throw IOException("Analysis data source is closed")
            val bufferedOffset = (readPosition - bufferedStart).toInt()
            val bytesRead = minOf(size - totalRead, bufferedLength - bufferedOffset)
            readAhead.copyInto(buffer, offset + totalRead, bufferedOffset, bufferedOffset + bytesRead)
            totalRead += bytesRead
        }
        return if (totalRead > 0) totalRead else C.RESULT_END_OF_INPUT
    }

    private fun fillReadAhead(position: Long, contentLength: Long): Int {
        val length = if (contentLength >= 0) {
            minOf(READ_AHEAD_SIZE.toLong(), contentLength - position).toInt()
        } else READ_AHEAD_SIZE
        // Background extraction waits for the foreground writer instead of downloading
        // the same cache hole through a second upstream connection.
        val dataSource = readerFactory?.createDataSourceForDownloading()
            ?: (source.upstream ?: httpFactory()).createDataSource()
        var totalRead = 0
        try {
            // Batch tiny extractor reads without retaining a song or an open network request.
            // Never hold an open-ended cache hole while the extractor decodes or seeks.
            dataSource.open(
                DataSpec.Builder()
                    .setUri(source.uri)
                    .setKey(cacheKey)
                    .setPosition(position)
                    .setLength(length.toLong())
                    .build(),
            )
            while (totalRead < length) {
                checkActive()
                if (closed) throw IOException("Analysis data source is closed")
                val bytesRead = dataSource.read(readAhead, totalRead, length - totalRead)
                if (bytesRead == C.RESULT_END_OF_INPUT) break
                if (bytesRead == 0) throw IOException("Analysis data source made no progress")
                totalRead += bytesRead
            }
            return totalRead
        } catch (error: IOException) {
            if (contentLength < 0 && DataSourceException.isCausedByPositionOutOfRange(error)) {
                return totalRead
            }
            throw error
        } finally {
            dataSource.close()
        }
    }

    override fun close() {
        closed = true
    }

    private companion object {
        const val READ_AHEAD_SIZE = 64 * 1024
        const val CACHE_WAIT_INTERVAL_MS = 25L
    }
}
