package yos.music.player.code.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import java.nio.ByteBuffer
import org.ostrichbat2k.usbdac.protocol.*
import org.ostrichbat2k.usbdac.streaming.*

internal class UsbDriverException(val reason: String, message: String) : Exception(message)

/** Owns one exact device/format. No Android AudioTrack exists anywhere on this path. */
internal class UsbDeviceDriver private constructor(
    val session: UsbAudioSession,
    val target: UacStreamFormat,
    val pcm: UsbPcmFormat,
    val volumeChannels: List<Int>,
    val volumeRange: Pair<Int, Int>?,
    val currentVolume: Float?,
    private val onFailure: (String) -> Unit,
) {
    val ring = PcmRingBuffer(pcm.sampleRate * pcm.channels * target.subslotSize / 2)
    @Volatile var paused = true
    @Volatile var closed = false
    @Volatile var acceptedFrames = 0L
    @Volatile var ended = false
    private val engine = UsbIsoStreamEngine(
        session, target, pcm.channels, pcm.sampleRate, ring,
        paused = { paused || closed },
        reportPipelineStats = { stats ->
            if (stats != null && (stats.badPacketCount > 0 || stats.shortBytesCount > 0 || stats.reapErrors > 0)) {
                onFailure("USB_TRANSFER_ERROR")
            }
        },
        onFatalStreamError = { onFailure("USB_TRANSFER_ERROR") },
        onFeedbackRateMismatch = { _, _ -> onFailure("USB_FEEDBACK_MISMATCH") },
    )
    private val streamStartGate = UsbStreamStartGate {
        UsbAudioController.reassertKernelEviction(
            session,
            keep = setOf(session.controlInterface.id, session.topology.streamingInterfaceNumber),
        )
    }
    val completedFrames: Long get() = engine.framesOutput.coerceAtMost(acceptedFrames)
    val pending: Boolean get() = acceptedFrames > completedFrames || ring.availableToRead() > 0
    val speed: Int = UsbNative.getUsbSpeed(session.connection.fileDescriptor)

    @Synchronized fun write(buffer: ByteBuffer): Int {
        if (closed) return 0
        val frameBytes = pcm.channels * target.subslotSize
        val bytes = minOf(buffer.remaining(), ring.availableToWrite()) / frameBytes * frameBytes
        if (bytes <= 0) { kick(); return 0 }
        val oldLimit = buffer.limit()
        buffer.limit(buffer.position() + bytes)
        val written = ring.write(buffer)
        buffer.limit(oldLimit)
        acceptedFrames += written / frameBytes
        kick()
        return written
    }
    @Synchronized fun play() { if (!closed) { paused = false; kick() } }
    @Synchronized fun signalEnd() { ended = true; kick() }
    private fun kick() {
        if (closed || paused || engine.streaming) return
        // Prebuffer 80 ms; short songs are started by EOS without manufacturing media frames.
        val threshold = pcm.sampleRate * pcm.channels * target.subslotSize * 80 / 1000
        if (ring.availableToRead() < threshold && !ended) return
        streamStartGate.start { engine.start() }
        if (!engine.streaming) onFailure("USB_STREAM_START_FAILED")
    }
    @Synchronized fun stop(): Boolean {
        if (closed) return engine.isFullyStopped()
        paused = true
        engine.stop()
        if (!engine.isFullyStopped()) {
            onFailure("USB_STREAM_STOP_TIMEOUT")
            return false
        }
        closed = true
        ring.clear()
        UsbAudioController.selectZeroBandwidth(session)
        UsbAudioController.release(session)
        return true
    }
    @Synchronized fun setVolume(level: Float): Boolean {
        if (closed || volumeRange == null || volumeChannels.isEmpty()) return false
        val db = (volumeRange.first + (volumeRange.second - volumeRange.first) * level.coerceIn(0f, 1f)).toInt()
        for (channel in volumeChannels) {
            if (UsbAudioController.setVolume(session, db, channel) != UsbAudioController.ControlWriteOutcome.Success ||
                UsbAudioController.getVolume(session, channel) != db) return false
        }
        return true
    }

    companion object {
        fun open(context: Context, device: UsbDevice, input: UsbPcmFormat, failure: (String) -> Unit): UsbDeviceDriver {
            val usb = context.getSystemService(UsbManager::class.java)
            val probe = usb.openDevice(device) ?: throw UsbDriverException("USB_OPEN_FAILED", "Cannot open USB device")
            val (topology, descriptors) = try {
                (0 until device.configurationCount).firstNotNullOfOrNull { index ->
                    val raw = UsbAudioDescriptorHelper.fetchConfigurationDescriptor(probe, index) ?: return@firstNotNullOfOrNull null
                    val entries = UsbAudioDescriptorHelper.walk(raw)
                    val parsed = UsbAudioDescriptorParserUac3.parseUac3Playback(entries)
                        ?: UsbAudioDescriptorParserUac2.parseUac2Playback(entries)
                        ?: UsbAudioDescriptorParserUac1.parseUac1Playback(entries)
                    parsed?.let { it to entries }
                }
            } finally { probe.close() }
                ?: throw UsbDriverException("USB_UNSUPPORTED_TOPOLOGY", "No supported UAC playback topology")
            if (topology.mixerUnitId >= 0) throw UsbDriverException("USB_UNSUPPORTED_TOPOLOGY", "Hardware mixer topology requires device-specific verification")
            var session = UsbAudioController.activate(context, device, topology)
                ?: throw UsbDriverException("USB_CLAIM_FAILED", "Audio interfaces cannot be claimed")
            try {
                val speed = UsbNative.getUsbSpeed(session.connection.fileDescriptor)
                if (speed !in setOf(2, 3)) throw UsbDriverException("USB_UNSUPPORTED_SPEED", "Unsupported USB bus speed: $speed")
                val ranges = if (topology.uacVersion == 1) emptyList() else UsbAudioController.getClockFrequencyRanges(session).orEmpty()
                session = session.copy(clockSupportedRates = ranges)
                if (topology.powerDomainId >= 0) UsbAudioController.wakePowerDomain(session, topology.powerDomainId, topology.powerDomainD1RecoveryUs, topology.powerDomainD2RecoveryUs)
                val candidates = topology.formats.filter { f ->
                    val channels = if (topology.uacVersion == 3) {
                        if (f.clusterDescriptorId > 0) UsbAudioController.getClusterChannelCount(session, f.clusterDescriptorId) else null
                    } else alternateChannelCount(descriptors, topology, f)
                    channels == input.channels && f.bitResolution >= input.validBits && f.bitResolution <= 32 &&
                        f.subslotSize in 2..4 && f.bitResolution <= f.subslotSize * 8 &&
                        f.syncType != SyncType.NONE && !f.needsImplicitFeedback && f.bInterval in 1..4 &&
                        (topology.uacVersion != 1 || input.sampleRate in f.sampleRates) &&
                        (topology.uacVersion == 1 || (ranges.any { input.sampleRate in it.first..it.second } ||
                            (ranges.isEmpty() && UsbAudioController.getClockFrequency(session) == input.sampleRate)))
                }.sortedWith(compareBy<UacStreamFormat> { it.bitResolution != input.validBits }.thenBy { it.subslotSize })
                val target = candidates.firstOrNull() ?: throw UsbDriverException("USB_UNSUPPORTED_FORMAT", "Device cannot accept ${input} without conversion")
                val pacing = IsoPacing.forSpeed(speed, 8, target.bInterval)
                if (((input.sampleRate.toLong() + pacing.packetsPerSecond - 1) / pacing.packetsPerSecond) * input.channels * target.subslotSize > target.maxPacketSize) {
                    throw UsbDriverException("USB_UNSUPPORTED_FORMAT", "Endpoint packet budget is too small")
                }
                if (UsbAudioController.selectFormat(session, target) != UsbAudioController.ControlWriteOutcome.Success) throw UsbDriverException("USB_ALT_FAILED", "Cannot select stream format")
                val configured = UsbSampleRateConfigurator.writeSampleRateWithStreamIdle(session, target, input.sampleRate, maxRetries = 1)
                if (!configured.altRestored || !configured.write.accepted) throw UsbDriverException("USB_CLOCK_FAILED", "Device did not accept the requested sample rate")
                val settled = UsbSampleRateConfigurator.awaitClockSettled(session, maxValidRetries = 2)
                if (settled.valid == false) throw UsbDriverException("USB_CLOCK_FAILED", "Device clock did not settle")
                // Read existing hardware gain. Never force a DAC to unity or mirror system gain.
                val channels = (0..input.channels).mapNotNull { channel ->
                    val value = UsbAudioController.getVolume(session, channel)
                    val range = if (value == null) null else UsbAudioController.getVolumeRange(session, channel)
                    if (value != null && range != null && range.second > range.first) Triple(channel, value, range) else null
                }
                // A master channel may expose mute while volume is only implemented per-channel.
                // Prefer a complete set of channel volume controls, using master only as fallback.
                val selectedChannels = channels.filter { it.first > 0 }.takeIf { it.size == input.channels }
                    ?: channels.firstOrNull { it.first == 0 }?.let { listOf(it) }.orEmpty()
                // Confirm the advertised setter without raising volume; unequal channel ranges are not exposed as one slider.
                val verifiedChannels = selectedChannels.takeIf { controls ->
                    controls.isNotEmpty() && controls.map { it.third }.distinct().size == 1 &&
                        controls.all { (channel, value, _) ->
                            UsbAudioController.setVolume(session, value, channel) == UsbAudioController.ControlWriteOutcome.Success &&
                                UsbAudioController.getVolume(session, channel) == value
                        }
                }.orEmpty()
                val range = verifiedChannels.firstOrNull()?.third
                val level = verifiedChannels.firstOrNull()?.let { (it.second - it.third.first).toFloat() / (it.third.second - it.third.first) }
                // Unmute only the playback feature channels; retain the existing DAC gain.
                val muteChannels = if (verifiedChannels.isNotEmpty()) verifiedChannels.map { it.first } else listOf(0)
                for (channel in muteChannels) if (UsbAudioController.getMute(session, channel) == true &&
                    UsbAudioController.setMute(session, false, channel) != UsbAudioController.ControlWriteOutcome.Success) {
                    throw UsbDriverException("USB_MUTE_FAILED", "Device could not be unmuted")
                }
                UsbDiagnosticLog.i("Configured UAC${topology.uacVersion}: ${input}, endpoint=${target.endpointAddress}, valid=${target.bitResolution}, subslot=${target.subslotSize}, speed=$speed, volume=${level != null}")
                return UsbDeviceDriver(session, target, input.copy(subslotBytes = target.subslotSize), verifiedChannels.map { it.first }, range, level?.coerceIn(0f, 1f), failure)
            } catch (error: Throwable) {
                UsbAudioController.selectZeroBandwidth(session)
                UsbAudioController.release(session)
                throw error
            }
        }

        /** Channel layout belongs to the selected AS alternate, not the terminal as a whole. */
        private fun alternateChannelCount(
            entries: List<Pair<Int, ByteArray>>, topology: UacPlaybackTopology, format: UacStreamFormat,
        ): Int? {
            var matching = false
            for ((type, bytes) in entries) {
                if (type == UsbAudioDescriptorHelper.DESC_TYPE_INTERFACE) {
                    matching = bytes.size >= 9 && bytes.u8(2) == topology.streamingInterfaceNumber &&
                        bytes.u8(3) == format.alternateSetting && bytes.u8(5) == 1 && bytes.u8(6) == 2 &&
                        bytes.u8(7) == (if (topology.uacVersion == 1) 0 else 0x20)
                } else if (matching && type == UsbAudioDescriptorHelper.DESC_TYPE_CS_INTERFACE && bytes.size >= 3) {
                    if (topology.uacVersion == 1 && bytes.u8(2) == UsbAudioDescriptorHelper.AS2_FORMAT_TYPE &&
                        bytes.size >= 8 && bytes.u8(3) == 1) return bytes.u8(4).takeIf { it > 0 }
                    if (topology.uacVersion == 2 && bytes.u8(2) == UsbAudioDescriptorHelper.AS_GENERAL &&
                        bytes.size >= 16) return bytes.u8(10).takeIf { it > 0 }
                }
            }
            return null
        }
    }
}
