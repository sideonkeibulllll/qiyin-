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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.theme.ACCENTS
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.QChip
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.core.ui.Segmented
import com.yiyan.qiyin.core.ui.SubHead
import com.yiyan.qiyin.core.ui.WrapRow
import com.yiyan.qiyin.data.ScanPaths
import com.yiyan.qiyin.data.ScanProgress
import com.yiyan.qiyin.core.db.ScanRootEntity
import com.yiyan.qiyin.player.setFloatingLyrics
import com.yiyan.qiyin.ui.components.QProgressBar
import com.yiyan.qiyin.ui.components.QTopBar
import java.io.File
import kotlinx.coroutines.launch

private val MODES = listOf("light" to "浅色", "dark" to "深色", "system" to "跟随系统")

@Composable
fun SettingsScreen(
    c: AppContainer,
    accentId: String,
    mode: String,
    onAccent: (String) -> Unit,
    onMode: (String) -> Unit,
    roots: List<ScanRootEntity>,
    scan: ScanProgress,
    onBack: () -> Unit,
    onOpenFloatingLyrics: () -> Unit,
) {
    val q = LocalQ.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hint by remember { mutableStateOf<String?>(null) }
    var restore by remember { mutableStateOf(c.prefs.restoreLast) }
    var fade by remember { mutableStateOf(c.player.fadeEnabled) }
    val hidden by c.library.hiddenFolders.collectAsState()
    var dataMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "设置", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            SubHead("外观")
            Text("强调色", style = QType.label, color = q.inkFaint)
            Spacer(Modifier.height(8.dp))
            WrapRow(Modifier.fillMaxWidth()) {
                ACCENTS.forEach { a ->
                    QChip(
                        text = a.name,
                        selected = a.id == accentId,
                        dot = a.seed,
                        onClick = { onAccent(a.id) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("明暗", style = QType.label, color = q.inkFaint)
            Spacer(Modifier.height(8.dp))
            Segmented(
                options = MODES.map { it.second },
                selected = MODES.indexOfFirst { it.first == mode }.coerceAtLeast(0),
                onSelect = { onMode(MODES[it].first) },
                modifier = Modifier.fillMaxWidth(),
            )

            SubHead("播放")
            Panel(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("冷启动恢复上次队列", style = QType.sub, color = q.ink)
                            Text("重新打开栖音时接着上次的队列和进度，不自动出声", style = QType.small, color = q.inkFaint)
                        }
                        Switch(
                            checked = restore,
                            onCheckedChange = {
                                restore = it
                                c.prefs.restoreLast = it
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = q.onPrimary, checkedTrackColor = q.primary),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("淡入淡出", style = QType.sub, color = q.ink)
                            Text("播放、暂停、切歌、定时结束前柔和过渡", style = QType.small, color = q.inkFaint)
                        }
                        Switch(
                            checked = fade,
                            onCheckedChange = {
                                fade = it
                                c.player.updateFadeEnabled(it)
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = q.onPrimary, checkedTrackColor = q.primary),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("与其他应用同时播放", style = QType.sub, color = q.ink)
                            Text("不抢音频焦点，可以和其他应用的声音一起放", style = QType.small, color = q.inkFaint)
                        }
                        Switch(
                            checked = c.player.allowConcurrent,
                            onCheckedChange = { c.player.updateAllowConcurrent(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = q.onPrimary, checkedTrackColor = q.primary),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("悬浮歌词", style = QType.sub, color = q.ink)
                            Text("桌面显示当前一句歌词，需要「显示在其他应用上层」权限，播放时生效", style = QType.small, color = q.inkFaint)
                        }
                        Switch(
                            checked = c.player.floatingLyrics,
                            onCheckedChange = { setFloatingLyrics(context, c.player, it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = q.onPrimary, checkedTrackColor = q.primary),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenFloatingLyrics() }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "悬浮歌词样式（位置 / 字号 / 颜色 / 背景）",
                            style = QType.small,
                            color = q.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            QIcons.chevronRight,
                            contentDescription = null,
                            tint = q.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("倍速、均衡器、定时关闭、歌词在播放页里调。", style = QType.small, color = q.inkFaint)
                }
            }

            SubHead("曲库", "${roots.size} 个扫描根")
            Panel(modifier = Modifier.fillMaxWidth(), padding = 6.dp) {
                Column {
                    roots.forEach { root ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    root.path,
                                    style = QType.mono,
                                    color = q.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (ScanPaths.isWritable(root.path)) "栖音自己的目录 · 可写" else "外部目录 · 只读",
                                    style = QType.small,
                                    color = if (ScanPaths.isWritable(root.path)) q.success else q.inkFaint,
                                )
                            }
                            QIconButton(
                                icon = QIcons.trash,
                                onClick = {
                                    scope.launch {
                                        c.library.removeRoot(root.path)
                                        c.library.rescan()
                                    }
                                },
                                tint = if (roots.size > 1) q.error else q.inkFaint,
                                enabled = roots.size > 1,
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row {
                if (roots.none { it.path == ScanPaths.ownRoot }) {
                    QButton(
                        text = "＋ Qiyin",
                        onClick = {
                            scope.launch {
                                c.library.addRoot(ScanPaths.ownRoot)
                                c.library.rescan()
                            }
                        },
                        variant = BtnVariant.Outlined,
                        size = BtnSize.Sm,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                if (roots.none { it.path == ScanPaths.legacyRoot } && File(ScanPaths.legacyRoot).isDirectory) {
                    QButton(
                        text = "＋ 音乐qwq（只读试听）",
                        onClick = {
                            scope.launch {
                                c.library.addRoot(ScanPaths.legacyRoot)
                                c.library.rescan()
                            }
                        },
                        variant = BtnVariant.Outlined,
                        size = BtnSize.Sm,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            QButton(
                text = if (scan.scanning) "正在扫描…" else "重新扫描",
                onClick = {
                    hint = null
                    c.library.rescan()
                },
                icon = QIcons.refresh,
                loading = scan.scanning,
                modifier = Modifier.fillMaxWidth(),
            )
            if (scan.scanning) {
                Spacer(Modifier.height(10.dp))
                Text("${scan.done} / ${scan.total}", style = QType.mono, color = q.primary)
                Spacer(Modifier.height(6.dp))
                QProgressBar(if (scan.total > 0) scan.done.toFloat() / scan.total else 0f)
            } else if (scan.summary != null) {
                Spacer(Modifier.height(8.dp))
                Text(scan.summary!!, style = QType.small, color = q.inkSoft)
            }
            if (hint != null) {
                Spacer(Modifier.height(8.dp))
                Text(hint!!, style = QType.small, color = q.error)
            }

            if (hidden.isNotEmpty()) {
                SubHead("隐藏的文件夹", "${hidden.size} 个")
                Panel(modifier = Modifier.fillMaxWidth(), padding = 6.dp) {
                    Column {
                        hidden.forEach { h ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    relativeFolderLabel(h.path),
                                    style = QType.mono,
                                    color = q.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                QButton(
                                    text = "取消隐藏",
                                    onClick = { scope.launch { c.library.unhideFolder(h.path) } },
                                    variant = BtnVariant.Outlined,
                                    size = BtnSize.Sm,
                                )
                            }
                        }
                    }
                }
            }

            SubHead("数据", "本地 JSON 备份")
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        "导出会把播放记录、收藏、歌单写成一份 JSON，存在 Qiyin/backup/ 下；导入读取最新那份。曲库文件本身不进备份。",
                        style = QType.small,
                        color = q.inkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row {
                        QButton(
                            text = "导出备份",
                            onClick = {
                                busy = true
                                scope.launch {
                                    val res = runCatching { c.library.exportBackup() }
                                    busy = false
                                    dataMsg = res.fold(
                                        { f -> "已导出：${f.absolutePath}" },
                                        { "导出失败：${it.message}" },
                                    )
                                }
                            },
                            icon = QIcons.download,
                            size = BtnSize.Sm,
                            loading = busy,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        QButton(
                            text = "导入最新备份",
                            onClick = {
                                busy = true
                                scope.launch {
                                    dataMsg = c.library.importLatestBackup()
                                    busy = false
                                }
                            },
                            variant = BtnVariant.Outlined,
                            size = BtnSize.Sm,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (dataMsg != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(dataMsg!!, style = QType.small, color = q.inkSoft)
                    }
                }
            }

            SubHead("关于")
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("栖音 0.1.7", style = QType.sub, color = q.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("com.yiyan.qiyin · 本地优先，封面歌词按需联网，无账号", style = QType.small, color = q.inkSoft)
                    Spacer(Modifier.height(4.dp))
                    Text("改名、写标签、删除只在 Qiyin 目录内开放；旧库「音乐qwq」只会被搬迁向导按勾选搬走。", style = QType.small, color = q.inkFaint)
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}
