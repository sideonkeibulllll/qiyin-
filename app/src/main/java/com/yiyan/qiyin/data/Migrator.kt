package com.yiyan.qiyin.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 搬迁源目录里的一项：顶层文件夹，或直接躺在源根目录下的散装音频 */
data class SourceEntry(
    val label: String,
    val path: String,
    val audioCount: Int,
    val totalBytes: Long,
)

data class MoveProgress(val done: Int = 0, val total: Int = 0, val currentName: String = "")

data class MoveResult(
    val moved: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val movedBytes: Long = 0,
    val errors: List<String> = emptyList(),
)

/**
 * 搬迁：把选中的音频从源目录搬进 Qiyin，保留原相对目录结构。
 * - 同一分区直接 renameTo，几乎瞬间完成；改名失败才回退「复制 + 删源」
 * - 名字里带 awa 的文件夹视为课程录音，一律跳过，原样留在旧库
 * - 目标里已有同名文件就跳过，不覆盖
 */
class Migrator(private val ownRoot: String = ScanPaths.ownRoot) {

    /** 带 awa 的路径段 = 课程录音，不搬 */
    private fun isLecture(relPath: String): Boolean =
        relPath.split('/').any { it.contains("awa", ignoreCase = true) }

    private fun isMovable(f: File, root: File): Boolean {
        if (!f.isFile || !ScanPaths.isAudio(f.name)) return false
        val rel = f.relativeTo(root).path
        return !isLecture(rel)
    }

    fun listEntries(sourceRoot: String): List<SourceEntry> {
        val root = File(sourceRoot)
        if (!root.isDirectory) return emptyList()
        val entries = ArrayList<SourceEntry>()
        val loose = root.listFiles()?.filter { isMovable(it, root) } ?: emptyList()
        if (loose.isNotEmpty()) {
            entries.add(
                SourceEntry(
                    label = "（源目录下的散装歌曲）",
                    path = root.absolutePath,
                    audioCount = loose.size,
                    totalBytes = loose.sumOf { it.length() },
                )
            )
        }
        root.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name }
            ?.forEach { dir ->
                val (count, bytes) = countAudio(dir, root)
                if (count > 0) {
                    entries.add(SourceEntry(dir.name, dir.absolutePath, count, bytes))
                }
            }
        return entries
    }

    private fun countAudio(dir: File, root: File): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        dir.walkTopDown().forEach { f ->
            if (isMovable(f, root)) {
                count++
                bytes += f.length()
            }
        }
        return count to bytes
    }

    /** 把选中项展开成 (源文件, 目标文件) 清单 */
    fun plan(sourceRoot: String, selected: List<SourceEntry>): List<Pair<File, File>> {
        val root = File(sourceRoot)
        val result = ArrayList<Pair<File, File>>()
        selected.forEach { entry ->
            val dir = File(entry.path)
            dir.walkTopDown().forEach { f ->
                if (isMovable(f, root)) {
                    val rel = f.relativeTo(root).path
                    result.add(f to File(ownRoot, rel))
                }
            }
        }
        return result
    }

    suspend fun move(
        sourceRoot: String,
        plan: List<Pair<File, File>>,
        onProgress: (MoveProgress) -> Unit,
    ): MoveResult = withContext(Dispatchers.IO) {
        var moved = 0
        var skipped = 0
        var failed = 0
        var bytes = 0L
        val errors = ArrayList<String>()
        val touchedDirs = HashSet<File>()
        val total = plan.size
        plan.forEachIndexed { i, (src, dst) ->
            onProgress(MoveProgress(done = i, total = total, currentName = src.name))
            if (dst.exists()) {
                skipped++
            } else {
                try {
                    dst.parentFile?.mkdirs()
                    val renamed = src.renameTo(dst)
                    if (renamed && !src.exists() && dst.exists()) {
                        moved++
                        bytes += dst.length()
                        dst.parentFile?.let { touchedDirs.add(it) }
                    } else {
                        // 回退：复制到新家，确认长度一致后再删源
                        src.inputStream().use { input ->
                            dst.outputStream().use { output ->
                                input.copyTo(output, bufferSize = 128 * 1024)
                            }
                        }
                        if (dst.length() == src.length()) {
                            moved++
                            bytes += dst.length()
                            dst.parentFile?.let { touchedDirs.add(it) }
                            if (!src.delete()) {
                                errors.add("${src.name}：已搬进新家，但旧文件没删掉，可手动清理")
                            }
                        } else {
                            failed++
                            errors.add("${src.name}：写入长度不一致")
                            dst.delete()
                        }
                    }
                } catch (t: Throwable) {
                    failed++
                    errors.add("${src.name}：${t.message ?: "未知错误"}")
                }
            }
            if (i % 5 == 0 || i == total - 1) {
                onProgress(MoveProgress(done = i + 1, total = total, currentName = src.name))
            }
        }
        cleanupEmptyDirs(sourceRoot, touchedDirs)
        MoveResult(moved = moved, skipped = skipped, failed = failed, movedBytes = bytes, errors = errors)
    }

    /** 只删空文件夹，绝不碰还有文件的目录 */
    private fun cleanupEmptyDirs(sourceRoot: String, dirs: Set<File>) {
        val rootPath = File(sourceRoot).absolutePath.trimEnd('/')
        dirs.sortedByDescending { it.absolutePath.length }.forEach { start ->
            var dir: File? = start
            while (dir != null && dir.absolutePath != rootPath && dir.absolutePath.startsWith(rootPath)) {
                val children = dir.listFiles()
                if (children == null || children.isNotEmpty()) break
                if (!dir.delete()) break
                dir = dir.parentFile
            }
        }
    }
}
