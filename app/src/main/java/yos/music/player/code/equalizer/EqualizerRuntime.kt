package yos.music.player.code.equalizer

import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Published once per edit; playback threads never touch Compose or persistent storage. */
object EqualizerRuntime {
    private val current = AtomicReference(EqualizerConfiguration())
    private val changes = AtomicLong(0L)
    @Volatile private var changedAtNanos = 0L
    private val mutableSampleRate = MutableStateFlow(48_000)
    val sampleRate: StateFlow<Int> = mutableSampleRate.asStateFlow()
    val revision: Long get() = changes.get()

    fun snapshot(): EqualizerConfiguration = current.get()

    fun publish(configuration: EqualizerConfiguration) {
        val next = configuration.sanitized()
        val previous = current.getAndSet(next)
        // Editing a disabled curve or changing preset metadata does not invalidate a standby deck.
        val wasBypassed = !previous.enabled || previous.isFlat
        val isBypassed = !next.enabled || next.isFlat
        if ((wasBypassed && isBypassed) || previous == next) return
        changedAtNanos = System.nanoTime()
        changes.incrementAndGet()
    }

    fun isStable(): Boolean = System.nanoTime() - changedAtNanos >= 250_000_000L

    fun updateSampleRate(value: Int) {
        if (value > 0) mutableSampleRate.value = value
    }
}
