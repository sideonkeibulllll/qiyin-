package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.core.ui.QTag
import com.yiyan.qiyin.player.PlayerController
import com.yiyan.qiyin.ui.components.CoverArt
import com.yiyan.qiyin.ui.components.QTopBar
import kotlin.math.roundToInt

@Composable
fun QueueScreen(player: PlayerController, onBack: () -> Unit) {
    val q = LocalQ.current
    val list = player.queue
    val rowHeight = 64.dp
    var dragIndex by remember { mutableStateOf(-1) }
    var dragOffset by remember { mutableStateOf(0f) }
    var dragTarget by remember { mutableStateOf(-1) }

    Column(Modifier.fillMaxSize().background(q.bg)) {
        QTopBar(
            title = "播放队列",
            onBack = onBack,
            action = {
                Text("${list.size} 首 · 长按拖动排序", style = QType.monoSmall, color = q.inkFaint)
            },
        )
        if (list.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("队列是空的", style = QType.h3, color = q.ink)
                Spacer(Modifier.height(8.dp))
                Text("回曲库点一首，队列就有了", style = QType.small, color = q.inkFaint)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(list, key = { _, s -> s.path }) { i, song ->
                    val isCurrent = i == player.index
                    val dragging = i == dragIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .graphicsLayer {
                                translationY = if (dragging) dragOffset else 0f
                                alpha = if (dragging) 0.92f else 1f
                            }
                            .background(if (isCurrent) q.soft else Color.Transparent)
                            .pointerInput(song.path, i) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragIndex = i
                                        dragOffset = 0f
                                        dragTarget = i
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        dragTarget = (i + dragOffset / rowHeight.toPx())
                                            .roundToInt()
                                            .coerceIn(0, list.lastIndex)
                                    },
                                    onDragEnd = {
                                        if (dragIndex >= 0 && dragTarget >= 0 && dragTarget != dragIndex) {
                                            player.moveInQueue(dragIndex, dragTarget)
                                        }
                                        dragIndex = -1
                                        dragOffset = 0f
                                        dragTarget = -1
                                    },
                                    onDragCancel = {
                                        dragIndex = -1
                                        dragOffset = 0f
                                        dragTarget = -1
                                    },
                                )
                            }
                            .clickable { player.playAt(i) }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(QIcons.menu, contentDescription = null, tint = q.inkFaint, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        CoverArt(seed = song.title + song.artist, modifier = Modifier.size(40.dp), corner = 8.dp, coverPath = song.path)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                song.title,
                                style = QType.sub,
                                color = if (isCurrent) q.primary else q.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                song.artist,
                                style = QType.small,
                                color = q.inkSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isCurrent) {
                            QTag("正在放")
                        } else {
                            QIconButton(
                                icon = QIcons.arrowUp,
                                onClick = { player.playNext(song) },
                                contentDescription = "下一首播放",
                                tint = q.inkSoft,
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}
