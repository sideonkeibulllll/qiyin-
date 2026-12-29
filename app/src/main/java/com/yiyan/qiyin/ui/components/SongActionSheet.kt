package com.yiyan.qiyin.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.db.PlaylistEntity
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.QButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionSheet(
    song: SongEntity,
    isFavorite: Boolean,
    playlists: List<PlaylistEntity>,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onCreatePlaylistAndAdd: (String) -> Unit,
) {
    val q = LocalQ.current
    var newName by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = q.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverArt(song.title + song.artist, Modifier.size(46.dp), corner = 10.dp, coverPath = song.path)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = QType.sub, color = q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = QType.small, color = q.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(10.dp))
            SheetAction(QIcons.queue, "下一首播放") {
                onDismiss()
                onPlayNext()
            }
            SheetAction(if (isFavorite) QIcons.heart else QIcons.heart, if (isFavorite) "取消收藏" else "收藏", tint = if (isFavorite) q.error else q.ink) {
                onDismiss()
                onToggleFavorite()
            }
            Spacer(Modifier.height(8.dp))
            Text("添加到歌单", style = QType.label, color = q.inkFaint, modifier = Modifier.padding(vertical = 6.dp))
            if (playlists.isEmpty()) {
                Text("还没有自建歌单，下面新建一个吧", style = QType.small, color = q.inkFaint, modifier = Modifier.padding(vertical = 4.dp))
            }
            playlists.forEach { p ->
                SheetAction(QIcons.bookmark, p.name) {
                    onDismiss()
                    onAddToPlaylist(p.id)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("新建歌单…", style = QType.small) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                QButton(
                    text = "新建",
                    onClick = {
                        val n = newName.trim()
                        if (n.isNotEmpty()) {
                            onDismiss()
                            onCreatePlaylistAndAdd(n)
                        }
                    },
                    enabled = newName.isNotBlank(),
                    size = BtnSize.Sm,
                )
            }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, text: String, tint: Color? = null, onClick: () -> Unit) {
    val q = LocalQ.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint ?: q.ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = QType.sub, color = tint ?: q.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
