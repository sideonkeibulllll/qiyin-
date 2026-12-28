package com.yiyan.qiyin

import com.yiyan.qiyin.data.KwmCodec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KwmCodecTest {

    private fun header(keyId: Long, field: String = "192flac"): ByteArray {
        val h = ByteArray(KwmCodec.HEADER_SIZE)
        "yeelion-kuwo-tme".toByteArray(Charsets.ISO_8859_1).copyInto(h, 0)
        val key = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(keyId).array()
        key.copyInto(h, 0x18)
        field.toByteArray(Charsets.ISO_8859_1).copyInto(h, 0x30)
        return h
    }

    @Test
    fun parsesHeaderFields() {
        val info = KwmCodec.parseHeader(header(184622057L))
        assertEquals("184622057", info.resourceId)
        assertEquals("flac", info.declaredFormat)
        assertEquals(192, info.bitrate)
        assertEquals(32, info.mask.size)
    }

    @Test
    fun zeroKeyMaskMatchesSpec() {
        val mask = KwmCodec.buildMask(ByteArray(8))
        // keyStr = "000...0"（32 个 0），mask[i] = predefined[i] ^ '0'
        assertEquals(('M'.code xor '0'.code).toByte(), mask[0])
        assertEquals(('k'.code xor '0'.code).toByte(), mask[31])
    }

    @Test
    fun decryptRoundTripAcrossChunks() {
        val info = KwmCodec.parseHeader(header(184622057L))
        val plain = "fLaC".toByteArray() + ByteArray(200) { (it * 7 + 3).toByte() }

        // 模拟加密
        val cipher = plain.copyOf()
        KwmCodec.decryptChunk(cipher, cipher.size, info.mask, 0)

        // 按 37 字节分块解密，验证偏移连续性
        val out = cipher.copyOf()
        var off = 0
        while (off < out.size) {
            val n = minOf(37, out.size - off)
            val chunk = out.copyOfRange(off, off + n)
            KwmCodec.decryptChunk(chunk, n, info.mask, off.toLong())
            chunk.copyInto(out, off)
            off += n
        }
        assertArrayEquals(plain, out)
        assertEquals("flac", KwmCodec.sniffFormat(out))
    }

    @Test
    fun rejectsForeignMagic() {
        val bad = ByteArray(KwmCodec.HEADER_SIZE)
        val err = runCatching { KwmCodec.parseHeader(bad) }.exceptionOrNull()
        assertTrue(err is KwmCodec.KwmException)
    }

    @Test
    fun parsesTrackNameAndBuildsOutputName() {
        val meta = KwmCodec.parseTrackName("刻在我心底的名字-卢广仲-184622057.kwm")
        assertEquals("刻在我心底的名字", meta.title)
        assertEquals("卢广仲", meta.artist)
        assertEquals("184622057", meta.id)
        assertEquals("刻在我心底的名字-卢广仲", KwmCodec.outputBaseName("刻在我心底的名字-卢广仲-184622057.kwm"))

        val single = KwmCodec.parseTrackName("没有歌手.kwm")
        assertEquals("没有歌手", single.title)
        assertEquals("", single.artist)
        assertEquals("没有歌手", KwmCodec.outputBaseName("没有歌手.kwm"))
    }
}
