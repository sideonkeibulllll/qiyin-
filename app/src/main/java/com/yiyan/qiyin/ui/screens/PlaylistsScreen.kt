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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.PressCard
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.SubHead
import kotlinx.coroutines.launch

@Composable
fun PlaylistsScreen(
    c: AppContainer,
    onOpenFavorites: () -> Unit,
    onOpenSmart: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
) {
    val q = LocalQ.current
    val playlists by c.library.playlists.collectAsState()
    val counts by c.library.playlistCounts.collectAsState()
    val favCount by c.library.favoriteCount.collectAsState()
    val scope = rememberCoroutineScope()
    var showCreate by remember { mutableStateOf(false) }
    val countMap = remember(counts) { counts.associate { it.playlistId to it.count } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("歌单", style = QType.display, color = q.ink)
        Spacer(Modifier.height(4.dp))
        Text("收藏、自建歌单、智能列表", style = QType.small, color = q.inkFaint)
        Spacer(Modifier.height(18.dp))

        PressCard(onClick = onOpenFavorites, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(QIcons.heart, contentDescription = null, tint = q.error, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("我的收藏", style = QType.sub, color = q.ink)
                    Text("$favCount 首", style = QType.small, color = q.inkSoft)
                }
                Icon(QIcons.chevronRight, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(18.dp))
            }
        }

        SubHead("智能列表", "来自播放记录")
        Panel(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
            Column {
                SimpleRow(QIcons.clock, "最近播放", "按播放时间倒序") { onOpenSmart("recent") }
                SimpleRow(QIcons.sparkle, "播放最多", "按播放次数排") { onOpenSmart("most") }
            }
        }

        SubHead("自建歌单", "${playlists.size} 个")
        if (playlists.isEmpty()) {
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("还没有歌单", style = QType.sub, color = q.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("长按任意歌曲 → 添加到歌单，或者点下面的按钮先建一个空歌单。", style = QType.small, color = q.inkSoft)
                }
            }
        } else {
            Panel(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
                Column {
                    playlists.forEach { p ->
                        SimpleRow(
                            icon = QIcons.bookmark,
                            title = p.name,
                            note = "${countMap[p.id] ?: 0} 首",
                        ) { onOpenPlaylist(p.id) }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        QButton(
            text = "新建歌单",
            onClick = { showCreate = true },
            icon = QIcons.plus,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))
    }

    if (showCreate) {
        NameInputDialog(
            title = "新建歌单",
            initial = "",
            confirmText = "创建",
            onDismiss = { showCreate = false },
            onConfirm = { name ->
                scope.launch {
                    c.library.createPlaylist(name)
                    showCreate = false
                }
            },
        )
    }
}

@Composable
fun SimpleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    note: String,
    onClick: () -> Unit,
) {
    val q = LocalQ.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = q.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = QType.sub, color = q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note, style = QType.small, color = q.inkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(QIcons.chevronRight, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun NameInputDialog(
    title: String,
    initial: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = QType.h3) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                placeholder = { Text("起个名字") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (value.isNotBlank()) onConfirm(value.trim()) },
                enabled = value.isNotBlank(),
            ) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
