package yos.music.player.code.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.ostrichbat2k.usbdac.writedriven.UsbAudioStream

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
    @Volatile private var driver: UsbOutputDriver? = null
    @Volatile private var playbackAuthorized = false
    private var onModeChanged: ((Boolean) -> Unit)? = null
    private var onPlaybackBlocked: ((String) -> Unit)? = null
    private var onPlaybackReady: (() -> Unit)? = null
    private var permissionGeneration: Long? = null
    private val acknowledgedDevices = mutableSetOf<Int>()
    private var permissionAction = ""
    private var volumeReceiverRegistered = false
    private var volumeObserverRegistered = false
    @Volatile private var volumeSyncActive = false
    private val volumeUpdates = LatestValueDispatcher<VolumeUpdate>(worker) { update -> applyVolumeUpdate(update) }

    private data class VolumeUpdate(
        val epoch: Long,
        val deviceId: Int,
        val systemVolume: Float,
        val attenuation: Float,
        val effectiveVolume: Float,
        val targetAttenuationDb: Float,
    )

    private data class EffectiveVolumeSnapshot(
        val systemRatio: Float,
        val effectiveRatio: Float,
        val totalAttenuationDb: Float,
    )

    @Synchronized fun init(applicationContext: Context) {
        if (::context.isInitialized) return
        context = applicationContext.applicationContext
        usb = context.getSystemService(UsbManager::class.java)
        audioManager = context.getSystemService(AudioManager::class.java)
        permissionAction = "${context.packageName}.USB_EXCLUSIVE_PERMISSION"
        val preferences = context.getSharedPreferences("usb_exclusive", Context.MODE_PRIVATE)
        val saved = preferences.getBoolean("enabled", false)
        val savedAdaptive = preferences.getBoolean("adaptive_compatibility", false)
        val savedSoftwareVolume = preferences.getFloat("software_volume", 1f)
            .takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 1f
        val snap = readEffectiveVolumeSnapshot(savedSoftwareVolume)
        mutableState.value = UsbExclusiveState(
            enabled = saved,
            status = if (saved) UsbExclusiveStatus.WAITING_DEVICE else UsbExclusiveStatus.OFF,
            adaptiveCompatibility = savedAdaptive,
            softwareVolume = savedSoftwareVolume,
            systemVolume = snap.systemRatio,
            effectiveVolume = snap.effectiveRatio,
            volumeAttenuationDb = snap.totalAttenuationDb,
        )
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(permissionAction)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refreshDevices()
    }

    fun attachHost(
        onModeChanged: (Boolean) -> Unit,
        onPlaybackBlocked: (String) -> Unit,
        onPlaybackReady: () -> Unit = {},
    ) {
        this.onModeChanged = onModeChanged
        this.onPlaybackBlocked = onPlaybackBlocked
        this.onPlaybackReady = onPlaybackReady
    }

    /**
     * Detaches the playback service host and performs a bounded synchronous teardown
     * so the DAC's hardware volume is restored to 0 dB and USB interfaces are returned
     * to the Linux kernel before the service process exits.
     */
    fun detachHost() {
        onModeChanged = null
        onPlaybackBlocked = null
        onPlaybackReady = null
        setPlaybackAuthorized(false)
        invalidateVolumeUpdates()
        permissionGeneration = null
        generation.incrementAndGet()
        releaseGeneration.incrementAndGet()
        UsbDiagnosticLog.i("Release requested: service_detached (releaseToSystem=true, sync)")
        val future = worker.submit { synchronized(driverLock) { closeDriver(releaseToSystem = true) } }
        runCatching { future.get(800, TimeUnit.MILLISECONDS) }
            .onFailure { UsbDiagnosticLog.w("detachHost sync release timed out or interrupted: ${it.message}") }
    }

    /** Returns true if any USB audio playback device is currently physically attached. */
    fun hasConnectedPlaybackDevice(): Boolean =
        ::usb.isInitialized && usb.deviceList.values.any(::isPlaybackDevice)

    fun setEnabled(value: Boolean) {
        check(::context.isInitialized)
        if (enabled == value) return
        val modeToken = modeChangeGeneration.incrementAndGet()
        permissionGeneration = null
        context.getSharedPreferences("usb_exclusive", Context.MODE_PRIVATE).edit().putBoolean("enabled", value).apply()
        mutableState.update {
            it.copy(
                enabled = value,
                status = if (value) UsbExclusiveStatus.WAITING_DEVICE else UsbExclusiveStatus.OFF,
                resamplingActive = false,
                errorCode = null,
                errorDetail = null,
                outputFormat = null,
                hardwareVolume = null,
                hardwareVolumeRangeDb = null,
                volumeControlPath = null,
            )
        }
        releaseStream(
            reason = "mode_changed",
            releaseToSystem = !value,
            onReleased = {
                if (modeChangeGeneration.get() == modeToken && state.value.enabled == value) {
                    onModeChanged?.invoke(value)
                }
            },
            releaseStillRelevant = {
                modeChangeGeneration.get() == modeToken && state.value.enabled == value
            },
        )
        refreshDevices()
    }

    /** Optional adaptive compatibility mode (high-precision resampling & TPDF dither when DAC lacks native format). */
    fun setAdaptiveCompatibility(value: Boolean) {
        check(::context.isInitialized)
        if (state.value.adaptiveCompatibility == value) return
        context.getSharedPreferences("usb_exclusive", Context.MODE_PRIVATE)
            .edit().putBoolean("adaptive_compatibility", value).apply()
        mutableState.update { it.copy(adaptiveCompatibility = value) }
        if (enabled) {
            // Re-negotiate cleanly on next playback so strict/adaptive format takes effect immediately.
            releaseStream("adaptive_mode_changed", releaseToSystem = false)
            if (state.value.status == UsbExclusiveStatus.UNSUPPORTED) {
                mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
            }
        }
    }

    fun refreshDevices() {
        if (!::usb.isInitialized) return
        val devices = usb.deviceList.values.filter(::isPlaybackDevice).map { device ->
            UsbExclusiveDevice(
                device.deviceId,
                device.productName ?: device.deviceName,
                device.vendorId,
                device.productId,
                usb.hasPermission(device),
            )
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
        releaseStream("device_changed", releaseToSystem = true)
        generation.incrementAndGet()
        permissionGeneration = null
        val selected = state.value.devices.first { it.id == deviceId }
        mutableState.update {
            it.copy(
                selectedDeviceId = deviceId,
                deviceName = selected.name,
                outputFormat = null,
                resamplingActive = false,
                hardwareVolume = null,
                hardwareVolumeRangeDb = null,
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
        permissionGeneration = null
        if (state.value.status in setOf(
                UsbExclusiveStatus.ERROR,
                UsbExclusiveStatus.UNSUPPORTED,
                UsbExclusiveStatus.PERMISSION_REQUIRED,
                UsbExclusiveStatus.REQUESTING_PERMISSION,
                UsbExclusiveStatus.CONNECTING,
            )) {
            mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
        }
        return true
    }

    fun retry() {
        if (!enabled) return
        releaseStream("retry", releaseToSystem = false)
        mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
        if (beforePlay()) main.post { onPlaybackReady?.invoke() }
    }

    fun acknowledgeFixedVolume() {
        val id = state.value.selectedDeviceId ?: return
        synchronized(acknowledgedDevices) { acknowledgedDevices.add(id) }
        mutableState.update {
            it.copy(fixedVolumeAcknowledged = true, status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null)
        }
        main.post { onPlaybackReady?.invoke() }
    }

    /** USB-specific volume multiplier (0..1), independent from Android media volume. */
    fun setUsbAttenuation(level: Float) {
        if (!level.isFinite()) return
        val volume = level.coerceIn(0f, 1f)
        val snap = if (::audioManager.isInitialized) readEffectiveVolumeSnapshot(volume) else null
        mutableState.update { old ->
            val sysRatio = snap?.systemRatio ?: old.systemVolume
            val effective = snap?.effectiveRatio ?: UsbVolumePolicy.effectiveVolume(sysRatio, volume)
            val totalDb = snap?.totalAttenuationDb ?: UsbVolumePolicy.perceptualAttenuationDb(effective)
            old.copy(
                systemVolume = sysRatio,
                softwareVolume = volume,
                effectiveVolume = effective,
                volumeAttenuationDb = totalDb,
            )
        }
        if (::context.isInitialized) {
            context.getSharedPreferences("usb_exclusive", Context.MODE_PRIVATE)
                .edit().putFloat("software_volume", volume).apply()
        }
        scheduleVolumeSync()
    }

    fun setPlaybackAuthorized(authorized: Boolean) {
        playbackAuthorized = authorized && enabled
        if (!playbackAuthorized) driver?.pause()
    }

    fun releaseStream(reason: String, releaseToSystem: Boolean = false) {
        releaseStream(reason, releaseToSystem, onReleased = null)
    }

    private fun releaseStream(
        reason: String,
        releaseToSystem: Boolean,
        onReleased: (() -> Unit)?,
        releaseStillRelevant: (() -> Boolean)? = null,
    ) {
        setPlaybackAuthorized(false)
        invalidateVolumeUpdates()
        permissionGeneration = null
        generation.incrementAndGet()
        val releaseToken = releaseGeneration.incrementAndGet()
        UsbDiagnosticLog.i("Release requested: $reason (releaseToSystem=$releaseToSystem)")
        val stillRelevant = releaseStillRelevant ?: { releaseGeneration.get() == releaseToken }
        closeDriverAfterRelease(releaseToken, releaseToSystem, onReleased, stillRelevant)
    }

    private fun closeDriverAfterRelease(
        releaseToken: Long,
        releaseToSystem: Boolean,
        onReleased: (() -> Unit)?,
        releaseStillRelevant: () -> Boolean,
    ) {
        worker.execute {
            val closed = synchronized(driverLock) { closeDriver(releaseToSystem) }
            main.post {
                if (!releaseStillRelevant()) return@post
                if (closed) {
                    if (releaseStillRelevant()) onReleased?.invoke()
                } else {
                    main.postDelayed(
                        { closeDriverAfterRelease(releaseToken, releaseToSystem, onReleased, releaseStillRelevant) },
                        250,
                    )
                }
            }
        }
    }

    internal fun releaseSink(owned: UsbOutputDriver?) {
        worker.submit { synchronized(driverLock) { if (driver === owned) closeDriver(releaseToSystem = false) } }.get()
    }

    private fun closeDriver(releaseToSystem: Boolean): Boolean {
        val old = driver ?: return true
        if (!old.stop(releaseToSystem)) return false
        driver = null
        invalidateVolumeUpdates()
        mutableState.update {
            it.copy(
                outputFormat = null,
                resamplingActive = false,
                hardwareVolume = null,
                hardwareVolumeRangeDb = null,
                volumeControlPath = null,
                status = if (!it.enabled) UsbExclusiveStatus.OFF
                else if (it.status in setOf(
                        UsbExclusiveStatus.ERROR,
                        UsbExclusiveStatus.UNSUPPORTED,
                        UsbExclusiveStatus.PERMISSION_REQUIRED,
                        UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION,
                        UsbExclusiveStatus.WAITING_DEVICE,
                    )) it.status
                else if (it.devices.isEmpty()) UsbExclusiveStatus.WAITING_DEVICE
                else UsbExclusiveStatus.PAUSED,
            )
        }
        return true
    }

    internal fun deviceReadyToOpen(): Boolean {
        if (!::usb.isInitialized || !enabled) return false
        val device = selectedDevice() ?: return false
        return usb.hasPermission(device)
    }

    internal fun open(input: UsbPcmFormat): UsbOutputDriver? {
        val token = generation.get()
        return worker.submit<UsbOutputDriver?> {
            synchronized(driverLock) {
                if (!enabled || generation.get() != token) return@synchronized null
                val old = driver
                if (old != null && !old.closed &&
                    old.pcm.sampleRate == input.sampleRate &&
                    old.pcm.channels == input.channels &&
                    old.pcm.validBits == input.validBits &&
                    old.pcm.containerBytes == input.containerBytes) {
                    return@synchronized old
                }
                if (!closeDriver(releaseToSystem = false)) {
                    throw UsbDriverException("USB_STREAM_STOP_TIMEOUT", "Previous USB stream has not stopped")
                }
                if (driver != null) {
                    throw UsbDriverException("USB_STREAM_STOP_TIMEOUT", "Previous USB stream has not stopped")
                }
                val device = selectedDevice() ?: throw UsbDriverException("USB_DEVICE_REQUIRED", "USB output disconnected")
                if (!usb.hasPermission(device)) {
                    main.post { requestPermission(device) }
                    return@synchronized null
                }
                // Snapshot system USB headset volume BEFORE evicting the kernel driver so we
                // never accidentally read a different output device's (e.g. speaker) volume!
                refreshSystemVolume(syncDriver = false)
                val adaptive = state.value.adaptiveCompatibility
                val targetInitialEffective = state.value.effectiveVolume
                val targetInitialDb = state.value.volumeAttenuationDb
                mutableState.update {
                    it.copy(status = UsbExclusiveStatus.CONNECTING, decodedFormat = input, errorCode = null, errorDetail = null)
                }
                UsbDiagnosticLog.i(
                    "Opening unified USB exclusive driver (adaptive=$adaptive, in=$input, " +
                        "initEff=${"%.3f".format(targetInitialEffective)}, initDb=${targetInitialDb?.let { "%.1f".format(it) } ?: "auto"})",
                )
                val opened: UsbOutputDriver = UsbDeviceDriver.open(
                    context = context,
                    device = device,
                    input = input,
                    adaptiveCompatibility = adaptive,
                    initialEffectiveVolume = targetInitialEffective,
                    initialTargetDb = targetInitialDb,
                    failure = { reportPlaybackError(it) },
                )
                if (!enabled || generation.get() != token) {
                    opened.stop(releaseToSystem = !enabled)
                    return@synchronized null
                }
                // Reuse the exact verified volume already applied & pre-rolled inside UsbDeviceDriver.open()
                // (avoids redundant 4x SET_CUR bursts and protects against post-eviction speaker volume reads).
                val initialVolume = if (opened.initialHardwareVolumeApplied) {
                    UsbVolumePolicy.InitialControl(UsbVolumeControlPath.HARDWARE, targetInitialEffective)
                } else {
                    UsbVolumePolicy.initializeControlPath(
                        effectiveVolume = targetInitialEffective,
                        hardwareVolumeAvailable = opened.currentVolume != null,
                        writeHardwareVolume = { level -> opened.setVolume(level, targetInitialDb) },
                    )
                }
                if (opened.currentVolume != null && initialVolume.path == UsbVolumeControlPath.SOFTWARE) {
                    UsbDiagnosticLog.w("Initial hardware volume write failed; using perceptual PCM attenuation")
                }
                driver = opened
                volumeSyncActive = true
                val acknowledged = synchronized(acknowledgedDevices) { device.deviceId in acknowledgedDevices }
                val needsAck = opened.currentVolume == null && !acknowledged
                val outputPcm = UsbPcmFormat(
                    sampleRate = opened.targetSampleRate,
                    channels = opened.targetChannels,
                    validBits = opened.target.bitResolution.coerceIn(16, 32),
                    containerBytes = opened.target.subslotSize,
                    subslotBytes = opened.target.subslotSize,
                )
                mutableState.update {
                    it.copy(
                        status = if (needsAck) UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION else UsbExclusiveStatus.READY,
                        decodedFormat = input,
                        outputFormat = outputPcm,
                        resamplingActive = opened.resamplingActive || opened.ditherRequired,
                        hardwareVolume = initialVolume.hardwareVolume,
                        hardwareVolumeRangeDb = opened.volumeRange?.let { r -> r.minDb to r.ceilingDb },
                        fixedVolumeAcknowledged = acknowledged,
                        volumeControlPath = initialVolume.path,
                        volumeAttenuationDb = targetInitialDb ?: UsbVolumePolicy.perceptualAttenuationDb(it.effectiveVolume),
                        uacVersion = opened.session.topology.uacVersion,
                        usbSpeed = opened.speed,
                        errorCode = if (needsAck) "USB_FIXED_VOLUME_CONFIRMATION" else null,
                        errorDetail = null,
                    )
                }
                startVolumeObservation(volumeEpoch.get())
                if (needsAck) main.post { onPlaybackBlocked?.invoke("USB_FIXED_VOLUME_CONFIRMATION") }
                opened
            }
        }.get()
    }

    internal fun outputAllowed(): Boolean = enabled && playbackAuthorized &&
        state.value.status in setOf(UsbExclusiveStatus.READY, UsbExclusiveStatus.PLAYING, UsbExclusiveStatus.PAUSED)

    internal fun markPlaying() {
        mutableState.update { if (outputAllowed()) it.copy(status = UsbExclusiveStatus.PLAYING) else it }
    }

    internal fun markPaused() {
        mutableState.update { if (it.enabled && it.status == UsbExclusiveStatus.PLAYING) it.copy(status = UsbExclusiveStatus.PAUSED) else it }
    }

    fun reportSourceFormat(format: Format) {
        mutableState.update {
            it.copy(
                sourceFormat = listOfNotNull(
                    format.sampleMimeType,
                    format.sampleRate.takeIf { rate -> rate > 0 }?.let { rate -> "$rate Hz" },
                ).joinToString(" / "),
            )
        }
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
        mutableState.update { it.copy(status = status, errorCode = code, errorDetail = detail, outputFormat = null, resamplingActive = false) }
        releaseStream(code, releaseToSystem = false)
        main.post { onPlaybackBlocked?.invoke(code) }
    }

    fun createAudioSink(): AudioSink = UsbAudioSink()

    fun exportDiagnostics(): String = buildString {
        appendLine("Sonify USB Exclusive (Unified Write-Driven ISO Engine)")
        appendLine(state.value)
        appendLine(
            "Volume: system=${state.value.systemVolume}, attenuation=${state.value.softwareVolume}, " +
                "effective=${state.value.effectiveVolume}, dB=${state.value.volumeAttenuationDb}, " +
                "path=${state.value.volumeControlPath}, hwRangeDb=${state.value.hardwareVolumeRangeDb}",
        )
        val active = driver
        if (active != null) appendLine("Driver: ${active.diagnosticSummary()}")
        appendLine("--- Control Log ---")
        appendLine(UsbDiagnosticLog.snapshot())
        val nativeLogs = UsbAudioStream.recentNativeLogs()
        if (nativeLogs.isNotBlank()) {
            appendLine("--- Native ISO Log ---")
            appendLine(nativeLogs.lines().takeLast(80).joinToString("\n"))
        }
    }

    private fun selectedDevice(): UsbDevice? =
        usb.deviceList.values.firstOrNull { it.deviceId == state.value.selectedDeviceId && isPlaybackDevice(it) }

    private fun requestPermission(device: UsbDevice) {
        if (permissionGeneration != null || !enabled) return
        val token = generation.incrementAndGet()
        permissionGeneration = token
        val deviceId = device.deviceId
        mutableState.update { it.copy(status = UsbExclusiveStatus.REQUESTING_PERMISSION, errorCode = null, errorDetail = null) }
        val intent = Intent(permissionAction).setPackage(context.packageName)
            .setData(Uri.parse("sonify-usb://permission/$token/$deviceId"))
            .putExtra("generation", token).putExtra("device_id", deviceId)
        val pending = PendingIntent.getBroadcast(
            context, token.toInt(), intent, PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        runCatching { usb.requestPermission(device, pending) }.onFailure { permissionGeneration = null; fail(it); return }
        // Poll hasPermission() as an OEM-proof fallback in case Android 14/15 ColorOS/HyperOS delays or drops the PendingIntent broadcast.
        val startedAt = android.os.SystemClock.elapsedRealtime()
        fun pollPermission() {
            if (permissionGeneration != token || !enabled) return
            val currentDevice = usb.deviceList.values.firstOrNull { it.deviceId == deviceId }
            if (currentDevice == null) {
                permissionGeneration = null
                refreshDevices()
                return
            }
            if (usb.hasPermission(currentDevice)) {
                permissionGeneration = null
                refreshDevices()
                mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
                onPlaybackReady?.invoke()
                return
            }
            if (android.os.SystemClock.elapsedRealtime() - startedAt >= 30_000L) {
                permissionGeneration = null
                block("USB_PERMISSION_TIMEOUT", "USB permission request timed out", UsbExclusiveStatus.PERMISSION_REQUIRED)
                return
            }
            main.postDelayed(::pollPermission, 500L)
        }
        main.postDelayed(::pollPermission, 500L)
    }

    private fun lookupUsbHeadsetStepDb(stepIndex: Int): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val headsetDb = runCatching {
            audioManager.getStreamVolumeDb(AudioManager.STREAM_MUSIC, stepIndex, AudioDeviceInfo.TYPE_USB_HEADSET)
        }.getOrNull()
        if (headsetDb != null && headsetDb.isFinite() && headsetDb < -0.01f) return headsetDb
        return runCatching {
            audioManager.getStreamVolumeDb(AudioManager.STREAM_MUSIC, stepIndex, AudioDeviceInfo.TYPE_USB_DEVICE)
        }.getOrNull()
    }

    private fun readEffectiveVolumeSnapshot(usbVolume: Float): EffectiveVolumeSnapshot = runCatching {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maximum = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val sysRatio = UsbVolumePolicy.systemVolumeRatio(current, maximum)
        val effRatio = UsbVolumePolicy.effectiveVolume(sysRatio, usbVolume)
        val totalDb = UsbVolumePolicy.resolveProportionalAttenuationDb(
            currentIndex = current,
            maximumIndex = maximum,
            usbVolume = usbVolume,
            lookupStepDb = ::lookupUsbHeadsetStepDb,
        )
        EffectiveVolumeSnapshot(
            systemRatio = sysRatio,
            effectiveRatio = effRatio,
            totalAttenuationDb = totalDb,
        )
    }.getOrDefault(
        EffectiveVolumeSnapshot(
            systemRatio = 1f,
            effectiveRatio = usbVolume.coerceIn(0f, 1f),
            totalAttenuationDb = UsbVolumePolicy.perceptualAttenuationDb(usbVolume.coerceIn(0f, 1f)),
        ),
    )

    private fun readSystemVolume(): Float = runCatching {
        val maximum = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        UsbVolumePolicy.systemVolumeRatio(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC), maximum)
    }.getOrDefault(1f)

    fun refreshSystemVolumeNow() {
        refreshSystemVolume(syncDriver = true)
    }

    private fun refreshSystemVolume(syncDriver: Boolean = true) {
        if (!::audioManager.isInitialized) return
        val usbVol = state.value.softwareVolume
        val snap = readEffectiveVolumeSnapshot(usbVol)
        mutableState.update { old ->
            val effective = UsbVolumePolicy.effectiveVolume(snap.systemRatio, old.softwareVolume)
            val totalDb = if (old.softwareVolume == usbVol) {
                snap.totalAttenuationDb
            } else {
                readEffectiveVolumeSnapshot(old.softwareVolume).totalAttenuationDb
            }
            old.copy(
                systemVolume = snap.systemRatio,
                effectiveVolume = effective,
                volumeAttenuationDb = totalDb,
            )
        }
        if (syncDriver) scheduleVolumeSync()
    }

    private fun scheduleVolumeSync() {
        if (!volumeSyncActive) return
        if (driver == null) return
        val current = state.value
        if (!current.enabled || current.selectedDeviceId == null) return
        val epoch = volumeEpoch.get()
        val systemVolume = current.systemVolume
        val attenuation = current.softwareVolume
        val effective = UsbVolumePolicy.effectiveVolume(systemVolume, attenuation)
        val targetDb = current.volumeAttenuationDb ?: UsbVolumePolicy.perceptualAttenuationDb(effective)
        volumeUpdates.submit(
            VolumeUpdate(
                epoch = epoch,
                deviceId = current.selectedDeviceId,
                systemVolume = systemVolume,
                attenuation = attenuation,
                effectiveVolume = effective,
                targetAttenuationDb = targetDb,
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
                if (active.setVolume(update.effectiveVolume, update.targetAttenuationDb)) {
                    mutableState.update {
                        if (volumeEpoch.get() == update.epoch) {
                            it.copy(
                                hardwareVolume = update.effectiveVolume,
                                volumeAttenuationDb = update.targetAttenuationDb,
                            )
                        } else it
                    }
                } else {
                    UsbDiagnosticLog.w("Hardware volume write failed; switching to perceptual PCM attenuation")
                    mutableState.update {
                        if (volumeEpoch.get() == update.epoch) {
                            it.copy(
                                hardwareVolume = null,
                                volumeControlPath = UsbVolumeControlPath.SOFTWARE,
                            )
                        } else it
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
            if (volumeObserverRegistered) {
                runCatching { context.contentResolver.unregisterContentObserver(volumeContentObserver) }
                volumeObserverRegistered = false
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
                }.onFailure { UsbDiagnosticLog.w("Could not register volume broadcast: ${it.message}") }
            }
            if (!volumeObserverRegistered) {
                runCatching {
                    context.contentResolver.registerContentObserver(
                        Settings.System.CONTENT_URI, true, volumeContentObserver,
                    )
                    volumeObserverRegistered = true
                }.onFailure { UsbDiagnosticLog.w("Could not register volume observer: ${it.message}") }
            }
        }
    }

    private val volumeContentObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            if (enabled && volumeSyncActive && driver != null) {
                val current = readSystemVolume()
                if (current != state.value.systemVolume) {
                    refreshSystemVolume()
                }
            }
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == "android.media.VOLUME_CHANGED_ACTION" && enabled && volumeSyncActive && driver != null) {
                val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                    refreshSystemVolume()
                }
            }
        }
    }

    private fun isPlaybackDevice(device: UsbDevice): Boolean = (0 until device.interfaceCount).any { index ->
        val iface = device.getInterface(index)
        iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO && iface.interfaceSubclass == 2 &&
            (0 until iface.endpointCount).any { ep ->
                iface.getEndpoint(ep).let { it.direction == UsbConstants.USB_DIR_OUT && it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC }
            }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            @Suppress("DEPRECATION") val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
            when (intent.action) {
                permissionAction -> {
                    if (!enabled || device == null || device.deviceId != state.value.selectedDeviceId ||
                        usb.deviceList.values.none { it.deviceId == device.deviceId }) return
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && usb.hasPermission(device)
                    val token = intent.getLongExtra("generation", -1)
                    if (!granted && permissionGeneration != token) return
                    permissionGeneration = null
                    refreshDevices()
                    if (granted) {
                        mutableState.update { it.copy(status = UsbExclusiveStatus.READY, errorCode = null, errorDetail = null) }
                        onPlaybackReady?.invoke()
                    } else {
                        block("USB_PERMISSION_DENIED", "USB device permission was denied", UsbExclusiveStatus.PERMISSION_REQUIRED)
                    }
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
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    if (enabled && state.value.status in setOf(UsbExclusiveStatus.ERROR, UsbExclusiveStatus.UNSUPPORTED, UsbExclusiveStatus.WAITING_DEVICE)) {
                        mutableState.update {
                            it.copy(
                                status = UsbExclusiveStatus.WAITING_DEVICE,
                                errorCode = null,
                                errorDetail = null,
                            )
                        }
                    }
                    refreshDevices()
                }
            }
        }
    }
}
