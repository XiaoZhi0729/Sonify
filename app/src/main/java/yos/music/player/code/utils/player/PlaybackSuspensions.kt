package yos.music.player.code.utils.player

/** Independent owners cannot accidentally release another feature's playback restriction. */
internal class PlaybackSuspensions {
    private val reasons = mutableSetOf<String>()
    val suspended: Boolean get() = reasons.isNotEmpty()
    fun add(reason: String): Boolean = reasons.add(reason)
    fun remove(reason: String): Boolean = reasons.remove(reason)
    fun clear() = reasons.clear()
}
