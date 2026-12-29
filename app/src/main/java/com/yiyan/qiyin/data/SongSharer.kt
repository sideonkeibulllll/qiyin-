package com.yiyan.qiyin.data

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.yiyan.qiyin.core.db.SongEntity
import java.io.File

/** 把歌曲文件通过系统分享面板发出去 */
object SongSharer {
    fun share(context: Context, song: SongEntity): String? {
        val file = File(song.path)
        if (!file.isFile) return "文件不见了（可能在应用外被移动或删除）"
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeOf(song.format)
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, song.title)
                putExtra(
                    Intent.EXTRA_TEXT,
                    if (song.artist.isBlank()) song.title else "${song.title} - ${song.artist}",
                )
                clipData = ClipData.newUri(context.contentResolver, song.title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, "分享歌曲")
            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }.exceptionOrNull()?.let { it.message ?: "无法唤起分享面板" }
    }

    private fun mimeOf(format: String): String = when (format.lowercase()) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        "aac" -> "audio/aac"
        "wav" -> "audio/wav"
        else -> "audio/*"
    }
}
