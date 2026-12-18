package yos.music.player.code.fps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameRateMeterTest {

    private val hz60Nanos = 1_000_000_000L / 60L

    private fun feed(meter: FrameRateMeter, startNanos: Long, stepNanos: Long, frames: Int) {
        for (i in 0 until frames) meter.record(startNanos + i * stepNanos)
    }

    @Test
    fun steady60Hz_reads60() {
        val meter = FrameRateMeter()
        feed(meter, 1_000L, hz60Nanos, 31)
        assertEquals(60, meter.takeReading())
    }

    @Test
    fun steady120Hz_reads120() {
        val meter = FrameRateMeter()
        val step = FrameRateMeter.NANOS_PER_SECOND / 120L
        feed(meter, 1_000L, step, 61)
        assertEquals(120, meter.takeReading())
    }

    @Test
    fun steady144Hz_reads144() {
        val meter = FrameRateMeter()
        val step = FrameRateMeter.NANOS_PER_SECOND / 144L
        feed(meter, 1_000L, step, 73)
        assertEquals(144, meter.takeReading())
    }

    @Test
    fun longFrameInWindow_lowersReading() {
        val meter = FrameRateMeter()
        // 30 帧 60Hz，其中第 15 帧迟到了 40ms（正常 16.7ms）。
        var t = 1_000L
        for (i in 0 until 30) {
            meter.record(t)
            t += hz60Nanos
            if (i == 14) t += 40_000_000L
        }
        val fps = meter.takeReading()
        // 29 个间隔 × 16.666666ms + 40ms = 523.333314ms；29 × 1e9 / 523333314 ≈ 55.4fps，
        // 明显低于无卡顿时的 60fps。
        assertEquals(55, fps)
    }

    @Test
    fun singleFrame_isIdle() {
        val meter = FrameRateMeter()
        meter.record(123_456L)
        assertNull(meter.takeReading())
    }

    @Test
    fun emptyWindow_isIdle() {
        assertNull(FrameRateMeter().takeReading())
    }

    @Test
    fun duplicateTimestamps_doNotDivideByZero() {
        val meter = FrameRateMeter()
        repeat(5) { meter.record(777L) }
        assertNull(meter.takeReading())
    }

    @Test
    fun eachFrameReportedTwice_readsRealRefreshRate() {
        // HyperOS 实测：主窗口每个 vsync 会回调两次，两次的 VSYNC_TIMESTAMP 相同。
        // 去重后 120Hz 必须读成 120，而不是 ~200+。
        val meter = FrameRateMeter()
        val step = FrameRateMeter.NANOS_PER_SECOND / 120L
        var t = 5_000_000_000L
        repeat(61) {
            meter.record(t)
            meter.record(t)
            t += step
        }
        assertEquals(120, meter.takeReading())
    }

    @Test
    fun eachFrameReportedTwice_withJank_readsLower() {
        val meter = FrameRateMeter()
        val step = FrameRateMeter.NANOS_PER_SECOND / 120L
        var t = 1_000L
        // 60 个真实帧，120Hz 节奏；第 20 帧处卡了 40ms。
        for (i in 0 until 60) {
            meter.record(t)
            meter.record(t)
            t += step
            if (i == 19) t += 40_000_000L
        }
        val fps = meter.takeReading()
        // 真实跨度 = 59×8.333ms + 40ms = 531.67ms，59 个间隔 → ≈111fps。
        assertEquals(111, fps)
    }

    @Test
    fun timestampGoingBackwards_restartsWindow() {
        val meter = FrameRateMeter()
        meter.record(1_000_000_000L)
        meter.record(1_016_666_667L)
        // 时钟异常回退：丢弃旧窗口，从这帧重新开始。
        meter.record(500L)
        assertNull(meter.takeReading())
        feed(meter, 500L, hz60Nanos, 21)
        assertEquals(60, meter.takeReading())
    }

    @Test
    fun takeReading_resetsAccumulator() {
        val meter = FrameRateMeter()
        feed(meter, 0L, hz60Nanos, 31)
        assertEquals(60, meter.takeReading())
        assertNull(meter.takeReading())
        // 下一个窗口不受上一窗口的帧数或首帧时间影响。
        feed(meter, 10_000_000_000L, 1_000_000_000L / 30L, 11)
        assertEquals(30, meter.takeReading())
    }

    @Test
    fun readingAfterOnlyOneNewFrame_isIdle() {
        val meter = FrameRateMeter()
        feed(meter, 0L, hz60Nanos, 31)
        assertEquals(60, meter.takeReading())
        meter.record(5_000_000_000L)
        assertNull(meter.takeReading())
    }

    @Test
    fun absurdlyFastTimestamps_areRejected() {
        val meter = FrameRateMeter()
        meter.record(0L)
        meter.record(1L) // 1ns 间隔 → 10^9 fps，超出合理范围
        assertNull(meter.takeReading())
    }

    @Test
    fun formatIdle_isDashes() {
        val out = CharArray(8)
        val len = formatFpsText(IDLE_FPS, out)
        assertEquals("-- FPS", String(out, 0, len))
    }

    @Test
    fun formatNumbers_variableWidth() {
        val out = CharArray(8)
        assertEquals("7 FPS", String(out, 0, formatFpsText(7, out)))
        assertEquals("60 FPS", String(out, 0, formatFpsText(60, out)))
        assertEquals("120 FPS", String(out, 0, formatFpsText(120, out)))
        assertEquals("999 FPS", String(out, 0, formatFpsText(999, out)))
    }

    @Test
    fun formatClampsOutOfRangeValues() {
        val out = CharArray(8)
        assertEquals("999 FPS", String(out, 0, formatFpsText(5000, out)))
        assertEquals("0 FPS", String(out, 0, formatFpsText(0, out)))
    }

    @Test
    fun formatFpsText_handlesIdleAndReasonableRates() {
        val out = CharArray(8)
        assertEquals("-- FPS", String(out, 0, formatFpsText(IDLE_FPS, out)))
        assertEquals("120 FPS", String(out, 0, formatFpsText(120, out)))
    }

    @Test
    fun formatNeverWritesBeyondProvidedBuffer() {
        val out = CharArray(7)
        val len = formatFpsText(999, out)
        assertEquals(7, len)
    }
}
