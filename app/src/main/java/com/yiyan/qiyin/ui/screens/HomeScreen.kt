package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.PressCard
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.core.ui.SubHead
import com.yiyan.qiyin.data.ScanProgress
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.ui.components.CoverArt
import com.yiyan.qiyin.ui.components.QProgressBar
import com.yiyan.qiyin.ui.components.SongRow
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    c: AppContainer,
    songs: List<SongEntity>,
    scan: ScanProgress,
    onOpenPlayer: () -> Unit,
    onOpenMigrate: () -> Unit,
) {
    val q = LocalQ.current
    val player = c.player
    val prefs = c.prefs
    val scope = rememberCoroutineScope()
    val recent = remember(songs) { songs.sortedByDescending { it.dateAdded }.take(10) }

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
                Text("听", style = QType.display, color = q.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (songs.isEmpty()) "曲库还是空的" else "曲库 ${songs.size} 首 · 纯本地不联网",
                    style = QType.small,
                    color = q.inkFaint,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        if (scan.scanning) {
            item { ScanBanner(scan) }
        }

        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                val cur = player.current
                if (cur != null) {
                    PressCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenPlayer,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoverArt(cur.title + cur.artist, Modifier.size(56.dp), corner = 12.dp, coverPath = cur.path)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("继续听", style = QType.label, color = q.primary)
                                Text(
                                    cur.title,
                                    style = QType.sub,
                                    color = q.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    cur.artist,
                                    style = QType.small,
                                    color = q.inkSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            QIconButton(
                                icon = if (player.isPlaying) QIcons.pause else QIcons.play,
                                onClick = { player.toggle() },
                                filled = true,
                                tint = q.primary,
                            )
                        }
                    }
                } else if (songs.isNotEmpty()) {
                    PressCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { player.playQueue(songs.shuffled(), 0, "random") },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(QIcons.sparkle, contentDescription = null, tint = q.primary, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("随机来一首", style = QType.sub, color = q.ink)
                                Text("从 ${songs.size} 首里抽一首，不知道听什么的时候", style = QType.small, color = q.inkSoft)
                            }
                            Icon(QIcons.chevronRight, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
                    Panel(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text("曲库还是空的", style = QType.h3, color = q.ink)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "栖音不碰旧库。它有自己的文件夹 Qiyin，用搬迁向导把旧库里的歌搬过来就能开始听。",
                                style = QType.small,
                                color = q.inkSoft,
                            )
                            Spacer(Modifier.height(14.dp))
                            QButton("去搬歌", onClick = onOpenMigrate, icon = QIcons.move)
                        }
                    }
                }

                if (songs.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QButton(
                            text = "全部播放",
                            onClick = { player.playQueue(songs, 0, "all") },
                            icon = QIcons.play,
                            modifier = Modifier.weight(1f),
                        )
                        QButton(
                            text = "每日歌单",
                            onClick = {
                                scope.launch {
                                    val today = LocalDate.now().toString()
                                    val map = songs.associateBy { it.path }
                                    val cached = if (prefs.dailyMixDate == today) {
                                        prefs.dailyMixPaths.mapNotNull { map[it] }
                                    } else {
                                        emptyList()
                                    }
                                    val need = minOf(30, songs.size)
                                    val mix = if (cached.size >= need && need > 0) {
                                        cached
                                    } else {
                                        c.library.dailyMix().also { list ->
                                            prefs.dailyMixDate = today
                                            prefs.dailyMixPaths = list.map { it.path }
                                        }
                                    }
                                    if (mix.isNotEmpty()) player.playQueue(mix, 0, "daily")
                                }
                            },
                            variant = BtnVariant.Outlined,
                            icon = QIcons.shuffle,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (recent.isNotEmpty()) {
            item {
                SubHead("最近添加", "${recent.size} 首", Modifier.padding(horizontal = 20.dp))
            }
            itemsIndexed(recent, key = { _, s -> s.path }) { i, s ->
                SongRow(
                    song = s,
                    playing = player.current?.path == s.path,
                    onClick = { player.playQueue(recent, i, "recent") },
                )
            }
        }
    }
}

@Composable
fun ScanBanner(scan: ScanProgress, modifier: Modifier = Modifier) {
    val q = LocalQ.current
    Panel(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), padding = 14.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("正在扫描曲库", style = QType.sub, color = q.ink, modifier = Modifier.weight(1f))
                Text("${scan.done}/${scan.total}", style = QType.mono, color = q.primary)
            }
            Spacer(Modifier.height(10.dp))
            val ratio = if (scan.total > 0) scan.done.toFloat() / scan.total else 0f
            QProgressBar(ratio)
        }
    }
}
