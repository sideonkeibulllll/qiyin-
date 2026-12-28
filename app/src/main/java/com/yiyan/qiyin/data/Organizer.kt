package com.yiyan.qiyin.data

import com.yiyan.qiyin.core.db.QiyinDatabase
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.db.TrashEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey

/**
 * 整理中心的干活层：改名 / 移动 / 删除到回收站 / 恢复 / 写标签。
 * 所有写操作只对 Qiyin 目录内的文件开放（ScanPaths.isWritable 兜底）。
 */
class Organizer(private val db: QiyinDatabase) {

    data class RenameItem(
        val song: SongEntity,
        val newName: String,
        val newPath: String,
        val conflict: Boolean,
        val unchanged: Boolean,
    )

    data class RenameResult(val renamed: Int = 0, val skipped: Int = 0, val failed: Int = 0, val errors: List<String> = emptyList())
    data class MoveResult(val moved: Int = 0, val skipped: Int = 0, val failed: Int = 0, val errors: List<String> = emptyList())
    data class DeleteResult(val deleted: Int = 0, val failed: Int = 0, val errors: List<String> = emptyList())

    /** 生成改名预览，不碰文件 */
    fun planRename(songs: List<SongEntity>, template: NameFormatter.Template): List<RenameItem> {
        val taken = HashSet<String>()
        return songs.map { s ->
            val base = File(s.path).nameWithoutExtension
            val newName = NameFormatter.format(template, s.title, s.artist, base) + "." + s.format
            val newPath = s.folder.trimEnd('/') + "/" + newName
            val unchanged = newPath == s.path
            val conflict = !unchanged && (taken.contains(newPath) || File(newPath).exists())
            taken.add(newPath)
            RenameItem(s, newName, newPath, conflict, unchanged)
        }
    }

    suspend fun applyRename(items: List<RenameItem>): RenameResult = withContext(Dispatchers.IO) {
        var renamed = 0
        var skipped = 0
        var failed = 0
        val errors = ArrayList<String>()
        items.forEach { item ->
            when {
                item.unchanged -> skipped++
                item.conflict -> {
                    skipped++
                    errors.add("${item.song.title}：目标名已被占用，跳过")
                }
                !ScanPaths.isWritable(item.song.path) -> {
                    skipped++
                    errors.add("${item.song.title}：不在 Qiyin 目录内，只读跳过")
                }
                else -> {
                    val ok = runCatching { File(item.song.path).renameTo(File(item.newPath)) }.getOrDefault(false)
                    if (ok) {
                        runCatching { db.songs().movePath(item.song.path, item.newPath, item.song.folder) }
                        runCatching { db.playlists().updatePath(item.song.path, item.newPath) }
                        runCatching { db.favorites().updatePath(item.song.path, item.newPath) }
                        renamed++
                    } else {
                        failed++
                        errors.add("${item.song.title}：改名失败（可能目标已存在）")
                    }
                }
            }
        }
        RenameResult(renamed, skipped, failed, errors)
    }

    suspend fun moveSongsTo(songs: List<SongEntity>, targetFolder: String): MoveResult = withContext(Dispatchers.IO) {
        var moved = 0
        var skipped = 0
        var failed = 0
        val errors = ArrayList<String>()
        val target = targetFolder.trimEnd('/')
        if (!ScanPaths.isUnder(target, ScanPaths.ownRoot)) {
            return@withContext MoveResult(failed = songs.size, errors = listOf("目标不在 Qiyin 目录内，不允许写入"))
        }
        File(target).mkdirs()
        songs.forEach { song ->
            val src = File(song.path)
            val dst = File(target, src.name)
            when {
                !ScanPaths.isWritable(song.path) -> {
                    skipped++
                    errors.add("${song.title}：不在 Qiyin 目录内，只读跳过")
                }
                dst.exists() -> {
                    skipped++
                    errors.add("${song.title}：目标文件夹已有同名文件，跳过")
                }
                !src.exists() -> {
                    failed++
                    errors.add("${song.title}：源文件不见了")
                }
                runCatching { src.renameTo(dst) }.getOrDefault(false) -> {
                    runCatching { db.songs().movePath(song.path, dst.absolutePath, target) }
                    runCatching { db.playlists().updatePath(song.path, dst.absolutePath) }
                    runCatching { db.favorites().updatePath(song.path, dst.absolutePath) }
                    moved++
                }
                else -> {
                    failed++
                    errors.add("${song.title}：移动失败")
                }
            }
        }
        MoveResult(moved, skipped, failed, errors)
    }

    suspend fun deleteToTrash(songs: List<SongEntity>): DeleteResult = withContext(Dispatchers.IO) {
        var deleted = 0
        var failed = 0
        val errors = ArrayList<String>()
        val trashDir = File(ScanPaths.ownRoot, ".trash")
        if (!trashDir.exists()) trashDir.mkdirs()
        val now = System.currentTimeMillis()
        songs.forEach { song ->
            if (!ScanPaths.isWritable(song.path)) {
                failed++
                errors.add("${song.title}：不在 Qiyin 目录内，只读跳过")
                return@forEach
            }
            val src = File(song.path)
            val dst = File(trashDir, "${now}_${src.name}")
            if (!src.exists()) {
                failed++
                errors.add("${song.title}：源文件不见了")
                return@forEach
            }
            val ok = runCatching { src.renameTo(dst) }.getOrDefault(false)
            if (ok) {
                runCatching {
                    db.trash().add(TrashEntity(song.path, dst.absolutePath, now, song.title, song.artist))
                    db.songs().deletePaths(listOf(song.path))
                    db.playlists().removeEverywhere(song.path)
                    db.favorites().remove(song.path)
                }
                deleted++
            } else {
                failed++
                errors.add("${song.title}：删除失败")
            }
        }
        DeleteResult(deleted, failed, errors)
    }

    suspend fun restore(entry: TrashEntity): Boolean = withContext(Dispatchers.IO) {
        val dst = File(entry.originalPath)
        if (dst.exists()) return@withContext false
        dst.parentFile?.mkdirs()
        val ok = runCatching { File(entry.trashPath).renameTo(dst) }.getOrDefault(false)
        if (ok) runCatching { db.trash().remove(entry.originalPath) }
        ok
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val dir = File(ScanPaths.ownRoot, ".trash")
        var n = 0
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.delete()) n++
        }
        runCatching { db.trash().clear() }
        n
    }

    /** 写标签：FLAC / MP3 / OGG 走 jaudiotagger，写成功再更新数据库 */
    suspend fun writeTags(song: SongEntity, title: String, artist: String, album: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!ScanPaths.isWritable(song.path)) throw IllegalStateException("只允许改 Qiyin 目录内的文件")
                val t = title.trim()
                val a = artist.trim()
                val al = album.trim()
                if (t.isEmpty()) throw IllegalStateException("歌名不能为空")
                val audioFile = AudioFileIO.read(File(song.path))
                val tag = audioFile.tagOrCreateAndSetDefault
                tag.setField(FieldKey.TITLE, t)
                tag.setField(FieldKey.ARTIST, a)
                tag.setField(FieldKey.ALBUM, al)
                audioFile.commit()
                db.songs().updateTags(song.path, t, a, al)
            }
        }
}
