// Adapted from MeiloX 2.0.1 (GPL-3.0), TenBandEqualizer.kt.
// https://github.com/NEORUAA/MeiloX — original presets and RBJ peaking EQ design.
package yos.music.player.code.equalizer

import java.util.Collections
import kotlin.math.abs

object EqualizerBands {
    val frequenciesHz: List<Double> = listOf(31.25, 62.5, 125.0, 250.0, 500.0, 1_000.0, 2_000.0, 4_000.0, 8_000.0, 16_000.0)
}

data class EqualizerConfiguration(
    val enabled: Boolean = false,
    val preampDb: Float = 0f,
    val gainsDb: List<Float> = List(10) { 0f },
) {
    val isFlat: Boolean
        get() = abs(preampDb) < 0.0001f && gainsDb.size == 10 && gainsDb.all { abs(it) < 0.0001f }

    /** A detached, finite snapshot: callers cannot mutate the audio thread's gains list. */
    fun sanitized(): EqualizerConfiguration = copy(
        preampDb = if (preampDb.isFinite()) preampDb.coerceIn(-12f, 6f) else 0f,
        gainsDb = Collections.unmodifiableList(
            if (gainsDb.size == 10) {
                gainsDb.map { if (it.isFinite()) it.coerceIn(-12f, 12f) else 0f }
            } else List(10) { 0f },
        ),
    )
}

enum class EqualizerPreset(val id: String, val preampDb: Float, val gainsDb: List<Float>) {
    Flat("flat", 0f, listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    Acoustic("acoustic", -4f, listOf(4f, 3f, 2f, 1f, 0f, 1f, 2f, 3f, 4f, 3f)),
    BassBoost("bass_boost", -6f, listOf(7f, 6f, 5f, 3f, 1f, 0f, 0f, 0f, 0f, 0f)),
    Classical("classical", -4f, listOf(5f, 4f, 3f, 0f, -2f, -2f, 0f, 3f, 4f, 5f)),
    Dance("dance", -6f, listOf(6f, 5f, 2f, 0f, 0f, -3f, -4f, -4f, 0f, 0f)),
    Electronic("electronic", -5f, listOf(5f, 4f, 1f, 0f, -2f, 2f, 1f, 2f, 5f, 6f)),
    HipHop("hip_hop", -5f, listOf(6f, 5f, 2f, 3f, -1f, -1f, 2f, -1f, 2f, 3f)),
    Jazz("jazz", -4f, listOf(4f, 3f, 2f, 2f, -2f, -2f, 0f, 2f, 3f, 4f)),
    Pop("pop", -5f, listOf(-1f, 2f, 4f, 5f, 2f, -2f, -2f, -2f, -1f, -1f)),
    Rock("rock", -5f, listOf(5f, 3f, -1f, -3f, -2f, 1f, 3f, 5f, 5f, 5f)),
    SpokenWord("spoken_word", -3f, listOf(-6f, -5f, -3f, 0f, 3f, 5f, 5f, 3f, 0f, -2f)),
    TrebleBoost("treble_boost", -6f, listOf(0f, 0f, 0f, 0f, 0f, 1f, 3f, 5f, 6f, 7f)),
    Vocal("vocal", -4f, listOf(-2f, -3f, -3f, 1f, 4f, 5f, 4f, 2f, 0f, -2f)),
    Custom("custom", 0f, List(10) { 0f }),
}
