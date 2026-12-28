package com.yiyan.qiyin.data

/**
 * 批量重命名的命名模板（纯函数，方便单测）。
 * 默认「歌名-歌手」；网易云来的文件可以保留末尾的纯数字 ID。
 */
object NameFormatter {
    enum class Template(val label: String, val hint: String) {
        TitleArtist("歌名-歌手", "最清爽的模板"),
        TitleArtistId("歌名-歌手-ID", "保留网易云下载时的数字 ID"),
        Title("只留歌名", "歌名里已带歌手时用"),
    }

    private val illegal = Regex("[\\\\/:*?\"<>|\\n\\r\\t]")

    fun sanitize(s: String): String =
        s.trim()
            .replace(illegal, "_")
            .trim('.', ' ')
            .take(80)

    /** 从原文件名里抠出末尾纯数字 ID，没有就返回 null */
    fun originalId(originalBase: String): String? =
        originalBase.split('-').map { it.trim() }.lastOrNull()
            ?.takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } && it.length <= 12 }

    fun format(template: Template, title: String, artist: String, originalBase: String): String {
        val t = sanitize(title).ifEmpty { "未知歌曲" }
        val a = sanitize(artist).ifEmpty { "未知歌手" }
        return when (template) {
            Template.TitleArtist -> "$t-$a"
            Template.TitleArtistId -> {
                val id = originalId(originalBase)
                if (id != null) "$t-$a-$id" else "$t-$a"
            }
            Template.Title -> t
        }
    }
}
