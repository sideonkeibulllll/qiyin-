package com.yiyan.qiyin.data

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import org.json.JSONObject

/**
 * 按波点/酷我资源 ID 联网取封面与歌词。
 *
 * 只在用户主动触发（波点转换勾选、批量页）时调用，失败一律返回 null，不抛异常。
 * 接口：
 * - 封面：pic.web 返回纯文本图片 URL（CDN 只认 http，走网络安全配置放行）
 * - 歌词：songinfoandlrc 返回 JSON，lrclist 转成标准 LRC 文本
 * - 搜索：r.s 返回单引号 Python 字典格式，这里用容错解析
 */
object CoverFetcher {
    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"
    private const val COVER_API = "https://artistpicserver.kuwo.cn/pic.web?type=rid_pic&pictype=%d&size=%d&rid=%s"
    private const val LYRICS_API = "https://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=%s"
    private const val SEARCH_API =
        "https://search.kuwo.cn/r.s?all=%s&ft=music&itemset=web_2013&client=kt&pn=0&rn=8&rformat=json&encoding=utf8"
    private const val TIMEOUT_MS = 8000
    private const val MAX_TEXT = 128 * 1024
    private const val MAX_IMAGE = 5 * 1024 * 1024

    data class SearchItem(val rid: String, val name: String, val artist: String)

    /** 按资源 ID 取封面图片字节；取不到返回 null */
    fun fetchCoverByRid(rid: String, size: Int = 700): ByteArray? {
        if (rid.isBlank()) return null
        val urlText = httpGetText(COVER_API.format(size, size, rid))?.trim().orEmpty()
        if (!urlText.startsWith("http") || urlText.any { it.isWhitespace() }) return null
        val bytes = httpGetBytes(urlText, MAX_IMAGE) ?: return null
        if (!looksLikeImage(bytes)) return null
        return bytes
    }

    /** 按资源 ID 取歌词并转成 LRC 文本；没有歌词返回 null */
    fun fetchLyricsByRid(rid: String): String? {
        if (rid.isBlank()) return null
        val body = httpGetText(LYRICS_API.format(rid)) ?: return null
        return lrcFromResponse(body)
    }

    /** 用歌名 + 歌手搜 rid：先严格匹配，再宽松兜底，搜不到返回 null */
    fun findRid(title: String, artist: String): String? {
        val t = title.trim()
        if (t.isEmpty()) return null
        val artistClean = artist.trim().takeIf { it.isNotEmpty() && it != "未知歌手" }.orEmpty()
        val keyword = listOf(t, artistClean).filter { it.isNotEmpty() }.joinToString(" ")
        val encoded = URLEncoder.encode(keyword, "UTF-8").replace("+", "%20")
        val body = httpGetText(SEARCH_API.format(encoded)) ?: return null
        return pickRid(parseSearchItems(body), t, artistClean)
    }

    // ==================== 纯解析逻辑（可单测） ====================

    /** 把 songinfoandlrc 的 JSON 响应转成 LRC 文本；没有歌词返回 null */
    internal fun lrcFromResponse(body: String): String? = runCatching {
        val root = JSONObject(body.trim())
        val data = root.optJSONObject("data") ?: return null
        val arr = data.optJSONArray("lrclist") ?: return null
        if (arr.length() == 0) return null
        val lines = ArrayList<Pair<Double, String>>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val sec = o.optString("time").trim().toDoubleOrNull() ?: continue
            val text = o.optString("lineLyric").trim()
            if (text.isNotEmpty()) lines.add(sec to text)
        }
        if (lines.isEmpty()) return null
        lines.sortBy { it.first }
        lines.joinToString("\n") { (sec, text) -> "[" + formatLrcTime(sec) + "]" + text }
    }.getOrNull()

    internal fun formatLrcTime(sec: Double): String {
        val total = kotlin.math.round(sec.coerceAtLeast(0.0) * 100.0).toLong()
        val cs = total % 100
        val s = (total / 100) % 60
        val m = total / 6000
        return "%02d:%02d.%02d".format(m, s, cs)
    }

    /** 容错解析 r.s 搜索响应里的 abslist（单引号字典格式） */
    internal fun parseSearchItems(body: String): List<SearchItem> {
        val key = "'abslist':["
        val start = body.indexOf(key)
        if (start < 0) return emptyList()
        val open = start + key.length - 1
        val close = findClose(body, open, '[', ']')
        if (close <= open) return emptyList()
        val out = ArrayList<SearchItem>()
        var i = open + 1
        while (i < close) {
            val objStart = body.indexOf('{', i)
            if (objStart < 0 || objStart >= close) break
            val objEnd = findClose(body, objStart, '{', '}')
            if (objEnd < 0 || objEnd > close) break
            val obj = body.substring(objStart, objEnd + 1)
            val ridRaw = fieldValue(obj, "MUSICRID")
            val rid = ridRaw.removePrefix("MUSIC_").filter { it.isDigit() }
            val name = fieldValue(obj, "NAME")
            val artist = fieldValue(obj, "ARTIST")
            if (rid.isNotEmpty() && name.isNotEmpty()) out.add(SearchItem(rid, name, artist))
            i = objEnd + 1
        }
        return out
    }

    /**
     * 选 rid：
     * 1. 歌名相等 + 歌手匹配
     * 2. 歌名相等（歌手不匹配也接受）
     * 3. 歌名互相包含 + 歌手匹配
     * 4. 兜底：歌名互相包含的第一条
     */
    internal fun pickRid(items: List<SearchItem>, title: String, artist: String): String? {
        val nt = normalize(title)
        if (nt.isEmpty() || items.isEmpty()) return null
        val na = normalize(artist)
        val artistKnown = na.isNotEmpty() && artist.trim() != "未知歌手"

        fun artistOk(item: SearchItem): Boolean {
            if (!artistKnown) return true
            val ia = normalize(item.artist)
            return ia.isNotEmpty() && (ia.contains(na) || na.contains(ia))
        }

        fun nameStrict(item: SearchItem): Boolean = normalize(item.name) == nt

        fun nameLoose(item: SearchItem): Boolean {
            val nn = normalize(item.name)
            if (nn.isEmpty()) return false
            // 只认「结果歌名包含查询歌名」，避免 Pink Minuet 被配成 Minuet
            return nn.contains(nt)
        }

        items.firstOrNull { nameStrict(it) && artistOk(it) }?.let { return it.rid }
        items.firstOrNull { nameStrict(it) }?.let { return it.rid }
        items.firstOrNull { nameLoose(it) && artistOk(it) }?.let { return it.rid }
        items.firstOrNull { nameLoose(it) }?.let { return it.rid }
        return null
    }

    internal fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase(Locale.ROOT)) {
            if (ch.isLetterOrDigit()) sb.append(ch)
        }
        return sb.toString()
    }

    // ==================== 内部工具 ====================

    private fun findClose(s: String, openIdx: Int, open: Char, close: Char): Int {
        var depth = 0
        var inStr = false
        var esc = false
        var i = openIdx
        while (i < s.length) {
            val c = s[i]
            if (inStr) {
                if (esc) esc = false
                else if (c == '\\') esc = true
                else if (c == '\'') inStr = false
            } else {
                when (c) {
                    '\'' -> inStr = true
                    open -> depth++
                    close -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun fieldValue(obj: String, key: String): String {
        val token = "'$key':'"
        val idx = obj.indexOf(token)
        if (idx < 0) return ""
        var i = idx + token.length
        val sb = StringBuilder()
        while (i < obj.length) {
            val c = obj[i]
            if (c == '\\' && i + 1 < obj.length) {
                val n = obj[i + 1]
                when (n) {
                    'u' -> {
                        if (i + 5 < obj.length) {
                            val code = obj.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 6
                                continue
                            }
                        }
                        sb.append(n)
                        i += 2
                    }
                    'n', 't' -> {
                        sb.append(' ')
                        i += 2
                    }
                    else -> {
                        sb.append(n)
                        i += 2
                    }
                }
            } else if (c == '\'') {
                break
            } else {
                sb.append(c)
                i++
            }
        }
        return decodeEntities(sb.toString())
    }

    internal fun decodeEntities(s: String): String {
        var r = s
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
        r = Regex("&#(\\d+);").replace(r) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        return r.trim()
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val jpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
        val png = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte()
        val gif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
        val webp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()
        return jpeg || png || gif || webp
    }

    private fun open(url: String): HttpURLConnection? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", UA)
        conn
    }.getOrNull()

    private fun httpGetText(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = open(url) ?: return null
            if (conn.responseCode !in 200..299) return null
            val bytes = readLimited(conn.inputStream, MAX_TEXT) ?: return null
            String(bytes, Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun httpGetBytes(url: String, max: Int): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = open(url) ?: return null
            if (conn.responseCode !in 200..299) return null
            readLimited(conn.inputStream, max)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun readLimited(input: java.io.InputStream, max: Int): ByteArray? {
        input.use { ins ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                if (n == 0) continue
                if (out.size() + n > max) return null
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }
}
