package com.yiyan.qiyin.ui.screens

import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.SubHead
import com.yiyan.qiyin.data.CoverFetcher
import com.yiyan.qiyin.data.MediaEnricher
import com.yiyan.qiyin.data.ScanPaths
import com.yiyan.qiyin.ui.components.QTopBar
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class BatchItemResult(
    val fileName: String,
    val rid: String = "",
    val coverNote: String? = null,
    val lyricsNote: String? = null,
    val skipReason: String? = null,
)

/**
 * 批量获取封面 / 歌词：选一个文件夹，按资源 ID 取封面（嵌入音频标签）和歌词（同名 .lrc）。
 * 写入只对 Qiyin 目录内的文件开放。
 */
@Composable
fun CoverBatchScreen(
    c: AppContainer,
    onBack: () -> Unit,
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext

    var pickedDir by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var fetchCover by remember { mutableStateOf(true) }
    var fetchLyrics by remember { mutableStateOf(true) }
    var running by remember { mutableStateOf(false) }
    var doneCount by remember { mutableStateOf(0) }
    var totalCount by remember { mutableStateOf(0) }
    var currentName by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<BatchItemResult>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val dir = resolveTreeDir(uri)
        if (dir == null || !dir.isDirectory) {
            pickedDir = null
            files = emptyList()
            message = "无法解析所选文件夹的本地路径，换一个试试"
            return@rememberLauncherForActivityResult
        }
        pickedDir = dir.absolutePath
        results = emptyList()
        message = null
        scanning = true
        scope.launch {
            val list = withContext(Dispatchers.IO) { scanAudio(dir) }
            files = list
            scanning = false
            message = if (list.isEmpty()) "这个文件夹里没有可处理的音频" else null
        }
    }

    BackHandler(enabled = running) { }

    val start: () -> Unit = start@{
        if (running || scanning) return@start
        if (files.isEmpty()) {
            message = "先选择有音频的文件夹"
            return@start
        }
        if (!fetchCover && !fetchLyrics) {
            message = "至少勾选封面或歌词"
            return@start
        }
        running = true
        doneCount = 0
        totalCount = files.size
        results = emptyList()
        message = null
        scope.launch {
            val acc = ArrayList<BatchItemResult>()
            for ((idx, f) in files.withIndex()) {
                currentName = f.name
                val row = withContext(Dispatchers.IO) {
                    if (!ScanPaths.isWritable(f.absolutePath)) {
                        return@withContext BatchItemResult(f.name, skipReason = "跳过：不在 Qiyin 目录内（只写入 Qiyin）")
                    }
                    val rid = MediaEnricher.resolveRid(f.absolutePath)
                    if (rid.isBlank()) {
                        return@withContext BatchItemResult(f.name, skipReason = "跳过：没找到资源 ID")
                    }
                    var coverNote: String? = null
                    var lyricsNote: String? = null
                    if (fetchCover) {
                        val bytes = CoverFetcher.fetchCoverByRid(rid)
                        coverNote = if (bytes == null) {
                            "封面：未找到"
                        } else {
                            MediaEnricher.embedCover(appContext, f.absolutePath, bytes)
                                .fold({ "封面已嵌入" }, { "封面失败：${it.message}" })
                        }
                    }
                    if (fetchLyrics) {
                        val lrc = CoverFetcher.fetchLyricsByRid(rid)
                        lyricsNote = if (lrc == null) {
                            "歌词：无"
                        } else {
                            MediaEnricher.writeLyrics(f.absolutePath, lrc)
                                .fold({ "歌词已保存" }, { "歌词失败：${it.message}" })
                        }
                    }
                    BatchItemResult(f.name, rid, coverNote, lyricsNote)
                }
                acc.add(row)
                results = acc.toList()
                doneCount = idx + 1
            }
            running = false
            currentName = ""
            val success = acc.count { it.skipReason == null }
            val skipped = acc.count { it.skipReason != null }
            message = "处理完成：成功 $success 个，跳过 $skipped 个"
            if (success > 0) c.library.rescan()
        }
    }

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "批量封面歌词", onBack = if (running) null else onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("按资源 ID 批量补封面和歌词", style = QType.sub, color = q.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "先看文件名末尾的 -数字 当资源 ID，没有就按歌名 + 歌手去酷我搜；封面会嵌入音频文件标签，歌词存成同目录同名 .lrc。只写入 Qiyin 目录内的文件，联网只发生在点开始之后。",
                        style = QType.small,
                        color = q.inkSoft,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            QButton(
                text = if (pickedDir == null) "选择文件夹" else "重新选择文件夹",
                onClick = { picker.launch(null) },
                icon = null,
                variant = BtnVariant.Outlined,
                size = BtnSize.Md,
                enabled = !running && !scanning,
                loading = scanning,
                modifier = Modifier.fillMaxWidth(),
            )

            if (pickedDir != null) {
                Spacer(Modifier.height(10.dp))
                Panel(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Column {
                        Text(pickedDir!!, style = QType.monoSmall, color = q.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text("共 ${files.size} 首音频", style = QType.small, color = q.inkFaint)
                    }
                }
            }

            if (message != null) {
                Spacer(Modifier.height(10.dp))
                Panel(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text(message!!, style = QType.small, color = q.ink)
                }
            }

            if (files.isNotEmpty()) {
                SubHead("要获取的内容", "已选 ${files.size} 首")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !running) { fetchCover = !fetchCover },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = fetchCover,
                        onCheckedChange = null,
                        enabled = !running,
                        colors = CheckboxDefaults.colors(
                            checkedColor = q.primary,
                            checkmarkColor = q.onPrimary,
                            uncheckedColor = q.inkFaint,
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text("获取封面（嵌入音频文件标签）", style = QType.small, color = q.ink)
                        Text("按 700px 封面写入 FLAC / MP3 / OGG 的封面块", style = QType.small, color = q.inkFaint)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !running) { fetchLyrics = !fetchLyrics },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = fetchLyrics,
                        onCheckedChange = null,
                        enabled = !running,
                        colors = CheckboxDefaults.colors(
                            checkedColor = q.primary,
                            checkmarkColor = q.onPrimary,
                            uncheckedColor = q.inkFaint,
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text("获取歌词（存同名 .lrc）", style = QType.small, color = q.ink)
                        Text("纯音乐或接口没返回歌词就跳过", style = QType.small, color = q.inkFaint)
                    }
                }

                Spacer(Modifier.height(10.dp))
                QButton(
                    text = if (running) "处理中 $doneCount/$totalCount" else "开始获取",
                    onClick = start,
                    enabled = !running && !scanning && (fetchCover || fetchLyrics),
                    loading = running,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (running && currentName.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "处理中 $doneCount/$totalCount · 正在处理：$currentName",
                        style = QType.small,
                        color = q.inkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (results.isNotEmpty()) {
                val ok = results.count { it.skipReason == null }
                val skip = results.size - ok
                SubHead("处理结果", "$ok 成功 · $skip 跳过")
                Panel(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        results.forEach { r ->
                            Column {
                                Text(
                                    r.fileName,
                                    style = QType.small,
                                    color = q.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (r.skipReason != null) {
                                    Text(r.skipReason, style = QType.small, color = q.warning)
                                } else {
                                    val line = buildString {
                                        if (r.rid.isNotBlank()) append("ID ${r.rid}")
                                        if (r.coverNote != null) {
                                            if (isNotEmpty()) append(" · ")
                                            append(r.coverNote)
                                        }
                                        if (r.lyricsNote != null) {
                                            if (isNotEmpty()) append(" · ")
                                            append(r.lyricsNote)
                                        }
                                    }
                                    Text(line, style = QType.small, color = q.success)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "处理完会重新扫一遍曲库，封面和歌词在播放页立刻能看到；搜不到的歌会跳过，不会硬配。",
                style = QType.small,
                color = q.inkFaint,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 把 SAF 选中的 tree URI 解析成 primary 卷下的本地路径 */
private fun resolveTreeDir(uri: Uri): File? = runCatching {
    val docId = DocumentsContract.getTreeDocumentId(uri)
    val parts = docId.split(':', limit = 2)
    val volume = parts[0]
    val rel = parts.getOrElse(1) { "" }
    val base = if (volume.equals("primary", ignoreCase = true)) {
        Environment.getExternalStorageDirectory()
    } else {
        File("/storage/$volume")
    }
    val dir = if (rel.isBlank()) base else File(base, rel)
    dir.takeIf { it.isDirectory }
}.getOrNull()

private fun scanAudio(dir: File): List<File> {
    val out = ArrayList<File>()
    dir.walkTopDown()
        .maxDepth(12)
        .onEnter { f -> !(f.isDirectory && f.name == ".trash") }
        .forEach { f ->
            if (f.isFile && ScanPaths.isAudio(f.name)) out.add(f)
        }
    out.sortBy { it.absolutePath }
    return out
}
