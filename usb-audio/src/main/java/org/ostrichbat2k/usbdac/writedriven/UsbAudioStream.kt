package org.ostrichbat2k.usbdac.writedriven

/**
 * JNI wrapper for the unified write-driven USB Audio isochronous transport (`libwritedriven`).
 *
 * Accepts PCM already packed to exact USB [subslotBytes] per sample by [UsbPcmPacking],
 * drives xHCI isochronous URBs with poll(POLLOUT) backpressure + eventfd wakeup, and reports
 * real [framesCompleted] credited strictly upon URB completion.
 */
internal class UsbAudioStream(
    fd: Int,
    interfaceId: Int,
    endpointOut: Int,
    endpointFeedback: Int,
    sampleRate: Int,
    channelCount: Int,
    subslotBytes: Int,
    maxPacketSize: Int,
    feedbackMaxPacketSize: Int,
    packetsPerSecond: Int,
    packetsPerUrb: Int,
    numUrbs: Int,
) {
    @Volatile
    var nativeHandle: Long = 0L
        private set

    init {
        nativeHandle = nativeCreate(
            fd, interfaceId, endpointOut, endpointFeedback,
            sampleRate, channelCount, subslotBytes,
            maxPacketSize, feedbackMaxPacketSize,
            packetsPerSecond, packetsPerUrb, numUrbs,
        )
        if (nativeHandle == 0L) {
            UsbLog.e(TAG, "nativeCreate returned 0 — check native logs")
        }
    }

    val isReady: Boolean get() = nativeHandle != 0L
    val isHealthy: Boolean get() = nativeHandle != 0L && nativeIsHealthy(nativeHandle)
    val framesCompleted: Long get() = if (nativeHandle != 0L) nativeGetFramesCompleted(nativeHandle) else 0L
    val framesSubmitted: Long get() = if (nativeHandle != 0L) nativeGetFramesSubmitted(nativeHandle) else 0L

    fun start(): Boolean = nativeHandle != 0L && nativeStart(nativeHandle)

    /** Submit already-packed PCM bytes to the USB ISO pipeline. Blocks on full ring until reap or wakeup. */
    fun writePacked(pcm: ByteArray, offset: Int = 0, length: Int = pcm.size): Boolean {
        val h = nativeHandle
        if (h == 0L) return false
        return nativeWritePacked(h, pcm, offset, length)
    }

    /** Thread-safe: sets running=false and wakes poll() immediately via eventfd. */
    fun wakeForStop() {
        val h = nativeHandle
        if (h != 0L) nativeWakeForStop(h)
    }

    /** Thread-safe: wakes poll() via eventfd without clearing running (for pause/flush barrier). */
    fun wakeOnly() {
        val h = nativeHandle
        if (h != 0L) nativeWakeOnly(h)
    }

    /** Streaming thread only: naturally drains in-flight URBs on pause without resetting position. */
    fun drainForPause(): Int {
        val h = nativeHandle
        return if (h != 0L) nativeDrainForPause(h) else 0
    }

    /** Streaming thread only: resumes feedback URB after pause. */
    fun resumeFromPause() {
        val h = nativeHandle
        if (h != 0L) nativeResumeFromPause(h)
    }

    /** Streaming thread only: fast-discards in-flight URBs & resets counters on seek without closing USB. */
    fun flushAndDrain(): Int {
        val h = nativeHandle
        return if (h != 0L) nativeFlushAndDrain(h) else 0
    }

    /** Streaming thread only: drains remaining in-flight URBs naturally at End-Of-Stream. */
    fun drainEos(): Int {
        val h = nativeHandle
        return if (h != 0L) nativeDrainEos(h) else 0
    }

    /** Must ONLY be called after the streaming thread has completely exited! */
    fun release() {
        val h = nativeHandle
        if (h == 0L) return
        nativeHandle = 0L
        nativeDestroy(h)
    }

    data class Stats(
        val urbsSubmitted: Long,
        val urbsReaped: Long,
        val reapErrors: Long,
        val badPackets: Long,
        val shortBytes: Long,
        val feedbackCount: Long,
        val calibratedHz: Long,
    )

    fun stats(): Stats {
        val h = nativeHandle
        if (h == 0L) return Stats(0, 0, 0, 0, 0, 0, 0)
        val raw = nativeGetStats(h) ?: return Stats(0, 0, 0, 0, 0, 0, 0)
        return Stats(raw[0], raw[1], raw[2], raw[3], raw[4], raw[5], raw[6])
    }

    private external fun nativeCreate(
        fd: Int, interfaceId: Int, endpointOut: Int, endpointFeedback: Int,
        sampleRate: Int, channelCount: Int, subslotBytes: Int,
        maxPacketSize: Int, feedbackMaxPacketSize: Int,
        packetsPerSecond: Int, packetsPerUrb: Int, numUrbs: Int,
    ): Long

    private external fun nativeStart(handle: Long): Boolean
    private external fun nativeWritePacked(handle: Long, pcm: ByteArray, offset: Int, length: Int): Boolean
    private external fun nativeWakeForStop(handle: Long)
    private external fun nativeWakeOnly(handle: Long)
    private external fun nativeDrainForPause(handle: Long): Int
    private external fun nativeResumeFromPause(handle: Long)
    private external fun nativeFlushAndDrain(handle: Long): Int
    private external fun nativeDrainEos(handle: Long): Int
    private external fun nativeDestroy(handle: Long)
    private external fun nativeIsHealthy(handle: Long): Boolean
    private external fun nativeGetFramesCompleted(handle: Long): Long
    private external fun nativeGetFramesSubmitted(handle: Long): Long
    private external fun nativeGetStats(handle: Long): LongArray?

    companion object {
        private const val TAG = "UsbAudioStream"

        init {
            System.loadLibrary("writedriven")
        }

        @JvmStatic
        external fun nativeGetRecentLogs(): String?

        fun recentNativeLogs(): String =
            try { nativeGetRecentLogs() ?: "" } catch (_: Throwable) { "" }

        @JvmStatic
        external fun nativeUsbReconfigure(fd: Int): Int
    }
}
