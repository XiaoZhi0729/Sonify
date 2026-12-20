package yos.music.player.code.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.os.Process
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import org.ostrichbat2k.usbdac.protocol.UacStreamFormat
import org.ostrichbat2k.usbdac.protocol.UsbAudioController
import org.ostrichbat2k.usbdac.protocol.UsbAudioSession
import org.ostrichbat2k.usbdac.writedriven.UsbAudioStream

internal class UsbDriverException(val reason: String, message: String) : Exception(message)

/**
 * Single unified production USB exclusive driver:
 * - Control / UAC 1/2/3 negotiation: [UsbNegotiator] + [UsbAudioController]
 * - Transport: hardened native write-driven ISO engine ([UsbAudioStream])
 * - Honest position: [completedFrames] reflects ONLY URBs actually reaped by the USB host controller
 * - Non-destructive [flush] & [pause]: keeps USB interfaces claimed & clock locked across seeks/pauses
 * - Thread-safe [stop]: wakes poll() via eventfd and joins the writer thread before releasing native memory
 */
internal class UsbDeviceDriver private constructor(
    override val session: UsbAudioSession,
    override val target: UacStreamFormat,
    override val pcm: UsbPcmFormat,
    override val targetSampleRate: Int,
    override val targetChannels: Int,
    override val resamplingActive: Boolean,
    override val ditherRequired: Boolean,
    override val volumeChannels: List<Int>,
    override val volumeRange: UsbAudioController.VolumeRange?,
    override val currentVolume: Float?,
    override val initialHardwareVolumeApplied: Boolean,
    initialResidualGain: Float,
    initialPrerollFrames: Long,
    override val speed: Int,
    private val stream: UsbAudioStream,
    private val onFailure: (String) -> Unit,
) : UsbOutputDriver {
    private val frameBytes = targetChannels * target.subslotSize
    private val queue = ArrayBlockingQueue<ByteArray>(QUEUE_CAPACITY)
    private val stateLock = Object()

    @Volatile override var paused = true
    @Volatile override var closed = false
    @Volatile override var acceptedFrames = 0L
    @Volatile override var softwareResidualGain = initialResidualGain
    @Volatile private var prerollFrames = initialPrerollFrames
    @Volatile private var ended = false
    @Volatile private var eosDrained = false
    @Volatile private var threadRunning = true
    @Volatile private var flushLatch: CountDownLatch? = null
    @Volatile private var failureReported = false

    private val writerThread: Thread

    override val completedFrames: Long
        get() = (stream.framesCompleted - prerollFrames).coerceIn(0L, acceptedFrames)

    override val pending: Boolean
        get() {
            if (closed) return false
            if (queue.isNotEmpty()) return true
            if (ended && !eosDrained) return true
            return completedFrames < acceptedFrames
        }

    override val bufferedBytes: Int
        get() = queue.sumOf { it.size }

    init {
        writerThread = Thread(::runLoop, "SonifyUsbIso").apply {
            isDaemon = true
            start()
        }
    }

    private fun runLoop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
        var wasStreaming = false

        while (threadRunning && !closed) {
            // 1. Handle non-destructive Seek / Flush barrier on the streaming thread
            val pendingFlush = flushLatch
            if (pendingFlush != null) {
                queue.clear()
                stream.flushAndDrain()
                prerollFrames = 0L
                wasStreaming = false
                eosDrained = false
                flushLatch = null
                pendingFlush.countDown()
                continue
            }

            // 2. Handle Pause: drain in-flight URBs cleanly so xHCI never stalls while paused
            if (paused) {
                if (wasStreaming) {
                    stream.drainForPause()
                    wasStreaming = false
                }
                synchronized(stateLock) {
                    if (paused && threadRunning && !closed && flushLatch == null) {
                        try { stateLock.wait(50) } catch (_: InterruptedException) { /* wake */ }
                    }
                }
                continue
            }

            // 3. Entering active streaming after pause/start
            if (!wasStreaming) {
                stream.resumeFromPause()
                wasStreaming = true
            }

            // 4. Poll next packed PCM chunk
            val chunk = try {
                queue.poll(25, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                continue
            }

            if (chunk == null) {
                if (ended && !eosDrained && queue.isEmpty()) {
                    stream.drainEos()
                    eosDrained = true
                    wasStreaming = false
                }
                continue
            }

            val ok = stream.writePacked(chunk, 0, chunk.size)
            if (!ok && !closed && threadRunning && flushLatch == null && !stream.isHealthy) {
                reportFailureOnce("USB_TRANSFER_ERROR")
                break
            }
        }

        // Release any waiting flush caller on exit
        flushLatch?.countDown()
        flushLatch = null
    }

    private fun reportFailureOnce(reason: String) {
        if (!failureReported) {
            failureReported = true
            onFailure(reason)
        }
    }

    @Synchronized override fun write(buffer: ByteBuffer): Int {
        if (closed) return 0
        val remaining = buffer.remaining()
        if (remaining <= 0) return 0
        // Align to whole USB output frames
        val aligned = (remaining / frameBytes) * frameBytes
        if (aligned <= 0) return 0
        if (queue.size >= BACKPRESSURE_THRESHOLD) return 0

        val bytes = ByteArray(aligned)
        val oldPos = buffer.position()
        buffer.get(bytes)
        if (queue.offer(bytes)) {
            acceptedFrames += aligned / frameBytes
            eosDrained = false
            synchronized(stateLock) { stateLock.notifyAll() }
            return aligned
        }
        buffer.position(oldPos)
        return 0
    }

    @Synchronized override fun play() {
        if (closed) return
        paused = false
        synchronized(stateLock) { stateLock.notifyAll() }
    }

    @Synchronized override fun pause() {
        if (closed) return
        paused = true
        stream.wakeOnly()
        synchronized(stateLock) { stateLock.notifyAll() }
    }

    @Synchronized override fun flush() {
        if (closed) return
        queue.clear()
        acceptedFrames = 0L
        ended = false
        eosDrained = false
        val latch = CountDownLatch(1)
        flushLatch = latch
        stream.wakeOnly()
        synchronized(stateLock) { stateLock.notifyAll() }
        try {
            if (!latch.await(600, TimeUnit.MILLISECONDS)) {
                UsbDiagnosticLog.w("UsbDeviceDriver.flush timed out waiting for ISO drain")
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    @Synchronized override fun signalEnd() {
        if (closed) return
        ended = true
        synchronized(stateLock) { stateLock.notifyAll() }
    }

    @Synchronized override fun stop(releaseToSystem: Boolean): Boolean {
        if (closed && !writerThread.isAlive) return true
        paused = true
        closed = true
        threadRunning = false
        stream.wakeForStop()
        writerThread.interrupt()
        synchronized(stateLock) { stateLock.notifyAll() }

        try {
            writerThread.join(STOP_JOIN_TIMEOUT_MS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        if (writerThread.isAlive) {
            // Never destroy native UsbAudioContext while writerThread is still inside JNI (zero UAF)
            UsbDiagnosticLog.e("UsbDeviceDriver.stop: writer thread did not exit within ${STOP_JOIN_TIMEOUT_MS}ms")
            reportFailureOnce("USB_STREAM_STOP_TIMEOUT")
            return false
        }

        queue.clear()
        stream.release()
        UsbAudioController.selectZeroBandwidth(session)
        if (releaseToSystem) {
            restoreHardwareAudioStateForSystem()
            // Release streaming before control so Linux snd-usb-audio reprobes cleanly ONCE
            // (without redundant nativeUsbReconfigure double-disconnect/re-attach).
            UsbAudioController.releaseToKernel(session)
            session.connection.close()
        } else {
            UsbAudioController.release(session)
        }
        return true
    }

    /**
     * Restores the DAC Feature Unit back to 0 dB unity (ceilingRaw) and unmuted while
     * streaming is silent (alt=0), so Android's AudioFlinger does not apply software
     * attenuation on top of leftover USB exclusive hardware attenuation.
     */
    private fun restoreHardwareAudioStateForSystem() {
        val range = volumeRange
        if (range != null && volumeChannels.isNotEmpty()) {
            val restoreRaw = UsbAudioController.snapVolumeToRange(range.ceilingRaw, range)
            var restoredAll = true
            for (channel in volumeChannels) {
                if (UsbAudioController.setVolume(session, restoreRaw, channel) != UsbAudioController.ControlWriteOutcome.Success) {
                    restoredAll = false
                }
            }
            UsbDiagnosticLog.i(
                "Restored DAC hardware volume to ${restoreRaw / 256f} dB (raw=$restoreRaw, ok=$restoredAll) before kernel handoff",
            )
        }
        UsbAudioController.setMuteAllPlaybackChannels(session, muted = false, targetChannels)
    }

    @Synchronized override fun setVolume(effectiveLevel: Float, targetAttenuationDb: Float?): Boolean {
        val range = volumeRange
        if (closed || range == null || volumeChannels.isEmpty()) return false

        val split = UsbVolumePolicy.computeVolumeSplit(
            path = UsbVolumeControlPath.HARDWARE,
            effectiveVolume = effectiveLevel,
            hardwareRange = range,
            targetAttenDbOverride = targetAttenuationDb,
        )
        softwareResidualGain = split.pcmGain

        if (split.hardwareMuted) {
            UsbAudioController.setMuteAllPlaybackChannels(session, muted = true, targetChannels)
            return true
        }

        val targetRaw = split.hardwareRaw ?: return false
        val tolerance = maxOf(range.res, 256)
        for (channel in volumeChannels) {
            if (UsbAudioController.setVolume(session, targetRaw, channel) != UsbAudioController.ControlWriteOutcome.Success) {
                return false
            }
            val readBack = UsbAudioController.getVolume(session, channel)
            if (readBack != null && abs(readBack - targetRaw) > tolerance) {
                UsbDiagnosticLog.w("Hardware volume readback mismatch ch=$channel wrote=$targetRaw got=$readBack tol=$tolerance")
                return false
            }
        }
        UsbAudioController.setMuteAllPlaybackChannels(session, muted = false, targetChannels)
        return true
    }

    override fun diagnosticSummary(): String {
        val s = stream.stats()
        return "rate=$targetSampleRate ch=$targetChannels subslot=${target.subslotSize} speed=$speed " +
            "bInterval=${target.bInterval} adaptive=$resamplingActive " +
            "accepted=$acceptedFrames completed=$completedFrames submitted=${stream.framesSubmitted} " +
            "urbs=${s.urbsSubmitted}/${s.urbsReaped} reapErr=${s.reapErrors} badPkt=${s.badPackets} " +
            "fb=${s.feedbackCount}(${s.calibratedHz}Hz) qBytes=$bufferedBytes residualGain=${"%.3f".format(softwareResidualGain)}"
    }

    companion object {
        private const val QUEUE_CAPACITY = 128
        private const val BACKPRESSURE_THRESHOLD = 16
        private const val STOP_JOIN_TIMEOUT_MS = 1500L
        private const val PREROLL_SETTLE_MS = 80
        private const val PREROLL_RAMP_MS = 60

        /** Chooses optimal write-driven URB geometry based on real bus speed + endpoint bInterval. */
        internal fun chooseRingGeometry(packetsPerSecond: Int): Pair<Int, Int> {
            val packetsPerUrb = 8
            val numUrbs = when {
                packetsPerSecond >= 8000 -> 64  // 64 x 1ms = 64ms (Highscreen-proven high-speed depth)
                packetsPerSecond >= 4000 -> 32  // 32 x 2ms = 64ms
                packetsPerSecond >= 2000 -> 16  // 16 x 4ms = 64ms
                else -> 16                      // 16 x 8ms = 128ms (full-speed / bInterval=4)
            }
            return packetsPerUrb to numUrbs
        }

        fun open(
            context: Context,
            device: UsbDevice,
            input: UsbPcmFormat,
            adaptiveCompatibility: Boolean,
            initialEffectiveVolume: Float?,
            initialTargetDb: Float? = null,
            failure: (String) -> Unit,
        ): UsbDeviceDriver {
            val n = UsbNegotiator.negotiate(
                context = context,
                device = device,
                input = input,
                adaptiveCompatibility = adaptiveCompatibility,
                initialEffectiveVolume = initialEffectiveVolume,
                initialTargetDb = initialTargetDb,
            )
            try {
                // Re-evict any audio interfaces the kernel may have bound asynchronously after attach.
                UsbAudioController.reassertKernelEviction(
                    n.session,
                    keep = setOf(n.session.controlInterface.id, n.session.topology.streamingInterfaceNumber),
                )

                val pps = n.pacing.packetsPerSecond
                val (packetsPerUrb, numUrbs) = chooseRingGeometry(pps)
                val fb = n.target.feedbackEndpoint
                val stream = UsbAudioStream(
                    fd = n.session.connection.fileDescriptor,
                    interfaceId = n.session.topology.streamingInterfaceNumber,
                    endpointOut = n.target.endpointAddress,
                    endpointFeedback = fb?.address ?: 0,
                    sampleRate = n.targetSampleRate,
                    channelCount = n.targetChannels,
                    subslotBytes = n.target.subslotSize,
                    maxPacketSize = n.target.maxPacketSize,
                    feedbackMaxPacketSize = fb?.maxPacketSize ?: 0,
                    packetsPerSecond = pps,
                    packetsPerUrb = packetsPerUrb,
                    numUrbs = numUrbs,
                )
                if (!stream.isReady || !stream.start()) {
                    stream.release()
                    throw UsbDriverException("USB_STREAM_START_FAILED", "Failed to start native USB ISO stream")
                }

                // Silent pre-roll while STILL MUTED:
                // 1) Clock 80ms of zero PCM so the DAC PLL & amp wake up silently.
                // 2) Re-write target hardware volume (guards against DAC firmware that resets
                //    Feature Unit gain upon receiving initial ISO packets).
                // 3) Clock 60ms of zero PCM so sample-clocked hardware volume ramps slew from
                //    0 dB down to the attenuated target in complete silence.
                // 4) Unmute only after the DAC's internal gain has settled.
                val frameBytes = n.targetChannels * n.target.subslotSize
                val phase1Bytes = ByteArray(((n.targetSampleRate.toLong() * PREROLL_SETTLE_MS) / 1000L).toInt().coerceAtLeast(1) * frameBytes)
                stream.writePacked(phase1Bytes, 0, phase1Bytes.size)

                n.initialHardwareRaw?.let { raw ->
                    for (channel in n.volumeChannels) {
                        UsbAudioController.setVolume(n.session, raw, channel)
                    }
                }

                val phase2Bytes = ByteArray(((n.targetSampleRate.toLong() * PREROLL_RAMP_MS) / 1000L).toInt().coerceAtLeast(1) * frameBytes)
                stream.writePacked(phase2Bytes, 0, phase2Bytes.size)
                val prerollFrames = stream.framesSubmitted

                if (!n.initialHardwareMuted) {
                    UsbAudioController.setMuteAllPlaybackChannels(n.session, muted = false, n.targetChannels)
                }
                UsbDiagnosticLog.i("Silent pre-roll complete: frames=$prerollFrames, unmuted=${!n.initialHardwareMuted}")

                return UsbDeviceDriver(
                    session = n.session,
                    target = n.target,
                    pcm = n.pcm,
                    targetSampleRate = n.targetSampleRate,
                    targetChannels = n.targetChannels,
                    resamplingActive = n.resamplingRequired,
                    ditherRequired = n.ditherRequired,
                    volumeChannels = n.volumeChannels,
                    volumeRange = n.volumeRange,
                    currentVolume = n.currentVolume,
                    initialHardwareVolumeApplied = n.initialHardwareVolumeApplied,
                    initialResidualGain = n.initialResidualGain,
                    initialPrerollFrames = prerollFrames,
                    speed = n.speed,
                    stream = stream,
                    onFailure = failure,
                )
            } catch (error: Throwable) {
                UsbAudioController.selectZeroBandwidth(n.session)
                UsbAudioController.setMuteAllPlaybackChannels(n.session, muted = false, n.targetChannels)
                UsbAudioController.release(n.session)
                throw error
            }
        }
    }
}
