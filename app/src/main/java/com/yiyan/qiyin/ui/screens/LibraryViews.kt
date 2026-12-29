package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.data.ScanPaths
import com.yiyan.qiyin.player.PlayerController
import com.yiyan.qiyin.ui.components.CoverArt
import com.yiyan.qiyin.ui.components.QTopBar
import com.yiyan.qiyin.ui.components.fmtDuration

fun relativeFolderLabel(folder: String): String {
    val own = ScanPaths.ownRoot
    return if (folder.startsWith(own)) {
        folder.removePrefix(own).trimStart('/').ifEmpty { "Qiyin 根目录" }
    } else folder
}

fun isFolderHidden(folder: String, hidden: List<String>): Boolean =
    hidden.any { folder == it || folder.startsWith("$it/") }

/* ---------------------------------------------------------------------------
 * 文件夹视图
 * ------------------------------------------------------------------------- */

@Composable
fun FoldersView(
    songs: List<SongEntity>,
    hidden: List<String>,
    onOpenFolder: (String) -> Unit,
) {
    val q = LocalQ.current
    val rows = remember(songs, hidden) {
        val visible = songs.filter { !isFolderHidden(it.folder, hidden) }
        val counts = visible.groupingBy { it.folder }.eachCount()
        counts.entries
            .sortedBy { relativeFolderLabel(it.key).lowercase() }
            .map { (folder, count) ->
                val label = relativeFolderLabel(folder)
                val depth = (label.count { it == '/' }).coerceAtLeast(0)
                Triple(folder, count, depth to label)
            }
    }
    if (rows.isEmpty()) {
        EmptyHint("文件夹视图还是空的", "搬进歌曲后，这里按文件夹列出")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(rows, key = { it.first }) { (folder, count, meta) ->
            val (depth, label) = meta
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFolder(folder) }
                    .padding(start = (20 + depth * 16).dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(QIcons.folder, contentDescription = null, tint = q.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        label.substringAfterLast('/'),
                        style = QType.sub,
                        color = q.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (depth > 0) {
                        Text(
                            label.substringBeforeLast('/', ""),
                            style = QType.monoSmall,
                            color = q.inkFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text("$count 首", style = QType.mono, color = q.inkFaint)
                Spacer(Modifier.width(4.dp))
                Icon(QIcons.chevronRight, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/* ---------------------------------------------------------------------------
 * 艺术家 / 专辑视图
 * ------------------------------------------------------------------------- */

@Composable
fun GroupView(
    songs: List<SongEntity>,
    hidden: List<String>,
    keyOf: (SongEntity) -> String,
    subOf: (SongEntity) -> String,
    onOpen: (String) -> Unit,
) {
    val q = LocalQ.current
    val groups = remember(songs, hidden) {
        songs.filter { !isFolderHidden(it.folder, hidden) }
            .groupBy { keyOf(it).ifBlank { "未知" } }
            .entries
            .sortedByDescending { it.value.size }
            .map { it.key to it.value }
    }
    if (groups.isEmpty()) {
        EmptyHint("这里还是空的", "曲库有歌后自动分组")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(groups, key = { it.first }) { (name, list) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(name) }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(seed = name, modifier = Modifier.size(44.dp), corner = 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = QType.sub, color = q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        subOf(list.first()).takeIf { it.isNotBlank() } ?: "${list.size} 首",
                        style = QType.small,
                        color = q.inkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("${list.size} 首", style = QType.mono, color = q.inkFaint)
                Spacer(Modifier.width(4.dp))
                Icon(QIcons.chevronRight, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/* ---------------------------------------------------------------------------
 * 通用歌曲列表页（文件夹 / 艺术家 / 专辑 / 收藏 / 歌单 / 智能列表 详情）
 * ------------------------------------------------------------------------- */

@Composable
fun SongListScreen(
    title: String,
    subtitle: String,
    songs: List<SongEntity>,
    player: PlayerController,
    source: String,
    onBack: () -> Unit,
    onLongPress: (SongEntity) -> Unit,
    topActions: (@Composable () -> Unit)? = null,
    trailing: Pair<ImageVector, (SongEntity) -> Unit>? = null,
) {
    val q = LocalQ.current
    Column(Modifier.fillMaxSize()) {
        QTopBar(title = title, onBack = onBack, action = topActions)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(subtitle, style = QType.small, color = q.inkFaint)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QButton(
                            text = "播放全部",
                            onClick = { if (songs.isNotEmpty()) player.playQueue(songs, 0, source) },
                            icon = QIcons.play,
                            size = BtnSize.Sm,
                            enabled = songs.isNotEmpty(),
                        )
                        QButton(
                            text = "随机播放",
                            onClick = { if (songs.isNotEmpty()) player.playQueue(songs.shuffled(), 0, source) },
                            variant = com.yiyan.qiyin.core.ui.BtnVariant.Outlined,
                            icon = QIcons.shuffle,
                            size = BtnSize.Sm,
                            enabled = songs.isNotEmpty(),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
            if (songs.isEmpty()) {
                item { EmptyHint("这里还没有歌", "去曲库挑几首加进来") }
            }
            itemsIndexed(songs, key = { _, s -> s.path }) { i, s ->
                SongListRow(
                    song = s,
                    playing = player.current?.path == s.path,
                    onClick = { player.playQueue(songs, i, source) },
                    onLongClick = { onLongPress(s) },
                    trailing = trailing,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongListRow(
    song: SongEntity,
    playing: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    trailing: Pair<ImageVector, (SongEntity) -> Unit>? = null,
) {
    val q = LocalQ.current
    val subtitle = buildString {
        if (song.artist.isNotBlank() && song.artist != "未知歌手") append(song.artist)
        if (song.album.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(song.album)
        }
        if (isEmpty()) append(song.folder.substringAfterLast('/'))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp)) {
            CoverArt(seed = song.title + song.artist, modifier = Modifier.fillMaxSize(), corner = 10.dp, coverPath = song.path)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = QType.sub,
                color = if (playing) q.primary else q.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, style = QType.small, color = q.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) {
            QIconButton(
                icon = trailing.first,
                onClick = { trailing.second(song) },
                tint = q.inkFaint,
                size = 34.dp,
                iconSize = 18.dp,
            )
        } else {
            Text(fmtDuration(song.durationMs), style = QType.monoSmall, color = q.inkFaint)
        }
    }
}

@Composable
fun EmptyHint(title: String, note: String, modifier: Modifier = Modifier) {
    val q = LocalQ.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = QType.sub, color = q.inkSoft)
        Spacer(Modifier.height(6.dp))
        Text(note, style = QType.small, color = q.inkFaint)
    }
}
