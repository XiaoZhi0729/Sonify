package yos.music.player.code.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The sole owner of raw USB interfaces. Enabled is an intent, never a claim of active playback. */
@UnstableApi
object UsbExclusiveController {
    private val mutableState = MutableStateFlow(UsbExclusiveState())
    val state = mutableState.asStateFlow()
    val enabled: Boolean get() = state.value.enabled
    private lateinit var context: Context
    private lateinit var usb: UsbManager
    private lateinit var audioManager: AudioManager
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "SonifyUsbControl") }
    private val generation = AtomicLong()
    private val releaseGeneration = AtomicLong()
    private val modeChangeGeneration = AtomicLong()
    private val volumeEpoch = AtomicLong()
    private val driverLock = Any()
    @Volatile private var driver: UsbDeviceDriver? = null
    @Volatile private var playbackAuthorized = false
    private var onModeChanged: ((Boolean) -> Unit)? = null
    private var onPlaybackBlocked: ((String) -> Unit)? = null
    private var onPlaybackReady: (() -> Unit)? = null
    private var permissionGeneration: Long? = null
    private val acknowledgedDevices = mutableSetOf<Int>()
    private var permissionAction = ""
    private var volumeReceiverRegistered = false
    @Volatile private var volumeSyncActive = false
    private val volumeUpdates = LatestValueDispatcher<VolumeUpdate>(worker) { update -> applyVolumeUpdate(update) }

    private data class VolumeUpdate(
        val epoch: Long,
        val deviceId: Int,
        val systemVolume: Float,
        val attenuation: Float,
        val effectiveVolume: Float,
    )

    @Synchronized fun init(applicationContext: Context) {
        if (::context.isInitialized) return
        context = applicationContext.applicationContext
        usb = context.getSystemService(UsbManager::class.java)
        audioManager = context.getSystemService(AudioManager::class.java)
        permissionAction = "${context.packageName}.USB_EXCLUSIVE_PERMISSION"
        val preferences = context.getSharedPreferences("usb_exclusive", Context.MODE_PRIVATE)
        val saved = preferences.getBoolean("enabled", false)
        val savedSoftwareVolume = preferences.getFloat("software_volume", 1f)
            .takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 1f
        val systemVolume = readSystemVolume()
        mutableState.value = UsbExclusiveState(
            enabled = saved,
            status = if (saved) UsbExclusiveStatus.WAITING_DEVICE else UsbExclusiveStatus.OFF,
            softwareVolume = savedSoftwareVolume,
            systemVolume = systemVolume,
            effectiveVolume = UsbVolumePolicy.effectiveVolume(systemVolume, savedSoftwareVolume),
        )
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(permissionAction)
        }
        // USB permission results use our PendingIntent. Keep this dynamic receiver private so
        // unrelated apps cannot spoof permission callbacks or attachment state.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refreshDevices()
    }
    fun attachHost(onModeChanged: (Boolean) -> Unit, onPlaybackBlocked: (String) -> Unit, onPlaybackReady: () -> Unit = {}) {
        this.onModeChanged = onModeChanged
        this.onPlaybackBlocked = onPlaybackBlocked
        this.onPlaybackReady = onPlaybackReady
    }
    fun detachHost() {
        onModeChanged = null
        onPlaybackBlocked = null
        onPlaybackReady = null
        releaseStream("service_detached")
    }
    fun setEnabled(value: Boolean) {
        check(::context.isInitialized)
        if (enabled == value) return
        val modeToken = modeChangeGeneration.incrementAndGet()
        permissionGeneration = null
        context.getSharedPreferences("usb_exclusive", Context.MODE_PRIVATE).edit().putBoolean("enabled", value).apply()
        mutableState.update { it.copy(enabled = value, status = if (value) UsbExclusiveStatus.WAITING_DEVICE else UsbExclusiveStatus.OFF,
            errorCode = null, errorDetail = null, outputFormat = null, hardwareVolume = null, volumeControlPath = null) }
        releaseStream(
            reason = "mode_changed",
            onReleased = {
                if (modeChangeGeneration.get() == modeToken && state.value.enabled == value) onModeChanged?.invoke(value)
            },
            releaseStillRelevant = {
                modeChangeGeneration.get() == modeToken && state.value.enabled == value
            },
        )
        refreshDevices()
    }
    fun refreshDevices() {
        if (!::usb.isInitialized) return
        val devices = usb.deviceList.values.filter(::isPlaybackDevice).map { device ->
            UsbExclusiveDevice(device.deviceId, device.productName ?: device.deviceName,
                device.vendorId, device.productId, usb.hasPermission(device))
        }.sortedBy { it.id }
        mutableState.update { old ->
            val selected = old.selectedDeviceId?.takeIf { id -> devices.any { it.id == id } } ?: devices.singleOrNull()?.id
            val item = devices.firstOrNull { it.id == selected }
            val status = statusAfterDeviceRefresh(old, item)
            old.copy(devices = devices, selectedDeviceId = selected, deviceName = item?.name, status = status)
        }
    }
    fun selectDevice(deviceId: Int) {
        if (state.value.devices.none { it.id == deviceId }) return
        releaseStream("device_changed")
        generation.incrementAndGet()
        permissionGeneration = null
        val selected = state.value.devices.first { it.id == deviceId }
        mutableState.update {
            it.copy(
                selectedDeviceId = deviceId,
                deviceName = selected.name,
                outputFormat = null,
                hardwareVolume = null,
                volumeControlPath = null,
                fixedVolumeAcknowledged = synchronized(acknowledgedDevices) { deviceId in acknowledgedDevices },
                status = when {
                    !it.enabled -> UsbExclusiveStatus.OFF
                    selected.hasPermission -> UsbExclusiveStatus.READY
                    else -> UsbExclusiveStatus.PERMISSION_REQUIRED
                },
                errorCode = null,
                errorDetail = null,
            )
        }
        main.post { onPlaybackBlocked?.invoke("USB_DEVICE_CHANGED") }
        refreshDevices()
    }
    fun beforePlay(): Boolean {
        if (!enabled) return true
        refreshDevices()
        val device = selectedDevice()
        if (device == null) {
            block("USB_DEVICE_REQUIRED", "Connect and select a USB audio output", UsbExclusiveStatus.WAITING_DEVICE)
            return false
        }
        if (!usb.hasPermission(device)) {
            requestPermission(device)
            return false
        }
        if (state.value.status == UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION && !state.value.fixedVolumeAcknowledged) return false
        // Explicit play is a retry intent. Errors remain visible until this deliberate action.
        if (state.value.status in setOf(UsbExclusiveStatus.ERROR, UsbExclusiveStatus.UNSUPPORTED, UsbExclusiveStatus.PERMISSION_REQUIRED, UsbExclusiveStatus.CONNECTING)) {
            mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
        }
        return true
    }
    fun retry() {
        if (!enabled) return
        releaseStream("retry")
        mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
        if (beforePlay()) main.post { onPlaybackReady?.invoke() }
    }
    fun acknowledgeFixedVolume() {
        val id = state.value.selectedDeviceId ?: return
        synchronized(acknowledgedDevices) { acknowledgedDevices.add(id) }
        mutableState.update { it.copy(fixedVolumeAcknowledged = true, status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
        main.post { onPlaybackReady?.invoke() }
    }

    /** USB-specific attenuation, independent from the Android media volume key and slider. */
    fun setUsbAttenuation(level: Float) {
        if (!level.isFinite()) return
        val volume = level.coerceIn(0f, 1f)
        mutableState.update { old ->
            old.copy(softwareVolume = volume, effectiveVolume = UsbVolumePolicy.effectiveVolume(old.systemVolume, volume))
        }
        if (::context.isInitialized) {
            context.getSharedPreferences("usb_exclusive", Context.MODE_PRIVATE)
                .edit().putFloat("software_volume", volume).apply()
        }
        scheduleVolumeSync()
    }
    fun setPlaybackAuthorized(authorized: Boolean) {
        playbackAuthorized = authorized && enabled
        if (!playbackAuthorized) driver?.paused = true
    }
    fun releaseStream(reason: String) {
        releaseStream(reason, onReleased = null)
    }
    private fun releaseStream(
        reason: String,
        onReleased: (() -> Unit)?,
        releaseStillRelevant: (() -> Boolean)? = null,
    ) {
        setPlaybackAuthorized(false)
        invalidateVolumeUpdates()
        permissionGeneration = null
        generation.incrementAndGet()
        val releaseToken = releaseGeneration.incrementAndGet()
        UsbDiagnosticLog.i("Release requested: $reason")
        val stillRelevant = releaseStillRelevant ?: { releaseGeneration.get() == releaseToken }
        closeDriverAfterRelease(releaseToken, onReleased, stillRelevant)
    }
    private fun closeDriverAfterRelease(
        releaseToken: Long,
        onReleased: (() -> Unit)?,
        releaseStillRelevant: () -> Boolean,
    ) {
        worker.execute {
            val closed = synchronized(driverLock) { closeDriver() }
            main.post {
                if (!releaseStillRelevant()) return@post
                if (closed) {
                    if (releaseStillRelevant()) onReleased?.invoke()
                } else {
                    main.postDelayed({ closeDriverAfterRelease(releaseToken, onReleased, releaseStillRelevant) }, 250)
                }
            }
        }
    }
    internal fun releaseSink(owned: UsbDeviceDriver?) {
        worker.submit { synchronized(driverLock) { if (driver === owned) closeDriver() } }.get()
    }
    private fun closeDriver(): Boolean {
        val old = driver ?: return true
        if (!old.stop()) return false
        driver = null
        invalidateVolumeUpdates()
        mutableState.update { it.copy(outputFormat = null, hardwareVolume = null, volumeControlPath = null,
            status = if (!it.enabled) UsbExclusiveStatus.OFF else if (it.status in setOf(UsbExclusiveStatus.ERROR, UsbExclusiveStatus.UNSUPPORTED, UsbExclusiveStatus.PERMISSION_REQUIRED, UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION, UsbExclusiveStatus.WAITING_DEVICE)) it.status else if (it.devices.isEmpty()) UsbExclusiveStatus.WAITING_DEVICE else UsbExclusiveStatus.PAUSED) }
        return true
    }
    internal fun deviceReadyToOpen(): Boolean {
        if (!::usb.isInitialized || !enabled) return false
        val device = selectedDevice() ?: return false
        return usb.hasPermission(device)
    }
    internal fun open(input: UsbPcmFormat): UsbDeviceDriver? {
        val token = generation.get()
        return worker.submit<UsbDeviceDriver?> {
            synchronized(driverLock) {
                if (!enabled || generation.get() != token) return@synchronized null
                val old = driver
                if (old != null && !old.closed && old.pcm.copy(subslotBytes = input.subslotBytes) == input) return@synchronized old
                if (!closeDriver()) throw UsbDriverException("USB_STREAM_STOP_TIMEOUT", "Previous USB stream has not stopped")
                if (driver != null) throw UsbDriverException("USB_STREAM_STOP_TIMEOUT", "Previous USB stream has not stopped")
                val device = selectedDevice() ?: throw UsbDriverException("USB_DEVICE_REQUIRED", "USB output disconnected")
                if (!usb.hasPermission(device)) { main.post { requestPermission(device) }; return@synchronized null }
                mutableState.update { it.copy(status = UsbExclusiveStatus.CONNECTING, decodedFormat = input, errorCode = null, errorDetail = null) }
                val opened = UsbDeviceDriver.open(context, device, input) { reportPlaybackError(it) }
                if (!enabled || generation.get() != token) { opened.stop(); return@synchronized null }
                refreshSystemVolume()
                val initialVolume = UsbVolumePolicy.initializeControlPath(
                    effectiveVolume = state.value.effectiveVolume,
                    hardwareVolumeAvailable = opened.currentVolume != null,
                    writeHardwareVolume = opened::setVolume,
                )
                if (opened.currentVolume != null && initialVolume.path == UsbVolumeControlPath.SOFTWARE) {
                    UsbDiagnosticLog.w("Initial hardware volume write failed; using PCM attenuation")
                }
                driver = opened
                volumeSyncActive = true
                val acknowledged = synchronized(acknowledgedDevices) { device.deviceId in acknowledgedDevices }
                val needsAck = opened.currentVolume == null && !acknowledged
                mutableState.update { it.copy(status = if (needsAck) UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION else UsbExclusiveStatus.READY,
                    decodedFormat = input, outputFormat = input.copy(containerBytes = opened.target.subslotSize, subslotBytes = opened.target.subslotSize),
                    hardwareVolume = initialVolume.hardwareVolume, fixedVolumeAcknowledged = acknowledged,
                    volumeControlPath = initialVolume.path,
                    uacVersion = opened.session.topology.uacVersion, usbSpeed = opened.speed,
                    errorCode = if (needsAck) "USB_FIXED_VOLUME_CONFIRMATION" else null, errorDetail = null) }
                scheduleVolumeSync()
                startVolumeObservation(volumeEpoch.get())
                if (needsAck) main.post { onPlaybackBlocked?.invoke("USB_FIXED_VOLUME_CONFIRMATION") }
                opened
            }
        }.get()
    }
    internal fun outputAllowed(): Boolean = enabled && playbackAuthorized &&
        state.value.status in setOf(UsbExclusiveStatus.READY, UsbExclusiveStatus.PLAYING, UsbExclusiveStatus.PAUSED)
    internal fun markPlaying() { mutableState.update { if (outputAllowed()) it.copy(status = UsbExclusiveStatus.PLAYING) else it } }
    internal fun markPaused() { mutableState.update { if (it.enabled && it.status == UsbExclusiveStatus.PLAYING) it.copy(status = UsbExclusiveStatus.PAUSED) else it } }
    fun reportSourceFormat(format: Format) {
        mutableState.update { it.copy(sourceFormat = listOfNotNull(format.sampleMimeType, format.sampleRate.takeIf { rate -> rate > 0 }?.let { rate -> "$rate Hz" }).joinToString(" / ")) }
    }
    fun reportPlaybackError(reason: String) = block(reason, reason, UsbExclusiveStatus.ERROR)
    fun reportUnsupported(reason: String) = block("USB_UNSUPPORTED_FORMAT", reason, UsbExclusiveStatus.UNSUPPORTED)
    internal fun fail(error: Throwable) {
        val actual = error.cause ?: error
        val code = (actual as? UsbDriverException)?.reason ?: "USB_DRIVER_ERROR"
        block(code, actual.message ?: code, if (code.contains("UNSUPPORTED")) UsbExclusiveStatus.UNSUPPORTED else UsbExclusiveStatus.ERROR)
    }
    private fun block(code: String, detail: String, status: UsbExclusiveStatus) {
        if (!enabled) return
        UsbDiagnosticLog.e("$code: $detail")
        mutableState.update { it.copy(status = status, errorCode = code, errorDetail = detail, outputFormat = null) }
        releaseStream(code)
        main.post { onPlaybackBlocked?.invoke(code) }
    }
    fun createAudioSink(): AudioSink = UsbAudioSink()
    fun exportDiagnostics(): String = buildString {
        appendLine("Sonify USB exclusive / driver libusbdac v0.3.0 (7f8fcdc)")
        appendLine(state.value)
        appendLine("Volume: system=${state.value.systemVolume}, attenuation=${state.value.softwareVolume}, effective=${state.value.effectiveVolume}, path=${state.value.volumeControlPath}")
        val active = driver
        if (active != null) appendLine("accepted=${active.acceptedFrames}, completed=${active.completedFrames}, buffered=${active.ring.availableToRead()}")
        appendLine(UsbDiagnosticLog.snapshot())
    }
    private fun selectedDevice(): UsbDevice? = usb.deviceList.values.firstOrNull { it.deviceId == state.value.selectedDeviceId && isPlaybackDevice(it) }
    private fun requestPermission(device: UsbDevice) {
        if (permissionGeneration != null || !enabled) return
        val token = generation.incrementAndGet()
        permissionGeneration = token
        mutableState.update { it.copy(status = UsbExclusiveStatus.REQUESTING_PERMISSION, errorCode = null, errorDetail = null) }
        val intent = Intent(permissionAction).setPackage(context.packageName)
            .setData(Uri.parse("sonify-usb://permission/$token/${device.deviceId}"))
            .putExtra("generation", token).putExtra("device_id", device.deviceId)
        val pending = PendingIntent.getBroadcast(context, token.toInt(), intent, PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE)
        runCatching { usb.requestPermission(device, pending) }.onFailure { permissionGeneration = null; fail(it) }
        main.postDelayed({
            if (permissionGeneration == token) {
                permissionGeneration = null
                block("USB_PERMISSION_TIMEOUT", "USB permission request timed out", UsbExclusiveStatus.PERMISSION_REQUIRED)
            }
        }, 30_000)
    }

    private fun readSystemVolume(): Float = runCatching {
        val maximum = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        UsbVolumePolicy.systemVolumeRatio(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC), maximum)
    }.getOrDefault(1f)

    private fun refreshSystemVolume() {
        if (!::audioManager.isInitialized) return
        val systemVolume = readSystemVolume()
        mutableState.update { old ->
            old.copy(
                systemVolume = systemVolume,
                effectiveVolume = UsbVolumePolicy.effectiveVolume(systemVolume, old.softwareVolume),
            )
        }
        scheduleVolumeSync()
    }

    private fun scheduleVolumeSync() {
        if (!volumeSyncActive) return
        val active = driver ?: return
        val current = state.value
        if (!current.enabled || current.selectedDeviceId == null) return
        val epoch = volumeEpoch.get()
        val systemVolume = current.systemVolume
        val attenuation = current.softwareVolume
        volumeUpdates.submit(
            VolumeUpdate(
                epoch = epoch,
                deviceId = current.selectedDeviceId,
                systemVolume = systemVolume,
                attenuation = attenuation,
                effectiveVolume = UsbVolumePolicy.effectiveVolume(systemVolume, attenuation),
            ),
        )
    }

    private fun applyVolumeUpdate(update: VolumeUpdate) {
        synchronized(driverLock) {
            if (volumeEpoch.get() != update.epoch || !enabled || !volumeSyncActive) return
            val active = driver ?: return
            if (active.session.device.deviceId != update.deviceId) return
            val current = state.value
            if (current.systemVolume != update.systemVolume || current.softwareVolume != update.attenuation) return
            val path = state.value.volumeControlPath
            if (path == UsbVolumeControlPath.HARDWARE) {
                if (active.setVolume(update.effectiveVolume)) {
                    mutableState.update {
                        if (volumeEpoch.get() == update.epoch) it.copy(hardwareVolume = update.effectiveVolume) else it
                    }
                } else {
                    UsbDiagnosticLog.w("Hardware volume write failed; switching to PCM attenuation")
                    mutableState.update {
                        if (volumeEpoch.get() == update.epoch) it.copy(
                            hardwareVolume = null,
                            volumeControlPath = UsbVolumeControlPath.SOFTWARE,
                        ) else it
                    }
                }
            }
        }
    }

    private fun invalidateVolumeUpdates() {
        volumeSyncActive = false
        volumeEpoch.incrementAndGet()
        volumeUpdates.clear()
        main.post {
            if (volumeReceiverRegistered) {
                runCatching { context.unregisterReceiver(volumeReceiver) }
                volumeReceiverRegistered = false
            }
        }
    }

    private fun startVolumeObservation(expectedEpoch: Long) {
        main.post {
            if (volumeEpoch.get() != expectedEpoch || !enabled || !volumeSyncActive || driver == null) return@post
            if (!volumeReceiverRegistered) {
                val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
                runCatching {
                    ContextCompat.registerReceiver(context, volumeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                    volumeReceiverRegistered = true
                }.onFailure { UsbDiagnosticLog.w("Could not observe Android media volume: ${it.message}") }
            }
            refreshSystemVolume()
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == "android.media.VOLUME_CHANGED_ACTION" && enabled && volumeSyncActive && driver != null) {
                refreshSystemVolume()
            }
        }
    }
    private fun isPlaybackDevice(device: UsbDevice): Boolean = (0 until device.interfaceCount).any { index ->
        val iface = device.getInterface(index)
        iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO && iface.interfaceSubclass == 2 &&
            (0 until iface.endpointCount).any { ep -> iface.getEndpoint(ep).let { it.direction == UsbConstants.USB_DIR_OUT && it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC } }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            @Suppress("DEPRECATION") val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
            when (intent.action) {
                permissionAction -> {
                    val token = intent.getLongExtra("generation", -1)
                    if (!enabled || permissionGeneration != token || generation.get() != token ||
                        device == null || device.deviceId != state.value.selectedDeviceId || usb.deviceList.values.none { it.deviceId == device.deviceId }) return
                    permissionGeneration = null
                    refreshDevices()
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && usb.hasPermission(device)) {
                        mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
                        onPlaybackReady?.invoke()
                    } else block("USB_PERMISSION_DENIED", "USB device permission was denied", UsbExclusiveStatus.PERMISSION_REQUIRED)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val wasSelected = device?.deviceId == state.value.selectedDeviceId
                    device?.let { synchronized(acknowledgedDevices) { acknowledgedDevices.remove(it.deviceId) } }
                    if (wasSelected && enabled) {
                        permissionGeneration = null
                        block("USB_DEVICE_DETACHED", "USB audio device was disconnected", UsbExclusiveStatus.WAITING_DEVICE)
                    }
                    refreshDevices()
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> refreshDevices() // Never claim or play on attachment.
            }
        }
    }
}
