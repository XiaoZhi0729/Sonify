package yos.music.player.code.usb

import java.util.concurrent.Executor

/** Serializes updates while replacing queued values with the latest requested value. */
internal class LatestValueDispatcher<T : Any>(
    private val executor: Executor,
    private val consume: (T) -> Unit,
) {
    private val lock = Any()
    private var pending: T? = null
    private var scheduled = false

    fun submit(value: T) {
        val shouldSchedule = synchronized(lock) {
            pending = value
            if (scheduled) false else {
                scheduled = true
                true
            }
        }
        if (shouldSchedule) executor.execute(::drain)
    }

    fun clear() {
        synchronized(lock) { pending = null }
    }

    private fun drain() {
        while (true) {
            val next = synchronized(lock) {
                val value = pending
                pending = null
                if (value == null) scheduled = false
                value
            } ?: return
            runCatching { consume(next) }
        }
    }
}
