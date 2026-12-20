package yos.music.player.code.utils.lrc

import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine

const val CAPTION_MASK_TRANSLATION = 1 shl 0
const val CAPTION_MASK_PHONETIC = 1 shl 1
const val CAPTION_MASK_ALL = CAPTION_MASK_TRANSLATION or CAPTION_MASK_PHONETIC

/** 当前歌曲实际拥有的辅助歌词轨（译文 / 音译）。 */
data class LyricCaptionAvailability(
    val hasTranslation: Boolean,
    val hasPhonetic: Boolean,
)

/** 短按智能总开关计算后的新状态。 */
data class LyricCaptionState(
    val showTranslation: Boolean,
    val showPhonetic: Boolean,
    val lastActiveMask: Int,
)

fun captionMaskOf(showTranslation: Boolean, showPhonetic: Boolean): Int =
    (if (showTranslation) CAPTION_MASK_TRANSLATION else 0) or
        (if (showPhonetic) CAPTION_MASK_PHONETIC else 0)

/**
 * 统计当前歌曲是否存在非空译文 / 音译。
 * 与 [resolveSyncedLyrics] 一致：富 TTML 优先，否则检查 [LyricEntry]。
 */
fun resolveCaptionAvailability(
    entries: List<LyricEntry>,
    syncedLyrics: SyncedLyrics? = null,
): LyricCaptionAvailability {
    if (syncedLyrics != null) {
        var hasTranslation = false
        var hasPhonetic = false
        for (line in syncedLyrics.lines) {
            when (line) {
                is KaraokeLine -> {
                    if (!hasTranslation && !line.translation.isNullOrBlank()) hasTranslation = true
                    if (!hasPhonetic && !line.phonetic.isNullOrBlank()) hasPhonetic = true
                }
                is SyncedLine -> {
                    if (!hasTranslation && !line.translation.isNullOrBlank()) hasTranslation = true
                    if (!hasPhonetic && !line.phonetic.isNullOrBlank()) hasPhonetic = true
                }
            }
            if (hasTranslation && hasPhonetic) break
        }
        return LyricCaptionAvailability(hasTranslation = hasTranslation, hasPhonetic = hasPhonetic)
    }

    var hasTranslation = false
    var hasPhonetic = false
    for (entry in entries) {
        if (!hasTranslation && !entry.translation.isNullOrBlank()) hasTranslation = true
        if (!hasPhonetic && !entry.romanization.isNullOrBlank()) hasPhonetic = true
        if (hasTranslation && hasPhonetic) break
    }
    return LyricCaptionAvailability(hasTranslation = hasTranslation, hasPhonetic = hasPhonetic)
}

/**
 * 短按翻译药丸按钮的智能总开关状态转移：
 * - 任一开关已开启：记住当前组合，一键全关；
 * - 两项全关：恢复上次记忆的非空组合（无效或为空时兜底为仅译文）。
 */
fun nextCaptionToggleState(
    showTranslation: Boolean,
    showPhonetic: Boolean,
    lastActiveMask: Int,
): LyricCaptionState {
    val currentMask = captionMaskOf(showTranslation, showPhonetic)
    return if (currentMask != 0) {
        LyricCaptionState(
            showTranslation = false,
            showPhonetic = false,
            lastActiveMask = currentMask,
        )
    } else {
        val restoreMask = (lastActiveMask and CAPTION_MASK_ALL)
            .takeIf { it != 0 } ?: CAPTION_MASK_TRANSLATION
        LyricCaptionState(
            showTranslation = (restoreMask and CAPTION_MASK_TRANSLATION) != 0,
            showPhonetic = (restoreMask and CAPTION_MASK_PHONETIC) != 0,
            lastActiveMask = restoreMask,
        )
    }
}
