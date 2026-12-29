package com.yiyan.qiyin.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.flac.metadatablock.MetadataBlockDataPicture
import org.jaudiotagger.tag.images.Artwork

/**
 * 把封面嵌进音频标签、把歌词写成同名 .lrc、给本地文件找资源 ID。
 * 写操作只对 Qiyin 目录内的文件开放（ScanPaths.isWritable 兜底）。
 */
object MediaEnricher {

    fun lrcFileFor(audioPath: String): File {
        val f = File(audioPath)
        return File(f.parentFile, f.nameWithoutExtension + ".lrc")
    }

    fun hasLyrics(audioPath: String): Boolean = lrcFileFor(audioPath).let { it.isFile && it.length() > 0 }

    /** 从文件名末尾 `-<纯数字>` 提取 rid；没有返回空串 */
    fun ridFromFileName(path: String): String {
        val base = File(path).nameWithoutExtension
        val m = Regex("^(.*)-(\\d{4,})$").matchEntire(base) ?: return ""
        return m.groupValues[2]
    }

    /** 读音频标签里的歌名 / 歌手，读不到返回空串 */
    fun readTitleArtist(path: String): Pair<String, String> {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(path)
            val t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty()
            val a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim().orEmpty()
            t to a
        } catch (_: Throwable) {
            "" to ""
        } finally {
            runCatching { mmr.release() }
        }
    }

    /** 给任意音频找 rid：文件名 → 标签 / 文件名解析后搜索（严格再兜底） */
    fun resolveRid(path: String): String {
        ridFromFileName(path).takeIf { it.isNotEmpty() }?.let { return it }
        var (title, artist) = readTitleArtist(path)
        if (title.isBlank()) {
            val meta = KwmCodec.parseTrackName(File(path).name)
            title = meta.title
            if (artist.isBlank()) artist = meta.artist
        }
        if (title.isBlank()) return ""
        return CoverFetcher.findRid(title, artist).orEmpty()
    }

    /** 把封面写进音频标签（FLAC / MP3 / OGG），成功后同步写显示缓存 */
    fun embedCover(context: Context, audioPath: String, coverBytes: ByteArray): Result<Unit> = runCatching {
        if (!ScanPaths.isWritable(audioPath)) throw IllegalStateException("不在 Qiyin 目录内，只读跳过")
        val file = File(audioPath)
        if (!file.isFile) throw IllegalStateException("文件不存在")
        if (coverBytes.isEmpty()) throw IllegalStateException("封面数据为空")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(coverBytes, 0, coverBytes.size, bounds)
        val w = bounds.outWidth.coerceAtLeast(0)
        val h = bounds.outHeight.coerceAtLeast(0)
        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tagOrCreateAndSetDefault
        runCatching { tag.deleteArtworkField() }
        tag.setField(QiyinArtwork(coverBytes, mimeOf(coverBytes), w, h))
        audioFile.commit()
        CoverStore.save(context, audioPath, coverBytes)
    }

    /** 歌词写成同目录同名 .lrc */
    fun writeLyrics(audioPath: String, lrc: String): Result<File> = runCatching {
        if (!ScanPaths.isWritable(audioPath)) throw IllegalStateException("不在 Qiyin 目录内，只读跳过")
        val f = lrcFileFor(audioPath)
        f.writeText(lrc, Charsets.UTF_8)
        f
    }

    private fun mimeOf(bytes: ByteArray): String = when {
        bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "image/png"
        bytes.size >= 4 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() -> "image/webp"
        else -> "image/jpeg"
    }

    /**
     * jaudiotagger 自带的 AndroidArtwork 在 setImageFromData() 会直接抛异常，
     * StandardArtwork 又依赖 Android 上不存在的 ImageIO；所以自己实现一个只带数据的 Artwork。
     */
    private class QiyinArtwork(
        private val data: ByteArray,
        private val mime: String,
        private val w: Int,
        private val h: Int,
    ) : Artwork {
        override fun getBinaryData(): ByteArray = data
        override fun setBinaryData(binaryData: ByteArray?) {}
        override fun getMimeType(): String = mime
        override fun setMimeType(mimeType: String?) {}
        override fun getDescription(): String = ""
        override fun setDescription(description: String?) {}
        override fun getHeight(): Int = h
        override fun getWidth(): Int = w
        override fun setImageFromData(): Boolean = true
        override fun getImage(): Any? = throw UnsupportedOperationException("只写不读")
        override fun isLinked(): Boolean = false
        override fun setLinked(linked: Boolean) {}
        override fun getImageUrl(): String? = null
        override fun setImageUrl(url: String?) {}
        override fun getPictureType(): Int = 3
        override fun setPictureType(pictureType: Int) {}
        override fun setFromFile(file: File?) {}
        override fun setFromMetadataBlockDataPicture(picture: MetadataBlockDataPicture?) {}
        override fun setWidth(width: Int) {}
        override fun setHeight(height: Int) {}
    }
}
