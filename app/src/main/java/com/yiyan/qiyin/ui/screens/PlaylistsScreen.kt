package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.data.db.SongEntity

@Composable
fun PlaylistsScreen(songs: List<SongEntity>) {
    val q = LocalQ.current
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("歌单", style = QType.display, color = q.ink)
        Spacer(Modifier.height(4.dp))
        Text("收藏、自建歌单、智能列表", style = QType.small, color = q.inkFaint)
        Spacer(Modifier.height(20.dp))
        Panel(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("歌单和收藏还没上岗", style = QType.h3, color = q.ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    "这一步先保证「能扫、能列、能放」。收藏夹、自建歌单、文件夹即歌单、智能列表安排在 M3，曲库里现有的 ${songs.size} 首会原样继承过去。",
                    style = QType.small,
                    color = q.inkSoft,
                )
            }
        }
    }
}
