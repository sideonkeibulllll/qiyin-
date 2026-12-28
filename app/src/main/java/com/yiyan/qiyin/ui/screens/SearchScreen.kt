package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.ui.components.QTopBar

@Composable
fun SearchScreen(
    songs: List<SongEntity>,
    hidden: List<String>,
    onBack: () -> Unit,
    onPlay: (List<SongEntity>, Int) -> Unit,
    onLongPress: (SongEntity) -> Unit,
) {
    val q = LocalQ.current
    var query by remember { mutableStateOf("") }

    val results = remember(query, songs, hidden) {
        val k = query.trim().lowercase()
        if (k.isEmpty()) emptyList()
        else songs.filter { s ->
            !isFolderHidden(s.folder, hidden) && (
                s.title.lowercase().contains(k) ||
                    s.artist.lowercase().contains(k) ||
                    s.album.lowercase().contains(k) ||
                    s.path.substringAfterLast('/').lowercase().contains(k) ||
                    s.folder.lowercase().contains(k)
                    )
        }
    }

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "搜索", onBack = onBack)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("歌名、歌手、专辑、文件名、文件夹") },
            leadingIcon = { Icon(QIcons.search, contentDescription = null, tint = q.inkFaint) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        when {
            query.isBlank() -> EmptyHint("想找什么？", "输入关键词，歌名、歌手、专辑、文件名、文件夹都能搜")
            results.isEmpty() -> EmptyHint("没找到「${query.trim()}」", "换个关键词试试，或者去曲库里翻翻")
            else -> {
                Text(
                    "找到 ${results.size} 首",
                    style = QType.small,
                    color = q.inkFaint,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    itemsIndexed(results, key = { _, s -> s.path }) { i, s ->
                        SongListRow(
                            song = s,
                            playing = false,
                            onClick = { onPlay(results, i) },
                            onLongClick = { onLongPress(s) },
                        )
                    }
                }
            }
        }
    }
}
