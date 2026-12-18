package yos.music.player.code.fps

import kotlin.math.roundToLong

/**
 * 帧率 HUD 的读数与格式化：纯 Kotlin，不依赖 Android，方便单元测试。
 *
 * 设计约束（性能）：[record] 与 [takeReading] 只做整数加法和一次除法，不分配对象、
 * 不写日志、不触发任何回调；调用方保证在同一个线程上调用。
 */

/** HUD 的空闲读数：画面没有在渲染新帧时显示 `-- FPS`。 */
internal const val IDLE_FPS = -1

/** 帧率上限：只用于挡住异常时间戳算出的离谱读数，正常刷新率（24..240Hz）远低于它。 */
private const val MAX_REASONABLE_FPS = 999

/** 采样窗口内帧间隔的帧率累加器。 */
internal class FrameRateMeter {

    private var frameCount = 0
    private var firstTimestampNanos = 0L
    private var lastTimestampNanos = 0L

    /**
     * 记录一帧的时间戳（单调时钟，纳秒）。
     *
     * - 同一时间戳连续到达：视为**同一帧被重复上报**，忽略。真机（HyperOS）实测每个
     *   窗口帧会触发两次回调、且两次的 VSYNC_TIMESTAMP 完全相同；不去重会把读数放大
     *   近一倍（120Hz 报成 200+）。一个 vsync 只可能呈现一帧，所以时间戳相同就是同一帧。
     * - 时间戳回退（时钟异常或迟到的旧帧）：丢弃本窗口并把这帧当作新窗口的第一帧，
     *   避免算出负间隔或把坏数据带进下一个窗口。
     */
    fun record(timestampNanos: Long) {
        if (frameCount == 0) {
            firstTimestampNanos = timestampNanos
            lastTimestampNanos = timestampNanos
            frameCount = 1
            return
        }
        if (timestampNanos == lastTimestampNanos) return
        if (timestampNanos < lastTimestampNanos) {
            firstTimestampNanos = timestampNanos
            lastTimestampNanos = timestampNanos
            frameCount = 1
            return
        }
        lastTimestampNanos = timestampNanos
        frameCount++
    }

    /**
     * 返回本窗口的整数帧率并清空累加器。
     *
     * 帧率 = (帧数 - 1) × 1e9 / (末帧时间 - 首帧时间)：这是窗口内相邻帧实际间隔的
     * 倒数，窗口里夹进一个长卡顿会直接拉低读数，而不是被帧数“平均”掉。
     * 不足两帧、时间差非正或读数超出合理范围时返回 null（视为空闲）。
     */
    fun takeReading(): Int? {
        val count = frameCount
        val first = firstTimestampNanos
        val last = lastTimestampNanos
        frameCount = 0
        if (count < 2) return null
        val elapsedNanos = last - first
        if (elapsedNanos <= 0L) return null
        val fps = ((count - 1).toDouble() * NANOS_PER_SECOND / elapsedNanos.toDouble()).roundToLong()
        return if (fps in 1..MAX_REASONABLE_FPS.toLong()) fps.toInt() else null
    }

    companion object {
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}

/**
 * 把帧率写成定长字符缓冲，返回写入的字符数；不创建 String、不分配对象。
 * `fps < 0` 写成 `-- FPS`；其余钳到 0..999，保证不超过最宽样本 `999 FPS`（7 个字符）。
 */
internal fun formatFpsText(fps: Int, out: CharArray): Int {
    var index = 0
    if (fps < 0) {
        out[index++] = '-'
        out[index++] = '-'
    } else {
        val value = fps.coerceAtMost(MAX_REASONABLE_FPS)
        if (value >= 100) out[index++] = '0' + value / 100
        if (value >= 10) out[index++] = '0' + (value / 10) % 10
        out[index++] = '0' + value % 10
    }
    out[index++] = ' '
    out[index++] = 'F'
    out[index++] = 'P'
    out[index++] = 'S'
    return index
}
