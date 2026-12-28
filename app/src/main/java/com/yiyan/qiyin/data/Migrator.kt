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

data class CopyProgress(val done: Int = 0, val total: Int = 0, val currentName: String = "")

data class CopyResult(
    val copied: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val copiedBytes: Long = 0,
    val errors: List<String> = emptyList(),
)

/**
 * 搬迁：只读源目录，把选中的音频复制进 Qiyin，保留原相对目录结构。
 * 不删源、不覆盖已有文件（重名跳过并计数）。
 */
class Migrator(private val ownRoot: String = ScanPaths.ownRoot) {

    fun listEntries(sourceRoot: String): List<SourceEntry> {
        val root = File(sourceRoot)
        if (!root.isDirectory) return emptyList()
        val entries = ArrayList<SourceEntry>()
        val loose = root.listFiles()?.filter { it.isFile && ScanPaths.isAudio(it.name) } ?: emptyList()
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
                val (count, bytes) = countAudio(dir)
                if (count > 0) {
                    entries.add(SourceEntry(dir.name, dir.absolutePath, count, bytes))
                }
            }
        return entries
    }

    private fun countAudio(dir: File): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile && ScanPaths.isAudio(f.name)) {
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
                if (f.isFile && ScanPaths.isAudio(f.name)) {
                    val rel = f.relativeTo(root).path
                    result.add(f to File(ownRoot, rel))
                }
            }
        }
        return result
    }

    suspend fun copy(
        plan: List<Pair<File, File>>,
        onProgress: (CopyProgress) -> Unit,
    ): CopyResult = withContext(Dispatchers.IO) {
        var copied = 0
        var skipped = 0
        var failed = 0
        var bytes = 0L
        val errors = ArrayList<String>()
        val total = plan.size
        plan.forEachIndexed { i, (src, dst) ->
            onProgress(CopyProgress(done = i, total = total, currentName = src.name))
            if (dst.exists()) {
                skipped++
            } else {
                try {
                    dst.parentFile?.mkdirs()
                    src.inputStream().use { input ->
                        dst.outputStream().use { output ->
                            input.copyTo(output, bufferSize = 128 * 1024)
                        }
                    }
                    if (dst.length() == src.length()) {
                        copied++
                        bytes += dst.length()
                    } else {
                        failed++
                        errors.add("${src.name}：写入长度不一致")
                        dst.delete()
                    }
                } catch (t: Throwable) {
                    failed++
                    errors.add("${src.name}：${t.message ?: "未知错误"}")
                }
            }
            if (i % 5 == 0 || i == total - 1) {
                onProgress(CopyProgress(done = i + 1, total = total, currentName = src.name))
            }
        }
        CopyResult(copied = copied, skipped = skipped, failed = failed, copiedBytes = bytes, errors = errors)
    }
}
