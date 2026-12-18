package yos.music.player.code.utils.player

/** A prepared, silent AudioTrack can still contain PCM rendered with an older EQ. */
internal enum class EqualizerPrefetchAction { KEEP, DISCARD, WAIT, PREPARE }

internal fun equalizerPrefetchAction(
    preparedRevision: Long?,
    currentRevision: Long,
    stable: Boolean,
    audible: Boolean,
): EqualizerPrefetchAction = when {
    // Once mixing starts, never flush an audible deck to update an effect.
    audible -> EqualizerPrefetchAction.KEEP
    preparedRevision != null -> if (preparedRevision == currentRevision) {
        EqualizerPrefetchAction.KEEP
    } else {
        EqualizerPrefetchAction.DISCARD
    }
    stable -> EqualizerPrefetchAction.PREPARE
    else -> EqualizerPrefetchAction.WAIT
}
