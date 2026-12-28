package com.yiyan.qiyin.data

import android.media.MediaMetadataRetriever
import com.yiyan.qiyin.core.db.QiyinDatabase
import com.yiyan.qiyin.core.db.SongEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScanProgress(
    val scanning: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val summary: String? = null,
)

data class ScanResult(val total: Int, val added: Int, val updated: Int, val removed: Int)

class LibraryScanner(private val db: QiyinDatabase) {

    /**
     * 增量对齐扫描：
     * 1. 只遍历目录、stat 文件（很便宜）；
     * 2. 与库里已有记录比 size + mtime，没变的直接复用，不读标签、不写库；
     * 3. 只有新增 / 变化的文件才走 MediaMetadataRetriever 解析并 upsert；
     * 4. 磁盘上已不存在的路径从库里删掉。
     */
    suspend fun scan(roots: List<String>, onProgress: (ScanProgress) -> Unit): ScanResult = withContext(Dispatchers.IO) {
        val files = ArrayList<File>()
        roots.forEach { root ->
            val dir = File(root)
            if (dir.isDirectory) {
                dir.walkTopDown()
                    .maxDepth(12)
                    .onEnter { f -> !(f.isDirectory && f.name == ".trash") }
                    .forEach { f ->
                        if (f.isFile && ScanPaths.isAudio(f.name)) files.add(f)
                    }
            }
        }
        val total = files.size
        onProgress(ScanProgress(scanning = true, done = 0, total = total))

        val dao = db.songs()
        val existing = dao.allSongs().associateBy { it.path }
        val now = System.currentTimeMillis()
        val batch = ArrayList<SongEntity>(64)
        var added = 0
        var updated = 0
        val seen = HashSet<String>(total)

        files.forEachIndexed { i, f ->
            val path = f.absolutePath
            if (!seen.add(path)) return@forEachIndexed
            val prev = existing[path]
            val size = f.length()
            val mtime = f.lastModified()
            if (prev == null || prev.sizeBytes != size || prev.modifiedAt != mtime) {
                batch.add(readSong(f, prev, now, size, mtime))
                if (prev == null) added++ else updated++
                if (batch.size >= 40) {
                    dao.upsertAll(batch.toList())
                    batch.clear()
                }
            }
            if (i % 20 == 0 || i == total - 1) {
                onProgress(ScanProgress(scanning = true, done = i + 1, total = total))
            }
        }
        if (batch.isNotEmpty()) dao.upsertAll(batch.toList())

        val stale = existing.keys.filter { it !in seen }
        if (stale.isNotEmpty()) {
            stale.chunked(200).forEach { dao.deletePaths(it) }
        }
        val result = ScanResult(total = seen.size, added = added, updated = updated, removed = stale.size)
        val summary = if (added == 0 && updated == 0 && stale.isEmpty()) {
            "共 ${seen.size} 首 · 无变化"
        } else {
            "共 ${seen.size} 首 · 新增 $added · 更新 $updated · 移除 ${stale.size}"
        }
        onProgress(ScanProgress(scanning = false, done = seen.size, total = seen.size, summary = summary))
        result
    }

    private fun readSong(file: File, prev: SongEntity?, now: Long, size: Long, mtime: Long): SongEntity {
        val nameParsed = parseName(file.nameWithoutExtension)
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var duration = 0L
        var bitrate = 0
        var sampleRate = 0
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()?.takeIf { it.isNotEmpty() }
            duration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            bitrate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            sampleRate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
        } catch (_: Throwable) {
            // 读不到标签就走文件名兜底
        } finally {
            runCatching { mmr.release() }
        }
        val finalTitle = title?.takeIf { it.length <= 40 } ?: nameParsed.first
        val finalArtist = artist?.takeIf { it.length <= 40 } ?: nameParsed.second
        val finalAlbum = album?.takeIf { it.length <= 40 } ?: ""
        return SongEntity(
            path = file.absolutePath,
            folder = file.parent ?: "",
            title = finalTitle,
            artist = finalArtist,
            album = finalAlbum,
            durationMs = duration,
            format = ScanPaths.extOf(file.name),
            bitrate = bitrate,
            sampleRate = sampleRate,
            sizeBytes = size,
            dateAdded = prev?.dateAdded ?: now,
            lastScanned = now,
            modifiedAt = mtime,
            rawTitle = title,
            rawArtist = artist,
            rawAlbum = album,
        )
    }

    /** 文件名兜底解析：歌名-歌手-ID */
    private fun parseName(base: String): Pair<String, String> {
        val parts = base.split('-').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return base to "未知歌手"
        val noId = if (parts.size >= 2 && parts.last().all { it.isDigit() }) parts.dropLast(1) else parts
        return when {
            noId.size >= 2 -> noId.first() to noId.drop(1).joinToString("-")
            else -> noId.first() to "未知歌手"
        }
    }
}
