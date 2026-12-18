package yos.music.player.code.utils.player.automix

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import yos.music.player.code.utils.player.AppVolumeController

/** Silent local decks exercise the real Media3 end-of-item pause and handoff without touching the library. */
@RunWith(AndroidJUnit4::class)
class AutoMixPlaybackTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun repeatedQueueEntryPausesResumesAndPromotesOnce() = runBlocking {
        val file = File.createTempFile("mix-silence", ".wav", context.cacheDir)
        try {
            writeSilence(file)
            withContext(Dispatchers.Main) {
                val p = ExoPlayer.Builder(context).build()
                val s = ExoPlayer.Builder(context).build()
                var promotions = 0
                var showing = false
                val engine = AutoMixEngine(
                    context = context,
                    standby = { s },
                    promote = { _, _ -> promotions++; true },
                    config = { AutoMixConfig(smart = false, durationMs = 3_000) },
                    showMix = { showing = it },
                )
                p.addListener(object : Player.Listener {
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        engine.onPlayWhenReadyChanged(p, playWhenReady, reason)
                    }
                })
                try {
                    val item = MediaItem.fromUri(Uri.fromFile(file))
                    p.setMediaItems(listOf(item, item), 0, 7_000L)
                    p.setPlaybackSpeed(1.25f)
                    p.prepare()
                    p.play()
                    withTimeout(15_000L) {
                        while (!engine.mixing) {
                            engine.step(p)
                            delay(20)
                        }
                        assertTrue(showing)
                        assertEquals(1, s.currentMediaItemIndex)
                        delay(200)
                        engine.step(p)
                        p.pause()
                        assertFalse(s.playWhenReady)
                        val gain = s.volume
                        delay(250)
                        engine.step(p)
                        assertEquals(gain, s.volume, 0f)
                        p.play()
                        assertTrue(s.playWhenReady)
                        while (promotions == 0) {
                            engine.step(p)
                            delay(20)
                        }
                    }
                    assertEquals(1, promotions)
                    assertFalse(showing)
                    assertTrue(s.isPlaying)
                    assertTrue(s.currentPosition > 1_000L)
                    assertEquals(1.25f, s.playbackParameters.speed, 0.0001f)
                    assertEquals(AppVolumeController.currentMasterGain(), s.volume, 0.0001f)
                } finally {
                    engine.release()
                    p.release()
                    s.release()
                }
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun lyricUpdatesDuringMixKeepBothDecksAndPromoteOnce() = withMix { p, s, engine, promotions, starts ->
        var previousPosition = s.currentPosition
        var previousGain = s.volume
        var timelineChanges = 0
        var rebufferings = 0
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) rebufferings++
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    timelineChanges++
                    engine.onTimelineChanged()
                }
            }
        })
        repeat(6) { line ->
            val item = p.currentMediaItem!!
            p.replaceMediaItem(0, item.buildUpon().setMediaMetadata(
                item.mediaMetadata.buildUpon().setTitle("Lyric $line").setArtist("Artist - Song").build(),
            ).build())
            delay(80)
            engine.step(p)
            assertTrue("A lyric update cancelled the mix", engine.mixing)
            assertTrue("Incoming playback stopped", s.isPlaying)
            assertEquals(Player.STATE_READY, s.playbackState)
            assertTrue("Incoming position went backwards", s.currentPosition >= previousPosition)
            assertTrue("Incoming gain restarted", s.volume >= previousGain)
            previousPosition = s.currentPosition
            previousGain = s.volume
        }
        // The incoming queue entry may also receive artwork or other metadata before handoff.
        p.replaceMediaItem(1, p.getMediaItemAt(1).buildUpon().setMediaMetadata(
            MediaMetadata.Builder().setTitle("Incoming title updated").build(),
        ).build())
        delay(80)
        engine.step(p)
        assertTrue(engine.mixing)
        s.replaceMediaItem(1, p.getMediaItemAt(1))
        assertEquals(7, timelineChanges)
        withTimeout(8_000L) {
            while (promotions() == 0) {
                engine.step(p)
                delay(20)
            }
        }
        assertEquals(1, promotions())
        assertEquals("The same transition started more than once", 1, starts())
        assertEquals("Lyric updates interrupted primary playback", 0, rebufferings)
        assertTrue(s.isPlaying)
        assertTrue(s.currentPosition > 1_000L)
    }

    @Test
    fun lyricUpdatesWithoutTimelineCallbackStillKeepTheAttempt() = withMix { p, _, engine, _, starts ->
        p.replaceMediaItem(0, p.currentMediaItem!!.buildUpon().setMediaMetadata(
            MediaMetadata.Builder().setTitle("A new lyric line").build(),
        ).build())
        delay(80)
        engine.step(p)
        assertTrue(engine.mixing)
        assertEquals(1, starts())
    }

    @Test
    fun playbackAndQueueChangesCancelThePreparedMix() = runBlocking {
        val changes: List<(ExoPlayer) -> Unit> = listOf(
            { p -> p.replaceMediaItem(0, p.getMediaItemAt(0).buildUpon().setUri("file:///changed-source.wav").build()) },
            { p -> p.replaceMediaItem(1, p.getMediaItemAt(1).buildUpon().setUri("file:///changed-next.wav").build()) },
            { p -> p.addMediaItem(p.getMediaItemAt(0).buildUpon().setMediaId("added").build()) },
            { p -> p.removeMediaItem(2) },
            { p -> p.moveMediaItem(2, 3) },
            { p -> p.replaceMediaItem(3, p.getMediaItemAt(3).buildUpon().setUri("file:///changed-later.wav").build()) },
        )
        for (change in changes) {
            withMix { p, s, engine, _, _ ->
                p.addListener(object : Player.Listener {
                    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) engine.onTimelineChanged()
                    }
                })
                change(p)
                delay(80)
                assertFalse("A playback change kept a stale mix", engine.mixing)
                assertEquals(0, s.mediaItemCount)
                assertEquals(AppVolumeController.currentMasterGain(), p.volume, 0.0001f)
            }
        }
    }

    private fun withMix(
        block: suspend (ExoPlayer, ExoPlayer, AutoMixEngine, () -> Int, () -> Int) -> Unit,
    ) = runBlocking {
        val file = File.createTempFile("mix-metadata", ".wav", context.cacheDir)
        try {
            writeSilence(file)
            withContext(Dispatchers.Main) {
                val p = ExoPlayer.Builder(context).build()
                val s = ExoPlayer.Builder(context).build()
                var promotions = 0
                var starts = 0
                val engine = AutoMixEngine(
                    context = context,
                    standby = { s },
                    promote = { _, _ -> promotions++; true },
                    config = { AutoMixConfig(smart = false, durationMs = 3_000) },
                    showMix = { if (it) starts++ },
                )
                p.addListener(object : Player.Listener {
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        engine.onPlayWhenReadyChanged(p, playWhenReady, reason)
                    }
                })
                try {
                    val item = MediaItem.fromUri(Uri.fromFile(file))
                    p.setMediaItems(listOf(item, item, item.buildUpon().setMediaId("later-a").build(),
                        item.buildUpon().setMediaId("later-b").build()), 0, 8_800L)
                    p.prepare()
                    p.play()
                    withTimeout(10_000L) {
                        while (!engine.mixing) {
                            engine.step(p)
                            delay(20)
                        }
                    }
                    delay(150)
                    engine.step(p)
                    block(p, s, engine, { promotions }, { starts })
                } finally {
                    engine.release()
                    p.release()
                    s.release()
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun writeSilence(file: File) {
        val rate = 44_100
        val bytes = rate * 2 * 12
        val wav = ByteBuffer.allocate(bytes + 44).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray()).putInt(bytes + 36).put("WAVEfmt ".toByteArray())
        wav.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2)
        wav.putShort(2).putShort(16).put("data".toByteArray()).putInt(bytes)
        file.writeBytes(wav.array())
    }
}
