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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.data.db.SongEntity

@Composable
fun MeScreen(
    songs: List<SongEntity>,
    onOpenSettings: () -> Unit,
    onOpenMigrate: () -> Unit,
) {
    val q = LocalQ.current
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
                Text("今年听了什么", style = QType.label, color = q.primary)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("0", style = QType.num, color = q.ink)
                    Spacer(Modifier.width(6.dp))
                    Text("分钟", style = QType.small, color = q.inkSoft)
                    Spacer(Modifier.width(20.dp))
                    Text("0", style = QType.num, color = q.ink)
                    Spacer(Modifier.width(6.dp))
                    Text("次播放", style = QType.small, color = q.inkSoft)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "播放记录从 M4 开始积累，年度报告的数据就靠它。曲库现有 ${songs.size} 首。",
                    style = QType.small,
                    color = q.inkFaint,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Panel(modifier = Modifier.fillMaxWidth(), padding = 6.dp) {
            Column {
                MeRow(QIcons.move, "搬迁向导", "把旧库的歌复制进 Qiyin", onClick = onOpenMigrate)
                MeRow(QIcons.sliders, "整理中心", "乱名识别、批量重命名、写标签（M4）", enabled = false)
                MeRow(QIcons.book, "听歌档案", "年度 / 月度 / 全时段（二期）", enabled = false)
                MeRow(QIcons.grid, "设置", "主题、扫描根、重新扫描", onClick = onOpenSettings)
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("栖音 0.1.0 · 纯本地，不联网", style = QType.monoSmall, color = q.inkFaint)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MeRow(
    icon: ImageVector,
    title: String,
    note: String,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val q = LocalQ.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled && onClick != null) { onClick?.invoke() }
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) q.ink else q.inkFaint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.sub, color = if (enabled) q.ink else q.inkFaint)
            Text(note, style = QType.small, color = q.inkFaint)
        }
        if (enabled && onClick != null) {
            Icon(QIcons.chevronRight, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(16.dp))
        }
    }
}
