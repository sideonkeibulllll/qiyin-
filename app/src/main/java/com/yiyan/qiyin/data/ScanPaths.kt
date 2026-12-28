package com.yiyan.qiyin.data

import android.os.Environment
import java.io.File

/**
 * 曲库目录约定：
 * - 栖音自己的目录 Qiyin 是唯一可写目录，也是默认扫描根
 * - 旧库 音乐qwq 只读，只作为搬迁源
 */
object ScanPaths {
    private val externalRoot: File get() = Environment.getExternalStorageDirectory()

    val ownRoot: String get() = File(externalRoot, "Qiyin").absolutePath
    val legacyRoot: String get() = File(externalRoot, "音乐qwq").absolutePath

    /** 波点转换产出的专用英文文件夹：Qiyin/bodian */
    val bodianImportDir: String get() = File(ownRoot, "bodian").absolutePath

    val AUDIO_EXTS = setOf("flac", "mp3", "ogg", "aac")

    fun isAudio(name: String): Boolean = extOf(name) in AUDIO_EXTS

    fun extOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    /** 写入边界：只有 Qiyin 目录内的路径允许改名 / 写标签 / 移动 / 删除 */
    fun isWritable(path: String): Boolean = isUnder(path, ownRoot)

    fun isUnder(path: String, root: String): Boolean {
        val r = root.trimEnd('/')
        return path == r || path.startsWith("$r/")
    }

    fun folderOf(path: String): String = path.substringBeforeLast('/', "")
}
