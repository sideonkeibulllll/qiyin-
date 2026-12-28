package com.yiyan.qiyin.archive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yiyan.qiyin.core.db.QiyinDatabase
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.core.ui.QTag
import com.yiyan.qiyin.core.ui.Segmented
import java.util.Calendar
import kotlin.math.abs

private enum class ChapterKind { Cover, Volume, TopSongs, TopArtists, LoopKing, Hours, Calendar, Folders, Favorites, Compare, Ending }

private fun chapterKinds(d: ArchiveData): List<ChapterKind> = buildList {
    add(ChapterKind.Cover)
    add(ChapterKind.Volume)
    if (d.topSongs.isNotEmpty()) add(ChapterKind.TopSongs)
    if (d.topArtists.isNotEmpty()) add(ChapterKind.TopArtists)
    if (d.topSongs.isNotEmpty()) add(ChapterKind.LoopKing)
    add(ChapterKind.Hours)
    if (d.range.dim != ArchiveDim.All) add(ChapterKind.Calendar)
    if (d.topFolders.isNotEmpty()) add(ChapterKind.Folders)
    add(ChapterKind.Favorites)
    if (d.range.dim != ArchiveDim.All) add(ChapterKind.Compare)
    add(ChapterKind.Ending)
}

@Composable
fun ArchiveScreen(db: QiyinDatabase, rootPath: String, onBack: () -> Unit) {
    val q = LocalQ.current
    val cal = remember { Calendar.getInstance() }
    var dim by remember { mutableStateOf(ArchiveDim.Year) }
    var year by remember { mutableStateOf(cal.get(Calendar.YEAR)) }
    var month0 by remember { mutableStateOf(cal.get(Calendar.MONTH)) }
    val range = remember(dim, year, month0) { rangeFor(dim, year, month0) }
    var data by remember { mutableStateOf<ArchiveData?>(null) }

    LaunchedEffect(dim, year, month0) {
        data = loadArchive(db, range)
    }

    Column(Modifier.fillMaxSize().background(q.bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QIconButton(QIcons.arrowLeft, onClick = onBack, contentDescription = "返回")
            Spacer(Modifier.width(4.dp))
            Text("听歌档案", style = QType.h2, color = q.ink, modifier = Modifier.weight(1f))
            Text("只读 · 本地", style = QType.monoSmall, color = q.inkFaint)
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            Segmented(
                options = ArchiveDim.entries.map { it.label },
                selected = dim.ordinal,
                onSelect = { dim = ArchiveDim.entries[it] },
                modifier = Modifier.fillMaxWidth(),
            )
            if (dim != ArchiveDim.All) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QIconButton(
                        icon = QIcons.arrowLeft,
                        onClick = {
                            if (dim == ArchiveDim.Year) year -= 1
                            else if (month0 == 0) {
                                month0 = 11
                                year -= 1
                            } else month0 -= 1
                        },
                        contentDescription = "上一段",
                        size = 36.dp,
                        iconSize = 18.dp,
                        tint = q.inkSoft,
                    )
                    Text(
                        range.title,
                        style = QType.sub,
                        color = q.ink,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    QIconButton(
                        icon = QIcons.arrowRight,
                        onClick = {
                            if (dim == ArchiveDim.Year) year += 1
                            else if (month0 == 11) {
                                month0 = 0
                                year += 1
                            } else month0 += 1
                        },
                        contentDescription = "下一段",
                        size = 36.dp,
                        iconSize = 18.dp,
                        tint = q.inkSoft,
                    )
                }
            }
        }

        val d = data
        when {
            d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = q.primary)
            }
            d.plays == 0 -> EmptyArchive(d.range.title)
            else -> {
                val kinds = remember(d) { chapterKinds(d) }
                val pager = rememberPagerState(pageCount = { kinds.size })
                Box(Modifier.fillMaxSize()) {
                    VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                        Box(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            when (kinds[page]) {
                                ChapterKind.Cover -> ChCover(d)
                                ChapterKind.Volume -> ChVolume(d)
                                ChapterKind.TopSongs -> ChTopSongs(d)
                                ChapterKind.TopArtists -> ChTopArtists(d)
                                ChapterKind.LoopKing -> ChLoopKing(d)
                                ChapterKind.Hours -> ChHours(d)
                                ChapterKind.Calendar -> ChCalendar(d)
                                ChapterKind.Folders -> ChFolders(d, rootPath)
                                ChapterKind.Favorites -> ChFavorites(d)
                                ChapterKind.Compare -> ChCompare(d)
                                ChapterKind.Ending -> ChEnding(d)
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        kinds.indices.forEach { i ->
                            Box(
                                Modifier
                                    .size(if (i == pager.currentPage) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(if (i == pager.currentPage) q.primary else q.line)
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ---------------------------------------------------------------------------
 * 篇章
 * ------------------------------------------------------------------------- */

@Composable
private fun ChapterScaffold(
    kicker: String,
    title: String,
    body: @Composable () -> Unit,
) {
    val q = LocalQ.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 26.dp, vertical = 20.dp),
    ) {
        Text(kicker, style = QType.over, color = q.primary)
        Spacer(Modifier.height(10.dp))
        Text(title, style = QType.h1, color = q.ink)
        Spacer(Modifier.height(18.dp))
        body()
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ChCover(d: ArchiveData) {
    val q = LocalQ.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text("QIYIN · LISTENING ARCHIVE", style = QType.over, color = q.inkFaint)
            Spacer(Modifier.height(16.dp))
            Text(d.range.title, style = QType.hero, color = q.ink)
            Spacer(Modifier.height(6.dp))
            Text("我的聆听档案", style = QType.h2, color = q.primary)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val stroke = Stroke(width = h * 0.09f, cap = StrokeCap.Round)
                drawArc(
                    color = q.primary.copy(alpha = 0.85f),
                    startAngle = 200f,
                    sweepAngle = 230f,
                    useCenter = false,
                    topLeft = Offset(w * 0.06f, h * 0.05f),
                    size = Size(h * 0.95f, h * 0.95f),
                    style = stroke,
                )
                drawArc(
                    color = q.primary.copy(alpha = 0.35f),
                    startAngle = 150f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(w * 0.24f, h * 0.15f),
                    size = Size(h * 0.7f, h * 0.7f),
                    style = stroke,
                )
                drawCircle(
                    color = q.primary.copy(alpha = 0.16f),
                    radius = h * 0.42f,
                    center = Offset(w * 0.86f, h * 0.5f),
                )
                drawCircle(
                    color = q.primary,
                    radius = h * 0.05f,
                    center = Offset(w * 0.86f, h * 0.5f),
                )
            }
        }
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(ArchiveMath.shortNumber(d.totalMs), style = QType.display.copy(fontSize = 62.sp), color = q.ink)
                Spacer(Modifier.width(8.dp))
                Text(ArchiveMath.shortUnit(d.totalMs), style = QType.h3, color = q.inkSoft)
                Spacer(Modifier.width(4.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text("累计交给音乐的时间", style = QType.body, color = q.inkSoft)
            Spacer(Modifier.height(10.dp))
            Text("向下滑，看看这段时间你听了什么", style = QType.small, color = q.inkFaint)
        }
    }
}

@Composable
private fun ChVolume(d: ArchiveData) {
    val q = LocalQ.current
    val days = when (d.range.dim) {
        ArchiveDim.Year -> 365
        ArchiveDim.Month -> 30
        ArchiveDim.All -> {
            val span = if (d.firstPlayAt > 0) ((System.currentTimeMillis() - d.firstPlayAt) / 86_400_000L).toInt() + 1 else 1
            span.coerceAtLeast(1)
        }
    }
    val perDay = d.totalMs / days.coerceAtLeast(1)
    val donePct = ArchiveMath.pct(d.completed.toLong(), d.plays.toLong())
    ChapterScaffold(kicker = "第一章 · 体量", title = "你按下了 ${d.plays} 次播放") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${d.plays}", style = QType.display.copy(fontSize = 64.sp), color = q.primary)
            Spacer(Modifier.width(8.dp))
            Text("次", style = QType.h3, color = q.inkSoft)
        }
        Spacer(Modifier.height(6.dp))
        Text("累计 ${ArchiveMath.hoursText(d.totalMs)}，平均每天 ${ArchiveMath.hoursText(perDay)}。", style = QType.body, color = q.inkSoft)
        Spacer(Modifier.height(20.dp))
        Panel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                StatRow("听完的比例", "$donePct%", "完整听完的有 ${d.completed} 首")
                StatRow("听过的歌", "${d.distinctSongs} 首", "来自 ${d.distinctArtists} 位歌手")
                StatRow("每首平均", ArchiveMath.hoursText(if (d.plays > 0) d.totalMs / d.plays else 0L), "你愿意给一首歌的时间")
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String, note: String) {
    val q = LocalQ.current
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = QType.small, color = q.inkSoft, modifier = Modifier.weight(1f))
            Text(value, style = QType.h3, color = q.ink)
        }
        Text(note, style = QType.small, color = q.inkFaint)
    }
}

@Composable
private fun ChTopSongs(d: ArchiveData) {
    val q = LocalQ.current
    ChapterScaffold(kicker = "第二章 · 歌单", title = "反复宠幸的歌") {
        d.topSongs.forEachIndexed { i, s ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "%02d".format(i + 1),
                    style = QType.mono,
                    color = if (i == 0) q.primary else q.inkFaint,
                    modifier = Modifier.width(28.dp),
                )
                ArchiveCover(seed = s.songTitle + s.songArtist, size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.songTitle, style = QType.sub, color = q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.songArtist, style = QType.small, color = q.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text("×${s.plays}", style = QType.mono, color = q.primary)
            }
        }
    }
}

@Composable
private fun ChTopArtists(d: ArchiveData) {
    val q = LocalQ.current
    val max = d.topArtists.firstOrNull()?.plays ?: 1
    ChapterScaffold(kicker = "第三章 · 偏爱", title = "最常点名的人") {
        d.topArtists.forEachIndexed { i, a ->
            Column(Modifier.padding(vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "%02d".format(i + 1),
                        style = QType.mono,
                        color = if (i == 0) q.primary else q.inkFaint,
                        modifier = Modifier.width(28.dp),
                    )
                    Text(
                        a.artist,
                        style = QType.sub,
                        color = q.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${a.plays} 次", style = QType.mono, color = q.inkSoft)
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(q.surfaceLow)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((a.plays.toFloat() / max).coerceIn(0.04f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (i == 0) q.primary else q.primary.copy(alpha = 0.55f))
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("榜首这位，陪你过了 ${d.topArtists.first().plays} 首歌的时间。", style = QType.small, color = q.inkFaint)
    }
}

@Composable
private fun ChLoopKing(d: ArchiveData) {
    val q = LocalQ.current
    val top = d.topSongs.first()
    ChapterScaffold(kicker = "第四章 · 单曲循环王", title = "有一首被你翻来覆去地听") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ArchiveCover(seed = top.songTitle + top.songArtist, size = 200.dp, corner = 24.dp)
        }
        Spacer(Modifier.height(20.dp))
        Text(top.songTitle, style = QType.h2, color = q.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(top.songArtist, style = QType.body, color = q.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${top.plays}", style = QType.display.copy(fontSize = 52.sp), color = q.primary)
            Spacer(Modifier.width(8.dp))
            Text("遍", style = QType.h3, color = q.inkSoft)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            if (top.plays >= 3) "加起来 ${ArchiveMath.hoursText(top.ms)}，它大概住进了你的日常。"
            else "这个周期里没有哪首被反复宠幸，你的耳朵很花心。",
            style = QType.body,
            color = q.inkSoft,
        )
    }
}

@Composable
private fun ChHours(d: ArchiveData) {
    val q = LocalQ.current
    val hours = d.hours
    val peak = ArchiveMath.peakIndex(hours)
    val max = hours.maxOrNull()?.coerceAtLeast(1) ?: 1
    val night = ArchiveMath.nightPlays(hours)
    val totalPlays = hours.sum().coerceAtLeast(1)
    ChapterScaffold(kicker = "第五章 · 时钟", title = "你最常在 $peak 点按下播放") {
        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val gap = w * 0.012f
                val bw = (w - gap * 23) / 24f
                for (i in 0 until 24) {
                    val ratio = hours[i].toFloat() / max
                    val bh = (h * 0.86f * ratio).coerceAtLeast(if (hours[i] > 0) h * 0.05f else 2f)
                    val color = when {
                        i == peak -> q.primary
                        i in 22..23 || i in 0..3 -> q.primary.copy(alpha = 0.75f)
                        else -> q.primary.copy(alpha = 0.30f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * (bw + gap), h - bh),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(bw / 2.2f),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("0 点", style = QType.monoSmall, color = q.inkFaint)
            Spacer(Modifier.weight(1f))
            Text("12 点", style = QType.monoSmall, color = q.inkFaint)
            Spacer(Modifier.weight(1f))
            Text("23 点", style = QType.monoSmall, color = q.inkFaint)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "22 点到凌晨 4 点的歌占了 ${ArchiveMath.pct(night.toLong(), totalPlays.toLong())}%，夜里 ${peak} 点最热闹。",
            style = QType.body,
            color = q.inkSoft,
        )
        Spacer(Modifier.height(6.dp))
        Text("一共 ${totalPlays} 次播放，分布在一天的不同时刻。", style = QType.small, color = q.inkFaint)
    }
}

@Composable
private fun ChCalendar(d: ArchiveData) {
    val q = LocalQ.current
    val isYear = d.range.dim == ArchiveDim.Year
    val bars = if (isYear) d.months else d.days
    val labels = if (isYear) (1..12).map { "${it}月" } else (1..31).map { "$it" }
    val peak = ArchiveMath.peakIndex(bars)
    val max = bars.maxOrNull()?.coerceAtLeast(1) ?: 1
    ChapterScaffold(
        kicker = "第六章 · 节奏",
        title = if (isYear) "${peak + 1} 月最忙" else "${peak + 1} 号最忙",
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val n = bars.size
                val gap = w * 0.01f
                val bw = (w - gap * (n - 1)) / n
                for (i in 0 until n) {
                    val ratio = bars[i].toFloat() / max
                    val bh = (h * 0.86f * ratio).coerceAtLeast(if (bars[i] > 0) h * 0.06f else 2f)
                    val color = if (i == peak) q.primary else q.primary.copy(alpha = 0.34f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * (bw + gap), h - bh),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(bw / 2.2f),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(labels.first(), style = QType.monoSmall, color = q.inkFaint)
            Spacer(Modifier.weight(1f))
            Text(labels[labels.size / 2], style = QType.monoSmall, color = q.inkFaint)
            Spacer(Modifier.weight(1f))
            Text(labels.last(), style = QType.monoSmall, color = q.inkFaint)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            if (isYear) "这一年你在 ${peak + 1} 月听了 ${bars[peak]} 次，是整年最热闹的一个月。"
            else "这个月你在 ${peak + 1} 号听了 ${bars[peak]} 次，那天格外需要音乐。",
            style = QType.body,
            color = q.inkSoft,
        )
    }
}

@Composable
private fun ChFolders(d: ArchiveData, rootPath: String) {
    val q = LocalQ.current
    val total = d.topFolders.sumOf { it.plays }.coerceAtLeast(1)
    ChapterScaffold(kicker = "第七章 · 归处", title = "歌都藏在哪些文件夹") {
        d.topFolders.forEachIndexed { i, f ->
            val pct = ArchiveMath.pct(f.plays.toLong(), total.toLong())
            Column(Modifier.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        ArchiveMath.relativeFolder(f.folder, rootPath),
                        style = QType.sub,
                        color = q.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text("$pct%", style = QType.mono, color = q.primary)
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(q.surfaceLow)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((pct / 100f).coerceIn(0.03f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (i == 0) q.primary else q.primary.copy(alpha = 0.5f))
                    )
                }
            }
        }
    }
}

@Composable
private fun ChFavorites(d: ArchiveData) {
    val q = LocalQ.current
    ChapterScaffold(kicker = "第八章 · 收藏", title = "给喜欢的歌发了 ${d.favoritesAdded} 张户口") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${d.favoritesAdded}", style = QType.display.copy(fontSize = 64.sp), color = q.primary)
            Spacer(Modifier.width(8.dp))
            Text("首", style = QType.h3, color = q.inkSoft)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (d.favoritesAdded > 0) "这些是你亲手按过心形的歌。它们不会消失，下次打开还在收藏夹里等你。"
            else "这段日子你还没按过心形。听到真正喜欢的，记得给它点个心。",
            style = QType.body,
            color = q.inkSoft,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(5) { i ->
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(q.primary.copy(alpha = 0.14f + i * 0.1f))
                )
            }
        }
    }
}

@Composable
private fun ChCompare(d: ArchiveData) {
    val q = LocalQ.current
    ChapterScaffold(kicker = "第九章 · 对照", title = "和${d.range.prevLabel}比一比") {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("这一段", style = QType.label, color = q.inkFaint)
                Spacer(Modifier.height(4.dp))
                Text(ArchiveMath.shortNumber(d.totalMs), style = QType.display.copy(fontSize = 44.sp), color = q.primary)
                Text(ArchiveMath.shortUnit(d.totalMs), style = QType.small, color = q.inkSoft)
            }
            Column(Modifier.weight(1f)) {
                Text(d.range.prevLabel, style = QType.label, color = q.inkFaint)
                Spacer(Modifier.height(4.dp))
                Text(ArchiveMath.shortNumber(d.prevTotalMs), style = QType.display.copy(fontSize = 44.sp), color = q.inkSoft)
                Text(ArchiveMath.shortUnit(d.prevTotalMs), style = QType.small, color = q.inkFaint)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(ArchiveMath.compareText(d.totalMs, d.prevTotalMs), style = QType.body, color = q.inkSoft)
    }
}

@Composable
private fun ChEnding(d: ArchiveData) {
    val q = LocalQ.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 26.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("尾声", style = QType.over, color = q.primary)
        Spacer(Modifier.height(12.dp))
        Text("给每首歌\n一个栖身处。", style = QType.h1, color = q.ink)
        Spacer(Modifier.height(18.dp))
        Text(
            "这份档案只存在这台手机里。不联网，不上传，${d.range.title}听完的每一首歌，都算数。",
            style = QType.body,
            color = q.inkSoft,
        )
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            QTag("栖音 QIYIN", color = q.primary)
            Spacer(Modifier.width(8.dp))
            Text("v0.1.2", style = QType.monoSmall, color = q.inkFaint)
        }
    }
}

@Composable
private fun EmptyArchive(title: String) {
    val q = LocalQ.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(26.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("还没有记录", style = QType.h2, color = q.ink)
        Spacer(Modifier.height(8.dp))
        Text("$title 里还没有完整的听歌记录。去听几首歌，这份档案会自己长出来。", style = QType.body, color = q.inkSoft)
    }
}

/* ---------------------------------------------------------------------------
 * 本地小组件：返回键、程序化封面
 * ------------------------------------------------------------------------- */

@Composable
private fun ArchiveCover(seed: String, size: Dp, corner: Dp = 10.dp) {
    val q = LocalQ.current
    val scale = q.scale
    val h = seed.hashCode()
    val base = scale[2 + (abs(h) % 5)]
    val alt = scale[abs(h / 7) % 11]
    val variant = abs(h / 13) % 4
    val shape = RoundedCornerShape(corner)
    Canvas(Modifier.size(size).clip(shape)) {
        drawRect(
            brush = Brush.linearGradient(
                listOf(base, alt),
                start = Offset.Zero,
                end = Offset(this.size.width, this.size.height),
            )
        )
        val min = this.size.minDimension
        val light = Color.White.copy(alpha = 0.16f)
        val deep = Color.Black.copy(alpha = 0.10f)
        when (variant) {
            0 -> {
                drawCircle(light, radius = min * 0.36f, center = Offset(this.size.width * 0.74f, this.size.height * 0.26f))
                drawCircle(deep, radius = min * 0.24f, center = Offset(this.size.width * 0.22f, this.size.height * 0.78f))
            }
            1 -> {
                drawRoundRect(
                    color = light,
                    topLeft = Offset(this.size.width * 0.12f, this.size.height * 0.16f),
                    size = Size(this.size.width * 0.5f, this.size.height * 0.16f),
                    cornerRadius = CornerRadius(min * 0.08f),
                )
                drawRoundRect(
                    color = deep,
                    topLeft = Offset(this.size.width * 0.38f, this.size.height * 0.66f),
                    size = Size(this.size.width * 0.5f, this.size.height * 0.16f),
                    cornerRadius = CornerRadius(min * 0.08f),
                )
            }
            2 -> {
                drawArc(
                    color = light,
                    startAngle = 200f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(this.size.width * 0.1f, this.size.height * 0.1f),
                    size = Size(this.size.width * 0.8f, this.size.height * 0.8f),
                    style = Stroke(width = min * 0.1f, cap = StrokeCap.Round),
                )
            }
            else -> {
                drawCircle(
                    color = deep,
                    radius = min * 0.30f,
                    center = Offset(this.size.width * 0.5f, this.size.height * 0.5f),
                    style = Stroke(width = min * 0.08f),
                )
                drawCircle(light, radius = min * 0.12f, center = Offset(this.size.width * 0.5f, this.size.height * 0.5f))
            }
        }
    }
}
