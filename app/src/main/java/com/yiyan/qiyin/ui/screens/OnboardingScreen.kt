package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton

@Composable
fun OnboardingScreen(onRequest: () -> Unit) {
    val c = LocalQ.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("栖音", style = QType.display, color = c.ink)
        Spacer(Modifier.height(8.dp))
        Text("给每首歌一个栖身处。", style = QType.h3, color = c.inkSoft)
        Spacer(Modifier.height(28.dp))
        Panel(modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(QIcons.shield, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("需要「所有文件访问」权限", style = QType.sub, color = c.ink)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "栖音只在你指定的外部目录里读写音频：扫描曲库、把旧库的歌搬进栖音自己的文件夹、以后改名和写标签。不联网、不上传；旧库「音乐qwq」只在你点搬迁时按勾选搬走，其余不动。",
                    style = QType.small,
                    color = c.inkSoft,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        QButton(
            text = "去开启「所有文件访问」",
            onClick = onRequest,
            size = BtnSize.Lg,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Text("开启后回到栖音会自动继续。", style = QType.small, color = c.inkFaint)
    }
}
