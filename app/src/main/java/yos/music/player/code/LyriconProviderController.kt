package yos.music.player.code

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.Player
import io.github.proify.lyricon.lyric.model.Song
import io.github.proify.lyricon.provider.ConnectionListener
import io.github.proify.lyricon.provider.LyriconFactory
import io.github.proify.lyricon.provider.LyriconProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import yos.music.player.code.MediaController.musicPlaying
import yos.music.player.code.utils.lrc.LyricEntry
import yos.music.player.code.utils.lrc.LyriconLyricMapper
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.MediaViewModelObject

enum class LyriconConnectionStatus {
    DISABLED,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    TIMEOUT,
}

/** Compose-readable connection state for the settings page. */
object LyriconProviderState {
    val connectionStatus = mutableStateOf(LyriconConnectionStatus.DISABLED)
}

/**
 * Publishes the active Media3 track and its asynchronously loaded lyrics to LyricProvider/Lyricon.
 * The controller lives for exactly as long as [yos.music.player.code.YosPlaybackService].
 */
class LyriconProviderController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var provider: LyriconProvider? = null
    private var player: Player? = null
    private var syncJob: Job? = null
    private var positionJob: Job? = null
    private var registered = false
    private var enabled = false
    private var destroyed = false

    private var currentSnapshot = LyriconSnapshot()
    private var lastPublishedContent: PublishedContent? = null
    private var lastBaseSongId: String? = null
    private var republishRevision = 0

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = syncPlaybackState()

        override fun onPlaybackStateChanged(playbackState: Int) = syncPlaybackState()

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (!enabled) return
            runCatching {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    provider?.player?.seekTo(newPosition.positionMs)
                } else {
                    provider?.player?.setPosition(newPosition.positionMs)
                }
            }.onFailure { logFailure("seek", it) }
            syncPlaybackState()
        }
    }

    fun start(initialPlayer: Player) {
        if (destroyed || syncJob != null) return
        attachPlayer(initialPlayer)
        provider = runCatching {
            LyriconFactory.createProvider(appContext).apply {
                autoSync = true
                service.addConnectionListener(connectionListener)
            }
        }.onFailure {
            logFailure("create", it)
            updateConnectionState(LyriconConnectionStatus.DISCONNECTED)
        }.getOrNull()

        syncJob = scope.launch {
            snapshotFlow {
                val song = musicPlaying.value
                val mediaId = song?.mediaId
                val ownsLyrics = mediaId != null && MediaViewModelObject.lyricMediaId.value == mediaId
                LyriconSnapshot(
                    enabled = SettingsLibrary.LyriconEnabled,
                    displayTranslation = SettingsLibrary.LyriconDisplayTranslation,
                    displayRoma = SettingsLibrary.LyriconDisplayRoma,
                    song = song,
                    entries = if (ownsLyrics) MediaViewModelObject.lrcEntries.value else emptyList(),
                )
            }.distinctUntilChanged().collect { snapshot ->
                currentSnapshot = snapshot
                applySnapshot()
            }
        }
    }

    /** Moves the listener and position source when AutoMix promotes the secondary player. */
    fun attachPlayer(newPlayer: Player) {
        if (destroyed) return
        if (player === newPlayer) {
            syncPlaybackState()
            return
        }
        player?.removeListener(playerListener)
        player = newPlayer
        newPlayer.addListener(playerListener)
        // During AutoMix promotion the snapshot still points at the previous track. Its imminent
        // handleTrackSwitched update will publish the new song; do not resend the old one here.
        syncPlaybackState()
    }

    private fun applySnapshot() {
        val snapshot = currentSnapshot
        if (snapshot.enabled != enabled) {
            enabled = snapshot.enabled
            if (enabled) registerProvider() else unregisterProvider()
        }
        if (!enabled) {
            updateConnectionState(LyriconConnectionStatus.DISABLED)
            return
        }

        runCatching {
            provider?.player?.setDisplayTranslation(snapshot.displayTranslation)
            provider?.player?.setDisplayRoma(snapshot.displayRoma)
        }.onFailure { logFailure("display options", it) }
        publishCurrentSong()
        syncPlaybackState()
    }

    private fun registerProvider() {
        positionJob?.cancel()
        val currentProvider = provider ?: run {
            updateConnectionState(LyriconConnectionStatus.DISCONNECTED)
            return
        }
        if (!registered) {
            runCatching {
                currentProvider.register()
                registered = true
                updateConnectionState(LyriconConnectionStatus.CONNECTING)
            }.onFailure {
                logFailure("register", it)
                updateConnectionState(LyriconConnectionStatus.DISCONNECTED)
            }
        }
        // setSong also seeds the SDK cache, so a later connection can auto-sync this track.
        publishCurrentSong(force = true)
        syncPlaybackState()
    }

    private fun unregisterProvider() {
        positionJob?.cancel()
        runCatching { provider?.unregister() }.onFailure { logFailure("unregister", it) }
        registered = false
        lastPublishedContent = null
        lastBaseSongId = null
        updateConnectionState(LyriconConnectionStatus.DISABLED)
    }

    private fun publishCurrentSong(force: Boolean = false) {
        if (!enabled || destroyed) return
        val currentPlayer = provider?.player ?: return
        val snapshot = currentSnapshot
        val item = snapshot.song
        if (item == null) {
            if (force || lastPublishedContent != null) {
                runCatching { currentPlayer.setSong(Song()) }.onFailure { logFailure("clear song", it) }
            }
            lastPublishedContent = null
            lastBaseSongId = null
            return
        }

        val baseId = item.stableSongId()
        val content = PublishedContent(
            baseId = baseId,
            name = item.title.orEmpty(),
            artist = item.artists.orEmpty(),
            duration = item.duration.takeIf { it > 0L }
                ?: player?.duration?.takeIf { it > 0L } ?: 0L,
            entries = snapshot.entries,
        )
        if (!force && content == lastPublishedContent) return

        if (baseId != lastBaseSongId) {
            lastBaseSongId = baseId
            republishRevision = 0
        } else {
            republishRevision++
        }
        // Lyricon's bridge de-duplicates a repeated id. A revision keeps asynchronous lyric
        // arrival and explicit reconnect republishes from being silently discarded.
        val publishedId = if (republishRevision == 0) baseId
        else "$baseId#lyricon-$republishRevision"
        val song = Song(
            id = publishedId,
            name = content.name,
            artist = content.artist,
            duration = content.duration,
            lyrics = LyriconLyricMapper.map(content.entries, content.duration),
        )
        runCatching {
            currentPlayer.setPlaybackState(player?.isPlaying == true)
            currentPlayer.setSong(song)
            currentPlayer.setPosition(player?.currentPosition ?: 0L)
            lastPublishedContent = content
        }.onFailure { logFailure("set song", it) }
    }

    private fun syncPlaybackState() {
        if (!enabled || destroyed) return
        val currentPlayer = player ?: return
        runCatching {
            provider?.player?.setPlaybackState(currentPlayer.isPlaying)
            provider?.player?.setPosition(currentPlayer.currentPosition)
        }.onFailure { logFailure("playback state", it) }
        if (currentPlayer.isPlaying) {
            if (positionJob?.isActive != true) {
                positionJob = scope.launch {
                    while (isActive && enabled && player?.isPlaying == true) {
                        runCatching {
                            provider?.player?.setPosition(player?.currentPosition ?: 0L)
                        }.onFailure { logFailure("position", it) }
                        delay(POSITION_UPDATE_INTERVAL_MS)
                    }
                }
            }
        } else {
            positionJob?.cancel()
        }
    }

    private val connectionListener = object : ConnectionListener {
        override fun onConnected(provider: LyriconProvider) = onServiceConnected()

        override fun onReconnected(provider: LyriconProvider) = onServiceConnected()

        override fun onDisconnected(provider: LyriconProvider) {
            scope.launch {
                if (enabled) updateConnectionState(LyriconConnectionStatus.DISCONNECTED)
            }
        }

        override fun onConnectTimeout(provider: LyriconProvider) {
            scope.launch {
                if (enabled) updateConnectionState(LyriconConnectionStatus.TIMEOUT)
            }
        }

        private fun onServiceConnected() {
            scope.launch {
                if (!enabled || destroyed) return@launch
                updateConnectionState(LyriconConnectionStatus.CONNECTED)
                publishCurrentSong(force = true)
                syncPlaybackState()
            }
        }
    }

    private fun updateConnectionState(status: LyriconConnectionStatus) {
        LyriconProviderState.connectionStatus.value = status
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        enabled = false
        syncJob?.cancel()
        positionJob?.cancel()
        player?.removeListener(playerListener)
        player = null
        runCatching { provider?.unregister() }
        runCatching { provider?.destroy() }
        provider = null
        registered = false
        updateConnectionState(LyriconConnectionStatus.DISABLED)
        scope.cancel()
    }

    private fun logFailure(operation: String, error: Throwable) {
        Log.w(TAG, "Lyricon $operation failed: ${error.message}")
    }

    private data class LyriconSnapshot(
        val enabled: Boolean = false,
        val displayTranslation: Boolean = true,
        val displayRoma: Boolean = false,
        val song: YosMediaItem? = null,
        val entries: List<LyricEntry> = emptyList(),
    )

    private data class PublishedContent(
        val baseId: String,
        val name: String,
        val artist: String,
        val duration: Long,
        val entries: List<LyricEntry>,
    )

    private companion object {
        const val TAG = "LyriconProvider"
        const val POSITION_UPDATE_INTERVAL_MS = 200L
    }
}

private fun YosMediaItem.stableSongId(): String =
    mediaId?.takeIf { it.isNotBlank() }
        ?: uri?.toString()?.takeIf { it.isNotBlank() }
        ?: "${title.orEmpty()}|${artists.orEmpty()}"
