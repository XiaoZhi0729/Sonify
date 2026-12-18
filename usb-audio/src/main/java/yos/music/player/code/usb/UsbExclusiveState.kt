package yos.music.player.code.usb

/** UI projection only: hardware ownership remains in the controller. */
enum class UsbExclusiveStatus {
    OFF, WAITING_DEVICE, PERMISSION_REQUIRED, REQUESTING_PERMISSION, CONNECTING,
    READY, PLAYING, PAUSED, FIXED_VOLUME_CONFIRMATION, UNSUPPORTED, ERROR,
}

enum class UsbVolumeControlPath { HARDWARE, SOFTWARE }

data class UsbExclusiveDevice(val id: Int, val name: String, val vendorId: Int, val productId: Int, val hasPermission: Boolean)
data class UsbPcmFormat(
    val sampleRate: Int, val channels: Int, val validBits: Int, val containerBytes: Int,
    val subslotBytes: Int = containerBytes,
) {
    init { require(sampleRate > 0 && channels in 1..2 && validBits in listOf(16, 24)); require(containerBytes in 2..4 && subslotBytes in 2..4) }
    override fun toString(): String = "$sampleRate Hz / $validBits bit / $channels ch"
}
data class UsbExclusiveState(
    val enabled: Boolean = false,
    val status: UsbExclusiveStatus = UsbExclusiveStatus.OFF,
    val devices: List<UsbExclusiveDevice> = emptyList(),
    val selectedDeviceId: Int? = null,
    val deviceName: String? = null,
    val sourceFormat: String? = null,
    val decodedFormat: UsbPcmFormat? = null,
    val outputFormat: UsbPcmFormat? = null,
    val hardwareVolume: Float? = null,
    val softwareVolume: Float = 1f,
    val systemVolume: Float = 1f,
    val effectiveVolume: Float = 1f,
    val volumeControlPath: UsbVolumeControlPath? = null,
    val fixedVolumeAcknowledged: Boolean = false,
    val errorCode: String? = null,
    val errorDetail: String? = null,
    val uacVersion: Int? = null,
    val usbSpeed: Int? = null,
    val diagnostic: String = "",
)

internal object UsbVolumePolicy {
    data class InitialControl(val path: UsbVolumeControlPath, val hardwareVolume: Float?)

    fun systemVolumeRatio(currentVolume: Int, maximumVolume: Int): Float =
        if (maximumVolume <= 0) 1f else (currentVolume.toFloat() / maximumVolume).coerceIn(0f, 1f)

    fun effectiveVolume(systemVolume: Float, usbAttenuation: Float): Float =
        sanitize(systemVolume) * sanitize(usbAttenuation)

    fun pcmGain(path: UsbVolumeControlPath?, effectiveVolume: Float, playerVolume: Float): Float =
        when (path) {
            UsbVolumeControlPath.HARDWARE -> if (sanitize(effectiveVolume) == 0f) 0f else 1f
            UsbVolumeControlPath.SOFTWARE -> sanitize(effectiveVolume)
            null -> sanitize(playerVolume)
        }

    fun initializeControlPath(
        effectiveVolume: Float,
        hardwareVolumeAvailable: Boolean,
        writeHardwareVolume: (Float) -> Boolean,
    ): InitialControl {
        if (!hardwareVolumeAvailable) return InitialControl(UsbVolumeControlPath.SOFTWARE, null)

        val target = sanitize(effectiveVolume)
        val written = runCatching { writeHardwareVolume(target) }.getOrDefault(false)
        return if (written) {
            InitialControl(UsbVolumeControlPath.HARDWARE, target)
        } else {
            InitialControl(UsbVolumeControlPath.SOFTWARE, null)
        }
    }

    private fun sanitize(value: Float): Float =
        if (value.isFinite()) value.coerceIn(0f, 1f) else 1f
}

internal fun statusAfterDeviceRefresh(
    previous: UsbExclusiveState,
    selectedDevice: UsbExclusiveDevice?,
): UsbExclusiveStatus = when {
    !previous.enabled -> UsbExclusiveStatus.OFF
    selectedDevice == null -> UsbExclusiveStatus.WAITING_DEVICE
    previous.status == UsbExclusiveStatus.REQUESTING_PERMISSION -> UsbExclusiveStatus.REQUESTING_PERMISSION
    !selectedDevice.hasPermission -> UsbExclusiveStatus.PERMISSION_REQUIRED
    previous.status in setOf(
        UsbExclusiveStatus.CONNECTING,
        UsbExclusiveStatus.READY,
        UsbExclusiveStatus.PLAYING,
        UsbExclusiveStatus.PAUSED,
        UsbExclusiveStatus.FIXED_VOLUME_CONFIRMATION,
        UsbExclusiveStatus.UNSUPPORTED,
        UsbExclusiveStatus.ERROR,
    ) -> previous.status
    else -> UsbExclusiveStatus.READY
}
