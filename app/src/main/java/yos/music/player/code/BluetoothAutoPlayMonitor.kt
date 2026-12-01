package yos.music.player.code

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.code.utils.player.FadeExo
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.objects.MediaViewModelObject

/**
 * 监听蓝牙音频输出设备连接，并在「连接蓝牙后自动播放音乐」开启时自动续播。
 *
 * 使用 [AudioManager.registerAudioDeviceCallback]（API 23+）：
 * - 无需 `BLUETOOTH_CONNECT` 运行时权限即可感知 A2DP / BLE Audio 输出路由就绪；
 * - 仅响应真正的媒体输出端（A2DP / BLE Headset / BLE Speaker），忽略仅用于通话的 SCO；
 * - 注册时先记录当前已连接的蓝牙设备 ID，避免应用启动或服务重建时误触发。
 */
object BluetoothAutoPlayMonitor {
    private const val ROUTE_SETTLE_DELAY_MS = 350L
    private const val TRIGGER_COOLDOWN_MS = 2_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val connectedBtSinkIds = HashSet<Int>()

    private var initialized = false
    private var audioManager: AudioManager? = null
    private var pendingResumeJob: Job? = null
    private var lastTriggerAtMs = 0L

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val newlyConnected = addedDevices.filter { isBluetoothMediaSink(it) && connectedBtSinkIds.add(it.id) }
            if (newlyConnected.isEmpty()) return

            val deviceNames = newlyConnected.joinToString(",") {
                runCatching { it.productName?.toString() }.getOrNull().orEmpty().ifBlank { "bt#${it.id}" }
            }
            onBluetoothMediaSinkConnected(deviceNames)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            removedDevices.forEach { device ->
                connectedBtSinkIds.remove(device.id)
            }
        }
    }

    fun init(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = manager
        initialized = true

        // 预先记录已连接的蓝牙媒体输出端，避免 registerAudioDeviceCallback 的首帧回调误触发自动播放。
        runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter { isBluetoothMediaSink(it) }
                .forEach { connectedBtSinkIds.add(it.id) }
        }

        manager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
    }

    private fun isBluetoothMediaSink(device: AudioDeviceInfo): Boolean {
        if (!device.isSink) return false
        return when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> true
            else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                )
        }
    }

    private fun onBluetoothMediaSinkConnected(deviceNames: String) {
        if (!SettingsLibrary.AutoPlayOnBluetoothConnect) return

        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastTriggerAtMs < TRIGGER_COOLDOWN_MS) {
            YosDiagnostics.log("BT_AUTO_PLAY_SKIP", "why" to "cooldown", "dev" to deviceNames)
            return
        }

        pendingResumeJob?.cancel()
        pendingResumeJob = scope.launch {
            delay(ROUTE_SETTLE_DELAY_MS)
            if (!SettingsLibrary.AutoPlayOnBluetoothConnect) return@launch

            val mode = audioManager?.mode ?: AudioManager.MODE_NORMAL
            if (mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION ||
                mode == AudioManager.MODE_RINGTONE
            ) {
                YosDiagnostics.log("BT_AUTO_PLAY_SKIP", "why" to "audio_mode_$mode", "dev" to deviceNames)
                return@launch
            }

            PlaybackRestoreGate.awaitReady()

            val controller = MediaController.mediaControl
            if (MediaViewModelObject.isPlaying.value || controller?.isPlaying == true) {
                YosDiagnostics.log("BT_AUTO_PLAY_SKIP", "why" to "already_playing", "dev" to deviceNames)
                return@launch
            }

            lastTriggerAtMs = android.os.SystemClock.elapsedRealtime()

            if (controller != null && controller.mediaItemCount > 0) {
                YosDiagnostics.log("BT_AUTO_PLAY_TRIGGER", "path" to "controller", "dev" to deviceNames)
                if (controller.playbackState == Player.STATE_IDLE) {
                    controller.prepare()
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
            val queue = MediaController.playingMusicList.value ?: list?.playingMusicList
            val target = MediaController.musicPlaying.value ?: status?.music ?: queue?.firstOrNull()
            if (target != null && !queue.isNullOrEmpty()) {
                YosDiagnostics.log("BT_AUTO_PLAY_TRIGGER", "path" to "restore", "dev" to deviceNames)
                MediaController.prepare(
                    music = target,
                    thisMusicList = queue,
                    position = status?.position ?: 0L,
                    shuffleModeEnabled = status?.shuffleModeEnabled ?: false,
                    repeatMode = status?.repeatMode ?: 2,
                    play = true,
                )
            } else {
                YosDiagnostics.log("BT_AUTO_PLAY_SKIP", "why" to "empty_queue", "dev" to deviceNames)
            }
        }
    }
}
