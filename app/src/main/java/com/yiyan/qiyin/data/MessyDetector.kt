package com.yiyan.qiyin.data

/**
 * 乱名识别：bilibili 来源的 mp3 常见特征——
 * 专辑写成 bilibili、标题是整段描述、文件名带 1080P / AVC_ 之类的下载痕迹。
 */
object MessyDetector {
    private val noisyMarks = listOf("1080p", "1080P", "720P", "AVC_", "AVC-", "高清", "bilibili", "bili-bgm")

    fun isMessy(
        rawTitle: String?,
        rawAlbum: String?,
        rawArtist: String?,
        title: String,
        album: String,
        fileName: String,
    ): Boolean {
        if (!rawAlbum.isNullOrBlank() && rawAlbum.equals("bilibili", ignoreCase = true)) return true
        if (album.equals("bilibili", ignoreCase = true)) return true
        if (!rawArtist.isNullOrBlank() && rawArtist.contains("bili-bgm", ignoreCase = true)) return true
        if (!rawTitle.isNullOrBlank() && rawTitle.length > 28) return true
        if (title.length > 34) return true
        if (noisyMarks.any { fileName.contains(it) }) return true
        return false
    }
}
