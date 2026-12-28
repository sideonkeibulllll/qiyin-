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
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.player.PlayerController
import com.yiyan.qiyin.ui.components.CoverArt
import com.yiyan.qiyin.ui.components.fmtDuration

@Composable
fun PlayerScreen(player: PlayerController, onBack: () -> Unit) {
    val q = LocalQ.current
    val song = player.current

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
        CoverArt(
            seed = song.title + song.artist,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            corner = 24.dp,
        )
        Spacer(Modifier.height(28.dp))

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

        Spacer(Modifier.height(20.dp))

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
                onClick = { },
                tint = q.inkFaint,
                contentDescription = "队列（M2）",
                enabled = false,
            )
        }
        Spacer(Modifier.weight(1f))
    }
}
