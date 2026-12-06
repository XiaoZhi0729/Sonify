package yos.music.player.ui.widgets.lyricshare

import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** 默认字符数上限：放宽至 240 字，兼顾长句与海报排版美感。 */
internal const val LyricsShareCharLimit = 240

/** 默认最多可选行数：支持跨行跳选最多 10 行。 */
internal const val LyricsShareLineLimit = 10

internal data class ShareableLyricLine(
    val text: String,
    val translation: String? = null,
    val phonetic: String? = null,
    val startMs: Int = 0,
    val endMs: Int = 0,
)

internal enum class LyricsShareImageFormat(
    val extension: String,
    val mimeType: String,
) {
    PNG("png", "image/png"),
    ULTRA_HDR_JPEG("jpg", "image/jpeg"),
}

internal enum class LyricsShareLimitReason {
    CHAR_LIMIT,
    LINE_LIMIT,
}

internal sealed interface LyricsShareTapResult {
    data class Updated(val selectedIndices: Set<Int>) : LyricsShareTapResult
    data class RequiresReplace(val targetIndex: Int, val reason: LyricsShareLimitReason) : LyricsShareTapResult
}

internal fun ISyncedLine.shareText(): String = when (this) {
    is KaraokeLine -> syllables.joinToString(separator = "") { it.content }
    is SyncedLine -> content
    else -> ""
}

internal fun ISyncedLine.shareTranslation(): String? = when (this) {
    is KaraokeLine -> translation
    is SyncedLine -> translation
    else -> null
}

internal fun ISyncedLine.sharePhonetic(): String? = when (this) {
    is KaraokeLine -> phonetic
    is SyncedLine -> phonetic
    else -> null
}

internal fun ISyncedLine.toShareableLyricLine(): ShareableLyricLine = ShareableLyricLine(
    text = shareText(),
    translation = shareTranslation(),
    phonetic = sharePhonetic(),
    startMs = start,
    endMs = end,
)

/** 统计已选歌词行的总字符数（行间按 1 个换行符计入）。 */
internal fun selectedCharacterCountFromModels(
    lines: List<ShareableLyricLine>,
    selectedIndices: Set<Int>,
): Int {
    if (selectedIndices.isEmpty()) return 0
    val valid = selectedIndices.filter { it in lines.indices }.sorted()
    if (valid.isEmpty()) return 0
    var total = 0
    valid.forEachIndexed { idx, lineIndex ->
        if (idx > 0) total += 1
        total += lines[lineIndex].text.trim().length
    }
    return total
}

internal fun selectedCharacterCount(
    lines: List<ISyncedLine>,
    selectedIndices: Set<Int>,
): Int = selectedCharacterCountFromModels(lines.map { it.toShareableLyricLine() }, selectedIndices)

/** 判断点击/追加 [targetIndex] 后是否满足字符数与行数上限（用于列表亮态/灰态判断）。 */
internal fun canSelectLineFromModels(
    lines: List<ShareableLyricLine>,
    selectedIndices: Set<Int>,
    targetIndex: Int,
    charLimit: Int = LyricsShareCharLimit,
    lineLimit: Int = LyricsShareLineLimit,
): Boolean {
    if (targetIndex !in lines.indices) return false
    if (targetIndex in selectedIndices) return true
    if (selectedIndices.isEmpty()) return true
    val next = selectedIndices + targetIndex
    return next.size <= lineLimit && selectedCharacterCountFromModels(lines, next) <= charLimit
}

internal fun canSelectLine(
    lines: List<ISyncedLine>,
    selectedIndices: Set<Int>,
    targetIndex: Int,
    charLimit: Int = LyricsShareCharLimit,
    lineLimit: Int = LyricsShareLineLimit,
): Boolean = canSelectLineFromModels(lines.map { it.toShareableLyricLine() }, selectedIndices, targetIndex, charLimit, lineLimit)

/**
 * 自由跳行点选规则：
 * - 点击已选行：多于 1 行时取消该行；仅剩 1 行时保留不清空；
 * - 点击未选行：在行数与字符数上限内直接加入（支持跳行多选）；超出上限则返回 [LyricsShareTapResult.RequiresReplace]
 *   供 UI 弹出 Apple 风格「替换所选内容」确认弹窗。
 */
internal fun resolveSelectionTapFromModels(
    lines: List<ShareableLyricLine>,
    selectedIndices: Set<Int>,
    targetIndex: Int,
    charLimit: Int = LyricsShareCharLimit,
    lineLimit: Int = LyricsShareLineLimit,
): LyricsShareTapResult {
    if (targetIndex !in lines.indices) return LyricsShareTapResult.Updated(selectedIndices)
    if (targetIndex in selectedIndices) {
        return if (selectedIndices.size > 1) {
            LyricsShareTapResult.Updated(selectedIndices - targetIndex)
        } else {
            LyricsShareTapResult.Updated(selectedIndices)
        }
    }
    if (selectedIndices.isEmpty()) {
        return LyricsShareTapResult.Updated(setOf(targetIndex))
    }
    val next = selectedIndices + targetIndex
    if (next.size > lineLimit) {
        return LyricsShareTapResult.RequiresReplace(targetIndex, LyricsShareLimitReason.LINE_LIMIT)
    }
    if (selectedCharacterCountFromModels(lines, next) > charLimit) {
        return LyricsShareTapResult.RequiresReplace(targetIndex, LyricsShareLimitReason.CHAR_LIMIT)
    }
    return LyricsShareTapResult.Updated(next)
}

internal fun resolveSelectionTap(
    lines: List<ISyncedLine>,
    selectedIndices: Set<Int>,
    targetIndex: Int,
    charLimit: Int = LyricsShareCharLimit,
    lineLimit: Int = LyricsShareLineLimit,
): LyricsShareTapResult = resolveSelectionTapFromModels(lines.map { it.toShareableLyricLine() }, selectedIndices, targetIndex, charLimit, lineLimit)

/** 长按另一行时的快捷连续扩展：从最近锚点向 [targetIndex] 依次补齐，直到触达上限。 */
internal fun extendSelectionRangeFromModels(
    lines: List<ShareableLyricLine>,
    selectedIndices: Set<Int>,
    targetIndex: Int,
    charLimit: Int = LyricsShareCharLimit,
    lineLimit: Int = LyricsShareLineLimit,
): Set<Int> {
    if (targetIndex !in lines.indices || targetIndex in selectedIndices) return selectedIndices
    val anchor = selectedIndices.minWithOrNull(
        compareBy<Int> { abs(it.toLong() - targetIndex) }.thenBy { it }
    ) ?: return setOf(targetIndex)
    val range = if (anchor < targetIndex) anchor..targetIndex else anchor downTo targetIndex
    val result = selectedIndices.toMutableSet()
    for (idx in range) {
        if (idx in result) continue
        if (result.size >= lineLimit) break
        val candidate = result + idx
        if (selectedCharacterCountFromModels(lines, candidate) > charLimit) break
        result.add(idx)
    }
    return result
}

internal fun extendSelectionRange(
    lines: List<ISyncedLine>,
    selectedIndices: Set<Int>,
    targetIndex: Int,
    charLimit: Int = LyricsShareCharLimit,
    lineLimit: Int = LyricsShareLineLimit,
): Set<Int> = extendSelectionRangeFromModels(lines.map { it.toShareableLyricLine() }, selectedIndices, targetIndex, charLimit, lineLimit)

internal fun buildSharePlainTextFromModels(
    selectedLines: List<ShareableLyricLine>,
    title: String,
    artist: String,
    includeTranslation: Boolean,
): String {
    val body = buildString {
        selectedLines.forEachIndexed { idx, line ->
            val text = line.text.trim()
            if (text.isBlank()) return@forEachIndexed
            if (idx > 0) append('\n')
            append(text)
            if (includeTranslation) {
                line.translation?.trim()?.takeIf { it.isNotEmpty() }?.let { trans ->
                    append('\n')
                    append(trans)
                }
            }
        }
    }
    val cleanTitle = title.trim()
    val cleanArtist = artist.trim()
    val attribution = when {
        cleanTitle.isNotEmpty() && cleanArtist.isNotEmpty() -> "——《$cleanTitle》$cleanArtist"
        cleanTitle.isNotEmpty() -> "——《$cleanTitle》"
        cleanArtist.isNotEmpty() -> "—— $cleanArtist"
        else -> ""
    }
    return if (attribution.isNotEmpty() && body.isNotEmpty()) "$body\n\n$attribution" else body
}

internal fun buildSharePlainText(
    selectedLines: List<ISyncedLine>,
    title: String,
    artist: String,
    includeTranslation: Boolean,
): String = buildSharePlainTextFromModels(selectedLines.map { it.toShareableLyricLine() }, title, artist, includeTranslation)

/** 保持 360dp 逻辑宽度，通过导出像素密度切换 1080px / 2160px，确保折行 100% 一致。 */
internal fun lyricsShareExportWidth(highResolution: Boolean): Int = if (highResolution) 2160 else 1080
internal fun lyricsShareExportDensity(highResolution: Boolean): Float = if (highResolution) 6f else 3f

internal fun lyricsShareImageFormat(ultraHdr: Boolean, sdkInt: Int): LyricsShareImageFormat =
    if (ultraHdr && sdkInt >= 34) LyricsShareImageFormat.ULTRA_HDR_JPEG else LyricsShareImageFormat.PNG

internal fun <T> lyricsShareInitialScrollIndex(lines: List<T>, initialLine: T): Int =
    lines.indexOfFirst { it === initialLine }.takeIf { it >= 0 }
        ?: lines.indexOf(initialLine).takeIf { it >= 0 }
        ?: 0

/** 按实时播放时间定位当前或最接近的非空歌词行索引。 */
internal fun lyricsShareLineIndexAtPosition(
    lines: List<ShareableLyricLine>,
    positionMs: Int,
): Int? {
    var closestIdx: Int? = null
    var closestDistance = Long.MAX_VALUE
    val position = positionMs.toLong()
    for (i in lines.indices) {
        val line = lines[i]
        if (line.text.isBlank()) continue
        val start = line.startMs.toLong()
        val end = line.endMs.toLong().coerceAtLeast(start)
        val distance = when {
            position < start -> start - position + 1L
            position >= end -> position - end + 1L
            else -> 0L
        }
        val closestStart = closestIdx?.let { lines[it].startMs.toLong() } ?: Long.MIN_VALUE
        if (distance < closestDistance ||
            (distance == 0L && closestDistance == 0L && start <= position && start > closestStart)
        ) {
            closestIdx = i
            closestDistance = distance
        }
    }
    return closestIdx
}

/** 按实时播放时间定位当前或最接近的非空歌词行（供「更多」菜单入口调用）。 */
internal fun lyricsShareLineAtPosition(lyrics: SyncedLyrics, positionMs: Int): ISyncedLine? {
    val models = lyrics.lines.map { it.toShareableLyricLine() }
    val idx = lyricsShareLineIndexAtPosition(models, positionMs) ?: return null
    return lyrics.lines.getOrNull(idx)
}

/** 将自然分辨率导出的卡片完整等比缩放入预览视口，不裁切不滚动。 */
internal fun lyricsSharePreviewScale(
    availableWidth: Int,
    posterWidth: Int,
    availableHeight: Int = Int.MAX_VALUE,
    posterHeight: Int = 1,
): Float = minOf(
    availableWidth.coerceAtLeast(0).toFloat() / posterWidth.coerceAtLeast(1),
    availableHeight.coerceAtLeast(0).toFloat() / posterHeight.coerceAtLeast(1),
    1f,
)

internal fun lyricsSharePreviewSize(posterDimension: Int, scale: Float): Int =
    ceil(posterDimension.coerceAtLeast(0) * scale.toDouble()).toInt()

internal fun lyricsShareFontScale(scale: Float): Float =
    if (scale.isFinite()) scale.coerceIn(0.8f, 1.2f) else 1f

/** 无显式文字遮罩时的兜底 Ultra HDR 亮度映射：提取纯白高光歌词像素，排除顶部与底带。 */
internal fun lyricsShareHdrGainmapIntensity(
    red: Int,
    green: Int,
    blue: Int,
    y: Int,
    height: Int,
): Int {
    if (height <= 0) return 0
    val verticalFraction = y.toFloat() / height
    if (y < 64 || verticalFraction >= 0.86f) return 0
    val neutral = minOf(red, green, blue).coerceIn(0, 255) / 255f
    val coverage = ((neutral - 0.76f) / 0.23f).coerceIn(0f, 1f)
    return (coverage * 255f).roundToInt()
}
