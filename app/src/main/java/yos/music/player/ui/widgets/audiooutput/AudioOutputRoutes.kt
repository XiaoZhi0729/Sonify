package yos.music.player.ui.widgets.audiooutput

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRoute2Info
import android.media.MediaRouter
import android.media.MediaRouter2
import android.media.RouteDiscoveryPreference
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.R
import kotlin.math.roundToInt

private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

internal enum class AudioOutputKind(val label: String) {
    Speaker("扬声器"),
    Headphones("有线耳机"),
    Bluetooth("蓝牙"),
    Usb("USB 音频"),
    Hdmi("HDMI"),
    Line("线路输出"),
    Dock("扩展坞"),
    Other("音频设备"),
}

internal data class AudioOutputDevice(
    val id: String,
    val name: String,
    val kind: AudioOutputKind,
    val selected: Boolean,
    val volume: Int,
    val maxVolume: Int,
    val adjustable: Boolean,
    val enabled: Boolean = true,
    @DrawableRes val icon: Int = R.drawable.ic_output_hifispeaker,
) {
    val level: Float
        get() = if (maxVolume > 0) (volume.toFloat() / maxVolume).coerceIn(0f, 1f) else 0f
}

@DrawableRes
internal fun audioOutputIcon(type: Int): Int = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.drawable.ic_output_iphone
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> R.drawable.ic_output_earpods
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_USB_HEADSET -> R.drawable.ic_output_headphones
    AudioDeviceInfo.TYPE_BLE_HEADSET -> R.drawable.ic_output_earbuds
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    AudioDeviceInfo.TYPE_HDMI_EARC,
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    AudioDeviceInfo.TYPE_LINE_DIGITAL,
    AudioDeviceInfo.TYPE_AUX_LINE -> R.drawable.ic_output_cable
    else -> R.drawable.ic_output_hifispeaker
}

@DrawableRes
internal fun bluetoothOutputIcon(deviceClass: Int?): Int = when (deviceClass) {
    BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET -> R.drawable.ic_output_earbuds
    BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> R.drawable.ic_output_headphones
    else -> R.drawable.ic_output_hifispeaker
}

internal fun audioOutputVolume(level: Float, maximum: Int): Int =
    (level.coerceIn(0f, 1f) * maximum.coerceAtLeast(0)).roundToInt()

internal fun audioOutputKind(type: Int): AudioOutputKind = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputKind.Speaker
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> AudioOutputKind.Headphones
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutputKind.Bluetooth
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_USB_HEADSET -> AudioOutputKind.Usb
    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    AudioDeviceInfo.TYPE_HDMI_EARC -> AudioOutputKind.Hdmi
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    AudioDeviceInfo.TYPE_LINE_DIGITAL,
    AudioDeviceInfo.TYPE_AUX_LINE -> AudioOutputKind.Line
    AudioDeviceInfo.TYPE_DOCK,
    AudioDeviceInfo.TYPE_DOCK_ANALOG -> AudioOutputKind.Dock
    else -> AudioOutputKind.Other
}

internal fun hasOutputRoutingPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT,
    ) == PackageManager.PERMISSION_GRANTED

internal fun outputRoutingPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        emptyArray()
    }

private class BluetoothAndVolumeObserver(private val context: Context) {
    @Volatile
    private var icons: Map<String, Int> = emptyMap()
    private var onChanged: (() -> Unit)? = null
    private var registered = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_VOLUME_CHANGED) {
                refreshIconsAsync()
            } else {
                onChanged?.invoke()
            }
        }
    }

    fun start(onChanged: () -> Unit) {
        this.onChanged = onChanged
        if (!registered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_CLASS_CHANGED)
                addAction(BluetoothDevice.ACTION_NAME_CHANGED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(ACTION_VOLUME_CHANGED)
            }
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            registered = true
        }
        refreshIconsAsync()
    }

    fun stop() {
        if (registered) {
            runCatching { context.unregisterReceiver(receiver) }
            registered = false
        }
        onChanged = null
    }

    private fun refreshIconsAsync() {
        if (!hasOutputRoutingPermission(context)) return
        scope.launch {
            val next = readIcons()
            if (next != icons) {
                icons = next
                withContext(Dispatchers.Main) {
                    onChanged?.invoke()
                }
            }
        }
    }

    @DrawableRes
    fun icon(name: String): Int {
        if (!hasOutputRoutingPermission(context)) return R.drawable.ic_output_hifispeaker
        return icons[name] ?: R.drawable.ic_output_hifispeaker
    }

    @SuppressLint("MissingPermission")
    private fun readIcons(): Map<String, Int> = try {
        val matches = mutableMapOf<String, MutableSet<Int>>()
        val devices = context.getSystemService(BluetoothManager::class.java)
            ?.adapter
            ?.bondedDevices
            .orEmpty()
        for (device in devices) {
            val icon = bluetoothOutputIcon(device.bluetoothClass?.deviceClass)
            val names = listOfNotNull(
                device.name,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) device.alias else null,
            )
            for (name in names.distinct()) {
                matches.getOrPut(name) { mutableSetOf() }.add(icon)
            }
        }
        matches.mapValues { (_, candidates) ->
            candidates.singleOrNull() ?: R.drawable.ic_output_hifispeaker
        }
    } catch (_: SecurityException) {
        emptyMap()
    }
}

internal abstract class AudioOutputRoutes {
    protected val devices = MutableStateFlow<List<AudioOutputDevice>>(emptyList())
    val state = devices.asStateFlow()

    protected val failures = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = failures.asSharedFlow()

    abstract fun start()
    abstract fun stop()
    abstract fun select(id: String)
    abstract fun setVolume(id: String, level: Float)

    companion object {
        fun create(context: Context): AudioOutputRoutes =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ModernAudioOutputRoutes(context.applicationContext)
            } else {
                LegacyAudioOutputRoutes(context.applicationContext)
            }
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class ModernAudioOutputRoutes(context: Context) : AudioOutputRoutes() {
    private val router = MediaRouter2.getInstance(context)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val executor = ContextCompat.getMainExecutor(context)
    private val observer = BluetoothAndVolumeObserver(context)
    private var started = false

    private val routeCallback = object : MediaRouter2.RouteCallback() {
        override fun onRoutesUpdated(routes: List<MediaRoute2Info>) = refresh()
    }
    private val controllerCallback = object : MediaRouter2.ControllerCallback() {
        override fun onControllerUpdated(controller: MediaRouter2.RoutingController) = refresh()
    }
    private val transferCallback = object : MediaRouter2.TransferCallback() {
        override fun onTransfer(
            oldController: MediaRouter2.RoutingController,
            newController: MediaRouter2.RoutingController,
        ) = refresh()

        override fun onTransferFailure(requestedRoute: MediaRoute2Info) {
            failures.tryEmit("无法切换到 ${requestedRoute.name}")
            refresh()
        }
    }

    override fun start() {
        if (started) return
        started = true
        observer.start(::refresh)
        router.registerTransferCallback(executor, transferCallback)
        router.registerControllerCallback(executor, controllerCallback)
        router.registerRouteCallback(
            executor,
            routeCallback,
            RouteDiscoveryPreference.Builder(
                listOf(MediaRoute2Info.FEATURE_LIVE_AUDIO),
                false,
            ).build(),
        )
        refresh()
    }

    override fun stop() {
        if (!started) return
        started = false
        observer.stop()
        runCatching { router.unregisterRouteCallback(routeCallback) }
        runCatching { router.unregisterControllerCallback(controllerCallback) }
        runCatching { router.unregisterTransferCallback(transferCallback) }
    }

    private fun refresh() {
        if (!started) return
        val controller = router.systemController
        val selected = controller.selectedRoutes
        val streamVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val streamMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volumeFixed = audio.isVolumeFixed
        devices.value = (selected + router.routes.filter { it.isSystemRoute })
            .distinctBy { it.id }
            .map { route ->
                val current = selected.any { it.id == route.id }
                AudioOutputDevice(
                    id = route.id,
                    name = route.name.toString(),
                    kind = audioOutputKind(route.type),
                    selected = current,
                    volume = if (current) streamVol else route.volume,
                    maxVolume = if (current) streamMax else route.volumeMax,
                    adjustable = current && !volumeFixed,
                    icon = if (route.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
                        observer.icon(route.name.toString())
                    } else {
                        audioOutputIcon(route.type)
                    },
                )
            }
    }

    override fun select(id: String) {
        val route = router.routes.firstOrNull { it.id == id && it.isSystemRoute } ?: return
        if (router.systemController.selectedRoutes.any { it.id == id }) return
        try {
            router.transferTo(route)
        } catch (_: SecurityException) {
            failures.tryEmit("系统未允许切换到 ${route.name}")
        }
    }

    override fun setVolume(id: String, level: Float) {
        val controller = router.systemController
        if (controller.selectedRoutes.none { it.id == id } || audio.isVolumeFixed) return
        val volume = audioOutputVolume(level, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        if (volume != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
                refresh()
            } catch (_: SecurityException) {
                failures.tryEmit("系统未允许调整此设备的音量")
            }
        }
    }
}

@Suppress("DEPRECATION")
private class LegacyAudioOutputRoutes(context: Context) : AudioOutputRoutes() {
    private val router = context.getSystemService(MediaRouter::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val observer = BluetoothAndVolumeObserver(context)
    private val routes = mutableMapOf<String, MediaRouter.RouteInfo>()
    private var started = false

    private val callback = object : MediaRouter.SimpleCallback() {
        override fun onRouteAdded(router: MediaRouter, info: MediaRouter.RouteInfo) = refresh()
        override fun onRouteRemoved(router: MediaRouter, info: MediaRouter.RouteInfo) = refresh()
        override fun onRouteChanged(router: MediaRouter, info: MediaRouter.RouteInfo) = refresh()
        override fun onRouteSelected(router: MediaRouter, type: Int, info: MediaRouter.RouteInfo) = refresh()
        override fun onRouteVolumeChanged(router: MediaRouter, info: MediaRouter.RouteInfo) = refresh()
    }

    override fun start() {
        if (started) return
        started = true
        observer.start(::refresh)
        router.addCallback(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, callback)
        refresh()
    }

    override fun stop() {
        if (!started) return
        started = false
        observer.stop()
        runCatching { router.removeCallback(callback) }
    }

    private fun refresh() {
        if (!started) return
        val selected = router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO)
        val streamVol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val streamMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volumeFixed = audio.isVolumeFixed
        routes.clear()
        devices.value = (0 until router.routeCount)
            .map { router.getRouteAt(it) }
            .filter {
                (it.supportedTypes and MediaRouter.ROUTE_TYPE_LIVE_AUDIO) != 0 &&
                    it.playbackType == MediaRouter.RouteInfo.PLAYBACK_TYPE_LOCAL
            }
            .map { route ->
                val id = System.identityHashCode(route).toString()
                routes[id] = route
                val kind = when (route.deviceType) {
                    MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH -> AudioOutputKind.Bluetooth
                    MediaRouter.RouteInfo.DEVICE_TYPE_SPEAKER -> AudioOutputKind.Speaker
                    MediaRouter.RouteInfo.DEVICE_TYPE_TV -> AudioOutputKind.Hdmi
                    else -> AudioOutputKind.Other
                }
                val current = route === selected
                AudioOutputDevice(
                    id = id,
                    name = route.name.toString(),
                    kind = kind,
                    selected = current,
                    volume = if (current) streamVol else route.volume,
                    maxVolume = if (current) streamMax else route.volumeMax,
                    adjustable = current && !volumeFixed,
                    enabled = route.isEnabled,
                    icon = when (kind) {
                        AudioOutputKind.Speaker -> R.drawable.ic_output_iphone
                        AudioOutputKind.Bluetooth -> observer.icon(route.name.toString())
                        else -> R.drawable.ic_output_hifispeaker
                    },
                )
            }
            .sortedByDescending { it.selected }
    }

    override fun select(id: String) {
        routes[id]?.takeIf { it.isEnabled }?.let { route ->
            try {
                router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, route)
            } catch (_: SecurityException) {
                failures.tryEmit("系统未允许切换到 ${route.name}")
            }
        }
    }

    override fun setVolume(id: String, level: Float) {
        val route = routes[id] ?: return
        if (router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO) !== route || audio.isVolumeFixed) {
            return
        }
        val volume = audioOutputVolume(level, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        if (volume != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
                refresh()
            } catch (_: SecurityException) {
                failures.tryEmit("系统未允许调整此设备的音量")
            }
        }
    }
}
