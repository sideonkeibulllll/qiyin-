package com.yiyan.qiyin.ui.screens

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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.yiyan.qiyin.data.db.ScanRootEntity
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
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    var hint by remember { mutableStateOf<String?>(null) }
    var restore by remember { mutableStateOf(c.prefs.restoreLast) }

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
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = q.onPrimary,
                            checkedTrackColor = q.primary,
                        ),
                    )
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

            SubHead("关于")
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("栖音 0.1.0", style = QType.sub, color = q.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("com.yiyan.qiyin · 纯本地，不联网，无账号", style = QType.small, color = q.inkSoft)
                    Spacer(Modifier.height(4.dp))
                    Text("改名、写标签、删除只在 Qiyin 目录内开放；旧库「音乐qwq」只会被搬迁向导按勾选搬走。", style = QType.small, color = q.inkFaint)
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}
