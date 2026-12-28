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
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.QChip
import com.yiyan.qiyin.data.ScanProgress
import com.yiyan.qiyin.data.db.SongEntity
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
    onOpenMigrate: () -> Unit,
) {
    val q = LocalQ.current
    val player = c.player
    var sort by remember { mutableStateOf(SortKey.Title) }

    val sorted = remember(songs, sort) {
        when (sort) {
            SortKey.Title -> songs.sortedBy { it.title.lowercase() }
            SortKey.Artist -> songs.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
            SortKey.Album -> songs.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
            SortKey.Duration -> songs.sortedByDescending { it.durationMs }
            SortKey.Recent -> songs.sortedByDescending { it.dateAdded }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
    ) {
        item {
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("曲库", style = QType.display, color = q.ink, modifier = Modifier.weight(1f))
                    Text("${songs.size} 首", style = QType.mono, color = q.inkFaint)
                }
                Spacer(Modifier.height(4.dp))
                Text("点一首歌，就从它开始顺着往下放", style = QType.small, color = q.inkFaint)
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SortKey.entries.forEach { key ->
                        QChip(
                            text = key.label,
                            selected = sort == key,
                            onClick = { sort = key },
                            dot = if (sort == key) q.primary else null,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        if (scan.scanning) {
            item { ScanBanner(scan) }
        }

        if (songs.isEmpty()) {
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
                onClick = { player.playQueue(sorted, i) },
            )
        }
    }
}
