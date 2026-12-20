package yos.music.player.code.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import kotlin.math.abs
import org.ostrichbat2k.usbdac.protocol.*
import org.ostrichbat2k.usbdac.streaming.*

/** Result of full UAC 1/2/3 negotiation. */
internal data class NegotiatedUsbDevice(
    val session: UsbAudioSession,
    val target: UacStreamFormat,
    val pcm: UsbPcmFormat,
    val targetSampleRate: Int,
    val targetChannels: Int,
    val speed: Int,
    val pacing: IsoPacing,
    val resamplingRequired: Boolean,
    val ditherRequired: Boolean,
    val volumeChannels: List<Int>,
    val volumeRange: UsbAudioController.VolumeRange?,
    val currentVolume: Float?,
    val initialHardwareRaw: Int? = null,
    val initialHardwareMuted: Boolean = false,
    val initialResidualGain: Float = 1f,
    val initialHardwareVolumeApplied: Boolean = false,
)

/**
 * Full UAC 1/2/3 negotiation: configuration/topology parse, kernel eviction, format selection
 * (strict bit-exact by default, or adaptive rate/depth/channel fallback when enabled),
 * clock setup + settle, and Feature Unit volume range/RES discovery.
 */
internal object UsbNegotiator {
    private val STANDARD_RATES = intArrayOf(44100, 48000, 88200, 96000, 176400, 192000, 352800, 384000)

    fun negotiate(
        context: Context,
        device: UsbDevice,
        input: UsbPcmFormat,
        adaptiveCompatibility: Boolean = false,
        initialEffectiveVolume: Float? = null,
        initialTargetDb: Float? = null,
    ): NegotiatedUsbDevice {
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
        } finally {
            probe.close()
        } ?: throw UsbDriverException("USB_UNSUPPORTED_TOPOLOGY", "No supported UAC playback topology")

        if (topology.mixerUnitId >= 0) {
            throw UsbDriverException("USB_UNSUPPORTED_TOPOLOGY", "Hardware mixer topology requires device-specific verification")
        }

        var session = UsbAudioController.activate(context, device, topology)
            ?: throw UsbDriverException("USB_CLAIM_FAILED", "Audio interfaces cannot be claimed")

        try {
            val speed = UsbNative.getUsbSpeed(session.connection.fileDescriptor)
            if (speed !in setOf(2, 3, 5, 6)) {
                throw UsbDriverException("USB_UNSUPPORTED_SPEED", "Unsupported USB bus speed: $speed")
            }
            val ranges = if (topology.uacVersion == 1) emptyList() else UsbAudioController.getClockFrequencyRanges(session).orEmpty()
            session = session.copy(clockSupportedRates = ranges)
            if (topology.powerDomainId >= 0) {
                UsbAudioController.wakePowerDomain(
                    session, topology.powerDomainId, topology.powerDomainD1RecoveryUs, topology.powerDomainD2RecoveryUs,
                )
            }

            // Mute all playback Feature Unit channels FIRST (before selecting active alt-setting,
            // locking clock, or probing volume) so the DAC never emits a full-scale pop or blast.
            val muteChannels = maxOf(input.channels, 2)
            UsbAudioController.setMuteAllPlaybackChannels(session, muted = true, muteChannels)

            val selection = selectTargetFormat(session, descriptors, topology, input, speed, ranges, adaptiveCompatibility)
                ?: throw UsbDriverException(
                    "USB_UNSUPPORTED_FORMAT",
                    "Device cannot accept $input" + if (adaptiveCompatibility) " even with adaptation" else " without conversion",
                )

            val target = selection.format
            val targetRate = selection.sampleRate
            val targetChannels = selection.channels
            val pacing = selection.pacing

            if (UsbAudioController.selectFormat(session, target) != UsbAudioController.ControlWriteOutcome.Success) {
                throw UsbDriverException("USB_ALT_FAILED", "Cannot select stream format alt=${target.alternateSetting}")
            }
            val configured = UsbSampleRateConfigurator.writeSampleRateWithStreamIdle(session, target, targetRate, maxRetries = 1)
            if (!configured.altRestored || !configured.write.accepted) {
                throw UsbDriverException("USB_CLOCK_FAILED", "Device did not accept sample rate $targetRate Hz")
            }
            val settled = UsbSampleRateConfigurator.awaitClockSettled(session, maxValidRetries = 2)
            if (settled.valid == false) {
                throw UsbDriverException("USB_CLOCK_FAILED", "Device clock did not settle at $targetRate Hz")
            }

            // Discover hardware volume controls with full MIN/MAX/RES (supports UAC1 & UAC2/3)
            val discovered = (0..targetChannels).mapNotNull { ch ->
                val value = UsbAudioController.getVolume(session, ch)
                val range = if (value == null) null else UsbAudioController.getVolumeRangeWithRes(session, ch)
                if (value != null && range != null && range.max > range.min) Triple(ch, value, range) else null
            }
            val selectedControls = discovered.filter { it.first > 0 }.takeIf { it.size == targetChannels }
                ?: discovered.firstOrNull { it.first == 0 }?.let { listOf(it) }.orEmpty()

            // Verify hardware setter using the SAFE attenuated target (NEVER probing with 0 dB!)
            val verifiedControls = selectedControls.takeIf { controls ->
                controls.isNotEmpty() &&
                    controls.map { it.third.min to it.third.max }.distinct().size == 1 &&
                    controls.all { (ch, _, range) ->
                        val probeVal = UsbVolumePolicy.computeSafeProbeRaw(
                            initialEffectiveVolume = initialEffectiveVolume,
                            hardwareRange = range,
                            targetAttenDbOverride = initialTargetDb,
                        )
                        val writeOk = UsbAudioController.setVolume(session, probeVal, ch) == UsbAudioController.ControlWriteOutcome.Success
                        if (!writeOk) return@all false
                        val readBack = UsbAudioController.getVolume(session, ch) ?: return@all false
                        val tolerance = maxOf(range.res, 256)
                        abs(readBack - probeVal) <= tolerance
                    }
            }.orEmpty()

            val range = verifiedControls.firstOrNull()?.third
            val currentLevel = verifiedControls.firstOrNull()?.let { (_, value, r) ->
                val span = (r.ceilingRaw - r.min).coerceAtLeast(1)
                ((value - r.min).toFloat() / span).coerceIn(0f, 1f)
            }

            // Compute initial target hardware volume & keep DAC MUTED until UsbDeviceDriver finishes
            // silent pre-roll (so sample-clocked DAC gain ramps settle in complete silence).
            var initialHardwareRaw: Int? = null
            var initialHardwareMuted = false
            var initialResidualGain = 1f
            var initialHardwareApplied = false
            if (range != null && verifiedControls.isNotEmpty() && initialEffectiveVolume != null) {
                val split = UsbVolumePolicy.computeVolumeSplit(
                    path = UsbVolumeControlPath.HARDWARE,
                    effectiveVolume = initialEffectiveVolume,
                    hardwareRange = range,
                    targetAttenDbOverride = initialTargetDb,
                )
                initialHardwareRaw = split.hardwareRaw
                initialHardwareMuted = split.hardwareMuted
                initialResidualGain = split.pcmGain
                initialHardwareApplied = true
                // Probe already wrote split.hardwareRaw on every verified channel; only ensure mute if 0%.
                if (split.hardwareMuted) {
                    UsbAudioController.setMuteAllPlaybackChannels(session, muted = true, targetChannels)
                }
            }

            val resamplingRequired = targetRate != input.sampleRate || targetChannels != input.channels
            val ditherRequired = target.bitResolution < input.validBits
            UsbDiagnosticLog.i(
                "Configured UAC${topology.uacVersion}: in=$input -> out=${targetRate}Hz/${target.bitResolution}b(sub=${target.subslotSize})/${targetChannels}ch, " +
                    "ep=0x${target.endpointAddress.toString(16)}, fb=${target.feedbackEndpoint?.let { "0x${it.address.toString(16)}(${it.maxPacketSize}B)" } ?: "none"}, " +
                    "speed=$speed, bInterval=${target.bInterval}, pps=${pacing.packetsPerSecond}, " +
                    "hwVol=${range?.let { "[${it.minDb}..${it.maxDb}dB,res=${it.res / 256f}dB]" } ?: "none"}, " +
                    "initHwRaw=${initialHardwareRaw ?: "none"}, muted=$initialHardwareMuted, " +
                    "mode=${if (resamplingRequired || ditherRequired) "adaptive" else "bit-exact"}",
            )
            return NegotiatedUsbDevice(
                session = session,
                target = target,
                pcm = input.copy(subslotBytes = target.subslotSize),
                targetSampleRate = targetRate,
                targetChannels = targetChannels,
                speed = speed,
                pacing = pacing,
                resamplingRequired = resamplingRequired,
                ditherRequired = ditherRequired,
                volumeChannels = verifiedControls.map { it.first },
                volumeRange = range,
                currentVolume = currentLevel,
                initialHardwareRaw = initialHardwareRaw,
                initialHardwareMuted = initialHardwareMuted,
                initialResidualGain = initialResidualGain,
                initialHardwareVolumeApplied = initialHardwareApplied,
            )
        } catch (error: Throwable) {
            UsbAudioController.selectZeroBandwidth(session)
            UsbAudioController.setMuteAllPlaybackChannels(session, muted = false, maxOf(input.channels, 2))
            UsbAudioController.release(session)
            throw error
        }
    }

    private data class FormatSelection(
        val format: UacStreamFormat,
        val sampleRate: Int,
        val channels: Int,
        val pacing: IsoPacing,
    )

    private fun selectTargetFormat(
        session: UsbAudioSession,
        descriptors: List<Pair<Int, ByteArray>>,
        topology: UacPlaybackTopology,
        input: UsbPcmFormat,
        speed: Int,
        uac2Ranges: List<Pair<Int, Int>>,
        adaptive: Boolean,
    ): FormatSelection? {
        data class Candidate(
            val format: UacStreamFormat,
            val channels: Int,
            val supportedRates: List<Int>,
            val pacing: IsoPacing,
        )

        val uac2FallbackRate = if (topology.uacVersion != 1 && uac2Ranges.isEmpty()) {
            UsbAudioController.getClockFrequency(session)
        } else null

        val viable = topology.formats.mapNotNull { f ->
            if (f.bitResolution !in 16..32 || f.subslotSize !in 2..4 || f.bitResolution > f.subslotSize * 8) return@mapNotNull null
            if (f.syncType == SyncType.NONE || f.needsImplicitFeedback || f.bInterval !in 1..4) return@mapNotNull null
            val channels = if (topology.uacVersion == 3) {
                if (f.clusterDescriptorId > 0) UsbAudioController.getClusterChannelCount(session, f.clusterDescriptorId) else null
            } else {
                alternateChannelCount(descriptors, topology, f)
            } ?: return@mapNotNull null
            if (channels !in 1..2) return@mapNotNull null
            val rates = if (topology.uacVersion == 1) {
                f.sampleRates.distinct().sorted()
            } else if (uac2Ranges.isNotEmpty()) {
                STANDARD_RATES.filter { r -> uac2Ranges.any { r in it.first..it.second } }
                    .ifEmpty { uac2Ranges.flatMap { listOf(it.first, it.second) }.distinct().sorted() }
            } else {
                listOfNotNull(uac2FallbackRate)
            }
            if (rates.isEmpty()) return@mapNotNull null
            val pacing = IsoPacing.forSpeed(speed, 8, f.bInterval)
            Candidate(f, channels, rates, pacing)
        }

        fun fitsPacketBudget(c: Candidate, rate: Int): Boolean {
            val maxSamplesPerPacket = (rate.toLong() + c.pacing.packetsPerSecond - 1) / c.pacing.packetsPerSecond
            return maxSamplesPerPacket * c.channels * c.format.subslotSize <= c.format.maxPacketSize
        }

        // 1. Strict bit-exact match (always preferred even when adaptive is enabled)
        val exact = viable.filter { c ->
            c.channels == input.channels &&
                c.format.bitResolution >= input.validBits &&
                input.sampleRate in c.supportedRates &&
                fitsPacketBudget(c, input.sampleRate)
        }.minWithOrNull(
            compareBy<Candidate> { it.format.bitResolution != input.validBits }
                .thenBy { it.format.subslotSize },
        )
        if (exact != null) {
            return FormatSelection(exact.format, input.sampleRate, exact.channels, exact.pacing)
        }
        if (!adaptive) return null

        // 2. Adaptive fallback: allow mono->stereo, rate resampling, and 24->16bit TPDF dither
        val adaptiveSelections = viable.flatMap { c ->
            if (c.channels < input.channels) return@flatMap emptyList() // never downmix stereo to mono
            c.supportedRates.filter { r -> fitsPacketBudget(c, r) }.map { r ->
                FormatSelection(c.format, r, c.channels, c.pacing)
            }
        }
        return adaptiveSelections.minWithOrNull(
            compareBy<FormatSelection>(
                { it.channels != input.channels },                              // prefer exact channel count
                { it.format.bitResolution < input.validBits },                  // prefer no bit-depth reduction
                { it.sampleRate != input.sampleRate },                          // prefer native rate
                { !(it.sampleRate > input.sampleRate && it.sampleRate % input.sampleRate == 0) }, // prefer 2x/4x integer multiple
                { it.sampleRate < input.sampleRate },                           // prefer upsampling over downsampling
                { abs(it.sampleRate - input.sampleRate) },                      // closest rate (e.g. 44.1 -> 48)
                { -it.format.bitResolution },                                   // highest bit depth
                { it.format.subslotSize },                                      // smallest subslot for that depth
            ),
        )
    }

    /** Channel layout belongs to the selected AS alternate, not the terminal as a whole. */
    private fun alternateChannelCount(
        entries: List<Pair<Int, ByteArray>>,
        topology: UacPlaybackTopology,
        format: UacStreamFormat,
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
