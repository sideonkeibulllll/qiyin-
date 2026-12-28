package com.yiyan.qiyin.data

import java.math.BigInteger

/**
 * 波点音乐 / 酷我音乐 `.kwm` 容器解析与解密。
 *
 * 结构：固定 0x400 字节头 + 32 字节循环 XOR 加密的音频流。
 * - 头 0x00..0x10：魔数 `yeelion-kuwo-tme` 或 `yeelion-kuwo\0\0\0\0`
 * - 头 0x18..0x20：8 字节小端资源 ID → 十进制串 → 补/截成 32 位
 * - 头 0x30..0x38：`<码率数字><音频后缀>`，如 `192flac`
 * - 掩码 mask[i] = 预置串[i] ^ 密钥串[i]，音频第 n 字节 ^= mask[n & 0x1F]
 */
object KwmCodec {
    const val HEADER_SIZE = 0x400
    private const val MASK_LEN = 32
    private const val KEY_PREDEFINED = "MoOtOiTvINGwd2E6n0E1i7L5t2IoOoNk"
    private const val MAGIC_PRIMARY = "yeelion-kuwo-tme"
    private const val MAGIC_LEGACY = "yeelion-kuwo\u0000\u0000\u0000\u0000"

    class KwmException(message: String) : Exception(message)

    data class Header(val resourceId: String, val declaredFormat: String, val bitrate: Int, val mask: ByteArray)

    data class TrackMeta(val title: String, val artist: String, val id: String)

    fun parseHeader(header: ByteArray): Header {
        if (header.size < HEADER_SIZE) throw KwmException("文件太小，不像是 KWM 音频")
        val magic = String(header, 0, 16, Charsets.ISO_8859_1)
        if (magic != MAGIC_PRIMARY && magic != MAGIC_LEGACY) {
            throw KwmException("不是 KWM 文件（波点/酷我加密格式）")
        }
        val keyBytes = header.copyOfRange(0x18, 0x20)
        val mask = buildMask(keyBytes)
        val idInt = BigInteger(1, keyBytes.reversedArray())
        val field = header.copyOfRange(0x30, 0x38)
        val text = buildString {
            for (b in field) {
                if (b.toInt() == 0) break
                append((b.toInt() and 0xff).toChar())
            }
        }.trim()
        var sep = 0
        while (sep < text.length && text[sep].isDigit()) sep++
        val bitrate = if (sep > 0) text.substring(0, sep).toIntOrNull() ?: 0 else 0
        val format = text.substring(sep).lowercase().removePrefix(".")
        return Header(idInt.toString(10), format, bitrate, mask)
    }

    /** 由 8 字节密钥（头 0x18..0x20）生成 32 字节掩码 */
    fun buildMask(keyBytes: ByteArray): ByteArray {
        if (keyBytes.size < 8) throw KwmException("KWM 头部密钥缺失")
        val keyInt = BigInteger(1, keyBytes.copyOfRange(0, 8).reversedArray())
        val raw = keyInt.toString(10)
        var keyStr = raw
        if (keyStr.isNotEmpty()) {
            val sb = StringBuilder(keyStr)
            while (sb.length < MASK_LEN) sb.append(raw)
            keyStr = sb.substring(0, MASK_LEN)
        }
        val mask = ByteArray(MASK_LEN)
        for (i in 0 until MASK_LEN) {
            val k = if (keyStr.isNotEmpty()) keyStr[i].code else 0
            mask[i] = (KEY_PREDEFINED[i].code xor k).toByte()
        }
        return mask
    }

    /** 就地解密一段音频数据；offset 为这段数据在音频区里的起始偏移（不含 0x400 头） */
    fun decryptChunk(data: ByteArray, length: Int, mask: ByteArray, offset: Long) {
        val start = (offset and (MASK_LEN - 1).toLong()).toInt()
        val n = minOf(length, data.size)
        for (i in 0 until n) {
            data[i] = (data[i].toInt() xor mask[(start + i) and (MASK_LEN - 1)].toInt()).toByte()
        }
    }

    /** 根据解出内容的前几个字节粗判真实音频格式 */
    fun sniffFormat(head: ByteArray): String {
        if (head.size >= 4) {
            val s = String(head, 0, 4, Charsets.ISO_8859_1)
            when (s) {
                "fLaC" -> return "flac"
                "OggS" -> return "ogg"
                "RIFF" -> return "wav"
            }
        }
        if (head.size >= 3 && String(head, 0, 3, Charsets.ISO_8859_1) == "ID3") return "mp3"
        val limit = minOf(head.size - 1, 2048)
        for (i in 0 until limit) {
            val b0 = head[i].toInt() and 0xff
            val b1 = head[i + 1].toInt() and 0xff
            if (b0 == 0xff && (b1 and 0xe0) == 0xe0) return "mp3"
        }
        return ""
    }

    /** 解析波点下载文件名：`歌名-歌手-资源ID` */
    fun parseTrackName(fileName: String): TrackMeta {
        val base = fileName.substringBeforeLast('.', fileName).trim()
        var rest = base
        var id = ""
        val idMatch = Regex("^(.*)-(\\d{4,})$").matchEntire(rest)
        if (idMatch != null) {
            rest = idMatch.groupValues[1]
            id = idMatch.groupValues[2]
        }
        val idx = rest.lastIndexOf('-')
        if (idx > 0 && idx < rest.length - 1) {
            val title = rest.substring(0, idx).trim().ifEmpty { base }
            return TrackMeta(title, rest.substring(idx + 1).trim(), id)
        }
        return TrackMeta(rest.ifEmpty { base }, "", id)
    }

    /** 清洗文件名里不能出现的字符 */
    fun sanitizeFileName(name: String): String {
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(120).ifEmpty { "未命名" }
    }

    /** 输出文件名（不带后缀）：`歌名-歌手`，解析不出歌手就只留歌名 */
    fun outputBaseName(sourceName: String): String {
        val meta = parseTrackName(sourceName)
        val title = sanitizeFileName(meta.title)
        val artist = if (meta.artist.isBlank()) "" else sanitizeFileName(meta.artist)
        val base = if (artist.isNotEmpty()) "$title-$artist" else title
        return base.take(120).ifEmpty { "未命名" }
    }
}
