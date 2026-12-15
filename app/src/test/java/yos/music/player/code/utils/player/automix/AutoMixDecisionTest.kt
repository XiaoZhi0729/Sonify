// Adapted from MeiloX 2.0.1 (GPL-3.0). See assets/licenses/automix-NOTICE.txt.
package yos.music.player.code.utils.player.automix

import android.media.AudioFormat
import androidx.media3.common.Player
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AutoMixDecisionTest {
    private fun track(bpm: Double, confidence: Double, vararg beats: Long) =
        BeatNetTrackAnalysis(bpm, confidence, beats, beats.filterIndexed { i, _ -> i % 4 == 0 }.toLongArray())

    private fun plan(
        bpm: Double = 125.0,
        confidence: Double = 0.9,
        match: Boolean = true,
        tail: Int = 0,
        limit: Float = 8f,
    ) = BeatNetAutoMixAnalyzer.makePlan(
        BeatNetPairAnalysis(
            track(120.0, 0.8, *LongArray(64) { 148_000L + it * 500 }),
            track(bpm, confidence, 600, 1_080, 1_560),
        ), 180_000L, 8, tail, match, limit,
    )

    @Test
    fun modelInputHasOneSpectralAndOneOnsetVectorPerFrame() = runBlocking {
        val signal = FloatArray(22_050 * 32)
        signal[22_050] = 1f
        val features = BeatNetFeatureExtractor().extract(signal)
        assertEquals(1_600 * 272, features.size)
        assertTrue(features.all { it.isFinite() && it >= 0f })
        assertTrue((0 until 272).all { features[it] == 0f })
        val offset = 50 * 272
        assertTrue((0 until 136).any { features[offset + it] > 0f })
        assertTrue((136 until 272).any { features[offset + it] > 0f })
    }

    @Test
    fun decodeFindsBpmDownbeatsAndAbsoluteTailOffset() {
        val pulses = Array(1_600) { frame ->
            floatArrayOf(
                if (frame % 25 == 5) 1f else 0f,
                if (frame % 100 == 30) 1f else 0f,
            )
        }
        val analysis = BeatNetTemporalDecoder.decode(pulses, 148_000L)
        assertEquals(120.0, analysis.bpm, 0.001)
        assertEquals(148_100L, analysis.beatsMs.first())
        assertEquals(148_600L, analysis.downbeatsMs.first())
        assertEquals(16, analysis.downbeatsMs.size)
        assertTrue(analysis.confidence > 0.8)
        val silence = BeatNetTemporalDecoder.decode(Array(1_600) { FloatArray(2) }, 0L)
        assertEquals(0.0, silence.confidence, 0.0)
    }

    @Test
    fun planUsesDownbeatsAndSymmetricTempoChange() {
        val plan = requireNotNull(plan())
        assertEquals(164_000L, plan.outgoingStartMs)
        assertEquals(600L, plan.incomingStartMs)
        assertEquals(15_680L, plan.durationMs)
        assertEquals(0.96f, plan.incomingStartRate, 0.0001f)
        assertEquals(125f / 120, plan.outgoingEndRate, 0.0001f)
        assertEquals(156_000L, plan(tail = 4)?.outgoingStartMs)
    }

    @Test
    fun unreliableInputsFallBackAndLargeTempoGapsStillAlignBeats() {
        assertNull(plan(confidence = 0.079))
        assertNull(plan(confidence = Double.NaN))
        assertNull(plan(bpm = 0.0))
        assertNull(plan(bpm = Double.POSITIVE_INFINITY))
        for (p in listOf(plan(bpm = 150.0), plan(match = false), plan(limit = 3f))) {
            assertEquals(1f, p!!.incomingStartRate, 0f)
            assertEquals(1f, p.outgoingEndRate, 0f)
            assertEquals(600L, p.incomingStartMs)
        }
        assertEquals(0.96f, plan(bpm = 62.5)!!.incomingStartRate, 0.0001f)
        assertEquals(0.96f, plan(bpm = 250.0)!!.incomingStartRate, 0.0001f)
        assertEquals(1.04f, plan(limit = 4f)!!.outgoingEndRate, 0.0001f)
    }

    @Test
    fun introBeyondEightSecondsStartsAtZeroAndMissingBeatFallsBack() {
        val tail = track(120.0, 1.0, 165_000L)
        fun withIntro(vararg times: Long) = BeatNetAutoMixAnalyzer.makePlan(
            BeatNetPairAnalysis(tail, track(120.0, 0.8, *times)), 180_000L, 8, 0, true, 8f,
        )
        assertEquals(0L, withIntro(8_001L)!!.incomingStartMs)
        assertEquals(8_000L, withIntro(8_000L)!!.incomingStartMs)
        assertNull(withIntro())
    }

    @Test
    fun allCurvesRespectEndpointsAndEqualPowerStaysNormalized() {
        for (curve in AutoMixFadeCurve.entries) {
            assertEquals(1f to 0f, autoMixGains(-1f, curve))
            val (out, incoming) = autoMixGains(1.5f, curve)
            assertEquals(0f, out, 0.0001f)
            assertEquals(1f, incoming, 0.0001f)
        }
        for (i in 0..100) {
            val (out, incoming) = autoMixGains(i / 100f, AutoMixFadeCurve.EqualPower)
            assertEquals(1f, out * out + incoming * incoming, 0.00001f)
        }
        assertEquals(0.25f, autoMixGains(0.25f, AutoMixFadeCurve.Linear).second, 0f)
        assertEquals(0.15625f, autoMixGains(0.25f, AutoMixFadeCurve.Smooth).second, 0f)
    }

    @Test
    fun failedMixRecoversOnlyOneDelayedInternalEndPauseOnTheSameEntry() {
        val recovery = AutoMixEndPauseRecovery()
        recovery.arm("song", "outgoing")
        assertTrue(recovery.consume("song", "outgoing", false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM))
        assertFalse(recovery.consume("song", "outgoing", false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM))
        recovery.arm("song", "outgoing")
        assertFalse(recovery.consume("song", "duplicate", false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM))
    }

    @Test
    fun userPlaybackIntentAndQueueOrSeekCancellationRevokeEndPauseRecovery() {
        val recovery = AutoMixEndPauseRecovery()
        for (playWhenReady in listOf(false, true)) {
            recovery.arm("song", "outgoing")
            assertFalse(recovery.consume("song", "outgoing", playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST))
            assertFalse(recovery.consume("song", "outgoing", false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM))
        }
        recovery.arm("song", "outgoing")
        recovery.cancel()
        assertFalse(recovery.consume("song", "outgoing", false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM))
        recovery.arm("song", "outgoing")
        assertFalse(recovery.consume("song", "outgoing", false, Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS))
        assertFalse(recovery.consume("song", "outgoing", false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM))
    }

    @Test
    fun beatNetPcmBufferBoundsHighRateWindowAndIgnoresMorePcm() {
        val pcm = BeatNetPcmBuffer(durationMs = 32_000L)
        val samples = pcm.samples
        val source = ByteBuffer.allocate(1_920 * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(1_920) { putFloat(0.25f) }
        }
        repeat(3_200) { block ->
            pcm.append(
                buffer = source,
                offset = 0,
                size = source.capacity(),
                presentationTimeUs = block * 10_000L,
                channels = 1,
                encoding = AudioFormat.ENCODING_PCM_FLOAT,
                sampleRate = 192_000,
                requestedStartUs = 0L,
                requestedEndUs = 32_000_000L,
            )
        }
        pcm.finish()

        assertEquals(705_600, samples.size)
        assertEquals(samples.size, pcm.sampleCount)
        assertTrue(samples.all { it == 0.25f })

        pcm.append(
            buffer = source,
            offset = 0,
            size = source.capacity(),
            presentationTimeUs = 32_000_000L,
            channels = 1,
            encoding = AudioFormat.ENCODING_PCM_FLOAT,
            sampleRate = 192_000,
            requestedStartUs = 0L,
            requestedEndUs = 33_000_000L,
        )
        pcm.finish()
        assertTrue(samples === pcm.samples)
        assertEquals(samples.size, pcm.sampleCount)
        assertTrue(samples.all { it == 0.25f })
    }

    @Test
    fun beatNetPcmBufferPreservesLinearResamplingAcrossChunksAndPadsShortInput() {
        val frameCount = 53
        val source = ByteBuffer.allocate(frameCount * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(frameCount) { putFloat(it / 64f) }
        }
        for (sampleRate in listOf(11_025, 22_050, 44_100, 48_000, 192_000)) {
            val whole = BeatNetPcmBuffer(durationMs = 10L)
            val chunked = BeatNetPcmBuffer(durationMs = 10L)
            whole.append(
                buffer = source,
                offset = 0,
                size = source.capacity(),
                presentationTimeUs = 0L,
                channels = 1,
                encoding = AudioFormat.ENCODING_PCM_FLOAT,
                sampleRate = sampleRate,
                requestedStartUs = 0L,
                requestedEndUs = 10_000L,
            )
            var frameOffset = 0
            for (chunkFrames in listOf(1, 3, 8, 1, 13, 2, 7, 18)) {
                chunked.append(
                    buffer = source,
                    offset = frameOffset * Float.SIZE_BYTES,
                    size = chunkFrames * Float.SIZE_BYTES,
                    presentationTimeUs = frameOffset * 1_000_000L / sampleRate,
                    channels = 1,
                    encoding = AudioFormat.ENCODING_PCM_FLOAT,
                    sampleRate = sampleRate,
                    requestedStartUs = 0L,
                    requestedEndUs = 10_000L,
                )
                frameOffset += chunkFrames
            }
            whole.finish()
            chunked.finish()

            val expectedCount = frameCount * BeatNetPcmBuffer.SAMPLE_RATE / sampleRate
            val expected = FloatArray(221) { index ->
                if (index < expectedCount) {
                    // A linear ramp remains linear between samples and holds its last value at EOF.
                    (index.toDouble() * sampleRate / BeatNetPcmBuffer.SAMPLE_RATE)
                        .coerceAtMost((frameCount - 1).toDouble()).toFloat() / 64f
                } else 0f
            }
            assertEquals("sample rate $sampleRate", expectedCount, chunked.sampleCount)
            assertArrayEquals("sample rate $sampleRate", expected, whole.samples, 0.000001f)
            assertArrayEquals("sample rate $sampleRate", whole.samples, chunked.samples, 0.000001f)
        }
    }

    @Test
    fun beatNetPcmBufferMixesStereoAndClipsSeekWindow() {
        val byteOffset = 7
        val frameCount = 400
        val source = ByteBuffer.allocate(byteOffset + frameCount * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
            position(byteOffset)
            repeat(frameCount) { frame ->
                putShort(((frame % 10) * 1_024).toShort())
                putShort((-(frame % 7) * 1_024).toShort())
            }
        }
        val pcm = BeatNetPcmBuffer(durationMs = 6L)
        pcm.append(
            buffer = source,
            offset = byteOffset,
            size = frameCount * 4,
            presentationTimeUs = 1_000_000L,
            channels = 2,
            encoding = AudioFormat.ENCODING_PCM_16BIT,
            sampleRate = 22_050,
            requestedStartUs = 1_004_000L,
            requestedEndUs = 1_010_000L,
        )
        pcm.finish()

        assertEquals(132, pcm.sampleCount)
        val expected = FloatArray(133) { index ->
            if (index < 132) {
                val sourceFrame = index + 88
                ((sourceFrame % 10) - (sourceFrame % 7)) / 64f
            } else 0f
        }
        assertArrayEquals(expected, pcm.samples, 0f)
    }


    @Test
    fun transitionProgressUsesBothDeckPositionsAndNeverMovesBackward() {
        val waitingForIncoming = autoMixTransitionProgress(
            lastProgress = 0f,
            outgoingPositionMs = 4_000L,
            incomingPositionMs = 0L,
            outgoingStartPositionMs = 0L,
            incomingStartPositionMs = 0L,
            durationMs = 8_000L,
            outgoingEndRate = 1f,
            incomingStartRate = 1f,
        )
        assertEquals(0f, waitingForIncoming, 0.0001f)

        val bothAdvanced = autoMixTransitionProgress(
            lastProgress = waitingForIncoming,
            outgoingPositionMs = 4_000L,
            incomingPositionMs = 4_000L,
            outgoingStartPositionMs = 0L,
            incomingStartPositionMs = 0L,
            durationMs = 8_000L,
            outgoingEndRate = 1f,
            incomingStartRate = 1f,
        )
        assertEquals(0.5f, bothAdvanced, 0.001f)

        val monotonic = autoMixTransitionProgress(
            lastProgress = 0.7f,
            outgoingPositionMs = 2_000L,
            incomingPositionMs = 2_000L,
            outgoingStartPositionMs = 0L,
            incomingStartPositionMs = 0L,
            durationMs = 8_000L,
            outgoingEndRate = 1f,
            incomingStartRate = 1f,
        )
        assertEquals(0.7f, monotonic, 0.0001f)
    }

    @Test
    fun tempoAndFadeEnvelopesMatchMeloXShape() {
        assertEquals(
            7_680.0,
            autoMixTempoContentDuration(
                wallClockDurationMs = 8_000L,
                startRate = 0.92f,
                endRate = 1f,
            ),
            0.01,
        )
        assertEquals(
            0.5f,
            autoMixTempoProgress(
                contentDurationMs = 4_000L,
                wallClockDurationMs = 8_000L,
                startRate = 1f,
                endRate = 1f,
            ),
            0.001f,
        )
        val (outgoing, incoming) = autoMixGains(0.5f, AutoMixFadeCurve.EqualPower)
        val midpointGain = (sqrt(2.0) / 2.0).toFloat()
        assertEquals(midpointGain, outgoing, 0.0001f)
        assertEquals(midpointGain, incoming, 0.0001f)
    }
}
