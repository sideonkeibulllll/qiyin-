package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.db.TrashEntity
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.QChip
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.core.ui.SubHead
import com.yiyan.qiyin.data.MessyDetector
import com.yiyan.qiyin.data.NameFormatter
import com.yiyan.qiyin.data.Organizer
import com.yiyan.qiyin.data.ScanPaths
import com.yiyan.qiyin.ui.components.CoverArt
import com.yiyan.qiyin.ui.components.QTopBar
import com.yiyan.qiyin.ui.components.fmtDate
import kotlinx.coroutines.launch

fun SongEntity.isMessy(): Boolean = MessyDetector.isMessy(
    rawTitle = rawTitle,
    rawAlbum = rawAlbum,
    rawArtist = rawArtist,
    title = title,
    album = album,
    fileName = path.substringAfterLast('/'),
)

/* ---------------------------------------------------------------------------
 * 整理中心首页
 * ------------------------------------------------------------------------- */

@Composable
fun OrganizeHomeScreen(
    c: AppContainer,
    songs: List<SongEntity>,
    onBack: () -> Unit,
    onOpenWorkbench: (String) -> Unit,
    onOpenTrash: () -> Unit,
) {
    val q = LocalQ.current
    val trash by c.library.trash.collectAsState()
    val scope = rememberCoroutineScope()
    val messy = remember(songs) { songs.filter { it.isMessy() } }
    val folders = remember(songs) {
        songs.filter { ScanPaths.isWritable(it.path) }
            .groupingBy { it.folder }
            .eachCount()
            .entries
            .sortedBy { relativeFolderLabel(it.key).lowercase() }
            .map { it.key to it.value }
    }
    var editing by remember { mutableStateOf<SongEntity?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "整理中心", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            if (message != null) {
                Panel(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text(message!!, style = QType.small, color = q.success)
                }
                Spacer(Modifier.height(8.dp))
            }

            SubHead("待整理", "${messy.size} 首")
            if (messy.isEmpty()) {
                Panel(modifier = Modifier.fillMaxWidth()) {
                    Text("没有发现乱名歌曲，标签看着都挺干净。", style = QType.small, color = q.inkSoft)
                }
            } else {
                Panel(modifier = Modifier.fillMaxWidth(), padding = 6.dp) {
                    Column {
                        messy.take(6).forEach { s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editing = s }
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.title, style = QType.sub, color = q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        s.path.substringAfterLast('/'),
                                        style = QType.monoSmall,
                                        color = q.inkFaint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(QIcons.edit, contentDescription = "改标签", tint = q.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (messy.size > 6) {
                            Text(
                                "还有 ${messy.size - 6} 首，去文件夹工作台里一起处理",
                                style = QType.small,
                                color = q.inkFaint,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("点一首改标签；批量格式化请进「按文件夹整理」。", style = QType.small, color = q.inkFaint)
            }

            SubHead("按文件夹整理", "${folders.size} 个文件夹")
            Text("选一个文件夹：批量格式化改名、移动、删进回收站、改标签。", style = QType.small, color = q.inkFaint)
            Spacer(Modifier.height(10.dp))
            if (folders.isEmpty()) {
                Panel(modifier = Modifier.fillMaxWidth()) {
                    Text("Qiyin 目录里还没有歌。", style = QType.small, color = q.inkSoft)
                }
            } else {
                Panel(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
                    Column {
                        folders.forEach { (folder, count) ->
                            SimpleRow(
                                icon = QIcons.folder,
                                title = relativeFolderLabel(folder).substringAfterLast('/'),
                                note = "${relativeFolderLabel(folder)} · $count 首",
                            ) { onOpenWorkbench(folder) }
                        }
                    }
                }
            }

            SubHead("回收站", "${trash.size} 首")
            Panel(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
                SimpleRow(
                    icon = QIcons.trash,
                    title = "回收站",
                    note = if (trash.isEmpty()) "空的，删掉的歌会先来这里" else "有 ${trash.size} 首待处理，可恢复",
                    onClick = onOpenTrash,
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    editing?.let { song ->
        TagEditDialog(
            song = song,
            onDismiss = { editing = null },
            onSave = { t, a, al ->
                scope.launch {
                    val res = c.organizer.writeTags(song, t, a, al)
                    editing = null
                    message = if (res.isSuccess) "标签已写回：$t"
                    else "写标签失败：${res.exceptionOrNull()?.message ?: "未知错误"}"
                }
            },
        )
    }
}

/* ---------------------------------------------------------------------------
 * 文件夹工作台
 * ------------------------------------------------------------------------- */

@Composable
fun WorkbenchScreen(
    c: AppContainer,
    folder: String,
    allSongs: List<SongEntity>,
    onBack: () -> Unit,
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    val songs = remember(allSongs, folder) { allSongs.filter { it.folder == folder } }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var message by remember { mutableStateOf<String?>(null) }
    var showRename by remember { mutableStateOf(false) }
    var showMove by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SongEntity?>(null) }
    var busy by remember { mutableStateOf(false) }

    val selectedSongs = remember(songs, selected) { songs.filter { it.path in selected } }

    Column(Modifier.fillMaxSize()) {
        QTopBar(
            title = "整理 · " + relativeFolderLabel(folder).substringAfterLast('/'),
            onBack = onBack,
            action = {
                Text("${songs.size} 首", style = QType.mono, color = q.inkFaint)
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                relativeFolderLabel(folder),
                style = QType.monoSmall,
                color = q.inkFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            if (message != null) {
                Panel(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Text(message!!, style = QType.small, color = q.inkSoft)
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                QButton(
                    text = if (selected.size == songs.size && songs.isNotEmpty()) "取消全选" else "全选",
                    onClick = {
                        selected = if (selected.size == songs.size) emptySet() else songs.map { it.path }.toSet()
                    },
                    variant = BtnVariant.Outlined,
                    size = BtnSize.Sm,
                )
                Text("已选 ${selected.size} 首", style = QType.small, color = q.inkSoft, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QButton(
                    text = "格式化重命名",
                    onClick = { showRename = true },
                    size = BtnSize.Sm,
                    enabled = selectedSongs.isNotEmpty() && !busy,
                    modifier = Modifier.weight(1f),
                )
                QButton(
                    text = "移动",
                    onClick = { showMove = true },
                    variant = BtnVariant.Outlined,
                    size = BtnSize.Sm,
                    enabled = selectedSongs.isNotEmpty() && !busy,
                    modifier = Modifier.weight(1f),
                )
                QButton(
                    text = "删除",
                    onClick = { showDelete = true },
                    variant = BtnVariant.Danger,
                    size = BtnSize.Sm,
                    enabled = selectedSongs.isNotEmpty() && !busy,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text("点歌曲勾选，右侧铅笔改标签。删除先进回收站，可恢复。", style = QType.small, color = q.inkFaint)
            Spacer(Modifier.height(8.dp))

            if (songs.isEmpty()) {
                EmptyHint("这个文件夹里没有歌了", "可能已经改名或移走，回上一页重新选一个")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    items(songs, key = { it.path }) { s ->
                        val on = s.path in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selected = if (on) selected - s.path else selected + s.path }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CheckSquare(on)
                            Spacer(Modifier.width(10.dp))
                            CoverArt(s.title + s.artist, Modifier.size(40.dp), corner = 8.dp, coverPath = s.path)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, style = QType.sub, color = q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    s.path.substringAfterLast('/'),
                                    style = QType.monoSmall,
                                    color = q.inkFaint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            QIconButton(
                                icon = QIcons.edit,
                                onClick = { editing = s },
                                contentDescription = "改标签",
                                tint = q.inkSoft,
                                size = 34.dp,
                                iconSize = 17.dp,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRename) {
        RenameDialog(
            organizer = c.organizer,
            songs = selectedSongs,
            onDismiss = { showRename = false },
            onDone = { msg ->
                showRename = false
                message = msg
                selected = emptySet()
                c.library.rescan()
            },
        )
    }
    if (showMove) {
        MoveDialog(
            c = c,
            songs = selectedSongs,
            allSongs = allSongs,
            onDismiss = { showMove = false },
            onDone = { msg ->
                showMove = false
                message = msg
                selected = emptySet()
                c.library.rescan()
            },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除 ${selectedSongs.size} 首？", style = QType.h3) },
            text = { Text("会先移进 Qiyin/.trash 回收站，随时可以恢复。", style = QType.small) },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    busy = true
                    scope.launch {
                        val res = c.organizer.deleteToTrash(selectedSongs)
                        busy = false
                        message = "已移进回收站 ${res.deleted} 首" + if (res.failed > 0) "，失败 ${res.failed} 首" else ""
                        selected = emptySet()
                        c.library.rescan()
                    }
                }) { Text("删除", color = q.error) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } },
        )
    }
    editing?.let { song ->
        TagEditDialog(
            song = song,
            onDismiss = { editing = null },
            onSave = { t, a, al ->
                scope.launch {
                    val res = c.organizer.writeTags(song, t, a, al)
                    editing = null
                    message = if (res.isSuccess) "标签已写回：$t" else "写标签失败：${res.exceptionOrNull()?.message ?: "未知错误"}"
                }
            },
        )
    }
}

/* ---------------------------------------------------------------------------
 * 重命名 / 移动 / 改标签 对话框
 * ------------------------------------------------------------------------- */

@Composable
private fun RenameDialog(
    organizer: Organizer,
    songs: List<SongEntity>,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit,
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    var template by remember { mutableStateOf(NameFormatter.Template.TitleArtist) }
    val plan = remember(songs, template) { organizer.planRename(songs, template) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("格式化重命名", style = QType.h3) },
        text = {
            Column {
                Text("选模板，下面就是改名预览，确认后才会动文件。", style = QType.small, color = q.inkSoft)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NameFormatter.Template.entries.forEach { t ->
                        QChip(text = t.label, selected = template == t, onClick = { template = t })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    plan.take(30).forEach { item ->
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(
                                item.song.path.substringAfterLast('/'),
                                style = QType.monoSmall,
                                color = q.inkFaint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "→ " + item.newName + when {
                                    item.unchanged -> "（不变）"
                                    item.conflict -> "（重名跳过）"
                                    else -> ""
                                },
                                style = QType.monoSmall,
                                color = when {
                                    item.conflict -> q.error
                                    item.unchanged -> q.inkFaint
                                    else -> q.primary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (plan.size > 30) {
                        Text("… 还有 ${plan.size - 30} 首", style = QType.monoSmall, color = q.inkFaint)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        val res = organizer.applyRename(plan)
                        onDone("改名完成：成功 ${res.renamed}，跳过 ${res.skipped}，失败 ${res.failed}" + if (res.errors.isNotEmpty()) "（${res.errors.first()}）" else "")
                    }
                },
            ) { Text("确认改名") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") } },
    )
}

@Composable
private fun MoveDialog(
    c: AppContainer,
    songs: List<SongEntity>,
    allSongs: List<SongEntity>,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit,
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    val folders = remember(allSongs) {
        allSongs.map { it.folder }
            .filter { ScanPaths.isUnder(it, ScanPaths.ownRoot) }
            .distinct()
            .sortedBy { relativeFolderLabel(it).lowercase() }
    }
    var target by remember { mutableStateOf(folders.firstOrNull() ?: ScanPaths.ownRoot) }
    var newFolder by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("移动 ${songs.size} 首到…", style = QType.h3) },
        text = {
            Column {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    folders.forEach { f ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { target = f }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CheckSquare(target == f)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                relativeFolderLabel(f),
                                style = QType.small,
                                color = q.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newFolder,
                    onValueChange = { newFolder = it },
                    placeholder = { Text("或在 Qiyin 下新建文件夹…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    val dest = if (newFolder.isNotBlank()) {
                        ScanPaths.ownRoot.trimEnd('/') + "/" + NameFormatter.sanitize(newFolder)
                    } else target
                    busy = true
                    scope.launch {
                        val res = c.organizer.moveSongsTo(songs, dest)
                        onDone("移动完成：成功 ${res.moved}，跳过 ${res.skipped}，失败 ${res.failed}" + if (res.errors.isNotEmpty()) "（${res.errors.first()}）" else "")
                    }
                },
            ) { Text("确认移动") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") } },
    )
}

@Composable
private fun TagEditDialog(
    song: SongEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(song.artist) }
    var album by remember { mutableStateOf(song.album) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑标签", style = QType.h3) },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("歌名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("歌手") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("专辑") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("会写回音频文件本身（FLAC / MP3 / OGG），写成功才更新曲库。", style = QType.monoSmall, color = com.yiyan.qiyin.core.theme.LocalQ.current.inkFaint)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, artist, album) }, enabled = title.isNotBlank()) { Text("写回文件") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/* ---------------------------------------------------------------------------
 * 回收站
 * ------------------------------------------------------------------------- */

@Composable
fun TrashScreen(
    c: AppContainer,
    onBack: () -> Unit,
) {
    val q = LocalQ.current
    val trash by c.library.trash.collectAsState()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "回收站", onBack = onBack, action = { Text("${trash.size} 首", style = QType.mono, color = q.inkFaint) })
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            if (message != null) {
                Panel(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Text(message!!, style = QType.small, color = q.inkSoft)
                }
                Spacer(Modifier.height(8.dp))
            }
            Text("删掉的歌先躺在这里，恢复会放回原来的文件夹。", style = QType.small, color = q.inkFaint)
            Spacer(Modifier.height(10.dp))
            if (trash.isEmpty()) {
                EmptyHint("回收站是空的", "整理中心里删掉的歌会先来这里")
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(trash, key = { it.originalPath }) { t: TrashEntity ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = QType.sub, color = q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${t.artist} · ${fmtDate(t.deletedAt)}",
                                    style = QType.small,
                                    color = q.inkFaint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            QButton(
                                text = "恢复",
                                onClick = {
                                    scope.launch {
                                        val ok = c.organizer.restore(t)
                                        message = if (ok) "已恢复：${t.title}" else "恢复失败：原位置已有同名文件"
                                        c.library.rescan()
                                    }
                                },
                                variant = BtnVariant.Outlined,
                                size = BtnSize.Sm,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                QButton(
                    text = "清空回收站",
                    onClick = { confirmEmpty = true },
                    variant = BtnVariant.Danger,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("清空回收站？", style = QType.h3) },
            text = { Text("里面的 ${trash.size} 首歌会被永久删除，找不回来了。", style = QType.small) },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    scope.launch {
                        val n = c.organizer.emptyTrash()
                        message = "已永久删除 $n 个文件"
                        c.library.rescan()
                    }
                }) { Text("永久删除", color = q.error) }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun CheckSquare(on: Boolean) {
    val q = LocalQ.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(shape)
            .background(if (on) q.primary else Color.Transparent)
            .border(1.5.dp, if (on) q.primary else q.line, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(QIcons.check, contentDescription = null, tint = q.onPrimary, modifier = Modifier.size(14.dp))
    }
}
