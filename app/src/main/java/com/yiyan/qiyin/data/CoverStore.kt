package com.yiyan.qiyin.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.security.MessageDigest

/**
 * 封面读取与显示缓存。
 *
 * 真实封面以嵌入音频文件的图片为准；这里只是按歌曲路径缓存的加速层：
 * - 内存 LRU + filesDir/cover_cache/<sha1(路径)>.jpg
 * - 缓存没有时，从音频里抽内嵌封面（MediaMetadataRetriever）再落缓存
 * - version 是 Compose 状态：写入新封面后自增，界面跟着刷新
 */
object CoverStore {
    private const val DIR_NAME = "cover_cache"
    private const val MAX_UI_SIDE = 512

    var version by mutableStateOf(0)
        private set

    private val bytesCache = object : LruCache<String, ByteArray>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    private val bitmapCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    /** 记住「这首歌抽过没有封面」，key 带 size+mtime，文件变了会重新抽 */
    private val missing = HashSet<String>()

    fun cacheFile(context: Context, songPath: String): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, sha1(songPath) + ".jpg")
    }

    /** 拿到封面后立刻写缓存，界面与通知栏马上能显示 */
    fun save(context: Context, songPath: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val key = sha1(songPath)
        runCatching {
            val target = cacheFile(context, songPath)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }
        bytesCache.put(key, bytes)
        bitmapCache.remove(key)
        synchronized(missing) {
            missing.removeAll(missing.filter { it.startsWith("$key|") }.toSet())
        }
        version++
    }

    /** 只查内存 / 磁盘缓存，不碰音频文件；主线程可用（通知栏封面） */
    fun cachedBytes(context: Context, songPath: String): ByteArray? {
        val key = sha1(songPath)
        bytesCache.get(key)?.let { return it }
        val f = cacheFile(context, songPath)
        if (!f.isFile || f.length() == 0L) return null
        val bytes = runCatching { f.readBytes() }.getOrNull() ?: return null
        bytesCache.put(key, bytes)
        return bytes
    }

    /** 后台线程调用：缓存 → 抽内嵌封面 → 落缓存 */
    fun loadBytes(context: Context, songPath: String): ByteArray? {
        cachedBytes(context, songPath)?.let { return it }
        val file = File(songPath)
        if (!file.isFile) return null
        val key = sha1(songPath)
        val stamp = "$key|${file.length()}|${file.lastModified()}"
        synchronized(missing) { if (stamp in missing) return null }
        val bytes = extractEmbedded(file)
        if (bytes == null || bytes.isEmpty()) {
            synchronized(missing) { missing.add(stamp) }
            return null
        }
        save(context, songPath, bytes)
        return bytes
    }

    /** 后台线程调用：拿解码好的小图给 Compose 用 */
    fun bitmap(context: Context, songPath: String): ImageBitmap? {
        val key = sha1(songPath)
        bitmapCache.get(key)?.let { return it }
        val bytes = loadBytes(context, songPath) ?: return null
        val bmp = decodeForUi(bytes) ?: return null
        bitmapCache.put(key, bmp)
        return bmp
    }

    /** 只查内存里的已解码小图，滚动列表时首帧直接用 */
    fun peekBitmap(songPath: String): ImageBitmap? = bitmapCache.get(sha1(songPath))

    private fun extractEmbedded(file: File): ByteArray? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(file.absolutePath)
            mmr.embeddedPicture
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun decodeForUi(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > MAX_UI_SIDE || bounds.outHeight / sample > MAX_UI_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        return bmp.asImageBitmap()
    }

    private fun sha1(s: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        return md.digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
