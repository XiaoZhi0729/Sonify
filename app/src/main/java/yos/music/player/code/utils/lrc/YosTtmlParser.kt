package yos.music.player.code.utils.lrc

import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.core.parser.TTMLParser
import java.util.Locale
import kotlin.math.roundToInt

/**
 * TTML 歌词解析与归一化封装层。
 *
 * 复用 `com.mocharealm.accompanist:lyrics-core` 内置的 [TTMLParser]（原生支持 Apple Music / AMLL
 * 的逐字卡拉OK、背景和声 `x-bg`、对唱分栏 `ttm:agent`、内联与 `itunes:translations` 翻译、
 * `x-roman` 与 `itunes:transliterations` 音译），并在外层补齐四类实战兼容：
 *  1. 宽松识别（去 UTF-8 BOM、支持 `https://` 或省略命名空间的 `<tt>`）；
 *  2. W3C 偏移时间格式（`12.34s` / `1234ms` / `1.5m` / `0.5h`）与 `begin + dur` 自动换算；
 *  3. `<itunes:translations>` 多语言翻译按中文优先筛选，避免多语并存时随机命中；
 *  4. 同步投影出 [LyricEntry] 与 `otherSideForLines`，供状态栏/通知栏/超级岛/车机共用。
 */
object YosTtmlParser {

    private const val TTML_NS_HTTP = "http://www.w3.org/ns/ttml"
    private const val TTML_NS_HTTPS = "https://www.w3.org/ns/ttml"
    private const val FALLBACK_LINE_DURATION_MS = 3_000

    private val ttOpenTagRegex = Regex("<(?:[\\w-]+:)?tt(?=\\s|>)", RegexOption.IGNORE_CASE)
    private val ttCloseTagRegex = Regex("</(?:[\\w-]+:)?tt\\s*>", RegexOption.IGNORE_CASE)
    private val timedElementTagRegex = Regex("<(?:[\\w-]+:)?(?:p|span)\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val timeAttrRegex = Regex(
        "\\b(begin|end|dur)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')",
        RegexOption.IGNORE_CASE,
    )
    private val offsetTimeRegex = Regex(
        "^\\s*(\\d+(?:\\.\\d+)?)\\s*(ms|s|m|h)\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val translationsBlockRegex = Regex(
        "(<(?:[\\w-]+:)?translations\\b[^>]*>)([\\s\\S]*?)(</(?:[\\w-]+:)?translations\\s*>)",
        RegexOption.IGNORE_CASE,
    )
    private val translationElemRegex = Regex(
        "<(?:[\\w-]+:)?translation\\b([^>]*)>[\\s\\S]*?</(?:[\\w-]+:)?translation\\s*>",
        RegexOption.IGNORE_CASE,
    )
    private val xmlLangAttrRegex = Regex(
        "\\b(?:xml:)?lang\\s*=\\s*[\"']([^\"']+)[\"']",
        RegexOption.IGNORE_CASE,
    )

    data class ParsedTtml(
        val syncedLyrics: SyncedLyrics,
        val entries: List<LyricEntry>,
        val otherSideForLines: List<Boolean>,
    )

    /** 快速判断文本是否为 TTML XML（兼容 BOM、https 命名空间与无命名空间的 `<tt>`）。 */
    fun isTtml(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val cleaned = stripBom(raw).trimStart()
        if (!cleaned.startsWith("<")) return false
        if (cleaned.contains(TTML_NS_HTTP, ignoreCase = true) ||
            cleaned.contains(TTML_NS_HTTPS, ignoreCase = true)
        ) {
            return true
        }
        return ttOpenTagRegex.containsMatchIn(cleaned) && ttCloseTagRegex.containsMatchIn(cleaned)
    }

    /**
     * 解析 TTML 文本。非 TTML、格式损坏或无有效歌词行时返回 null（调用方安全降级）。
     */
    fun parse(raw: String): ParsedTtml? {
        if (!isTtml(raw)) return null
        val normalized = normalizeTtml(raw)
        val parsed = runCatching { TTMLParser().parse(normalized) }.getOrNull() ?: return null
        val sanitized = sanitizeSyncedLyrics(parsed)
        if (sanitized.lines.isEmpty()) return null
        val (entries, otherSides) = projectToEntries(sanitized)
        if (entries.isEmpty()) return null
        return ParsedTtml(
            syncedLyrics = sanitized,
            entries = entries,
            otherSideForLines = otherSides,
        )
    }

    internal fun normalizeTtml(raw: String): String {
        var text = stripBom(raw).trim()
        // 1. 命名空间归一：TTMLParser.canParse() 仅检查字面量 http://www.w3.org/ns/ttml
        text = text.replace(TTML_NS_HTTPS, TTML_NS_HTTP, ignoreCase = true)
        if (!text.contains(TTML_NS_HTTP, ignoreCase = true)) {
            ttOpenTagRegex.find(text)?.let { match ->
                text = text.replaceRange(match.range, "${match.value} xmlns=\"$TTML_NS_HTTP\"")
            }
        }
        // 2. 多语言 <itunes:translations> 挑选最佳中文译文
        text = selectPreferredTranslations(text)
        // 3. 规范化 <p> / <span> 上的 W3C 偏移时间格式与 dur 属性
        text = normalizeTimingAttributes(text)
        return text
    }

    private fun stripBom(raw: String): String =
        if (raw.startsWith('\uFEFF')) raw.substring(1) else raw

    private fun selectPreferredTranslations(xml: String): String =
        translationsBlockRegex.replace(xml) { blockMatch ->
            val openTag = blockMatch.groupValues[1]
            val body = blockMatch.groupValues[2]
            val closeTag = blockMatch.groupValues[3]
            val items = translationElemRegex.findAll(body).toList()
            if (items.size <= 1) return@replace blockMatch.value
            val best = items.minByOrNull { match ->
                val attrs = match.groupValues[1]
                val lang = xmlLangAttrRegex.find(attrs)?.groupValues?.get(1)
                translationLangPriority(lang)
            } ?: items.first()
            "$openTag${best.value}$closeTag"
        }

    private fun translationLangPriority(lang: String?): Int {
        val normalized = lang?.trim()?.lowercase(Locale.ROOT)?.replace('_', '-') ?: return 50
        return when {
            normalized == "zh-hans" || normalized == "zh-cn" || normalized == "zh-sg" || normalized == "zh" -> 0
            normalized.startsWith("zh-hans-") -> 1
            normalized == "zh-hant" || normalized == "zh-tw" || normalized == "zh-hk" -> 2
            normalized.startsWith("zh") -> 3
            normalized.startsWith("en") -> 10
            else -> 20
        }
    }

    private fun normalizeTimingAttributes(xml: String): String =
        timedElementTagRegex.replace(xml) { tagMatch ->
            val tag = tagMatch.value
            val attrs = timeAttrRegex.findAll(tag).toList()
            if (attrs.isEmpty()) return@replace tag

            var beginMs: Int? = null
            var hasEnd = false
            var durMs: Int? = null
            var modified = tag

            // 倒序替换保持前文偏移稳定
            for (attr in attrs.asReversed()) {
                val name = attr.groupValues[1].lowercase(Locale.ROOT)
                val quoted = attr.groupValues[2]
                val quoteChar = quoted.firstOrNull() ?: '"'
                val rawValue = attr.groupValues[3].ifEmpty { attr.groupValues[4] }
                val offsetParsed = parseOffsetTimeMs(rawValue)
                when (name) {
                    "begin" -> {
                        beginMs = offsetParsed ?: parseClockTimeMs(rawValue)
                        if (offsetParsed != null) {
                            val formatted = formatClockTime(offsetParsed)
                            modified = modified.replaceRange(
                                attr.range,
                                "${attr.groupValues[1]}=$quoteChar$formatted$quoteChar",
                            )
                        }
                    }

                    "end" -> {
                        hasEnd = true
                        if (offsetParsed != null) {
                            val formatted = formatClockTime(offsetParsed)
                            modified = modified.replaceRange(
                                attr.range,
                                "${attr.groupValues[1]}=$quoteChar$formatted$quoteChar",
                            )
                        }
                    }

                    "dur" -> {
                        durMs = offsetParsed ?: parseClockTimeMs(rawValue)
                    }
                }
            }

            if (!hasEnd && beginMs != null && durMs != null && durMs > 0) {
                val computedEnd = formatClockTime(beginMs + durMs)
                val insertPos = if (modified.endsWith("/>")) modified.length - 2 else modified.length - 1
                modified = modified.substring(0, insertPos) +
                    " end=\"$computedEnd\"" +
                    modified.substring(insertPos)
            }
            modified
        }

    internal fun parseOffsetTimeMs(value: String): Int? {
        val match = offsetTimeRegex.matchEntire(value) ?: return null
        val number = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase(Locale.ROOT)
        val ms = when (unit) {
            "ms" -> number
            "s" -> number * 1_000.0
            "m" -> number * 60_000.0
            "h" -> number * 3_600_000.0
            else -> return null
        }
        return ms.roundToInt().coerceAtLeast(0)
    }

    private fun parseClockTimeMs(value: String): Int? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(':')
        val secPart = parts.lastOrNull() ?: return null
        val secMillis = secPart.toDoubleOrNull()?.times(1_000.0)?.roundToInt() ?: return null
        return when (parts.size) {
            1 -> secMillis
            2 -> {
                val min = parts[0].toIntOrNull() ?: return null
                min * 60_000 + secMillis
            }

            3 -> {
                val hour = parts[0].toIntOrNull() ?: return null
                val min = parts[1].toIntOrNull() ?: return null
                hour * 3_600_000 + min * 60_000 + secMillis
            }

            else -> null
        }
    }

    private fun formatClockTime(totalMs: Int): String {
        val safe = totalMs.coerceAtLeast(0)
        val hours = safe / 3_600_000
        val minutes = (safe % 3_600_000) / 60_000
        val seconds = (safe % 60_000) / 1_000
        val millis = safe % 1_000
        return if (hours > 0) {
            "%02d:%02d:%02d.%03d".format(Locale.ROOT, hours, minutes, seconds, millis)
        } else {
            "%02d:%02d.%03d".format(Locale.ROOT, minutes, seconds, millis)
        }
    }

    private fun sanitizeSyncedLyrics(lyrics: SyncedLyrics): SyncedLyrics {
        val nonEmpty = lyrics.lines.filter { line ->
            when (line) {
                is KaraokeLine -> line.syllables.any { it.content.isNotBlank() }
                is SyncedLine -> line.content.isNotBlank()
                else -> false
            }
        }
        val sorted = nonEmpty.sortedBy { it.start }
        val fixed = sorted.mapIndexed { index, line ->
            val nextStart = sorted.getOrNull(index + 1)?.start
            fixLineTiming(line, nextStart)
        }
        return lyrics.copy(lines = fixed)
    }

    private fun fixLineTiming(line: ISyncedLine, nextStart: Int?): ISyncedLine {
        val resolvedEnd = if (line.end > line.start) {
            line.end
        } else {
            val candidate = nextStart?.takeIf { it > line.start }
            candidate ?: (line.start + FALLBACK_LINE_DURATION_MS)
        }
        return when (line) {
            is KaraokeLine.MainKaraokeLine -> {
                val fixedSyllables = sanitizeSyllables(line.syllables, line.start, resolvedEnd)
                val fixedEnd = maxOf(resolvedEnd, fixedSyllables.lastOrNull()?.end ?: resolvedEnd)
                val fixedBg = line.accompanimentLines?.map { bg ->
                    val bgEnd = if (bg.end > bg.start) bg.end else maxOf(bg.start + 1, fixedEnd)
                    val bgSyllables = sanitizeSyllables(bg.syllables, bg.start, bgEnd)
                    bg.copy(
                        syllables = bgSyllables,
                        end = maxOf(bgEnd, bgSyllables.lastOrNull()?.end ?: bgEnd),
                    )
                }
                line.copy(
                    syllables = fixedSyllables,
                    end = fixedEnd,
                    accompanimentLines = fixedBg,
                )
            }

            is KaraokeLine.AccompanimentKaraokeLine -> {
                val fixedSyllables = sanitizeSyllables(line.syllables, line.start, resolvedEnd)
                line.copy(
                    syllables = fixedSyllables,
                    end = maxOf(resolvedEnd, fixedSyllables.lastOrNull()?.end ?: resolvedEnd),
                )
            }

            is SyncedLine -> line.copy(end = resolvedEnd)
            else -> line
        }
    }

    private fun sanitizeSyllables(
        syllables: List<KaraokeSyllable>,
        lineStart: Int,
        lineEnd: Int,
    ): List<KaraokeSyllable> {
        var cursor = lineStart
        return syllables.map { s ->
            val safeStart = maxOf(s.start, cursor)
            val safeEnd = maxOf(s.end, safeStart)
            cursor = safeEnd
            if (safeStart == s.start && safeEnd == s.end) s
            else s.copy(start = safeStart, end = minOf(safeEnd, maxOf(lineEnd, safeEnd)))
        }
    }

    /**
     * 将完整 [SyncedLyrics] 投影为 [LyricEntry] 列表与对唱标记列表。
     *
     * 投影规则：
     * - 逐字行（[KaraokeLine]）：保留首尾锚点与词间停顿空锚点，[LyricInfoSerializer] 会自动识别并输出逐字 ELRC；
     * - 逐行（[SyncedLine]）：生成 2 元素行级表示，与普通 LRC 语义一致。
     */
    private fun projectToEntries(lyrics: SyncedLyrics): Pair<List<LyricEntry>, List<Boolean>> {
        val entries = ArrayList<LyricEntry>(lyrics.lines.size)
        val otherSides = ArrayList<Boolean>(lyrics.lines.size)
        for (line in lyrics.lines) {
            when (line) {
                is KaraokeLine -> {
                    val mainLyric = ArrayList<Pair<Float, String>>(line.syllables.size + 4)
                    var cursor = line.start.toFloat()
                    mainLyric += cursor to ""
                    for (syllable in line.syllables) {
                        if (syllable.content.isEmpty()) continue
                        val startMs = syllable.start.toFloat()
                        val endMs = maxOf(syllable.end, syllable.start).toFloat()
                        if (startMs > cursor) {
                            // 词间停顿锚点：让 ELRC 序列化与下游消费者知道下一个词的实际起点
                            mainLyric += startMs to ""
                        }
                        mainLyric += endMs to syllable.content
                        cursor = endMs
                    }
                    if (mainLyric.size <= 1) continue
                    val lineEndMs = maxOf(line.end.toFloat(), cursor)
                    mainLyric += lineEndMs to ""
                    val romanization = line.phonetic?.takeIf { it.isNotBlank() }
                        ?: line.syllables
                            .mapNotNull { it.phonetic?.takeIf(String::isNotBlank) }
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(" ")
                    entries += LyricEntry(
                        mainLyric = mainLyric,
                        translation = line.translation?.takeIf { it.isNotBlank() },
                        romanization = romanization,
                    )
                    otherSides += (line.alignment == KaraokeAlignment.End)
                }

                is SyncedLine -> {
                    val text = line.content.trim()
                    if (text.isEmpty()) continue
                    val startMs = line.start.toFloat()
                    entries += LyricEntry(
                        mainLyric = listOf(startMs to "", startMs to text),
                        translation = line.translation?.takeIf { it.isNotBlank() },
                        romanization = line.phonetic?.takeIf { it.isNotBlank() },
                    )
                    otherSides += false
                }
            }
        }
        return entries to otherSides
    }
}
