package com.yiyan.qiyin

import com.yiyan.qiyin.data.MessyDetector
import com.yiyan.qiyin.data.NameFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NameFormatterTest {
    @Test
    fun defaultTemplateJoinsTitleAndArtist() {
        assertEquals(
            "晴天-周杰伦",
            NameFormatter.format(NameFormatter.Template.TitleArtist, "晴天", "周杰伦", "晴天-周杰伦-186016"),
        )
    }

    @Test
    fun keepsNetEaseIdWhenAsked() {
        assertEquals(
            "晴天-周杰伦-186016",
            NameFormatter.format(NameFormatter.Template.TitleArtistId, "晴天", "周杰伦", "晴天-周杰伦-186016"),
        )
        // 原文件名没有纯数字尾巴时，退回不带 ID 的形式
        assertEquals(
            "晴天-周杰伦",
            NameFormatter.format(NameFormatter.Template.TitleArtistId, "晴天", "周杰伦", "晴天-周杰伦"),
        )
    }

    @Test
    fun titleOnlyDropsArtist() {
        assertEquals(
            "晴天",
            NameFormatter.format(NameFormatter.Template.Title, "晴天", "周杰伦", "晴天-周杰伦-186016"),
        )
    }

    @Test
    fun stripsIllegalFileCharsAndFallsBack() {
        assertEquals("A_B_C", NameFormatter.sanitize("A/B:C"))
        assertEquals(
            "未知歌曲-未知歌手",
            NameFormatter.format(NameFormatter.Template.TitleArtist, "   ", "", "x"),
        )
    }

    @Test
    fun messyDetectorFlagsBilibiliStyleFiles() {
        assertTrue(
            MessyDetector.isMessy(
                rawTitle = "你真的会学习吗？-1080P 高清-AVC_20241210172645",
                rawAlbum = "bilibili",
                rawArtist = "bili-bgm",
                title = "你真的会学习吗？",
                album = "bilibili",
                fileName = "你真的会学习吗？-1080P 高清-AVC_20241210172645.mp3",
            )
        )
        assertTrue(
            MessyDetector.isMessy(
                rawTitle = null,
                rawAlbum = null,
                rawArtist = null,
                title = "晴天",
                album = "叶惠美",
                fileName = "晴天-周杰伦-186016.flac",
            ).not()
        )
        assertFalse(
            MessyDetector.isMessy(
                rawTitle = "晴天",
                rawAlbum = "叶惠美",
                rawArtist = "周杰伦",
                title = "晴天",
                album = "叶惠美",
                fileName = "晴天-周杰伦-186016.flac",
            )
        )
    }
}
