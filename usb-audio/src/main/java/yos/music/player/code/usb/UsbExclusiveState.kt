package yos.music.player.code.usb

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import org.ostrichbat2k.usbdac.protocol.UsbAudioController

/** UI projection only: hardware ownership remains in the controller. */
enum class UsbExclusiveStatus {
    OFF, WAITING_DEVICE, PERMISSION_REQUIRED, REQUESTING_PERMISSION, CONNECTING,
    READY, PLAYING, PAUSED, FIXED_VOLUME_CONFIRMATION, UNSUPPORTED, ERROR,
}

enum class UsbVolumeControlPath { HARDWARE, SOFTWARE }

data class UsbExclusiveDevice(val id: Int, val name: String, val vendorId: Int, val productId: Int, val hasPermission: Boolean)

data class UsbPcmFormat(
    val sampleRate: Int,
    val channels: Int,
    val validBits: Int,
    val containerBytes: Int,
    val subslotBytes: Int = containerBytes,
) {
    init {
        require(sampleRate > 0 && channels in 1..2 && validBits in listOf(16, 24, 32))
        require(containerBytes in 2..4 && subslotBytes in 2..4)
    }
    override fun toString(): String = "$sampleRate Hz / $validBits bit / $channels ch"
}

data class UsbExclusiveState(
    val enabled: Boolean = false,
    val status: UsbExclusiveStatus = UsbExclusiveStatus.OFF,
    val adaptiveCompatibility: Boolean = false,
    val resamplingActive: Boolean = false,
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
    val volumeAttenuationDb: Float? = null,
    val hardwareVolumeRangeDb: Pair<Float, Float>? = null,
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

    /**
     * Result of mapping a user's perceptual effective volume [0..1] onto DAC hardware dB + optional
     * software residual trim (used only if the DAC's hardware floor is shallower than the requested dB).
     */
    data class VolumeSplit(
        val hardwareRaw: Int?,
        val hardwareMuted: Boolean,
        val pcmGain: Float,
        val effectiveDb: Float,
    )

    fun systemVolumeRatio(currentVolume: Int, maximumVolume: Int): Float =
        if (maximumVolume <= 0) 1f else (currentVolume.toFloat() / maximumVolume).coerceIn(0f, 1f)

    fun effectiveVolume(systemVolume: Float, usbAttenuation: Float): Float =
        sanitize(systemVolume) * sanitize(usbAttenuation)

    /**
     * Exact AOSP STREAM_MUSIC headphone/USB 4-point piecewise-dB loudness curve:
     * - 100% ->   0.0 dB (1.000)
     * -  80% ->  -7.6 dB (0.415)
     * -  66% -> -13.0 dB (0.224)
     * -  50% -> -20.3 dB (0.097)
     * -  33% -> -28.0 dB (0.040)
     * -  15% -> -40.1 dB (0.010)
     * - 7.5% -> -45.1 dB (0.0055)
     * -   1% -> -49.5 dB (0.0033)
     * -   0% ->   mute   (0.000)
     */
    fun perceptualAttenuationDb(effectiveVolume: Float): Float {
        val v = sanitize(effectiveVolume)
        if (v <= 0f) return Float.NEGATIVE_INFINITY
        if (v >= 1f) return 0f
        return when {
            v <= 0.01f -> -49.5f - (0.01f - v) * 1000f // smooth ramp down near 0%
            v <= 0.33f -> lerp(-49.5f, -28.0f, (v - 0.01f) / (0.33f - 0.01f))
            v <= 0.66f -> lerp(-28.0f, -13.0f, (v - 0.33f) / (0.66f - 0.33f))
            else -> lerp(-13.0f, 0.0f, (v - 0.66f) / (1.00f - 0.66f))
        }
    }

    fun perceptualGain(effectiveVolume: Float): Float {
        val v = sanitize(effectiveVolume)
        if (v <= 0f) return 0f
        if (v >= 1f) return 1f
        val db = perceptualAttenuationDb(v)
        return 10.0.pow(db / 20.0).toFloat().coerceIn(0f, 1f)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun computeVolumeSplit(
        path: UsbVolumeControlPath?,
        effectiveVolume: Float,
        hardwareRange: UsbAudioController.VolumeRange?,
        playerVolume: Float = 1f,
    ): VolumeSplit {
        val v = sanitize(effectiveVolume)
        return when (path) {
            UsbVolumeControlPath.HARDWARE -> {
                if (v <= 0f) {
                    VolumeSplit(
                        hardwareRaw = hardwareRange?.min,
                        hardwareMuted = true,
                        pcmGain = 0f,
                        effectiveDb = Float.NEGATIVE_INFINITY,
                    )
                } else if (hardwareRange == null) {
                    VolumeSplit(
                        hardwareRaw = null,
                        hardwareMuted = false,
                        pcmGain = 1f,
                        effectiveDb = perceptualAttenuationDb(v),
                    )
                } else {
                    val targetAttenDb = perceptualAttenuationDb(v) // <= 0
                    val ceilingDb = hardwareRange.ceilingDb
                    val desiredAbsDb = ceilingDb + targetAttenDb
                    val desiredRaw = (desiredAbsDb * 256f).roundToInt()
                    val snappedRaw = UsbAudioController.snapVolumeToRange(desiredRaw, hardwareRange)
                    val actualHwAttenDb = (snappedRaw - hardwareRange.ceilingRaw) / 256f
                    // Keep PCM bit-perfect (1.0f) whenever the DAC hardware covers the target dB;
                    // smoothly trim only the deficit below the DAC's hardware floor (e.g. -30 dB DAC at 10%).
                    val pcmGain = if (desiredAbsDb < hardwareRange.minDb - 0.5f) {
                        val residualDb = (targetAttenDb - actualHwAttenDb).coerceAtMost(0f)
                        10.0.pow(residualDb / 20.0).toFloat().coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    VolumeSplit(
                        hardwareRaw = snappedRaw,
                        hardwareMuted = false,
                        pcmGain = pcmGain,
                        effectiveDb = targetAttenDb,
                    )
                }
            }
            UsbVolumeControlPath.SOFTWARE -> {
                VolumeSplit(
                    hardwareRaw = null,
                    hardwareMuted = false,
                    pcmGain = perceptualGain(v),
                    effectiveDb = perceptualAttenuationDb(v),
                )
            }
            null -> {
                val p = sanitize(playerVolume)
                VolumeSplit(
                    hardwareRaw = null,
                    hardwareMuted = false,
                    pcmGain = perceptualGain(p),
                    effectiveDb = perceptualAttenuationDb(p),
                )
            }
        }
    }

    fun pcmGain(
        path: UsbVolumeControlPath?,
        effectiveVolume: Float,
        playerVolume: Float,
        hardwareResidualGain: Float = 1f,
    ): Float = when (path) {
        UsbVolumeControlPath.HARDWARE -> if (sanitize(effectiveVolume) == 0f) 0f else sanitize(hardwareResidualGain)
        UsbVolumeControlPath.SOFTWARE -> perceptualGain(effectiveVolume)
        null -> perceptualGain(playerVolume)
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
    !selectedDevice.hasPermission ->
        if (previous.status == UsbExclusiveStatus.REQUESTING_PERMISSION) UsbExclusiveStatus.REQUESTING_PERMISSION
        else UsbExclusiveStatus.PERMISSION_REQUIRED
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
