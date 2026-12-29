package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.QChip
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.core.ui.WrapRow
import com.yiyan.qiyin.data.SongSharer
import com.yiyan.qiyin.player.Lyrics
import com.yiyan.qiyin.player.PlayerController
import com.yiyan.qiyin.player.setFloatingLyrics
import com.yiyan.qiyin.ui.components.CoverArt
import com.yiyan.qiyin.ui.components.fmtDuration
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PlayerScreen(
    c: AppContainer,
    onBack: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenFloatingLyrics: () -> Unit,
) {
    val q = LocalQ.current
    val context = LocalContext.current
    val player = c.player
    val song = player.current
    val favs by c.library.favorites.collectAsState()
    val scope = rememberCoroutineScope()
    val isFav = song != null && favs.any { it.songPath == song.path }

    var showSleep by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    val lyrics by produceState<Lyrics?>(initialValue = null, song?.path) {
        value = song?.let { s -> withContext(Dispatchers.IO) { Lyrics.loadFromSidecar(s.path) } }
    }
    val doShare: () -> Unit = {
        val s = player.current
        if (s != null) {
            val err = SongSharer.share(context, s)
            if (err != null) {
                android.widget.Toast.makeText(context, "分享失败：$err", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(q.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QIconButton(QIcons.chevronDown, onClick = onBack, contentDescription = "收起")
            Spacer(Modifier.weight(1f))
            Text("正在播放", style = QType.over, color = q.inkFaint)
            Spacer(Modifier.weight(1f))
            Text(
                if (player.queue.isEmpty()) "0/0" else "${player.index + 1}/${player.queue.size}",
                style = QType.mono,
                color = q.inkFaint,
            )
        }

        if (song == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("还没在放歌", style = QType.h2, color = q.ink)
                Spacer(Modifier.height(8.dp))
                Text("回曲库点一首就开始", style = QType.small, color = q.inkFaint)
            }
            return@Column
        }

        Spacer(Modifier.weight(1f))
        val lrc = lyrics
        if (player.showLyrics && lrc != null) {
            LyricsOverlay(
                lyrics = lrc,
                positionMs = player.positionMs,
                seed = song.title + song.artist,
                coverPath = song.path,
                onSeek = { player.seekTo(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                CoverArt(
                    seed = song.title + song.artist,
                    coverPath = song.path,
                    modifier = Modifier.fillMaxSize(),
                    corner = 24.dp,
                )
                if (player.showLyrics) {
                    Text(
                        "暂无歌词",
                        style = QType.monoSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = QType.h2,
                    color = q.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val subtitle = buildString {
                    append(if (song.artist.isBlank()) "未知歌手" else song.artist)
                    if (song.album.isNotBlank()) append(" · ").append(song.album)
                }
                Text(
                    subtitle,
                    style = QType.body,
                    color = q.inkSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            QIconButton(
                icon = QIcons.heart,
                onClick = { scope.launch { c.library.toggleFavorite(song) } },
                contentDescription = if (isFav) "取消收藏" else "收藏",
                tint = if (isFav) q.error else q.inkSoft,
                filled = true,
            )
        }

        Spacer(Modifier.height(14.dp))

        val dur = player.durationMs.takeIf { it > 0 } ?: song.durationMs
        var dragging by remember { mutableStateOf<Float?>(null) }
        val ratio = dragging ?: if (dur > 0) (player.positionMs.toFloat() / dur).coerceIn(0f, 1f) else 0f
        Slider(
            value = ratio,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { player.seekTo((it * dur).toLong()) }
                dragging = null
            },
            colors = SliderDefaults.colors(
                thumbColor = q.primary,
                activeTrackColor = q.primary,
                inactiveTrackColor = q.surfaceHigh,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(fmtDuration((ratio * dur).toLong()), style = QType.monoSmall, color = q.inkFaint)
            Spacer(Modifier.weight(1f))
            Text(fmtDuration(dur), style = QType.monoSmall, color = q.inkFaint)
        }

        Spacer(Modifier.height(8.dp))

        WrapRow(h = 8.dp, v = 8.dp) {
            QChip(
                text = "歌词",
                selected = player.showLyrics,
                onClick = { player.updateShowLyrics(!player.showLyrics) },
            )
            QChip(
                text = "悬浮歌词",
                selected = player.floatingLyrics,
                onClick = { setFloatingLyrics(context, player, !player.floatingLyrics) },
            )
            QChip(
                text = "···",
                onClick = { showMore = true },
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QIconButton(
                icon = if (player.repeatMode == Player.REPEAT_MODE_ONE) QIcons.repeatOne else QIcons.repeat,
                onClick = { player.toggleRepeat() },
                tint = if (player.repeatMode == Player.REPEAT_MODE_OFF) q.inkFaint else q.primary,
                contentDescription = "循环模式",
            )
            QIconButton(
                icon = QIcons.skipPrev,
                onClick = { player.previous() },
                size = 52.dp,
                iconSize = 28.dp,
                contentDescription = "上一首",
            )
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(q.primary)
                    .clickable { player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (player.isPlaying) QIcons.pause else QIcons.play,
                    contentDescription = if (player.isPlaying) "暂停" else "播放",
                    tint = q.onPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
            QIconButton(
                icon = QIcons.skipNext,
                onClick = { player.next() },
                size = 52.dp,
                iconSize = 28.dp,
                contentDescription = "下一首",
            )
            QIconButton(
                icon = QIcons.queue,
                onClick = onOpenQueue,
                tint = q.inkSoft,
                contentDescription = "播放队列",
            )
        }
        Spacer(Modifier.weight(1f))
    }

    if (showSleep) {
        val options = listOf(15, 30, 60)
        AlertDialog(
            onDismissRequest = { showSleep = false },
            title = { Text("定时关闭", style = QType.h3) },
            text = {
                Column {
                    options.forEach { m ->
                        Text(
                            "$m 分钟后停止（最后 15 秒淡出）",
                            style = QType.sub,
                            color = q.ink,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSleep = false
                                    player.startSleepTimer(m)
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                    Text(
                        "播完当前曲目后停止",
                        style = QType.sub,
                        color = q.ink,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showSleep = false
                                player.sleepAfterCurrentSong()
                            }
                            .padding(vertical = 10.dp),
                    )
                    if (player.sleepRemainingMs != null || player.sleepAfterCurrent) {
                        Text(
                            "关闭定时",
                            style = QType.sub,
                            color = q.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSleep = false
                                    player.cancelSleepTimer()
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSleep = false }) { Text("取消") } },
        )
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text("倍速", style = QType.h3) },
            text = {
                Column {
                    PlayerController.SPEEDS.forEach { s ->
                        Text(
                            "${s}x" + if (s == 1.0f) "（原速）" else "",
                            style = QType.sub,
                            color = if (player.speed == s) q.primary else q.ink,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showSpeed = false
                                    player.updateSpeed(s)
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("取消") } },
        )
    }

    if (showEq) {
        AlertDialog(
            onDismissRequest = { showEq = false },
            title = { Text("均衡器", style = QType.h3) },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { player.updateEqEnabled(!player.eqEnabled) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("开关", style = QType.sub, color = q.ink, modifier = Modifier.weight(1f))
                        Text(if (player.eqEnabled) "已开启" else "已关闭", style = QType.small, color = if (player.eqEnabled) q.primary else q.inkFaint)
                    }
                    PlayerController.EQ_PRESETS.forEachIndexed { i, name ->
                        Text(
                            name,
                            style = QType.sub,
                            color = if (player.eqEnabled && player.eqPreset == i) q.primary else q.ink,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    player.updateEqPreset(i)
                                    if (!player.eqEnabled) player.updateEqEnabled(true)
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("均衡器走系统音效，个别机型可能不支持，开启无效果就是没支持。", style = QType.monoSmall, color = q.inkFaint)
                }
            },
            confirmButton = { TextButton(onClick = { showEq = false }) { Text("完成") } },
        )
    }

    if (showMore) {
        val sleepLabel = when {
            player.sleepRemainingMs != null -> "定时 ${fmtDuration(player.sleepRemainingMs ?: 0L)}"
            player.sleepAfterCurrent -> "播完这首停"
            else -> "关闭"
        }
        AlertDialog(
            onDismissRequest = { showMore = false },
            title = { Text("更多", style = QType.h3) },
            text = {
                Column {
                    MoreRow("定时关闭", sleepLabel) {
                        showMore = false
                        showSleep = true
                    }
                    MoreRow("倍速", if (player.speed == 1f) "1.0x" else "${player.speed}x") {
                        showMore = false
                        showSpeed = true
                    }
                    MoreRow(
                        "均衡器",
                        if (player.eqEnabled) PlayerController.EQ_PRESETS[player.eqPreset] else "关闭",
                    ) {
                        showMore = false
                        showEq = true
                    }
                    MoreRow("分享", "发送音频文件") {
                        showMore = false
                        doShare()
                    }
                    MoreRow("悬浮歌词设置", "位置 / 字号 / 颜色 / 背景") {
                        showMore = false
                        onOpenFloatingLyrics()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMore = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun MoreRow(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    val q = LocalQ.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = QType.sub, color = q.ink, modifier = Modifier.weight(1f))
        Text(
            value,
            style = QType.small,
            color = q.inkFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 歌词叠在封面上：同一张封面模糊成毛玻璃底 + 黑色渐变蒙层保证可读，
 * 当前句白色加粗，前后各 3 句，点某句跳到对应时间。
 */
@Composable
private fun LyricsOverlay(
    lyrics: Lyrics,
    positionMs: Long,
    seed: String,
    coverPath: String?,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cur = lyrics.indexAt(positionMs)
    val lines = lyrics.lines
    val window = 3
    val start = if (cur < 0) 0 else (cur - window).coerceAtLeast(0)
    val end = if (cur < 0) (window * 2).coerceAtMost(lines.lastIndex) else (cur + window).coerceAtMost(lines.lastIndex)
    val textShadow = Shadow(color = Color.Black.copy(alpha = 0.7f), offset = Offset(0f, 2f), blurRadius = 10f)
    Box(
        modifier = modifier.clip(RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center,
    ) {
        CoverArt(
            seed = seed,
            coverPath = coverPath,
            modifier = Modifier.fillMaxSize(),
            corner = 0.dp,
        )
        // 毛玻璃：同一张封面模糊后盖一层（API 31+ 生效，低版本自动退回清晰封面 + 蒙层）
        CoverArt(
            seed = seed,
            coverPath = coverPath,
            modifier = Modifier
                .fillMaxSize()
                .blur(26.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
            corner = 0.dp,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.20f),
                            Color.Black.copy(alpha = 0.36f),
                            Color.Black.copy(alpha = 0.56f),
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for (i in start..end) {
                val line = lines[i]
                val isCur = i == cur
                val dist = abs(i - cur)
                Text(
                    text = line.text,
                    style = (if (isCur) QType.h3 else QType.body).copy(shadow = textShadow),
                    color = when {
                        isCur -> Color.White
                        cur < 0 -> Color.White.copy(alpha = 0.82f)
                        dist == 1 -> Color.White.copy(alpha = 0.78f)
                        else -> Color.White.copy(alpha = 0.5f)
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeek(line.timeMs) }
                        .padding(vertical = 2.dp),
                )
            }
        }
    }
}
