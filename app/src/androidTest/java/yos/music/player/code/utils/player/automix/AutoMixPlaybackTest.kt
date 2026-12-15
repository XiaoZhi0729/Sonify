package yos.music.player.code.utils.player.automix

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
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
