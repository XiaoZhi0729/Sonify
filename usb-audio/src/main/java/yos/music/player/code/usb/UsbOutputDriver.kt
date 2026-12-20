package yos.music.player.code.usb

import java.nio.ByteBuffer
import org.ostrichbat2k.usbdac.protocol.UacStreamFormat
import org.ostrichbat2k.usbdac.protocol.UsbAudioController
import org.ostrichbat2k.usbdac.protocol.UsbAudioSession

/**
 * Unified contract for the USB exclusive output driver.
 */
internal interface UsbOutputDriver {
    val session: UsbAudioSession
    val target: UacStreamFormat
    val pcm: UsbPcmFormat
    val targetSampleRate: Int
    val targetChannels: Int
    val resamplingActive: Boolean
    val ditherRequired: Boolean
    val volumeChannels: List<Int>
    val volumeRange: UsbAudioController.VolumeRange?
    val currentVolume: Float?

    /** True when the initial target hardware volume was already verified & applied during open(). */
    val initialHardwareVolumeApplied: Boolean get() = false

    /** Residual software gain (1.0f when DAC hardware covers target dB; < 1.0f only below DAC floor). */
    val softwareResidualGain: Float

    /** Real USB bus speed from USBDEVFS_GET_SPEED (2 = full, 3 = high, 5 = super, 6 = super+). */
    val speed: Int

    val acceptedFrames: Long
    val completedFrames: Long
    val pending: Boolean
    val closed: Boolean
    var paused: Boolean

    /** Bytes currently queued in Kotlin waiting to enter native ISO URBs (diagnostics). */
    val bufferedBytes: Int

    /** Enqueues already-packed PCM (in [target.subslotSize] bytes/sample, [targetChannels] channels). */
    fun write(buffer: ByteBuffer): Int

    fun play()
    fun pause()
    fun flush()
    fun signalEnd()
    fun stop(releaseToSystem: Boolean = false): Boolean
    fun setVolume(effectiveLevel: Float, targetAttenuationDb: Float? = null): Boolean
    fun diagnosticSummary(): String
}
