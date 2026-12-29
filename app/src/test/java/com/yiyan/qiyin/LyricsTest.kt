package com.yiyan.qiyin

import com.yiyan.qiyin.player.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTest {

    @Test
    fun parsesAndSortsLines() {
        val raw = """
            [00:03.50]第二句
            [00:01.20]第一句
            [00:10.00]第三句
        """.trimIndent()
        val lyrics = LrcParser.parse(raw)
        requireNotNull(lyrics)
        assertEquals(3, lyrics.lines.size)
        assertEquals(1200L, lyrics.lines[0].timeMs)
        assertEquals("第一句", lyrics.lines[0].text)
        assertEquals(3500L, lyrics.lines[1].timeMs)
        assertEquals(10000L, lyrics.lines[2].timeMs)
    }

    @Test
    fun supportsMultipleTimeTagsOnOneLine() {
        val raw = "[00:01.00][00:05.00]重复句\n[00:03.00]中间句"
        val lyrics = requireNotNull(LrcParser.parse(raw))
        assertEquals(3, lyrics.lines.size)
        assertEquals("重复句", lyrics.lines[0].text)
        assertEquals("中间句", lyrics.lines[1].text)
        assertEquals("重复句", lyrics.lines[2].text)
        assertEquals(5000L, lyrics.lines[2].timeMs)
    }

    @Test
    fun appliesOffsetAndIgnoresMetadata() {
        val raw = """
            [ti:测试]
            [ar:某人]
            [offset:500]
            [00:01.00]被提前
        """.trimIndent()
        val lyrics = requireNotNull(LrcParser.parse(raw))
        assertEquals(1, lyrics.lines.size)
        assertEquals(500L, lyrics.lines[0].timeMs)
    }

    @Test
    fun handlesColonFractionAndThreeDigitMillis() {
        val raw = "[01:02:5]冒号分秒\n[00:02.345]毫秒"
        val lyrics = requireNotNull(LrcParser.parse(raw))
        // 按时间排序后：00:02.345 在前，01:02:5 在后（"5" 按一位小数处理成 500ms）
        assertEquals(2345L, lyrics.lines[0].timeMs)
        assertEquals(62500L, lyrics.lines[1].timeMs)
    }

    @Test
    fun indexAtAndLineAtWork() {
        val lyrics = requireNotNull(LrcParser.parse("[00:01.00]一\n[00:02.00]二\n[00:03.00]三"))
        assertEquals(-1, lyrics.indexAt(500))
        assertEquals(0, lyrics.indexAt(1500))
        assertEquals(1, lyrics.indexAt(2500))
        assertEquals(2, lyrics.indexAt(99999))
        assertEquals("二", lyrics.lineAt(2500))
        assertNull(lyrics.lineAt(0))
    }

    @Test
    fun returnsNullWhenNoUsableLines() {
        assertNull(LrcParser.parse(""))
        assertNull(LrcParser.parse("[ti:只有元信息]\n[ar:没有歌词]"))
        assertNull(LrcParser.parse("[00:01.00]   "))
    }
}
