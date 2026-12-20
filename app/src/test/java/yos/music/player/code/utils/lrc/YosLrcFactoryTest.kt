package yos.music.player.code.utils.lrc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.objects.MediaViewModelObject
import java.util.Base64

class YosLrcFactoryTest {
    private val factory = YosLrcFactory()

    @Test
    fun sameTimestampLrcKeepsInlineTranslation() {
        val entries = factory.formatLrcEntries("[00:01.00]Hello\n[00:01.00]你好")

        assertEquals(1, entries.size)
        assertEquals("Hello", entries.single().mainLyric.joinToString("") { it.second })
        assertEquals("你好", entries.single().translation)
    }

    @Test
    fun separateTranslationLrcIsMatchedByTimestamp() {
        val entries = factory.formatLrcEntries(
            "[00:01.00]Hello\n[00:03.00]World",
            "[00:01.20]你好\n[00:03.10]世界"
        )

        assertEquals(listOf("你好", "世界"), entries.map { it.translation })
    }

    @Test
    fun unicodeEscapedTranslationIsDecodedBeforeRendering() {
        val entry = factory.formatLrcEntries(
            "[00:01.00]If you",
            "[00:01.00]\\U82E5\\U4F60"
        ).single()

        assertEquals("若你", entry.translation)
    }

    @Test
    fun singleLanguageLrcHasNoSyntheticTranslation() {
        val entry = factory.formatLrcEntries("[00:01.00]Hello").single()

        assertNull(entry.translation)
        assertEquals("Hello", entry.mainLyric.joinToString("") { it.second })
    }

    @Test
    fun krcKeepsWordTimingWhenTranslationHasWholeSecondTimestamp() {
        val entry = factory.formatKrcEntries(
            "[1000,2000]<0,500,0>H<500,500,0>i",
            "[00:01]你好"
        ).single()

        assertEquals("你好", entry.translation)
        assertTrue(entry.mainLyric.map { it.first }.distinct().size > 2)
    }

    @Test
    fun embeddedTranslationsSkipOriginalSingerMetadataRows() {
        val languageJson = """
            {"content":[{"language":0,"lyricContent":[["译文一"],["译文二"]]}]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            """
                [language:$encoded]
                [0,500]原曲歌手：歌手名
                [1000,1000]<0,500,0>First<500,500,0>line
                [3000,1000]<0,500,0>Second<500,500,0>line
            """.trimIndent()
        )

        assertEquals(listOf("Firstline", "Secondline"), entries.map { it.mainLyric.joinToString("") { pair -> pair.second } })
        assertEquals(listOf("译文一", "译文二"), entries.map { it.translation })
    }

    @Test
    fun emptyEmbeddedTranslationSlotDoesNotShiftLaterLines() {
        val languageJson = """{"content":[{"language":0,"lyricContent":[["译文一"],[],["译文三"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            """
                [language:$encoded]
                [1000,1000]<0,500,0>First<500,500,0>line
                [3000,1000]<0,500,0>Middle<500,500,0>line
                [5000,1000]<0,500,0>Third<500,500,0>line
            """.trimIndent()
        )

        assertEquals(listOf("译文一", null, "译文三"), entries.map { it.translation })
    }

    @Test
    fun krcEndMarkerIsNotUsedAsTranslation() {
        val entry = factory.formatKrcEntries(
            "[1000,2000]<0,500,0>H<500,500,0>i"
        ).single()

        assertNull(entry.translation)
        assertEquals("Hi", entry.mainLyric.joinToString("") { it.second })
        assertEquals(3000f, entry.mainLyric.last().first, 0.0f)
    }

    @Test
    fun krcLanguagePayloadProvidesTranslation() {
        val languageJson = """
            {"content":[
              {"language":0,"lyricContent":[["你好"]]},
              {"language":1,"lyricContent":[["ni","hao"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>H<500,500,0>i"
        )

        assertEquals("你好", entries.single().translation)
    }

    @Test
    fun krcLanguagePayloadProvidesRomanization() {
        val languageJson = """
            {"content":[
              {"language":0,"lyricContent":[["你好"]]},
              {"language":1,"lyricContent":[["ni","hao"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entry = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>H<500,500,0>i"
        ).single()

        assertEquals("你好", entry.translation)
        assertEquals("ni hao", entry.romanization)
    }

    @Test
    fun singleElementRomanizationRowIsNotTreatedAsTranslation() {
        // language=1 即便整行只有一段文本，也归罗马音、不得当翻译（守住既有语义）
        val languageJson = """{"content":[{"language":1,"lyricContent":[["若你"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entry = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>H"
        ).single()

        assertNull(entry.translation)
        assertEquals("若你", entry.romanization)
    }

    @Test
    fun krcLanguagePayloadAllowsFieldsAfterLyricContent() {
        val languageJson = """
            {"content":[{"language":0,"lyricContent":[["你好"]],"extra":true}]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entry = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>H"
        ).single()

        assertEquals("你好", entry.translation)
    }

    @Test
    fun romanizationPayloadIsNotShownAsTranslation() {
        val languageJson = """{"content":[{"language":1,"lyricContent":[["若你"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entry = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>H"
        ).single()

        assertNull(entry.translation)
    }

    @Test
    fun explicitTranslationTakesPriorityOverEmbeddedKrcTranslation() {
        val languageJson = """{"content":[{"language":0,"lyricContent":[["内嵌译文"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>H<500,500,0>i",
            "[00:01.00]显式译文"
        )

        assertEquals("显式译文", entries.single().translation)
    }

    @Test
    fun malformedLanguagePayloadDegradesWithoutDroppingKrc() {
        val entries = factory.formatKrcEntries(
            "[language:not-valid-base64]\n[1000,2000]<0,500,0>H"
        )

        assertTrue(entries.isNotEmpty())
        assertNull(entries.single().translation)
    }

    @Test
    fun romajiEntryWithSameLanguageStillClassifiesByStructure() {
        // 《Precious My Heroes》(fox capture plan) 实测结构：罗马音与翻译都是
        // language=0，且罗马音条目在前。按结构分类：多元素行=罗马音，单元素行=翻译。
        val languageJson = """
            {"content":[
              {"language":0,"lyricContent":[["fo","x cap"],["ture"]]},
              {"language":0,"lyricContent":[["译文一"],["译文二"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            """
                [language:$encoded]
                [1000,1000]<0,500,0>First<500,500,0>line
                [3000,1000]<0,500,0>Second<500,500,0>line
            """.trimIndent()
        )

        assertEquals(listOf("译文一", "译文二"), entries.map { it.translation })
        assertEquals(listOf("fo x cap", "ture"), entries.map { it.romanization })
    }

    @Test
    fun translationEntryWithNonZeroLanguageIsStillExtracted() {
        // 恋してる自分すら愛せるんだ 的形态：翻译条目 language=2（非 0 非 1），
        // 罗马音条目 language=1。旧逻辑要求翻译 language==0 → 整条翻译被排除，
        // 只剩罗马音上屏。结构分类下 language 非 0 不再是翻译的排除条件。
        val languageJson = """
            {"content":[
              {"language":1,"lyricContent":[["koi","shi"],["te","ru"]]},
              {"language":2,"lyricContent":[["译文一"],["译文二"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            """
                [language:$encoded]
                [1000,1000]<0,500,0>First<500,500,0>line
                [3000,1000]<0,500,0>Second<500,500,0>line
            """.trimIndent()
        )

        assertEquals(listOf("译文一", "译文二"), entries.map { it.translation })
        assertEquals(listOf("koi shi", "te ru"), entries.map { it.romanization })
    }

    @Test
    fun translationEntryWithoutLanguageFieldIsStillExtracted() {
        // 翻译条目缺 language 字段：旧逻辑 language==0 对 null 不成立 → 翻译被排除。
        // 结构分类：单元素非空即翻译，与 language 是否缺失无关。
        val languageJson = """
            {"content":[
              {"lyricContent":[["译文一"]]},
              {"language":1,"lyricContent":[["ni","hao"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entry = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>H<500,500,0>i"
        ).single()

        assertEquals("译文一", entry.translation)
        assertEquals("ni hao", entry.romanization)
    }

    @Test
    fun extractTranslationLrcSynthesizesTimestampsFromKrcRows() {
        // 候选回退场景：把候选 KRC 的内嵌翻译合成带时间戳的 LRC，供跨候选合并
        val languageJson = """
            {"content":[
              {"language":1,"lyricContent":[["koi","shi"],["te","ru"]]},
              {"language":2,"lyricContent":[["译文一"],["译文二"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val lrc = factory.extractTranslationLrcFromKrc(
            """
                [language:$encoded]
                [1000,1000]<0,500,0>First<500,500,0>line
                [3000,1000]<0,500,0>Second<500,500,0>line
            """.trimIndent()
        )

        assertEquals("[00:01.000]译文一\n[00:03.000]译文二\n", lrc)
    }

    @Test
    fun extractTranslationLrcReturnsNullWhenOnlyRomanizationExists() {
        // 候选只带罗马音（无整行翻译条目）时返回 null，调用方继续扫描下一候选
        val languageJson = """{"content":[{"language":1,"lyricContent":[["ni","hao"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val lrc = factory.extractTranslationLrcFromKrc(
            "[language:$encoded]\n[1000,2000]<0,500,0>H<500,500,0>i"
        )

        assertNull(lrc)
    }

    @Test
    fun extractTranslationLrcRoundTripsIntoKrcEntries() {
        // 合成 LRC 回灌 formatKrcEntries：时间戳与原文行同源，nearestText 精确命中
        val languageJson = """{"content":[{"language":0,"lyricContent":[["你好"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val krc = "[language:$encoded]\n[1000,2000]<0,500,0>H<500,500,0>i"
        val lrc = factory.extractTranslationLrcFromKrc(krc)
        val entry = factory.formatKrcEntries(krc, lrc).single()

        assertEquals("你好", entry.translation)
    }

    // ---- 逐字时间戳 LRC（每个字符各带 [mm:ss.xxx] 标签，常见于 FLAC 内嵌歌词）----

    @Test
    fun wordTimedLrcMergesIntoSingleKaraokeEntry() {
        val entries = factory.formatLrcEntries("[00:10.000]夜[00:10.500]奔[00:11.000] - [00:11.500]黄")

        assertEquals(1, entries.size)
        val entry = entries.single()
        // 词间空格保留（" - " 不被 trim 吞掉），不再一字一行
        assertEquals("夜奔 - 黄", entry.mainLyric.joinToString("") { it.second })
        // 词级形状：行起点锚点 + 逐词 + 尾部空锚点（与 KRC 逐词路径同形）
        assertEquals(listOf("", "夜", "奔", " - ", "黄", ""), entry.mainLyric.map { it.second })
        // 词时间语义 = 该词高亮结束时间 = 下一个标签时间
        assertEquals(10000f, entry.mainLyric.first().first, 0f)
        assertEquals(10500f, entry.mainLyric[1].first, 0f)
        assertEquals(11000f, entry.mainLyric[2].first, 0f)
        assertEquals(11500f, entry.mainLyric[3].first, 0f)
    }

    @Test
    fun wordTimedLrcKeepsEnglishTokensIntact() {
        // 夜奔-黄诗扶 FLAC 内嵌歌词的真实两行：英文按整词带标签，中文按字带标签
        val lrc = "[00:02.108]Tureleon[00:02.176]郭[00:02.244]超[00:02.312]\n" +
            "[00:02.449] [00:02.517]Guitar：[00:02.585]Tureleon[00:02.653]郭[00:02.721]超[00:02.789]"
        val entries = factory.formatLrcEntries(lrc)

        assertEquals(2, entries.size)
        assertEquals("Tureleon郭超", entries[0].mainLyric.joinToString("") { it.second })
        assertTrue(entries[0].mainLyric.size <= 5)
        assertEquals(" Guitar：Tureleon郭超", entries[1].mainLyric.joinToString("") { it.second })
        // 前行末词的结束时间由下一行首个时间戳回填
        assertEquals(2449f, entries[0].mainLyric.last().first, 0f)
    }

    @Test
    fun lastWordOfFinalWordTimedLineFallsBackToStartPlusThreeSeconds() {
        val entry = factory.formatLrcEntries("[00:10.000]夜[00:10.500]奔").single()

        assertEquals(13000f, entry.mainLyric.last().first, 0f)
    }

    @Test
    fun wordTimedLrcTranslationMatchesByTimestamp() {
        val entries = factory.formatLrcEntries(
            "[00:10.000]夜[00:10.500]奔\n[00:20.000]第[00:20.500]二[00:21.000]行",
            "[00:10.200]逃\n[00:20.100]Line two"
        )

        assertEquals(listOf("逃", "Line two"), entries.map { it.translation })
    }

    @Test
    fun classicMultiTimestampLrcBehaviorIsUnchanged() {
        val entries = factory.formatLrcEntries("[00:01.00][00:02.00]Hello\n[00:03.00]World")

        assertEquals(listOf("Hello", "World"), entries.map { it.mainLyric.joinToString("") { pair -> pair.second } })
        assertEquals(listOf(2000f, 3000f), entries.map { it.startTime })
        // 行级行保持两元素形状（行级高亮，无词级时间轴）
        assertTrue(entries.all { it.mainLyric.size == 2 })
    }

    @Test
    fun plainTextFallbackPathIsUnchangedByWordTimedParsing() {
        val entries = factory.formatLrcEntriesWithFallback("第一行\n第二行", 20_000)

        assertEquals(2, entries.size)
        assertEquals(listOf("第一行", "第二行"), entries.map { it.mainLyric.joinToString("") { pair -> pair.second } })
        assertEquals(listOf(0f, 10000f), entries.map { it.startTime })
        assertTrue(entries.all { it.mainLyric.size == 2 })
    }

    // ---- A2 增强型 LRC（行级 [mm:ss] + 字级 <mm:ss> 尖括号标签，12.31.flac 内嵌歌词实测）----

    @Test
    fun angleWordTimedA2LrcMergesIntoKaraokeEntry() {
        // 字级标签不再漏进正文；行末孤立标签（其后无文本）作为末词的结束时间
        val entries = factory.formatLrcEntries(
            "[00:32.960] <00:32.960>欠<00:33.182>你<00:33.389>还<00:34.456>路<00:35.456>"
        )

        assertEquals(1, entries.size)
        val entry = entries.single()
        assertEquals("欠你还路", entry.mainLyric.joinToString("") { it.second })
        assertTrue(!entry.mainLyric.any { it.second.contains('<') })
        assertEquals(listOf("", "欠", "你", "还", "路", ""), entry.mainLyric.map { it.second })
        assertEquals(32960f, entry.mainLyric.first().first, 0f)
        assertEquals(33182f, entry.mainLyric[1].first, 0f)
        assertEquals(35456f, entry.mainLyric[4].first, 0f)
        assertEquals(35456f, entry.mainLyric.last().first, 0f)
    }

    @Test
    fun a2LrcLastWordWithoutTrailingTagFallsBackToNextLineStart() {
        val entries = factory.formatLrcEntries(
            "[00:10.000] <00:10.000>夜<00:10.500>奔\n[00:12.000] <00:12.000>第<00:12.500>二"
        )

        assertEquals(2, entries.size)
        assertEquals(12000f, entries[0].mainLyric.last().first, 0f)
        // 末行末词无后继标签 → 既有兜底 start+3s
        assertEquals(15000f, entries[1].mainLyric.last().first, 0f)
    }

    @Test
    fun a2LrcRealEmbeddedSampleHasNoTimestampsInBody() {
        // 12.31.flac（郑润泽）VORBIS_COMMENT LYRICS 的真实前四行，含无行级标签接续行
        val sample = """
            [00:00.000] <00:00.000>12.31 <00:00.033>- <00:00.066>郑<00:00.099>润<00:00.132>泽<00:00.165>
            [00:00.165] <00:00.165>作<00:00.198>词<00:00.231>: <00:00.264>郑<00:00.297>润<00:00.330>泽<00:00.363>
            [00:32.960] <00:32.960>欠<00:33.182>你<00:33.389>还<00:33.597>没<00:33.856>走<00:34.201>的<00:34.456>路<00:35.456>
            [00:35.745] <00:35.745>就<00:36.043>这<00:36.249>样<00:36.715>结<00:37.016>束<00:38.016>
        """.trimIndent()
        val entries = factory.formatLrcEntriesWithFallback(sample, 210_000)

        // 与 KRC/原版歌词一致保留制作信息行（`作词:`）
        assertEquals(4, entries.size)
        assertEquals(listOf("12.31 - 郑润泽", "作词: 郑润泽", "欠你还没走的路", "就这样结束"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second }.trim() })
        assertTrue(entries.all { entry -> entry.mainLyric.all { !it.second.contains('<') } })
        // 词级形状（行起点锚点 + 逐词 + 尾部空锚点），走逐字卡拉OK渲染
        assertTrue(entries[2].mainLyric.size > 4)
    }

    @Test
    fun classicLrcWithNonTimestampAngleBracketsIsUnchanged() {
        // 尖括号非时间戳形态（无 mm:ss 结构）不得触发词级分支
        val entries = factory.formatLrcEntries("[00:01.00]爱<3>你")

        assertEquals(1, entries.size)
        assertEquals("爱<3>你", entries.single().mainLyric.joinToString("") { it.second })
        assertEquals(2, entries.single().mainLyric.size)
    }

    @Test
    fun a2LrcWithTrailingBracketEndTimestampStripsTimestampAndUsesItAsEndMs() {
        // 秋天的玫瑰 - 陈瑞.flac 真实片段：行首 [mm:ss] + 逐字 <mm:ss> + 句末结束标记 [mm:ss]
        val sample = """
            [00:00.47]<00:00.47>陈<00:00.62>瑞 <00:00.78>- <00:00.93>秋<00:01.08>天<00:01.23>的<00:01.38>玫<00:01.54>瑰[00:01.64]
            [00:01.64]<00:01.64>作<00:01.94>词<00:02.09>：<00:02.40>绿<00:02.60>柳[00:02.70]
            [00:03.86]
            [00:22.66]<00:22.66>夜<00:23.01>深<00:23.36>了<00:24.07>人<00:24.32>静<00:24.93>了[00:25.95]
            [00:27.36]<00:27.36>为<00:27.72>何<00:27.92>你<00:28.22>还<00:28.62>没<00:29.49>有<00:29.74>睡[00:30.90]
        """.trimIndent()

        val entries = factory.formatLrcEntriesWithFallback(sample, 262_320)

        assertEquals(4, entries.size)
        assertEquals(
            listOf("陈瑞 - 秋天的玫瑰", "作词：绿柳", "夜深了人静了", "为何你还没有睡"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second } }
        )
        assertTrue(entries.all { entry -> entry.mainLyric.none { '[' in it.second || '<' in it.second } })
        assertEquals(22660f, entries[2].startTime, 0f)
        // 行尾 [00:25.95] 作为末词结束时间，不被下一行 [00:27.36] 覆盖
        assertEquals(25950f, entries[2].mainLyric.last().first, 0f)
        // 末行句尾 [00:30.90] 也直接生效，不走 +3000ms 兜底
        assertEquals(30900f, entries[3].mainLyric.last().first, 0f)
    }

    @Test
    fun a2LrcWithoutLeadingBracketUsesFirstAngleTagAsStartTime() {
        val entries = factory.formatLrcEntries("<00:22.66>夜<00:23.01>深[00:25.95]")

        assertEquals(1, entries.size)
        val entry = entries.single()
        assertEquals("夜深", entry.mainLyric.joinToString("") { it.second })
        assertEquals(22660f, entry.startTime, 0f)
        assertEquals(25950f, entry.mainLyric.last().first, 0f)
    }

    // ---- 演唱者报幕标签（左右对唱排版） ----

    @Test
    fun krcTitleTokenEndingWithColonIsNotSingerLabel() {
        // Re:Re: 的真实 KRC：首行首词是歌名 "Re:Re: "，冒号收尾但不是报幕标签
        val entries = factory.formatKrcEntries(
            """
                [40,1780]<0,240,0>Re:Re: <240,260,0>- <500,250,0>亚洲
                [32020,2910]<0,250,0>君<250,220,0>を
                [34930,3140]<0,250,0>途<250,190,0>切
            """.trimIndent()
        )

        assertEquals(3, entries.size)
        assertTrue(entries[0].mainLyric.joinToString("") { it.second }.contains("Re:Re: "))
        assertEquals(listOf(false, false, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun firstSingerLabelStaysLeftAndLaterLabelsAlternate() {
        val entries = factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>男：<300,300,0>君を
                [2000,1000]<0,300,0>女：<300,300,0>僕を
                [3000,1000]<0,300,0>男：<300,300,0>また
            """.trimIndent()
        )

        assertEquals(3, entries.size)
        assertEquals(listOf(false, true, false), MediaViewModelObject.otherSideForLines.toList())
        // 报幕词原样保留，不从正文摘除
        assertEquals("男：君を", entries[0].mainLyric.joinToString("") { it.second })
    }

    @Test
    fun repeatedSameSingerLabelNeverSwitchesSide() {
        factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>男：<300,300,0>一
                [2000,1000]<0,300,0>男：<300,300,0>二
            """.trimIndent()
        )

        assertEquals(listOf(false, false), MediaViewModelObject.otherSideForLines.toList())
    }

    // ---- 制作人员署名不得被当成报幕标签（独唱歌曲整首跑右边） ----

    @Test
    fun creditLinesEachAppearingOnceNeverSwitchSide() {
        // 万里长风（周深独唱）的真实署名行：每行只出现一次，曾把整首歌词翻到右侧
        val entries = factory.formatKrcEntries(
            """
                [0,3000]<0,300,0>万里长风<300,300,0> - <600,300,0>周深
                [5382,1000]<0,300,0>词：<300,300,0>毕磊
                [8073,1000]<0,300,0>曲：<300,300,0>钱雷
                [10764,1000]<0,300,0>编曲：<300,300,0>钱雷
                [29625,1000]<0,300,0>我们会到哪里
                [32859,1000]<0,300,0>曾经有人问起
            """.trimIndent()
        )

        assertTrue(MediaViewModelObject.otherSideForLines.all { !it })
        // 与原版歌词一致保留 `编曲：` 等制作署名，且不触发左右对唱分栏
        assertEquals(
            listOf("万里长风 - 周深", "词：毕磊", "曲：钱雷", "编曲：钱雷", "我们会到哪里", "曾经有人问起"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second }.trim() }
        )
    }

    @Test
    fun englishCreditLinesNeverSwitchSide() {
        // First Love 的真实署名行：Guitar：/Strings： 都是英文形态
        factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>Guitar：<300,300,0>秋山浩徳
                [2000,1000]<0,300,0>Strings：<300,300,0>後藤勇一郎
                [3000,1000]<0,300,0>最後のキスは
            """.trimIndent()
        )

        assertEquals(listOf(false, false, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun singleDistinctSingerLabelNeverEnablesSplitLayout() {
        // 只有一个歌手标签时不分栏：全程左对齐
        factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>男：<300,300,0>一
                [2000,1000]<0,300,0>男：<300,300,0>二
                [3000,1000]<0,300,0>男：<300,300,0>三
            """.trimIndent()
        )

        assertEquals(listOf(false, false, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun onceOnlySingerLabelBetweenRepeatedLabelsStillSplits() {
        // 某位歌手只唱一句，另一位重复出现：仍应判为对唱
        factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>男：<300,300,0>一
                [2000,1000]<0,300,0>女：<300,300,0>二
                [3000,1000]<0,300,0>男：<300,300,0>三
            """.trimIndent()
        )

        assertEquals(listOf(false, true, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun multiWordSingerLabelIsKeptIntactAndSplitsSides() {
        // KRC 把 `男：` 逐字切成 ["男", "："] 两个词，跨词识别分栏同时原样保留文本
        val entries = factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>男<300,300,0>：<600,300,0>君を
                [2000,1000]<0,300,0>女<300,300,0>：<600,300,0>僕を
                [3000,1000]<0,300,0>男<300,300,0>：<600,300,0>また
            """.trimIndent()
        )

        assertEquals(listOf("男：君を", "女：僕を", "男：また"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second }.trim() })
        assertEquals(listOf(false, true, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun standaloneSingerLabelLineIsKeptAndAlignedWithSinger() {
        // 独占一行的报幕标签：`男：` / `女：` 原样保留，且与对应演唱者同侧
        val entries = factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>男<300,300,0>：
                [2000,1000]<0,300,0>君を
                [3000,1000]<0,300,0>女<300,300,0>：
                [4000,1000]<0,300,0>僕を
                [5000,1000]<0,300,0>男<300,300,0>：
                [6000,1000]<0,300,0>また
            """.trimIndent()
        )

        assertEquals(listOf("男：", "君を", "女：", "僕を", "男：", "また"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second }.trim() })
        assertEquals(listOf(false, false, true, true, false, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun chorusLabelStaysLeftAndDoesNotFlipSoloSingers() {
        // 合：固定在主侧（左），且不打乱独唱者既有的左右归属
        val entries = factory.formatLrcEntries(
            """
                [00:10.00]女：
                [00:11.00]第一句
                [00:15.00]男：
                [00:16.00]第二句
                [00:20.00]女：
                [00:21.00]第三句
                [00:25.00]合：
                [00:26.00]合唱句
                [00:30.00]男：
                [00:31.00]第四句
            """.trimIndent()
        )

        assertEquals(
            listOf("女：", "第一句", "男：", "第二句", "女：", "第三句", "合：", "合唱句", "男：", "第四句"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second }.trim() }
        )
        assertEquals(
            listOf(false, false, true, true, false, false, false, false, true, true),
            MediaViewModelObject.otherSideForLines.toList()
        )
    }

    @Test
    fun lrcPathFiltersCreditLinesLikeKrcPath() {
        val entries = factory.formatLrcEntries(
            """
                [00:01.00]歌名 - 歌手
                [00:02.00]原曲歌手: 翻唱原唱
                [00:03.00]作词: 某人
                [00:04.00]作曲: 某人
                [00:05.00]编曲: 某人
                [00:06.00]真正的歌词
            """.trimIndent()
        )

        assertEquals(listOf("歌名 - 歌手", "作词: 某人", "作曲: 某人", "编曲: 某人", "真正的歌词"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second }.trim() })
    }

    // ---- 串烧（medley）：制作信息重复出现也不得判为对唱 ----

    @Test
    fun medleyWithRepeatedCreditLinesNeverSplits() {
        // 《季候风 / 有一天我会》真实形态：两首歌各带一份词/曲署名，
        // `词：`与`曲：`因此各出现两次——纯频次校验会把它们当成两位歌手。
        // 演唱报幕标签独占一行，制作署名带姓名，结构判据据此区分。
        val entries = factory.formatKrcEntries(
            """
                [220,33]<0,6,0>词<6,7,0>：<13,6,0>潘<19,7,0>源<26,7,0>良
                [253,263]<0,52,0>曲<52,53,0>：<105,52,0>陈<157,53,0>小<210,53,0>霞
                [516,2457]<0,248,0>那<248,169,0>次<417,176,0>季<593,240,0>候<833,1624,0>风
                [3572,2384]<0,329,0>吹<329,320,0>得<649,255,0>那<904,280,0>样<1184,1200,0>空
                [74923,856]<0,209,0>词<209,0,0>：<209,223,0>杨<432,200,0>立<632,224,0>德
                [75779,1777]<0,200,0>曲<200,0,0>：<200,168,0>陈<368,209,0>小<577,1200,0>霞
                [104115,5441]<0,344,0>有<344,232,0>一<576,248,0>天<824,256,0>我<1080,1897,0>会
            """.trimIndent()
        )

        assertTrue(MediaViewModelObject.otherSideForLines.all { !it })
        assertEquals(
            listOf("词：潘源良", "曲：陈小霞", "那次季候风", "吹得那样空", "词：杨立德", "曲：陈小霞", "有一天我会"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second }.trim() }
        )
    }

    @Test
    fun creditLineWithTrailingNameIsNotSingerLabel() {
        // 同行形态：冒号后还有姓名 → 制作署名，不是演唱报幕
        factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>词<300,300,0>：<600,300,0>潘源良
                [2000,1000]<0,300,0>曲<300,300,0>：<600,300,0>陈小霞
                [3000,1000]<0,300,0>词<300,300,0>：<600,300,0>杨立德
                [4000,1000]<0,300,0>曲<300,300,0>：<600,300,0>陈小霞
            """.trimIndent()
        )

        assertTrue(MediaViewModelObject.otherSideForLines.all { !it })
    }

    @Test
    fun roleWordLabelMayShareLineWithLyric() {
        // 演唱角色词允许「标签 + 歌词」同行；制作署名不会用这些词
        factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>男：<300,300,0>一
                [2000,1000]<0,300,0>女：<300,300,0>二
                [3000,1000]<0,300,0>男：<300,300,0>三
            """.trimIndent()
        )

        assertEquals(listOf(false, true, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun standaloneNameLabelStillSplitsWhenRepeated() {
        // 人名报幕独占一行（明天会更好的形态）：不靠角色词白名单也能识别
        factory.formatKrcEntries(
            """
                [1000,1000]<0,300,0>廖敏冲<300,300,0>：
                [2000,1000]<0,300,0>一
                [3000,1000]<0,300,0>张碧晨<300,300,0>：
                [4000,1000]<0,300,0>二
                [5000,1000]<0,300,0>廖敏冲<300,300,0>：
                [6000,1000]<0,300,0>三
            """.trimIndent()
        )

        assertEquals(listOf(false, false, true, true, false, false), MediaViewModelObject.otherSideForLines.toList())
    }

    @Test
    fun extractTranslationLrcSkipsMetadataRowWhenSlotsAreOmitted() {
        val languageJson = """{"content":[{"language":0,"lyricContent":[["译文一"],["译文二"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val lrc = factory.extractTranslationLrcFromKrc(
            """
                [language:$encoded]
                [0,500]原曲歌手：歌手名
                [1000,1000]<0,500,0>First<500,500,0>line
                [3000,1000]<0,500,0>Second<500,500,0>line
            """.trimIndent()
        )

        assertEquals("[00:01.000]译文一\n[00:03.000]译文二\n", lrc)
    }

    @Test
    fun extractTranslationLrcHandlesLeadingBom() {
        val languageJson = """{"content":[{"language":0,"lyricContent":[["你好"]]}]}"""
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val lrc = factory.extractTranslationLrcFromKrc(
            "\uFEFF[language:$encoded]\n[1000,2000]<0,500,0>H<500,500,0>i"
        )

        assertEquals("[00:01.000]你好\n", lrc)
    }

    @Test
    fun romanizationOnlyKrcKeepsArrangementAndSkipsFilteredHeaderWithoutShift() {
        // 粤语歌（无内嵌翻译、仅 language=1 音译）：`编曲：` 保留上屏，
        // 被过滤的 `原曲歌手：`（带词级标签）同步跳过其音译槽位，避免整首错位
        val languageJson = """
            {"content":[
              {"language":1,"lyricContent":[
                ["jyun","kuk"],
                ["hei","fun","nei"],
                ["ci","wong","gaa","keoi"],
                ["bin","kuk","Beyond"],
                ["sai","jyu","daai","fung"]
              ]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            """
                [language:$encoded]
                [0,500]<0,200,0>原曲歌手：<200,300,0>Beyond
                [500,500]<0,200,0>喜欢你 - Beyond
                [1000,500]<0,200,0>词：<200,300,0>黄家驹
                [1500,500]<0,200,0>编曲：<200,300,0>Beyond
                [2000,1000]<0,250,0>细雨带风
            """.trimIndent()
        )

        assertEquals(
            listOf("喜欢你 - Beyond", "词：黄家驹", "编曲：Beyond", "细雨带风"),
            entries.map { it.mainLyric.joinToString("") { pair -> pair.second } }
        )
        assertEquals(
            listOf("hei fun nei", "ci wong gaa keoi", "bin kuk Beyond", "sai jyu daai fung"),
            entries.map { it.romanization }
        )
        assertTrue(MediaViewModelObject.otherSideForLines.all { !it })
    }

    @Test
    fun translationAndRomanizationAlignIndependentlyWhenSlotCountsDiffer() {
        // 翻译省略被过滤行（size=lyricCount），音译保留全部行（size=numericCount）
        val languageJson = """
            {"content":[
              {"language":0,"lyricContent":[["译文一"],["译文二"]]},
              {"language":1,"lyricContent":[["jyun","kuk"],["yi","hang"],["er","hang"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            """
                [language:$encoded]
                [0,500]<0,500,0>原曲歌手：歌手名
                [1000,1000]<0,500,0>第一行
                [2000,1000]<0,500,0>第二行
            """.trimIndent()
        )

        assertEquals(listOf("译文一", "译文二"), entries.map { it.translation })
        assertEquals(listOf("yi hang", "er hang"), entries.map { it.romanization })
    }

    @Test
    fun nonEmptyAlignmentHandlesEmptyRowAlongsideFilteredMetadataRow() {
        // 保留 `原曲歌手：` 槽位、省略无字空行（slotCount == nonEmptyCount）
        val languageJson = """
            {"content":[
              {"language":0,"lyricContent":[["元信息译文"],["译文一"],["译文二"]]},
              {"language":1,"lyricContent":[["jyun","kuk"],["yi","hang"],["er","hang"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val krc = """
            [language:$encoded]
            [0,500]<0,500,0>原曲歌手：歌手名
            [1000,1000]<0,500,0>第一行
            [2000,1000]<0,500,0>第二行
            [3000,500]
        """.trimIndent()

        val entries = factory.formatKrcEntries(krc)
        assertEquals(listOf("译文一", "译文二"), entries.map { it.translation })
        assertEquals(listOf("yi hang", "er hang"), entries.map { it.romanization })
        assertEquals(
            "[00:00.000]元信息译文\n[00:01.000]译文一\n[00:02.000]译文二\n",
            factory.extractTranslationLrcFromKrc(krc)
        )
    }

    @Test
    fun emptyWordTagRowDoesNotShiftRomanizationOrdinals() {
        val languageJson = """
            {"content":[
              {"language":1,"lyricContent":[["yi","hang"],["er","hang"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entries = factory.formatKrcEntries(
            """
                [language:$encoded]
                [0,500]<0,500,0>
                [1000,1000]<0,500,0>第一行
                [2000,1000]<0,500,0>第二行
            """.trimIndent()
        )

        assertEquals(listOf("第一行", "第二行"), entries.map { it.mainLyric.joinToString("") { pair -> pair.second } })
        assertEquals(listOf("yi hang", "er hang"), entries.map { it.romanization })
    }

    @Test
    fun emptyRomanizationPlaceholderEntryDoesNotHideLaterRomanization() {
        val languageJson = """
            {"content":[
              {"language":1,"lyricContent":[[]]},
              {"language":1,"lyricContent":[["ni","hao"]]}
            ]}
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(languageJson.toByteArray())
        val entry = factory.formatKrcEntries(
            "[language:$encoded]\n[1000,2000]<0,500,0>你好"
        ).single()

        assertEquals("ni hao", entry.romanization)
    }
}
