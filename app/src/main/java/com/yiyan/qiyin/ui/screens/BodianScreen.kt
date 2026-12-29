package com.yiyan.qiyin.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.SubHead
import com.yiyan.qiyin.data.BodianKwmFile
import com.yiyan.qiyin.data.CoverFetcher
import com.yiyan.qiyin.data.KwmConvertResult
import com.yiyan.qiyin.data.MediaEnricher
import com.yiyan.qiyin.data.ScanPaths
import com.yiyan.qiyin.data.ShizukuKwm
import com.yiyan.qiyin.data.ShizukuStatus
import com.yiyan.qiyin.ui.components.QTopBar
import com.yiyan.qiyin.ui.components.fmtBytes
import com.yiyan.qiyin.ui.components.fmtDate
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 波点转换器：借 Shizuku 读取波点音乐下载目录里的 .kwm，解密成普通音频放到 Qiyin/bodian。
 */
@Composable
fun BodianScreen(
    c: AppContainer,
    onBack: () -> Unit,
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext

    var status by remember { mutableStateOf(ShizukuStatus()) }
    var requesting by remember { mutableStateOf(false) }
    var loadingList by remember { mutableStateOf(false) }
    var listLoaded by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<BodianKwmFile>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var listError by remember { mutableStateOf<String?>(null) }
    var deleteSource by remember { mutableStateOf(true) }
    var fetchCover by remember { mutableStateOf(true) }
    var fetchLyrics by remember { mutableStateOf(true) }
    var converting by remember { mutableStateOf(false) }
    var doneCount by remember { mutableStateOf(0) }
    var totalCount by remember { mutableStateOf(0) }
    var currentName by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<BodianResult>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }

    // 进页先查一次；之后定时轮询，Shizuku 刚启动 / binder 刚投递 / 授权被撤销都能自动跟上
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            val latest = ShizukuKwm.status()
            if (latest != status) status = latest
            kotlinx.coroutines.delay(1500)
        }
    }

    // 转换过程中拦住返回，避免协程随页面销毁被取消
    BackHandler(enabled = converting) { }

    val loadList: () -> Unit = {
        scope.launch {
            loadingList = true
            listError = null
            val r = runCatching { withContext(Dispatchers.IO) { ShizukuKwm.listMusic() } }
            loadingList = false
            r.onSuccess { list ->
                files = list
                listLoaded = true
                val names = list.map { it.name }.toSet()
                selected = selected.intersect(names)
            }.onFailure { t ->
                files = emptyList()
                listLoaded = true
                selected = emptySet()
                listError = t.message ?: "读取目录失败"
            }
        }
    }

    val onMainClick: () -> Unit = mainClick@{
        if (requesting || loadingList || converting) return@mainClick
        val latest = ShizukuKwm.status()
        status = latest
        message = null
        when {
            !latest.supported -> message = "当前系统不支持 Shizuku（需要 Android 7.0+）"
            !latest.installed -> message = "未安装 Shizuku"
            !latest.running -> message = "Shizuku 服务未运行，请先启动 Shizuku"
            !latest.authorized -> {
                requesting = true
                ShizukuKwm.requestPermission { granted ->
                    scope.launch {
                        requesting = false
                        status = ShizukuKwm.status()
                        if (granted && status.authorized) {
                            loadList()
                        } else if (granted) {
                            message = "授权尚未生效，请再试一次"
                        } else {
                            message = "未获得 Shizuku 授权"
                        }
                    }
                }
            }
            else -> loadList()
        }
    }

    val startConvert: () -> Unit = convert@{
        if (converting) return@convert
        val picked = files.filter { it.name in selected }
        if (picked.isEmpty()) {
            message = "先勾选要转换的 .kwm 文件"
            return@convert
        }
        val outDir = File(ScanPaths.bodianImportDir)
        converting = true
        totalCount = picked.size
        doneCount = 0
        currentName = ""
        results = emptyList()
        message = null
        scope.launch {
            val acc = ArrayList<BodianResult>()
            for ((idx, f) in picked.withIndex()) {
                currentName = f.name
                val row = withContext(Dispatchers.IO) {
                    val res = ShizukuKwm.convert(f.name, outDir, deleteSource, f.size)
                    val outPath = res.outputPath
                    if (res.error != null || outPath == null || res.resourceId.isBlank()) {
                        return@withContext BodianResult(res)
                    }
                    var coverNote: String? = null
                    var lyricsNote: String? = null
                    if (fetchCover) {
                        val cover = CoverFetcher.fetchCoverByRid(res.resourceId)
                        coverNote = if (cover == null) {
                            "未找到封面"
                        } else {
                            MediaEnricher.embedCover(appContext, outPath, cover)
                                .fold({ "封面已嵌入" }, { "封面嵌入失败：${it.message}" })
                        }
                    }
                    if (fetchLyrics) {
                        val lrc = CoverFetcher.fetchLyricsByRid(res.resourceId)
                        lyricsNote = if (lrc == null) {
                            "无歌词"
                        } else {
                            MediaEnricher.writeLyrics(outPath, lrc)
                                .fold({ "歌词已保存" }, { "歌词保存失败：${it.message}" })
                        }
                    }
                    BodianResult(res, coverNote, lyricsNote)
                }
                acc.add(row)
                results = acc.toList()
                doneCount = idx + 1
            }
            converting = false
            currentName = ""
            val ok = acc.count { it.result.error == null }
            val fail = acc.size - ok
            message = if (fail == 0) {
                "转换完成 $ok 个，已保存到 Qiyin/bodian/"
            } else {
                "完成 $ok 个，失败 $fail 个"
            }
            if (ok > 0) c.library.rescan()
            if (deleteSource && ok > 0) loadList()
        }
    }

    val statusTitle = when {
        !status.supported -> "系统版本不支持"
        !status.installed -> "未安装 Shizuku"
        !status.running -> "Shizuku 未运行"
        !status.authorized -> "等待授权"
        else -> "已连接 Shizuku"
    }
    val statusOk = status.supported && status.installed && status.running && status.authorized
    val statusHint = when {
        !status.supported -> "Shizuku 需要 Android 7.0 及以上"
        !status.installed -> "安装并启动 Shizuku 后才能读取波点音乐目录"
        !status.running -> "请先启动 Shizuku（无线调试 / ADB），再回到本页点刷新"
        !status.authorized -> "首次使用需要在 Shizuku 弹窗里允许本应用"
        else -> "可以读取波点音乐下载目录里的 .kwm"
    }
    val mainLabel = when {
        status.running && !status.authorized -> "授权 Shizuku 并读取"
        status.authorized && listLoaded -> "重新读取波点目录"
        else -> "读取波点目录"
    }
    val mainEnabled = statusOk && !requesting && !loadingList && !converting

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "波点转换", onBack = if (converting) null else onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("把波点音乐下载的 .kwm 还原成普通音频", style = QType.sub, color = q.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "加密只是固定字节异或，解密在本机完成，不联网、不上传。源文件在波点音乐的私有目录里，Android 11+ 只能借 Shizuku 代读。",
                        style = QType.small,
                        color = q.inkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("源目录", style = QType.label, color = q.primary)
                    Text(ShizukuKwm.BODIAN_MUSIC_DIR, style = QType.monoSmall, color = q.inkFaint)
                    Spacer(Modifier.height(4.dp))
                    Text("输出目录", style = QType.label, color = q.primary)
                    Text(ScanPaths.bodianImportDir, style = QType.monoSmall, color = q.inkFaint)
                }
            }

            SubHead("Shizuku 状态")
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(statusTitle, style = QType.sub, color = if (statusOk) q.success else q.warning)
                            Spacer(Modifier.height(2.dp))
                            Text(statusHint, style = QType.small, color = q.inkSoft)
                        }
                        Spacer(Modifier.width(8.dp))
                        QButton(
                            text = "刷新",
                            onClick = {
                                status = ShizukuKwm.status()
                                message = null
                            },
                            variant = BtnVariant.Outlined,
                            size = BtnSize.Sm,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    QButton(
                        text = mainLabel,
                        onClick = onMainClick,
                        enabled = mainEnabled,
                        loading = loadingList || requesting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (message != null) {
                Spacer(Modifier.height(10.dp))
                Panel(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Text(message!!, style = QType.small, color = q.ink)
                }
            }

            if (listLoaded) {
                SubHead(
                    "波点音乐下载目录",
                    if (files.isNotEmpty()) "共 ${files.size} 个 · 已选 ${selected.size}" else "",
                )
                when {
                    listError != null -> Panel(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Text(listError!!, style = QType.small, color = q.error)
                            Spacer(Modifier.height(10.dp))
                            QButton(
                                text = "重试",
                                onClick = loadList,
                                variant = BtnVariant.Outlined,
                                size = BtnSize.Sm,
                            )
                        }
                    }
                    files.isEmpty() -> Panel(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "目录里没有 .kwm 文件。先在波点音乐里下载歌曲，再回来点刷新。",
                            style = QType.small,
                            color = q.inkSoft,
                        )
                    }
                    else -> {
                        val allSelected = files.all { it.name in selected }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            QButton(
                                text = if (allSelected) "清空" else "全选",
                                onClick = {
                                    selected = if (allSelected) emptySet() else files.map { it.name }.toSet()
                                },
                                variant = BtnVariant.Outlined,
                                size = BtnSize.Sm,
                                enabled = !converting,
                            )
                            Spacer(Modifier.width(8.dp))
                            QButton(
                                text = "刷新列表",
                                onClick = loadList,
                                variant = BtnVariant.Outlined,
                                size = BtnSize.Sm,
                                enabled = !converting && !loadingList,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Panel(modifier = Modifier.fillMaxWidth(), padding = 6.dp) {
                            Column {
                                files.forEach { f ->
                                    val checked = f.name in selected
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !converting) {
                                                selected = if (checked) selected - f.name else selected + f.name
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = null,
                                            enabled = !converting,
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = q.primary,
                                                checkmarkColor = q.onPrimary,
                                                uncheckedColor = q.inkFaint,
                                            ),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                f.name,
                                                style = QType.small,
                                                color = q.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${fmtBytes(f.size)} · ${fmtDate(f.mtime * 1000)}",
                                                style = QType.monoSmall,
                                                color = q.inkFaint,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !converting) { deleteSource = !deleteSource },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = deleteSource,
                                onCheckedChange = null,
                                enabled = !converting,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = q.error,
                                    checkmarkColor = q.onPrimary,
                                    uncheckedColor = q.inkFaint,
                                ),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text("转换成功后删除波点目录里的源 .kwm（默认勾选）", style = QType.small, color = q.ink)
                                Text(
                                    "转换结果成功落盘后才删源；取消勾选则保留；删除后不可恢复",
                                    style = QType.small,
                                    color = q.inkFaint,
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !converting) { fetchCover = !fetchCover },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = fetchCover,
                                onCheckedChange = null,
                                enabled = !converting,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = q.primary,
                                    checkmarkColor = q.onPrimary,
                                    uncheckedColor = q.inkFaint,
                                ),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text("转换后自动获取封面（默认勾选）", style = QType.small, color = q.ink)
                                Text(
                                    "按资源 ID 从酷我取封面，直接嵌入音频文件标签",
                                    style = QType.small,
                                    color = q.inkFaint,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !converting) { fetchLyrics = !fetchLyrics },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = fetchLyrics,
                                onCheckedChange = null,
                                enabled = !converting,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = q.primary,
                                    checkmarkColor = q.onPrimary,
                                    uncheckedColor = q.inkFaint,
                                ),
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text("转换后自动获取歌词（默认勾选）", style = QType.small, color = q.ink)
                                Text(
                                    "按资源 ID 取歌词，存成同目录同名 .lrc；纯音乐或取不到就跳过",
                                    style = QType.small,
                                    color = q.inkFaint,
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        QButton(
                            text = if (converting) "转换中 $doneCount/$totalCount" else "开始转换${if (selected.isNotEmpty()) " (${selected.size})" else ""}",
                            onClick = startConvert,
                            enabled = !converting && selected.isNotEmpty(),
                            loading = converting,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (converting && currentName.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "转换中 $doneCount/$totalCount · 正在处理：$currentName",
                                style = QType.small,
                                color = q.inkSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (results.isNotEmpty()) {
                val okCount = results.count { it.result.error == null }
                val failCount = results.size - okCount
                SubHead("转换结果", "$okCount 成功 · $failCount 失败")
                Panel(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        results.forEach { row ->
                            val r = row.result
                            Column {
                                Text(
                                    r.sourceName,
                                    style = QType.small,
                                    color = q.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (r.error != null) {
                                    Text("失败：${r.error}", style = QType.small, color = q.error)
                                } else {
                                    val line = buildString {
                                        append("已转换 → ${r.outputName} · ${fmtBytes(r.sizeBytes)}")
                                        if (r.sourceDeleted) append(" · 已删源")
                                        if (row.coverNote != null) append(" · ${row.coverNote}")
                                        if (row.lyricsNote != null) append(" · ${row.lyricsNote}")
                                        if (r.warning != null) append(" · ${r.warning}")
                                    }
                                    Text(line, style = QType.small, color = q.success)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "转好的文件是普通音频，已经落在 Qiyin/bodian，曲库会增量扫进来；需要再分类就用 MT 管理器移动。",
                style = QType.small,
                color = q.inkFaint,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private data class BodianResult(
    val result: KwmConvertResult,
    val coverNote: String? = null,
    val lyricsNote: String? = null,
)
