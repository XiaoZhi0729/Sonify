package yos.music.player.code.usb

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Polyphase Kaiser-windowed Sinc FIR resampler for optional USB adaptive compatibility mode
 * (e.g., playing 44.1 kHz tracks on a 48 kHz-only USB-C headset).
 *
 * Completely bypassed in default strict bit-exact mode. Preserves filter history seamlessly
 * across consecutive chunks with linear phase and >85 dB stopband rejection.
 */
internal class UsbPcmResampler(
    val inputRate: Int,
    val outputRate: Int,
    val channels: Int,
) {
    init {
        require(inputRate > 0 && outputRate > 0 && channels in 1..2)
    }

    private companion object {
        const val HALF_TAPS = 16
        const val NUM_TAPS = HALF_TAPS * 2 // 32 taps
        const val NUM_PHASES = 128
        const val KAISER_BETA = 8.0

        /** Zeroth-order modified Bessel function I0(x) for Kaiser window generation. */
        fun besselI0(x: Double): Double {
            var sum = 1.0
            var term = 1.0
            val halfX = x * 0.5
            for (k in 1..20) {
                term *= (halfX / k) * (halfX / k)
                sum += term
                if (term < 1e-12 * sum) break
            }
            return sum
        }
    }

    // Ratio of input frames consumed per output frame
    private val step = inputRate.toDouble() / outputRate.toDouble()

    // Anti-aliasing cutoff normalized to input sample rate (Nyquist = 0.5)
    private val cutoff = if (outputRate >= inputRate) 0.46 else 0.46 * (outputRate.toDouble() / inputRate.toDouble())

    // Precomputed polyphase filter bank: [phase][tap]
    private val phaseTable: Array<FloatArray> = buildPhaseTable()

    // Interleaved history of the last NUM_TAPS input frames (normalized [-1, 1])
    private var history = FloatArray(NUM_TAPS * channels)
    private var historyInitialized = false

    // Fractional input frame position relative to the start of the current input block
    private var srcPos = 0.0

    // Reusable work buffer holding history + current input chunk
    private var work = FloatArray(0)

    private fun buildPhaseTable(): Array<FloatArray> {
        val invI0Beta = 1.0 / besselI0(KAISER_BETA)
        return Array(NUM_PHASES) { phase ->
            val frac = phase.toDouble() / NUM_PHASES
            val row = DoubleArray(NUM_TAPS)
            var sum = 0.0
            for (t in 0 until NUM_TAPS) {
                // Distance from tap center (HALF_TAPS - 1 + frac)
                val x = (t - (HALF_TAPS - 1)) - frac
                val u = x / HALF_TAPS
                val window = if (u >= -1.0 && u <= 1.0) {
                    besselI0(KAISER_BETA * sqrt((1.0 - u * u).coerceAtLeast(0.0))) * invI0Beta
                } else {
                    0.0
                }
                val sinc = if (kotlin.math.abs(x) < 1e-9) {
                    2.0 * cutoff
                } else {
                    sin(2.0 * PI * cutoff * x) / (PI * x)
                }
                val w = sinc * window
                row[t] = w
                sum += w
            }
            val norm = if (kotlin.math.abs(sum) > 1e-9) 1.0 / sum else 1.0
            FloatArray(NUM_TAPS) { t -> (row[t] * norm).toFloat() }
        }
    }

    /** Clears filter history and fractional phase (call on seek / flush / track change). */
    fun reset() {
        history.fill(0f)
        historyInitialized = false
        srcPos = 0.0
    }

    /**
     * Resamples [inputFrames] interleaved normalized float samples from [input]
     * and returns interleaved output samples (count = outputFrames * channels).
     */
    fun process(input: FloatArray, inputFrames: Int): FloatArray {
        if (inputFrames <= 0) return FloatArray(0)
        val histSamples = NUM_TAPS * channels
        val inSamples = inputFrames * channels
        val totalSamples = histSamples + inSamples
        if (work.size < totalSamples) {
            work = FloatArray(totalSamples)
        }
        System.arraycopy(history, 0, work, 0, histSamples)
        System.arraycopy(input, 0, work, histSamples, inSamples)

        // First chunk starts with HALF_TAPS lookahead into the history boundary
        if (!historyInitialized) {
            historyInitialized = true
            srcPos = 0.0
        }

        // We can safely evaluate whenever floor(srcPos) + HALF_TAPS < inputFrames
        // Center sample index in `work` is `NUM_TAPS + floor(srcPos) - HALF_TAPS` -> taps span
        // `[floor(srcPos) + 1 .. floor(srcPos) + NUM_TAPS]`, which stays strictly within `work`
        // as long as `floor(srcPos) < inputFrames`.
        val estimatedOut = ((inputFrames - srcPos) / step).toInt().coerceAtLeast(0) + 4
        var out = FloatArray(estimatedOut * channels)
        var outFrames = 0

        while (true) {
            val baseFrame = floor(srcPos).toInt()
            if (baseFrame >= inputFrames) break
            val frac = srcPos - baseFrame
            val phaseF = frac * NUM_PHASES
            val p0 = floor(phaseF).toInt().coerceIn(0, NUM_PHASES - 1)
            val p1 = if (p0 + 1 < NUM_PHASES) p0 + 1 else 0
            val alpha = (phaseF - p0).toFloat()
            val w0 = phaseTable[p0]
            val w1 = phaseTable[p1]

            // Ensure output capacity
            if ((outFrames + 1) * channels > out.size) {
                out = out.copyOf(out.size * 2)
            }

            // Starting frame in `work`: baseFrame + 1 (since history occupies 0 until NUM_TAPS,
            // and center tap HALF_TAPS-1 aligns with `baseFrame + HALF_TAPS` in `work`).
            val startFrame = baseFrame + 1
            val outOffset = outFrames * channels
            for (ch in 0 until channels) {
                var acc = 0.0
                if (p1 != 0) {
                    var idx = startFrame * channels + ch
                    for (t in 0 until NUM_TAPS) {
                        val w = w0[t] + (w1[t] - w0[t]) * alpha
                        acc += work[idx] * w
                        idx += channels
                    }
                } else {
                    // Wrap interpolation cleanly from phase NUM_PHASES-1 to next integer frame phase 0
                    var idx = startFrame * channels + ch
                    for (t in 0 until NUM_TAPS) {
                        val s0 = work[idx]
                        val s1 = if (idx + channels < totalSamples) work[idx + channels] else 0f
                        acc += s0 * w0[t] * (1f - alpha) + s1 * w1[t] * alpha
                        idx += channels
                    }
                }
                out[outOffset + ch] = acc.toFloat().coerceIn(-1f, 1f)
            }

            outFrames++
            srcPos += step
        }

        // Shift fractional cursor relative to next chunk
        srcPos -= inputFrames

        // Preserve the trailing NUM_TAPS frames of `work` as history for the next call
        System.arraycopy(work, totalSamples - histSamples, history, 0, histSamples)

        val actualSamples = outFrames * channels
        return if (actualSamples == out.size) out else out.copyOf(actualSamples)
    }
}
