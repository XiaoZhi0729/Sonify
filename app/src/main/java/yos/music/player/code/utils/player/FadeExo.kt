package yos.music.player.code.utils.player

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import androidx.compose.runtime.Stable
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import yos.music.player.code.usb.UsbExclusiveController
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.data.objects.MediaViewModelObject.isPlaying

@Stable
object FadeExo {
    private var fadeVolumeAnimator: ValueAnimator? = null
    private var fadeAnimationDuration: Long = 200L
    var targetStatus: Int = 0

    /**
     * 淡入淡出的代际号。每次起新的淡变都递增，回调里比对代际，过期回调直接丢弃。
     *
     * 为什么必须有它：`ValueAnimator.cancel()` 会回调**旧**动画的 `onAnimationEnd`。
     * 快速「暂停→播放」的真实顺序因此是 `play()` → `cancel(旧)` → 旧动画的 `pause()`，
     * 结果引擎被暂停、`targetStatus` 却是 1——界面显示在播、实际无声，而且不会自愈。
     */
    private var fadeGeneration = 0L

    /**
     * 归一化淡变包络（0f..1f）：与 [AppVolumeController.currentMasterGain] 相乘后才是写入
     * 播放器的实际增益，确保软件音量与淡入淡出正交互不覆盖。
     */
    private var currentEnvelope: Float = 1f

    private fun fadeVolume(
        player: ExoPlayer,
        fromEnvelope: Float,
        toEnvelope: Float,
        duration: Long,
        targetStatus: Int,
        onEnd: (() -> Unit)? = null
    ) {
        FadeExo.targetStatus = targetStatus
        // 先递增代际再 cancel：旧动画的 onAnimationEnd 在 cancel() 内同步触发，
        // 它拿到的代际已经过期，于是不会把刚发出的 play() 按回去。
        val generation = ++fadeGeneration
        fadeVolumeAnimator?.cancel()
        val safeFrom = fromEnvelope.coerceIn(0f, 1f)
        val safeTo = toEnvelope.coerceIn(0f, 1f)
        currentEnvelope = safeFrom
        fadeVolumeAnimator = ValueAnimator.ofFloat(safeFrom, safeTo)
        fadeVolumeAnimator?.duration = duration
        fadeVolumeAnimator?.addUpdateListener { animation ->
            val envelope = (animation.animatedValue as Float).coerceIn(0f, 1f)
            currentEnvelope = envelope
            val volume = AppVolumePolicy.scaleVolume(envelope, AppVolumeController.currentMasterGain())
            try {
                player.volume = volume
            } catch (e: Exception) {
                animation.cancel()
            }
        }
        fadeVolumeAnimator?.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (generation != fadeGeneration) return
                onEnd?.invoke()
            }
        })
        fadeVolumeAnimator?.start()
    }

    private fun fadeVolume(
        player: MediaController,
        fromEnvelope: Float,
        toEnvelope: Float,
        duration: Long,
        targetStatus: Int,
        onEnd: (() -> Unit)? = null
    ) {
        FadeExo.targetStatus = targetStatus
        val generation = ++fadeGeneration
        fadeVolumeAnimator?.cancel()
        val safeFrom = fromEnvelope.coerceIn(0f, 1f)
        val safeTo = toEnvelope.coerceIn(0f, 1f)
        currentEnvelope = safeFrom
        fadeVolumeAnimator = ValueAnimator.ofFloat(safeFrom, safeTo)
        fadeVolumeAnimator?.duration = duration
        fadeVolumeAnimator?.addUpdateListener { animation ->
            val envelope = (animation.animatedValue as Float).coerceIn(0f, 1f)
            currentEnvelope = envelope
            val volume = AppVolumePolicy.scaleVolume(envelope, AppVolumeController.currentMasterGain())
            try {
                player.volume = volume
            } catch (e: Exception) {
                animation.cancel()
            }
        }
        fadeVolumeAnimator?.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (generation != fadeGeneration) return
                onEnd?.invoke()
            }
        })
        fadeVolumeAnimator?.start()
    }

    internal fun shouldReportPlayingForFadePlay(playbackState: Int): Boolean =
        playbackState == Player.STATE_READY

    internal fun shouldPrepareBeforePlay(playbackState: Int, mediaItemCount: Int): Boolean =
        playbackState == Player.STATE_IDLE && mediaItemCount > 0

    internal fun shouldReportPlayingFromEngine(isPlayingNow: Boolean, playbackState: Int): Boolean =
        isPlayingNow && playbackState == Player.STATE_READY

    internal fun shouldDeferEngineSyncToFade(animatorRunning: Boolean, playbackState: Int): Boolean =
        animatorRunning && playbackState == Player.STATE_READY

    fun MediaController.fadePause() {
        if (UsbExclusiveController.enabled) {
            cancelForOutputChange()
            pause()
            return
        }
        // AutoMix already owns both gain envelopes. Let its listener pause/resume both decks.
        if (CrossfadeExo.isAutoMixing()) {
            pause()
            return
        }
        setPlaying(0)
        val fromEnv = currentEnvelope.coerceIn(0f, 1f)
        YosDiagnostics.log("FADE", "op" to "pause", "from" to "%.3f".format(fromEnv))
        fadeVolume(this, fromEnv, 0f, fadeAnimationDuration, 0) {
            this.pause()
        }
    }

    fun MediaController.fadePlay() {
        if (UsbExclusiveController.enabled) {
            cancelForOutputChange()
            play()
            return
        }
        // AutoMix already owns both gain envelopes. Let its listener pause/resume both decks.
        if (CrossfadeExo.isAutoMixing()) {
            play()
            return
        }
        val state = runCatching { this.playbackState }.getOrDefault(Player.STATE_IDLE)
        val fromEnv = currentEnvelope.coerceIn(0f, 1f)
        YosDiagnostics.log("FADE", "op" to "play", "from" to "%.3f".format(fromEnv))
        if (!shouldReportPlayingForFadePlay(state)) {
            // 仍在 BUFFERING/IDLE/ENDED 时不要抢跑把 isPlaying 写成 true：此时底层位置冻住，
            // onIsPlayingChanged 也不会因未变态而回调纠偏，会长期产生 STATE_LIE 并让歌词时钟抽搐。
            // 先作废未结束的旧淡出并复原音量，待进入 READY 后由 onIsPlayingChanged(true) 如实置位。
            fadeGeneration++
            fadeVolumeAnimator?.cancel()
            targetStatus = 0
            setPlaying(0)
            currentEnvelope = 1f
            runCatching { this.volume = AppVolumeController.currentMasterGain() }
            this.play()
            return
        }
        setPlaying(1)
        this.play()
        fadeVolume(this, fromEnv, 1f, fadeAnimationDuration, 1)
    }

    fun ExoPlayer.fadePause() {
        if (UsbExclusiveController.enabled) {
            cancelForOutputChange()
            pause()
            return
        }
        // AutoMix already owns both gain envelopes. Let its listener pause/resume both decks.
        if (CrossfadeExo.isAutoMixing()) {
            pause()
            return
        }
        setPlaying(0)
        val fromEnv = currentEnvelope.coerceIn(0f, 1f)
        YosDiagnostics.log("FADE", "op" to "pause", "from" to "%.3f".format(fromEnv))
        fadeVolume(this, fromEnv, 0f, fadeAnimationDuration, 0) {
            this.pause()
        }
    }

    fun ExoPlayer.fadePlay() {
        if (UsbExclusiveController.enabled) {
            cancelForOutputChange()
            play()
            return
        }
        // AutoMix already owns both gain envelopes. Let its listener pause/resume both decks.
        if (CrossfadeExo.isAutoMixing()) {
            play()
            return
        }
        val state = runCatching { this.playbackState }.getOrDefault(Player.STATE_IDLE)
        val fromEnv = currentEnvelope.coerceIn(0f, 1f)
        YosDiagnostics.log("FADE", "op" to "play", "from" to "%.3f".format(fromEnv))
        if (!shouldReportPlayingForFadePlay(state)) {
            fadeGeneration++
            fadeVolumeAnimator?.cancel()
            targetStatus = 0
            setPlaying(0)
            currentEnvelope = 1f
            runCatching { this.volume = AppVolumeController.currentMasterGain() }
            // 先 play() 再 prepare()：确保 playWhenReady 在加载开始前就已置 true，
            // 避免瞬间失败以 playWhenReady=false 抵达 onPlayerError 被静默吞掉；
            // 同时支持冷启动在线队列停在 STATE_IDLE 时，点击任意播放入口即自动 prepare 并起播。
            this.play()
            if (shouldPrepareBeforePlay(state, this.mediaItemCount)) {
                this.prepare()
            }
            return
        }
        setPlaying(1)
        this.play()
        fadeVolume(this, fromEnv, 1f, fadeAnimationDuration, 1)
    }

    private fun setPlaying(targetStatus: Int) {
        isPlaying.value = targetStatus == 1
    }

    /**
     * 软件音量滑杆或开关变化时，即时按当前归一化包络乘以新主增益刷新播放器音量。
     */
    fun reapplyMasterGain(player: ExoPlayer) {
        if (UsbExclusiveController.enabled) {
            cancelForOutputChange()
            player.volume = 1f
            return
        }
        val env = if (fadeVolumeAnimator?.isRunning == true) {
            currentEnvelope
        } else if (targetStatus != 0 || runCatching { player.isPlaying }.getOrDefault(false)) {
            currentEnvelope = 1f
            1f
        } else {
            currentEnvelope
        }
        val targetVolume = AppVolumePolicy.scaleVolume(env, AppVolumeController.currentMasterGain())
        runCatching { player.volume = targetVolume }
    }

    /**
     * 引擎真实状态回写：`targetStatus` 只在淡变时被写，一旦引擎自己变了（自然播完、
     * 出错进 IDLE、缓冲进 BUFFERING、被外部暂停/停止），它会停在旧值，`ForwardingPlayer.isPlaying()`
     * 就长期谎报——这正是 STATE_LIE 记录的那个形态。
     *
     * 由服务在 `onIsPlayingChanged` / `onPlaybackStateChanged` 里调用，把目标态收敛回事实。
     * 仅当引擎仍处于 `STATE_READY` 且淡变进行中时不覆盖（那 200ms 内淡出尚未降到 0，覆盖会让
     * 图标抖动）；一旦离开 `STATE_READY`（缓冲/空闲/结束）必须立即收敛，不留谎报窗口。
     */
    fun syncFromEngine(isPlayingNow: Boolean, playbackState: Int) {
        if (shouldDeferEngineSyncToFade(fadeVolumeAnimator?.isRunning == true, playbackState)) return
        val shouldReport = shouldReportPlayingFromEngine(isPlayingNow, playbackState)
        if (shouldReport) {
            currentEnvelope = 1f
        }
        targetStatus = if (shouldReport) 1 else 0
        isPlaying.value = shouldReport
    }

    /**
     * 播放出错时立即中止进行中的淡入动画并把状态归零，
     * 避免起播后数十毫秒内触发 `onPlayerError` 时因淡入动画仍在跑导致状态长期谎报在播。
     */
    fun cancelForOutputChange() {
        fadeGeneration++
        fadeVolumeAnimator?.cancel()
        fadeVolumeAnimator = null
        currentEnvelope = 1f
        targetStatus = 0
    }

    fun cancelOnError() {
        fadeGeneration++
        fadeVolumeAnimator?.cancel()
        targetStatus = 0
        isPlaying.value = false
    }

}