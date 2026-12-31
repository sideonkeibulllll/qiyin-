package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.QChip
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.core.ui.Segmented
import com.yiyan.qiyin.data.ScanProgress
import com.yiyan.qiyin.ui.components.SongRow

enum class SortKey(val label: String) {
    Title("标题"),
    Artist("歌手"),
    Album("专辑"),
    Duration("时长"),
    Recent("最近添加"),
}

@Composable
fun LibraryScreen(
    c: AppContainer,
    songs: List<SongEntity>,
    scan: ScanProgress,
    hidden: List<String>,
    onOpenMigrate: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onLongPress: (SongEntity) -> Unit,
) {
    val q = LocalQ.current
    val player = c.player
    val prefs = c.prefs
    var sort by remember {
        mutableStateOf(SortKey.entries.firstOrNull { it.name == prefs.librarySort } ?: SortKey.Title)
    }
    var view by remember { mutableStateOf(prefs.libraryView.coerceIn(0, 3)) }

    val visible = remember(songs, hidden) { songs.filter { !isFolderHidden(it.folder, hidden) } }

    val sorted = remember(visible, sort) {
        when (sort) {
            SortKey.Title -> visible.sortedBy { it.title.lowercase() }
            SortKey.Artist -> visible.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
            SortKey.Album -> visible.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
            SortKey.Duration -> visible.sortedByDescending { it.durationMs }
            SortKey.Recent -> visible.sortedByDescending { it.dateAdded }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("曲库", style = QType.display, color = q.ink, modifier = Modifier.weight(1f))
                QIconButton(
                    icon = QIcons.search,
                    onClick = onOpenSearch,
                    contentDescription = "搜索",
                    tint = q.ink,
                    filled = true,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text("${visible.size} 首 · 点一首就从它开始顺着往下放", style = QType.small, color = q.inkFaint)
            Spacer(Modifier.height(12.dp))
            Segmented(
                options = listOf("歌曲", "文件夹", "艺术家", "专辑"),
                selected = view,
                onSelect = {
                    view = it
                    prefs.libraryView = it
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }

        if (view == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SortKey.entries.forEach { key ->
                            QChip(
                                text = key.label,
                                selected = sort == key,
                                onClick = {
                                    sort = key
                                    prefs.librarySort = key.name
                                },
                                dot = if (sort == key) q.primary else null,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (scan.scanning) {
                    item { ScanBanner(scan) }
                }
                if (visible.isEmpty()) {
                    item {
                        Panel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Column {
                                Text("这里还没有歌", style = QType.h3, color = q.ink)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "扫描根目录里没找到音频。默认扫描的是栖音自己的 Qiyin 文件夹，去把旧库的歌搬进来吧。",
                                    style = QType.small,
                                    color = q.inkSoft,
                                )
                                Spacer(Modifier.height(14.dp))
                                QButton("去搬歌", onClick = onOpenMigrate, icon = QIcons.move)
                            }
                        }
                    }
                }
                itemsIndexed(sorted, key = { _, s -> s.path }) { i, s ->
                    SongRow(
                        song = s,
                        playing = player.current?.path == s.path,
                        onClick = { player.playQueue(sorted, i, "library") },
                        onLongClick = { onLongPress(s) },
                    )
                }
            }
        } else {
            val contentModifier = Modifier.fillMaxSize()
            when (view) {
                1 -> FoldersView(visible, hidden, onOpenFolder)
                2 -> GroupView(
                    songs = visible,
                    hidden = hidden,
                    keyOf = { it.artist },
                    subOf = { "" },
                    onOpen = onOpenArtist,
                )
                else -> GroupView(
                    songs = visible,
                    hidden = hidden,
                    keyOf = { it.album },
                    subOf = { it.artist },
                    onOpen = onOpenAlbum,
                )
            }
        }
    }
}
