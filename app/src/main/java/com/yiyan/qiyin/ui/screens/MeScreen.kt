package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.archive.ArchiveMath
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.Panel
import java.util.Calendar

@Composable
fun MeScreen(
    c: AppContainer,
    songs: List<SongEntity>,
    onOpenSettings: () -> Unit,
    onOpenMigrate: () -> Unit,
    onOpenBodian: () -> Unit,
    onOpenBatch: () -> Unit,
    onOpenOrganize: () -> Unit,
    onOpenArchive: () -> Unit,
) {
    val q = LocalQ.current
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }

    var totalMs by remember { mutableStateOf(0L) }
    var plays by remember { mutableStateOf(0) }
    var topSong by remember { mutableStateOf<String?>(null) }
    var topArtist by remember { mutableStateOf<String?>(null) }
    var topFolder by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val (from, to) = ArchiveMath.yearRange(year)
        val dao = c.db.sessions()
        val t = dao.totals(from, to)
        totalMs = t.totalMs
        plays = dao.playCountBetween(from, to)
        topSong = dao.topSongs(from, to, 1).firstOrNull()?.songTitle
        topArtist = dao.topArtists(from, to, 1).firstOrNull()?.artist
        topFolder = dao.topFolders(from, to, 1).firstOrNull()?.let { relativeFolderLabel(it.folder) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("我的", style = QType.display, color = q.ink)
        Spacer(Modifier.height(4.dp))
        Text("听歌概况、整理、设置", style = QType.small, color = q.inkFaint)
        Spacer(Modifier.height(20.dp))

        Panel(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("$year 年听了什么", style = QType.label, color = q.primary)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(ArchiveMath.shortNumber(totalMs), style = QType.num, color = q.ink)
                    Spacer(Modifier.width(6.dp))
                    Text(ArchiveMath.shortUnit(totalMs), style = QType.small, color = q.inkSoft)
                    Spacer(Modifier.width(18.dp))
                    Text("$plays", style = QType.num, color = q.ink)
                    Spacer(Modifier.width(6.dp))
                    Text("次播放", style = QType.small, color = q.inkSoft)
                }
                Spacer(Modifier.height(10.dp))
                if (plays == 0) {
                    Text(
                        "播放记录从这一版开始积累，曲库现有 ${songs.size} 首。去听几首，这里就有数了。",
                        style = QType.small,
                        color = q.inkFaint,
                    )
                } else {
                    if (topSong != null) {
                        Text("最常听：$topSong", style = QType.small, color = q.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (topArtist != null) {
                        Text("最爱的歌手：$topArtist", style = QType.small, color = q.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (topFolder != null) {
                        Text("最常翻的文件夹：$topFolder", style = QType.small, color = q.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Panel(modifier = Modifier.fillMaxWidth(), padding = 6.dp) {
            Column {
                MeRow(QIcons.sparkle, "听歌档案", "年度 / 月度 / 全时段，篇章式报告", onClick = onOpenArchive)
                MeRow(QIcons.sliders, "整理中心", "乱名识别、按文件夹格式化改名、移动、回收站、写标签", onClick = onOpenOrganize)
                MeRow(QIcons.move, "搬迁向导", "把旧库的歌搬进 Qiyin", onClick = onOpenMigrate)
                MeRow(QIcons.download, "波点转换", "读取波点下载的 .kwm，解密到 Qiyin/bodian", onClick = onOpenBodian)
                MeRow(QIcons.book, "批量封面歌词", "选文件夹，按资源 ID / 歌名补封面和歌词", onClick = onOpenBatch)
                MeRow(QIcons.grid, "设置", "主题、扫描根、播放、数据备份", onClick = onOpenSettings)
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("栖音 0.1.7 · 本地优先，封面歌词按需联网", style = QType.monoSmall, color = q.inkFaint)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MeRow(
    icon: ImageVector,
    title: String,
    note: String,
    onClick: () -> Unit,
) {
    val q = LocalQ.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = q.ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.sub, color = q.ink)
            Text(note, style = QType.small, color = q.inkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(QIcons.chevronRight, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(16.dp))
    }
}
