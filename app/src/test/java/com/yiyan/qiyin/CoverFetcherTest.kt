package com.yiyan.qiyin

import com.yiyan.qiyin.data.CoverFetcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverFetcherTest {

    @Test
    fun formatsLrcTime() {
        assertEquals("00:01.70", CoverFetcher.formatLrcTime(1.7))
        assertEquals("01:02.35", CoverFetcher.formatLrcTime(62.35))
        assertEquals("00:00.00", CoverFetcher.formatLrcTime(0.0))
        assertEquals("00:00.00", CoverFetcher.formatLrcTime(-3.0))
    }

    @Test
    fun convertsLyricsJsonToLrc() {
        val body = """
            {"data":{"lrclist":[
              {"lineLyric":"第二句","time":"3.5"},
              {"lineLyric":"第一句","time":"1.2"},
              {"lineLyric":"   ","time":"4.0"}
            ]},"status":200}
        """.trimIndent()
        val lrc = CoverFetcher.lrcFromResponse(body)
        assertEquals("[00:01.20]第一句\n[00:03.50]第二句", lrc)
    }

    @Test
    fun returnsNullWhenNoLyrics() {
        assertNull(CoverFetcher.lrcFromResponse("""{"data":{"lrclist":null},"status":200}"""))
        assertNull(CoverFetcher.lrcFromResponse("""{"data":null,"status":301}"""))
        assertNull(CoverFetcher.lrcFromResponse("not json"))
    }

    @Test
    fun parsesSearchResponseWithSingleQuotedDict() {
        val body = """
            {'HIT':'2','abslist':[
              {'MUSICRID':'MUSIC_51685512','NAME':'晴天&nbsp;(KTV版伴奏)','ARTIST':'周杰伦'},
              {'MUSICRID':'MUSIC_192580353','NAME':'晴天 (Remix)','ARTIST':'DJ杨洋\u0026何友'}
            ],'TOTAL':'2'}
        """.trimIndent()
        val items = CoverFetcher.parseSearchItems(body)
        assertEquals(2, items.size)
        assertEquals("51685512", items[0].rid)
        assertEquals("晴天 (KTV版伴奏)", items[0].name)
        assertEquals("周杰伦", items[0].artist)
        assertEquals("DJ杨洋&何友", items[1].artist)
    }

    @Test
    fun pickRidPrefersStrictNameAndArtist() {
        val items = listOf(
            CoverFetcher.SearchItem("1", "晴天 (Remix)", "某人"),
            CoverFetcher.SearchItem("2", "晴天", "其他歌手"),
            CoverFetcher.SearchItem("3", "晴天", "周杰伦"),
        )
        assertEquals("3", CoverFetcher.pickRid(items, "晴天", "周杰伦"))
        // 歌手对不上时，退到严格歌名
        assertEquals("2", CoverFetcher.pickRid(items, "晴天", "不存在的人"))
    }

    @Test
    fun pickRidFallsBackToLooseNameContainment() {
        val items = listOf(
            CoverFetcher.SearchItem("10", "Minuet", "Bizet"),
            CoverFetcher.SearchItem("11", "Pink Minuet (Live)", "PYKAMIA"),
        )
        // 宽松：歌名互相包含 + 歌手匹配
        assertEquals("11", CoverFetcher.pickRid(items, "Pink Minuet", "PYKAMIA"))
        // 完全不相关的结果不会硬配
        assertNull(CoverFetcher.pickRid(listOf(CoverFetcher.SearchItem("10", "Minuet", "Bizet")), "Pink Minuet", "PYKAMIA"))
    }

    @Test
    fun pickRidReturnsNullForEmptyInput() {
        assertNull(CoverFetcher.pickRid(emptyList(), "晴天", "周杰伦"))
        assertNull(CoverFetcher.pickRid(listOf(CoverFetcher.SearchItem("1", "晴天", "周杰伦")), " ", ""))
    }
}
