package com.yiyan.qiyin.player

import com.yiyan.qiyin.data.MediaEnricher
import java.io.File

data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(val lines: List<LyricLine>) {
    /** 当前时间对应的歌词行下标；还没到第一句返回 -1 */
    fun indexAt(positionMs: Long): Int {
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    fun lineAt(positionMs: Long): String? = lines.getOrNull(indexAt(positionMs))?.text

    companion object {
        /** 读同目录同名 .lrc；没有或解析失败返回 null */
        fun loadFromSidecar(audioPath: String): Lyrics? {
            return try {
                val f = MediaEnricher.lrcFileFor(audioPath)
                if (!f.isFile || f.length() == 0L) return null
                LrcParser.parse(f.readText(Charsets.UTF_8))
            } catch (_: Throwable) {
                null
            }
        }
    }
}

/** 标准 LRC 解析：支持一行多个时间标签、[offset:ms]、忽略 [ti:]/[ar:] 等元信息 */
object LrcParser {
    private val timeTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]")
    private val offsetTag = Regex("\\[offset:([+-]?\\d+)\\]", RegexOption.IGNORE_CASE)

    fun parse(raw: String): Lyrics? {
        val lines = ArrayList<LyricLine>()
        var offset = 0L
        raw.lineSequence().forEach { line ->
            val t = line.trim()
            if (t.isEmpty()) return@forEach
            val om = offsetTag.find(t)
            if (om != null && t.startsWith("[offset:", ignoreCase = true)) {
                offset = om.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }
            val matches = timeTag.findAll(t).toList()
            if (matches.isEmpty()) return@forEach
            val text = t.substring(matches.last().range.last + 1).trim()
            if (text.isEmpty()) return@forEach
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val frac = m.groupValues[3]
                val fracMs = when (frac.length) {
                    0 -> 0L
                    1 -> (frac.toLongOrNull() ?: 0L) * 100
                    2 -> (frac.toLongOrNull() ?: 0L) * 10
                    else -> frac.take(3).toLongOrNull() ?: 0L
                }
                val ms = ((min * 60 + sec) * 1000 + fracMs - offset).coerceAtLeast(0L)
                lines.add(LyricLine(ms, text))
            }
        }
        if (lines.isEmpty()) return null
        lines.sortBy { it.timeMs }
        return Lyrics(lines)
    }
}
