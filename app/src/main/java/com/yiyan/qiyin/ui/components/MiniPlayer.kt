package com.yiyan.qiyin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QRadius
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.player.PlayerController

@Composable
fun MiniPlayer(player: PlayerController, onOpen: () -> Unit) {
    val c = LocalQ.current
    val song = player.current ?: return
    val shape = RoundedCornerShape(QRadius.lg)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.line, shape)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(c.surfaceHigh)
        ) {
            val ratio = if (player.durationMs > 0) (player.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .fillMaxWidth(ratio)
                    .fillMaxHeight()
                    .background(c.primary)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(seed = song.title + song.artist, modifier = Modifier.size(40.dp), corner = 8.dp, coverPath = song.path)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = QType.sub, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = QType.small, color = c.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(50))
                    .background(c.primary)
                    .clickable { player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (player.isPlaying) QIcons.pause else QIcons.play,
                    contentDescription = if (player.isPlaying) "暂停" else "播放",
                    tint = c.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { player.next() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(QIcons.skipNext, contentDescription = "下一首", tint = c.ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

data class BottomTab(val label: String, val icon: ImageVector)

val BOTTOM_TABS = listOf(
    BottomTab("听", QIcons.music),
    BottomTab("曲库", QIcons.layers),
    BottomTab("歌单", QIcons.bookmark),
    BottomTab("我的", QIcons.person),
)

@Composable
fun QBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalQ.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.surface)
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.lineSoft))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BOTTOM_TABS.forEachIndexed { i, tab ->
                val on = i == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(i) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = tab.label,
                        tint = if (on) c.primary else c.inkFaint,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(tab.label, style = QType.label, color = if (on) c.primary else c.inkFaint)
                }
            }
        }
    }
}

@Composable
fun QTopBar(title: String, onBack: (() -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    val c = LocalQ.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(QIcons.arrowLeft, contentDescription = "返回", tint = c.ink, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(4.dp))
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Text(title, style = QType.h2, color = c.ink, modifier = Modifier.weight(1f))
        if (action != null) action()
    }
}
