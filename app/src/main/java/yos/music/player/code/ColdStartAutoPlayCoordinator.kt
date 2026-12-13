package yos.music.player.code

import android.content.Context
import android.media.AudioManager
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.utils.player.FadeExo
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.widget.SonifyWidgetState
import java.util.concurrent.atomic.AtomicBoolean

internal sealed interface ColdStartAutoPlayDecision {
    data object Proceed : ColdStartAutoPlayDecision
    data class Skip(val reason: String) : ColdStartAutoPlayDecision
}

/**
 * 冷启动前台准入判断（纯函数，便于单元测试）。
 *
 * 仅在首次全新创建 `MainActivity`（`savedInstanceState == null`）、非外部音频 `ACTION_VIEW`
 * 拉起、且未进入首次引导页时放行。
 */
internal fun evaluateLaunchGate(
    isFreshActivityCreate: Boolean,
    hasExternalAudioIntent: Boolean,
    isOnboarding: Boolean,
): Boolean = isFreshActivityCreate && !hasExternalAudioIntent && !isOnboarding

/**
 * 队列恢复完成后是否执行自动续播的运行时判定（纯函数，便于单元测试）。
 */
internal fun evaluateResumeReadiness(
    enabled: Boolean,
    isStillForeground: Boolean,
    audioMode: Int,
    isPlaying: Boolean,
    playWhenReady: Boolean,
    hasPlayedInSession: Boolean,
    hasPendingExternalAudio: Boolean,
    hasActiveListenTogetherRoom: Boolean,
): ColdStartAutoPlayDecision {
    if (!enabled) return ColdStartAutoPlayDecision.Skip("disabled")
    if (!isStillForeground) return ColdStartAutoPlayDecision.Skip("not_foreground")
    if (audioMode == AudioManager.MODE_IN_CALL ||
        audioMode == AudioManager.MODE_IN_COMMUNICATION ||
        audioMode == AudioManager.MODE_RINGTONE
    ) {
        return ColdStartAutoPlayDecision.Skip("audio_mode_$audioMode")
    }
    if (hasPendingExternalAudio) return ColdStartAutoPlayDecision.Skip("pending_external_audio")
    if (hasActiveListenTogetherRoom) return ColdStartAutoPlayDecision.Skip("listen_together_active")
    if (isPlaying || playWhenReady || hasPlayedInSession) {
        return ColdStartAutoPlayDecision.Skip("already_active")
    }
    return ColdStartAutoPlayDecision.Proceed
}

/**
 * 协调「启动应用（冷启动）后自动播放音乐」逻辑。
 *
 * 刻意从 `MainActivity` 前台冷启动入口触发，而非在 `YosBasicApplication.onCreate()` 直接起播：
 * 1. 避免桌面小组件刷新、应用升级广播或系统媒体会话查询在后台唤醒进程时误触发外放；
 * 2. 复用 `YosBasicApplication` 既有的 `play = false` 队列恢复链路，确保随机/循环模式与
 *    通知栏自定义按钮完整还原后，再通过 [PlaybackRestoreGate] 串行衔接 `fadePlay()`；
 * 3. 通过进程级一次性闸门确保热启动、返回键退出重进、旋屏或深浅色切换不会重复触发。
 */
object ColdStartAutoPlayCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val consumedThisProcess = AtomicBoolean(false)

    internal fun resetForTest() {
        consumedThisProcess.set(false)
    }

    internal fun tryConsumeProcessOnce(): Boolean =
        consumedThisProcess.compareAndSet(false, true)

    /**
     * 消费本次进程的冷启动机会但不触发播放（如由外部音频 Intent 或首次引导启动）。
     */
    fun consumeWithoutPlaying(reason: String) {
        if (tryConsumeProcessOnce()) {
            YosDiagnostics.log("COLD_START_AUTO_PLAY_SKIP", "why" to reason)
        }
    }

    /**
     * 在 `MainActivity.onStart()` 中调用：等待历史队列恢复就绪后按开关与运行时守卫决定是否续播。
     */
    fun onColdStartForeground(
        context: Context,
        isStillForeground: () -> Boolean,
    ) {
        if (!tryConsumeProcessOnce()) return
        if (!SettingsLibrary.AutoPlayOnColdStart) {
            YosDiagnostics.log("COLD_START_AUTO_PLAY_SKIP", "why" to "disabled")
            return
        }

        val appContext = context.applicationContext
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        scope.launch {
            PlaybackRestoreGate.awaitReady()

            val controller = MediaController.mediaControl
            val decision = evaluateResumeReadiness(
                enabled = SettingsLibrary.AutoPlayOnColdStart,
                isStillForeground = isStillForeground(),
                audioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL,
                isPlaying = MediaViewModelObject.isPlaying.value || controller?.isPlaying == true,
                playWhenReady = controller?.playWhenReady == true,
                hasPlayedInSession = SonifyWidgetState.hasPlayedInSession,
                hasPendingExternalAudio = MediaController.hasPendingExternalAudio(),
                hasActiveListenTogetherRoom = ListenTogetherObject.activeSession?.let { !it.closed } == true,
            )
            if (decision is ColdStartAutoPlayDecision.Skip) {
                YosDiagnostics.log("COLD_START_AUTO_PLAY_SKIP", "why" to decision.reason)
                return@launch
            }

            if (controller == null) {
                YosDiagnostics.log("COLD_START_AUTO_PLAY_SKIP", "why" to "no_controller")
                return@launch
            }

            if (controller.mediaItemCount > 0) {
                val state = controller.playbackState
                YosDiagnostics.log(
                    "COLD_START_AUTO_PLAY_TRIGGER",
                    "path" to "controller",
                    "state" to state,
                )
                if (state == Player.STATE_IDLE) {
                    controller.prepare()
                } else if (state == Player.STATE_ENDED) {
                    controller.seekTo(0L)
                }
                with(FadeExo) {
                    controller.fadePlay()
                }
                return@launch
            }

            val (status, list) = withContext(Dispatchers.IO) {
                runCatching { MusicLibrary.loadPlayStatus() }.getOrNull() to
                    runCatching { MusicLibrary.loadPlayList() }.getOrNull()
            }

            // 磁盘兜底读取期间若用户切走或已手动起播，放弃本次自动续播。
            val postLoadDecision = evaluateResumeReadiness(
                enabled = SettingsLibrary.AutoPlayOnColdStart,
                isStillForeground = isStillForeground(),
                audioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL,
                isPlaying = MediaViewModelObject.isPlaying.value || controller.isPlaying,
                playWhenReady = controller.playWhenReady,
                hasPlayedInSession = SonifyWidgetState.hasPlayedInSession,
                hasPendingExternalAudio = MediaController.hasPendingExternalAudio(),
                hasActiveListenTogetherRoom = ListenTogetherObject.activeSession?.let { !it.closed } == true,
            )
            if (postLoadDecision is ColdStartAutoPlayDecision.Skip) {
                YosDiagnostics.log("COLD_START_AUTO_PLAY_SKIP", "why" to postLoadDecision.reason)
                return@launch
            }

            val queue = MediaController.playingMusicList.value ?: list?.playingMusicList
            val target = MediaController.musicPlaying.value ?: status?.music ?: queue?.firstOrNull()
            if (target != null && !queue.isNullOrEmpty()) {
                YosDiagnostics.log("COLD_START_AUTO_PLAY_TRIGGER", "path" to "restore")
                MediaController.prepare(
                    music = target,
                    thisMusicList = queue,
                    position = status?.position ?: 0L,
                    shuffleModeEnabled = status?.shuffleModeEnabled ?: false,
                    repeatMode = status?.repeatMode ?: Player.REPEAT_MODE_ALL,
                    play = false,
                )
                with(FadeExo) {
                    controller.fadePlay()
                }
            } else {
                YosDiagnostics.log("COLD_START_AUTO_PLAY_SKIP", "why" to "empty_queue")
            }
        }
    }
}
