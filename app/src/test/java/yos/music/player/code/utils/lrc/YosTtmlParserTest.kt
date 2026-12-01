package yos.music.player.code.utils.lrc

import com.google.gson.JsonParser
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import yos.music.player.code.AudioMetadataUtils
import java.io.File

class YosTtmlParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun detectsTtmlFormatsAndRejectsNonTtml() {
        assertTrue(YosTtmlParser.isTtml("""<tt xmlns="http://www.w3.org/ns/ttml"><body></body></tt>"""))
        assertTrue(YosTtmlParser.isTtml("\uFEFF" + """<?xml version="1.0"?><tt xmlns="https://www.w3.org/ns/ttml"><body></body></tt>"""))
        assertTrue(YosTtmlParser.isTtml("""<tt xml:lang="ja"><body><div><p begin="00:01.000" end="00:02.000">hi</p></div></body></tt>"""))
        assertFalse(YosTtmlParser.isTtml("[00:01.00]Normal LRC line"))
        assertFalse(YosTtmlParser.isTtml("[1000,2000]<0,500,0>KRC"))
        assertFalse(YosTtmlParser.isTtml("Plain text lyric without tags"))
        assertFalse(YosTtmlParser.isTtml(""))
    }

    @Test
    fun parsesAppleMusicWordTimedTtmlWithDuetBackgroundAndTranslations() {
        val ttml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tt xmlns="http://www.w3.org/ns/ttml"
                xmlns:ttm="http://www.w3.org/ns/ttml#metadata"
                xmlns:itunes="http://music.apple.com/lyric-ttml-internal"
                itunes:timing="Word" xml:lang="ja">
              <head>
                <metadata>
                  <ttm:agent type="person" xml:id="v1"/>
                  <ttm:agent type="person" xml:id="v2"/>
                  <itunes:translations>
                    <translation type="subtitle" xml:lang="en">
                      <text for="L1">Hello world (EN)</text>
                    </translation>
                    <translation type="subtitle" xml:lang="zh-Hans">
                      <text for="L1">你好世界<span ttm:role="x-bg">(和声译文)</span></text>
                      <text for="L2">对唱第二句</text>
                    </translation>
                  </itunes:translations>
                  <itunes:transliterations>
                    <transliteration xml:lang="ja-Latn">
                      <text for="L1"><span begin="00:01.000" end="00:01.500">Kon</span><span begin="00:01.700" end="00:02.200">nichiwa</span></text>
                    </transliteration>
                  </itunes:transliterations>
                </metadata>
              </head>
              <body>
                <div>
                  <p begin="00:01.000" end="00:03.000" ttm:agent="v1" itunes:key="L1">
                    <span begin="00:01.000" end="00:01.500">こん</span><span begin="00:01.700" end="00:02.200">にちは</span>
                    <span ttm:role="x-bg"><span begin="00:02.200" end="00:02.900">(Yeah)</span></span>
                  </p>
                  <p begin="00:03.500" end="00:05.000" ttm:agent="v2" itunes:key="L2">
                    <span begin="00:03.500" end="00:04.200">さよ</span><span begin="00:04.200" end="00:05.000">なら</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = YosTtmlParser.parse(ttml)
        assertNotNull(parsed)
        parsed!!

        assertEquals(2, parsed.syncedLyrics.lines.size)
        val first = parsed.syncedLyrics.lines[0] as KaraokeLine.MainKaraokeLine
        val second = parsed.syncedLyrics.lines[1] as KaraokeLine.MainKaraokeLine

        // 优先挑选中文翻译
        assertEquals("你好世界", first.translation)
        assertEquals("对唱第二句", second.translation)
        // 对唱左右分栏
        assertEquals(KaraokeAlignment.Start, first.alignment)
        assertEquals(KaraokeAlignment.End, second.alignment)
        assertEquals(listOf(false, true), parsed.otherSideForLines)
        // 背景和声子行完整保留
        val bgLines = first.accompanimentLines.orEmpty()
        assertEquals(1, bgLines.size)
        val bg = bgLines.single()
        assertTrue(bg.syllables.joinToString("") { it.content }.contains("Yeah"))
        // 音译保留
        assertTrue(
            !first.phonetic.isNullOrBlank() ||
                first.syllables.any { !it.phonetic.isNullOrBlank() },
        )

        // 关闭对唱分栏开关时，主行与和声行都折叠为 Start
        val collapsed = applyDuetAlignment(parsed.syncedLyrics, duetAlignment = false)
        assertEquals(
            listOf(KaraokeAlignment.Start, KaraokeAlignment.Start),
            collapsed.lines.map { (it as KaraokeLine.MainKaraokeLine).alignment },
        )

        // 投影到 LyricEntry 后，外设通道 LyricInfoSerializer 能正常生成 ELRC 与翻译
        val encoded = LyricInfoSerializer.encode(
            songName = "Test",
            artist = "Tester",
            album = null,
            songId = "local-1",
            entries = parsed.entries,
        )
        assertNotNull(encoded)
        val json = JsonParser.parseString(encoded).asJsonObject
        assertTrue(json.get("lyric").asString.contains("[00:01.000]こんにちは"))
        assertTrue(json.get("rawLyric").asString.contains("<00:01.000>こん"))
        assertTrue(json.get("rawLyric").asString.contains("<00:01.700>にちは"))
        assertTrue(json.get("translationLyric").asString.contains("[00:01.000]你好世界"))
    }

    @Test
    fun parsesAmllInlineTranslationAndRomanization() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div>
                  <p begin="00:05.000" end="00:08.000" ttm:agent="v1">
                    <span begin="00:05.000" end="00:06.000">夢</span><span begin="00:06.000" end="00:07.500">ならば</span>
                    <span ttm:role="x-translation" xml:lang="zh-CN">如果那是梦</span>
                    <span ttm:role="x-roman">yume naraba</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = YosTtmlParser.parse(ttml)
        assertNotNull(parsed)
        parsed!!

        val line = parsed.syncedLyrics.lines.single() as KaraokeLine.MainKaraokeLine
        assertEquals("如果那是梦", line.translation)
        assertEquals("yume naraba", line.phonetic)
        assertEquals("如果那是梦", parsed.entries.single().translation)
        assertEquals("yume naraba", parsed.entries.single().romanization)
    }

    @Test
    fun normalizesW3cOffsetTimesAndDurAttribute() {
        val ttml = """
            <tt xml:lang="en">
              <body>
                <div>
                  <p begin="1.5s" dur="2.5s">Line one</p>
                  <p begin="5000ms" end="7500ms">Line two</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = YosTtmlParser.parse(ttml)
        assertNotNull(parsed)
        parsed!!

        assertEquals(2, parsed.syncedLyrics.lines.size)
        val first = parsed.syncedLyrics.lines[0] as SyncedLine
        val second = parsed.syncedLyrics.lines[1] as SyncedLine
        assertEquals(1500, first.start)
        assertEquals(4000, first.end)
        assertEquals("Line one", first.content)
        assertEquals(5000, second.start)
        assertEquals(7500, second.end)
        assertEquals("Line two", second.content)
    }

    @Test
    fun brokenOrEmptyTtmlReturnsNullSafely() {
        assertNull(YosTtmlParser.parse("<tt xmlns=\"http://www.w3.org/ns/ttml\"><body></body></tt>"))
        assertNull(YosTtmlParser.parse("<tt>unclosed"))
        assertNull(YosTtmlParser.parse("not xml at all"))
    }

    @Test
    fun sidecarFilePriorityPrefersTtmlOverLrc() {
        val dir = tempFolder.newFolder("music")
        val audio = File(dir, "song.flac").apply { writeText("audio") }
        val lrc = File(dir, "song.lrc").apply { writeText("[00:01.00]lrc") }
        assertEquals(lrc.absolutePath, AudioMetadataUtils.findSidecarLyricFile(audio.absolutePath)?.absolutePath)

        val ttml = File(dir, "song.ttml").apply { writeText("<tt><body></body></tt>") }
        assertEquals(ttml.absolutePath, AudioMetadataUtils.findSidecarLyricFile(audio.absolutePath)?.absolutePath)
    }

    @Test
    fun renderKeyAndBuildSyncedLyricsRespectShowPhonetic() {
        val k1 = lyricRenderKey("m1", 360f, 18, 1f, 10, 1f, "800", false, "", true, showPhonetic = false, hasRichSyncedLyrics = false)
        val k2 = lyricRenderKey("m1", 360f, 18, 1f, 10, 1f, "800", false, "", true, showPhonetic = true, hasRichSyncedLyrics = false)
        val k3 = lyricRenderKey("m1", 360f, 18, 1f, 10, 1f, "800", false, "", true, showPhonetic = false, hasRichSyncedLyrics = true)
        assertNotEquals(k1, k2)
        assertNotEquals(k1, k3)

        val entry = LyricEntry(
            mainLyric = listOf(1000f to "", 2000f to "夢", 2000f to ""),
            translation = "梦",
            romanization = "yume",
        )
        val withPhonetic = buildSyncedLyrics(listOf(entry), emptyList(), showPhonetic = true).lines.single()
            as KaraokeLine.MainKaraokeLine
        assertEquals("梦", withPhonetic.translation)
        assertEquals("yume", withPhonetic.phonetic)
    }
}
