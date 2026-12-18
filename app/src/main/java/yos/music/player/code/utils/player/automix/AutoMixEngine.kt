// Adapted from MeiloX 2.0.1 (GPL-3.0). See assets/licenses/automix-NOTICE.txt.
package yos.music.player.code.utils.player.automix

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import yos.music.player.code.livesort.LiveSortTransitionController
import yos.music.player.code.equalizer.EqualizerRuntime
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.utils.player.AppVolumeController
import yos.music.player.code.utils.player.AppVolumePolicy
import yos.music.player.code.utils.player.EqualizerPrefetchAction
import yos.music.player.code.utils.player.equalizerPrefetchAction
import yos.music.player.data.libraries.SettingsLibrary
import kotlin.math.abs
import kotlin.math.min

private fun readAutoMixConfig() = with(SettingsLibrary) {
    AutoMixConfig(
        smart = AutoMixSmart,
        durationMs = AutoMixDuration.coerceIn(3, 20) * 1_000L,
        fadeCurve = AutoMixFadeCurve.entries.getOrNull(AutoMixCurve) ?: AutoMixFadeCurve.EqualPower,
        tempoMatching = AutoMixTempo,
        maxTempoPercent = AutoMixMaxTempo.coerceIn(1, 8),
        bars = AutoMixBars.coerceIn(4, 16),
        tailBars = AutoMixTailBars.coerceIn(0, 8),
    )
}

/** Only the analysis job runs off the player looper. Each attempt owns one immutable queue pair. */
internal class AutoMixEngine(
    context: Context,
    private val standby: () -> ExoPlayer?,
    private val promote: (ExoPlayer, ExoPlayer) -> Boolean,
    private val config: () -> AutoMixConfig = ::readAutoMixConfig,
    private val showMix: (Boolean) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val analyzer = lazy { BeatNetAutoMixAnalyzer(context.applicationContext) }
    private val endPause = AutoMixEndPauseRecovery()
    private var attempt: Attempt? = null
    private var analysis: Job? = null

    private class Attempt(val player: ExoPlayer, val config: AutoMixConfig) {
        val index = player.currentMediaItemIndex
        val next = player.nextMediaItemIndex
        val items = List(player.mediaItemCount, player::getMediaItemAt)
        val current = items[index]
        val target = items[next]
        val repeat = player.repeatMode
        val shuffle = player.shuffleModeEnabled
        val duration = player.duration
        val base = player.playbackParameters
        var plan: SmartAutoMixPlan? = null
        var deck: ExoPlayer? = null
        var equalizerRevision: Long? = null
        var analysisStarted = false
        var exhausted = false
        var mixing = false
        var start = 0L
        var head = 0L
        var length = 0L
        var progress = 0f
        var lastAdvance = 0L
        var recoveryStart = 0L
        var recoveryGain = 0f

        fun valid() = player.currentMediaItemIndex == index && player.nextMediaItemIndex == next &&
            player.repeatMode == repeat && player.shuffleModeEnabled == shuffle &&
            player.mediaItemCount == items.size && current.hasSameAutoMixContent(player.currentMediaItem) &&
            next in 0 until player.mediaItemCount && target.hasSameAutoMixContent(player.getMediaItemAt(next))

        fun queueValid() = valid() && items.hasSameAutoMixQueue(player.mediaItemCount, player::getMediaItemAt)

        fun ready(s: ExoPlayer) = s.currentMediaItemIndex == next && target.hasSameAutoMixContent(s.currentMediaItem) &&
            s.playbackState == Player.STATE_READY && s.playerError == null
    }

    val mixing get() = attempt?.mixing == true
    val controllingGain get() = mixing || (attempt?.recoveryStart ?: 0L) != 0L
    val intervalMs get() = when {
        mixing && attempt?.player?.playWhenReady == false -> 150L
        controllingGain -> 20L
        attempt?.deck != null -> 40L
        else -> 150L
    }

    fun step(p: ExoPlayer) {
        val remaining = p.duration - p.currentPosition
        if (attempt == null) {
            if (!p.isPlaying || p.duration <= 0 || remaining !in 1..60_000L ||
                p.repeatMode == Player.REPEAT_MODE_ONE || !p.hasNextMediaItem() ||
                p.nextMediaItemIndex == p.currentMediaItemIndex || p.currentMediaItem == null
            ) return
            attempt = Attempt(p, config())
        }
        val a = attempt ?: return
        if (p !== a.player || !a.valid() || p.playbackState == Player.STATE_IDLE ||
            (!a.mixing && !a.exhausted && (a.config != config() || a.base != p.playbackParameters))
        ) {
            reset()
            return
        }
        if (a.recoveryStart != 0L) {
            applyGain()
            return
        }
        if (a.exhausted) return
        if (a.mixing) {
            mix(a, requireNotNull(a.deck))
            return
        }
        val effectAction = equalizerPrefetchAction(
            a.equalizerRevision, EqualizerRuntime.revision, EqualizerRuntime.isStable(), false,
        )
        if (effectAction == EqualizerPrefetchAction.DISCARD) {
            // Keep this attempt, its analysis and beat plan. Only silent, already-rendered
            // PCM is stale; the original late-plan fallback still decides the next entry.
            stop(a)
            return
        }
        if (!p.isPlaying || remaining <= 0L) return
        val lead = (5_000 * a.base.speed).toLong()
        val fixed = min(a.config.durationMs, a.duration / 3)
        if (fixed < 1_000) {
            a.exhausted = true
            return
        }
        if (a.deck == null) {
            if (a.plan == null && remaining > fixed + lead) {
                if (a.config.smart && !a.analysisStarted) analyze(a)
                return
            }
            if (effectAction == EqualizerPrefetchAction.WAIT) return
            // A late result must never move a prepared deck to a different start position.
            analysis?.cancel()
            analysis = null
            if (a.plan?.let { p.currentPosition > it.outgoingStartMs } == true) {
                a.plan = null
                if (remaining > fixed + lead) return
            }
            runCatching { prepare(a) }.onFailure {
                fail(a, "prepare")
                return
            }
        }
        val s = requireNotNull(a.deck)
        val plan = a.plan
        if (s.playerError != null || s.playbackState == Player.STATE_IDLE ||
            s.playbackState == Player.STATE_ENDED || remaining < 1_000L) {
            fail(a, "standby")
            return
        }
        val start = plan?.outgoingStartMs ?: (a.duration - fixed)
        if (p.currentPosition < start) return
        // A late start would put the first strong beat in the wrong place. Use the
        // fixed fade from zero if the incoming decoder missed its beat.
        if (plan != null && p.currentPosition - start > 200L * a.base.speed) {
            stop(a)
            a.plan = null
            return
        }
        if (!a.ready(s)) return
        if (abs(s.currentPosition - (plan?.incomingStartMs ?: 0L)) > 1_000L) {
            fail(a, "position")
            return
        }
        a.length = min(plan?.durationMs ?: fixed, remaining)
        val needed = autoMixTempoContentDuration(a.length, plan?.incomingStartRate ?: 1f, 1f)
        if (s.duration > 0 && s.duration - s.currentPosition <= needed) {
            fail(a, "short_target")
            return
        }
        a.start = p.currentPosition
        a.head = s.currentPosition
        a.lastAdvance = SystemClock.elapsedRealtime()
        a.mixing = true
        p.setPauseAtEndOfMediaItems(true)
        s.setPauseAtEndOfMediaItems(true)
        s.playWhenReady = true
        showMix(true)
        YosDiagnostics.log("AUTOMIX_START", "beat" to (plan != null), "ms" to a.length, "head" to a.head)
    }

    private fun analyze(a: Attempt) {
        a.analysisStarted = true
        analysis = scope.launch {
            val plan = try {
                withTimeoutOrNull(30_000L) {
                    val pair = analyzer.value.analyzePair(a.current, a.duration, a.target)
                    BeatNetAutoMixAnalyzer.makePlan(
                        pair, a.duration, a.config.bars, a.config.tailBars,
                        a.config.tempoMatching, a.config.maxTempoPercent.toFloat(),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (error !is Exception && error !is LinkageError && error !is OutOfMemoryError) throw error
                YosDiagnostics.log("AUTOMIX_ANALYSIS_FAIL", "type" to error.javaClass.simpleName)
                null
            }
            if (attempt === a && a.deck == null && a.valid() && a.player.isPlaying) {
                a.plan = plan?.takeIf { it.outgoingStartMs > a.player.currentPosition }
                YosDiagnostics.log("AUTOMIX_PLAN", "beat" to (a.plan != null), "confidence" to plan?.confidence)
            }
        }
    }

    private fun prepare(a: Attempt) {
        val p = a.player
        val s = requireNotNull(standby())
        a.deck = s
        s.playWhenReady = false
        s.volume = 0f
        s.playbackParameters = a.base.atRate(a.plan?.incomingStartRate ?: 1f)
        s.repeatMode = p.repeatMode
        s.setMediaItems(List(p.mediaItemCount, p::getMediaItemAt), a.next, a.plan?.incomingStartMs ?: 0L)
        if (p.shuffleModeEnabled) {
            val timeline = p.currentTimeline
            var index = timeline.getFirstWindowIndex(true)
            val order = IntArray(timeline.windowCount) {
                index.also { index = timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true) }
            }
            s.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, System.nanoTime()))
        }
        s.shuffleModeEnabled = p.shuffleModeEnabled
        LiveSortTransitionController.bindTrack(
            LiveSortTransitionController.PLAYER_SECONDARY, a.target.mediaId, C.TIME_UNSET, false,
        )
        a.equalizerRevision = EqualizerRuntime.revision
        s.prepare()
    }

    private fun PlaybackParameters.atRate(rate: Float) =
        if (rate == 1f) this else PlaybackParameters(speed * rate, pitch)

    private fun mix(a: Attempt, s: ExoPlayer) {
        val p = a.player
        val now = SystemClock.elapsedRealtime()
        if (s.playerError != null || s.playbackState == Player.STATE_ENDED ||
            s.playbackState == Player.STATE_IDLE || s.currentMediaItemIndex != a.next) {
            fail(a, "incoming_lost")
            return
        }
        if (!p.playWhenReady || p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            s.playWhenReady = false
            a.lastAdvance = now
            return
        }
        if (p.playbackState == Player.STATE_ENDED) {
            finish(a, s)
            return
        }
        if (s.playWhenReady != p.isPlaying) s.playWhenReady = p.isPlaying
        val outRate = a.plan?.outgoingEndRate ?: 1f
        val inRate = a.plan?.incomingStartRate ?: 1f
        val progress = autoMixTransitionProgress(
            a.progress, p.currentPosition, s.currentPosition, a.start, a.head, a.length, outRate, inRate,
        )
        if (progress > a.progress) a.lastAdvance = now
        if (now - a.lastAdvance > 1_000L) {
            fail(a, "stalled")
            return
        }
        a.progress = progress
        applyGain()
        if (progress >= 1f) {
            finish(a, s)
            return
        }
        if (outRate != 1f) {
            updateTempo(p, a.base.atRate(autoMixTempoPlaybackRate(progress, 1f, outRate)))
            updateTempo(s, a.base.atRate(autoMixTempoPlaybackRate(progress, inRate, 1f)))
        }
    }

    private fun updateTempo(deck: ExoPlayer, parameters: PlaybackParameters) {
        // Avoid flushing Media3's software Sonic processor for sub-per-mille changes.
        if (abs(deck.playbackParameters.speed - parameters.speed) >= 0.001f) {
            deck.playbackParameters = parameters
        }
    }

    fun applyGain() {
        val a = attempt ?: return
        val master = AppVolumeController.currentMasterGain()
        if (a.recoveryStart != 0L) {
            val t = ((SystemClock.elapsedRealtime() - a.recoveryStart) / 200f).coerceIn(0f, 1f)
            val gain = a.recoveryGain + (1f - a.recoveryGain) * autoMixSmoothstep(t)
            a.player.volume = AppVolumePolicy.scaleVolume(gain, master)
            if (t == 1f) a.recoveryStart = 0L
        } else if (a.mixing) {
            val (outGain, inGain) = autoMixGains(a.progress, a.config.fadeCurve)
            a.player.volume = AppVolumePolicy.scaleVolume(outGain, master)
            a.deck?.volume = AppVolumePolicy.scaleVolume(inGain, master)
        }
    }

    fun onPlayWhenReadyChanged(p: ExoPlayer, play: Boolean, reason: Int) {
        if (endPause.consume(p.currentMediaItem?.mediaId, p.currentMediaItemIndex.toString(), play, reason)) {
            p.playWhenReady = true
            return
        }
        val a = attempt ?: return
        if (a.mixing) {
            val s = requireNotNull(a.deck)
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                finish(a, s)
                if (attempt === a) p.playWhenReady = true
            } else {
                a.lastAdvance = SystemClock.elapsedRealtime()
                s.playWhenReady = play && p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
            }
        } else if (!play && a.deck == null && !a.exhausted) {
            reset()
        }
    }

    private fun finish(a: Attempt, s: ExoPlayer) {
        if (!a.valid() || !a.ready(s) || !s.isPlaying) {
            fail(a, "not_ready")
            return
        }
        s.setPauseAtEndOfMediaItems(false)
        s.playbackParameters = a.base
        s.volume = AppVolumeController.currentMasterGain()
        a.player.setPauseAtEndOfMediaItems(false)
        a.player.volume = 0f
        if (!promote(a.player, s)) {
            fail(a, "promote")
            return
        }
        attempt = null
        endPause.cancel()
        showMix(false)
    }

    private fun fail(a: Attempt, reason: String) {
        YosDiagnostics.log("AUTOMIX_ABORT", "why" to reason)
        a.exhausted = true
        if (a.mixing) {
            a.recoveryGain = autoMixGains(a.progress, a.config.fadeCurve).first
            a.recoveryStart = SystemClock.elapsedRealtime()
            if (a.player.playWhenReady) endPause.arm(a.current.mediaId, a.index.toString())
        }
        stop(a)
    }

    private fun stop(a: Attempt) {
        if (a.mixing) {
            a.mixing = false
            a.player.setPauseAtEndOfMediaItems(false)
            a.player.playbackParameters = a.base
            showMix(false)
        }
        a.deck?.run {
            playWhenReady = false
            volume = 0f
            setPauseAtEndOfMediaItems(false)
            playbackParameters = a.base
            stop()
            clearMediaItems()
        }
        a.deck = null
        a.equalizerRevision = null
    }

    fun onTimelineChanged() {
        val a = attempt ?: return
        if (!a.queueValid()) reset()
    }

    fun reset() {
        endPause.cancel()
        analysis?.cancel()
        analysis = null
        val a = attempt ?: return
        if (controllingGain) a.player.volume = AppVolumeController.currentMasterGain()
        attempt = null
        stop(a)
    }

    fun release() {
        reset()
        scope.cancel()
        if (analyzer.isInitialized()) analyzer.value.close()
    }
}
