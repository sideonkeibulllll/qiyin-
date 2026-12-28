package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.SubHead
import com.yiyan.qiyin.data.Migrator
import com.yiyan.qiyin.data.MoveProgress
import com.yiyan.qiyin.data.MoveResult
import com.yiyan.qiyin.data.ScanPaths
import com.yiyan.qiyin.data.SourceEntry
import com.yiyan.qiyin.ui.components.QProgressBar
import com.yiyan.qiyin.ui.components.QTopBar
import com.yiyan.qiyin.ui.components.fmtBytes
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MigrateScreen(
    c: AppContainer,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    val migrator = remember { Migrator() }

    var step by remember { mutableStateOf(0) }
    var sourcePath by remember { mutableStateOf(ScanPaths.legacyRoot) }
    var entries by remember { mutableStateOf<List<SourceEntry>>(emptyList()) }
    var checked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var plan by remember { mutableStateOf<List<Pair<File, File>>>(emptyList()) }
    var progress by remember { mutableStateOf(MoveProgress()) }
    var result by remember { mutableStateOf<MoveResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    val moving = step == 3 && result == null
    val handleBack: () -> Unit = {
        when {
            moving -> Unit
            step in 1..2 -> step -= 1
            step == 3 -> {
                result = null
                step = 1
            }
            else -> onBack()
        }
    }

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "搬迁向导", onBack = handleBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            when (step) {
                0 -> {
                    StepHead(1, "从哪个目录搬", "默认是旧库 音乐qwq。勾选的歌会被搬进 Qiyin，旧库里对应文件随之移除；没勾的原样不动。")
                    Panel(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            OutlinedTextField(
                                value = sourcePath,
                                onValueChange = { sourcePath = it },
                                label = { Text("源目录") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (File(sourcePath).isDirectory) "目录存在，可以继续" else "这个目录不存在，检查一下路径",
                                style = QType.small,
                                color = if (File(sourcePath).isDirectory) q.success else q.error,
                            )
                        }
                    }
                    if (error != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(error!!, style = QType.small, color = q.error)
                    }
                    Spacer(Modifier.height(16.dp))
                    QButton(
                        text = "看看里面有什么",
                        onClick = {
                            loading = true
                            error = null
                            scope.launch {
                                val list = withContext(Dispatchers.IO) { migrator.listEntries(sourcePath) }
                                loading = false
                                if (list.isEmpty()) {
                                    error = "这个目录里没找到可搬的音频（带 awa 的课程录音会自动跳过）"
                                } else {
                                    entries = list
                                    checked = list.map { it.path }.toSet()
                                    step = 1
                                }
                            }
                        },
                        loading = loading,
                        size = BtnSize.Lg,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                1 -> {
                    StepHead(2, "挑要搬的文件夹", "不想要的取消勾选就行。名字里带 awa 的文件夹按课程录音处理，自动跳过。")
                    Panel(modifier = Modifier.fillMaxWidth(), padding = 6.dp) {
                        Column {
                            entries.forEach { entry ->
                                val on = entry.path in checked
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            checked = if (on) checked - entry.path else checked + entry.path
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CheckSquare(on)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            entry.label,
                                            style = QType.sub,
                                            color = q.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${entry.audioCount} 首 · ${fmtBytes(entry.totalBytes)}",
                                            style = QType.small,
                                            color = q.inkFaint,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QButton(
                            text = "上一步",
                            onClick = { step = 0 },
                            variant = BtnVariant.Outlined,
                            modifier = Modifier.weight(1f),
                        )
                        QButton(
                            text = "下一步：预览",
                            onClick = {
                                loading = true
                                scope.launch {
                                    val p = withContext(Dispatchers.IO) {
                                        migrator.plan(sourcePath, entries.filter { it.path in checked })
                                    }
                                    plan = p
                                    loading = false
                                    step = 2
                                }
                            },
                            enabled = checked.isNotEmpty() && !loading,
                            loading = loading,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                2 -> {
                    val bytes = plan.sumOf { it.first.length() }
                    StepHead(3, "确认一下", "下面就是将要发生的事，确认后才会动文件。")
                    Panel(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Row {
                                Text("将搬走", style = QType.small, color = q.inkSoft, modifier = Modifier.weight(1f))
                                Text("${plan.size} 首 · ${fmtBytes(bytes)}", style = QType.sub, color = q.ink)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("搬到", style = QType.label, color = q.inkFaint)
                            Spacer(Modifier.height(2.dp))
                            Text(ScanPaths.ownRoot, style = QType.mono, color = q.ink)
                            Spacer(Modifier.height(12.dp))
                            Bullet("移动而不是复制：同一分区直接改名，几乎瞬间完成，旧库里的源文件随之移除")
                            Bullet("带 awa 的文件夹当作课程录音，自动跳过，原样留在旧库")
                            Bullet("保留原文件夹结构，文件夹即歌单还能用")
                            Bullet("目标里已有同名文件就跳过，旧文件不删也不覆盖")
                            Bullet("搬完会自动重新扫描曲库")
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        QButton(
                            text = "上一步",
                            onClick = { step = 1 },
                            variant = BtnVariant.Outlined,
                            modifier = Modifier.weight(1f),
                        )
                        QButton(
                            text = "开始搬运",
                            onClick = {
                                step = 3
                                result = null
                                scope.launch {
                                    val res = migrator.move(sourcePath, plan) { p -> progress = p }
                                    result = res
                                    c.library.rescanNow()
                                }
                            },
                            icon = QIcons.move,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                3 -> {
                    val res = result
                    if (res == null) {
                        StepHead(3, "正在搬运", "同盘改名几乎瞬间完成，搬完会自动重扫曲库。")
                        val ratio = if (progress.total > 0) progress.done.toFloat() / progress.total else 0f
                        Text("${progress.done} / ${progress.total}", style = QType.mono, color = q.primary)
                        Spacer(Modifier.height(8.dp))
                        QProgressBar(ratio)
                        Spacer(Modifier.height(8.dp))
                        Text(progress.currentName, style = QType.small, color = q.inkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else {
                        StepHead(3, "搬完了", "歌已经在 Qiyin 里安家，旧库里勾选的歌已经搬走。")
                        Panel(modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Row {
                                    Text("成功搬走", style = QType.small, color = q.inkSoft, modifier = Modifier.weight(1f))
                                    Text("${res.moved} 首 · ${fmtBytes(res.movedBytes)}", style = QType.sub, color = q.success)
                                }
                                Spacer(Modifier.height(6.dp))
                                Row {
                                    Text("重名跳过", style = QType.small, color = q.inkSoft, modifier = Modifier.weight(1f))
                                    Text("${res.skipped} 首", style = QType.sub, color = q.ink)
                                }
                                Spacer(Modifier.height(6.dp))
                                Row {
                                    Text("失败", style = QType.small, color = q.inkSoft, modifier = Modifier.weight(1f))
                                    Text("${res.failed} 首", style = QType.sub, color = if (res.failed > 0) q.error else q.ink)
                                }
                                if (res.errors.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    res.errors.take(5).forEach { e ->
                                        Text("· $e", style = QType.small, color = q.error)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            QButton(
                                text = "再搬一批",
                                onClick = {
                                    result = null
                                    step = 1
                                },
                                variant = BtnVariant.Outlined,
                                modifier = Modifier.weight(1f),
                            )
                            QButton(
                                text = "完成，去曲库",
                                onClick = onDone,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun StepHead(step: Int, title: String, lead: String) {
    val q = LocalQ.current
    SubHead("第 $step 步 / 共 3 步")
    Text(title, style = QType.h1, color = q.ink)
    Spacer(Modifier.height(6.dp))
    Text(lead, style = QType.small, color = q.inkSoft)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun Bullet(text: String) {
    val q = LocalQ.current
    Row(Modifier.padding(vertical = 3.dp)) {
        Text("·", style = QType.body, color = q.primary)
        Spacer(Modifier.width(6.dp))
        Text(text, style = QType.small, color = q.inkSoft)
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
