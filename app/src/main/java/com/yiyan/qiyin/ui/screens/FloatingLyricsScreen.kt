package com.yiyan.qiyin.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.Panel
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.Segmented
import com.yiyan.qiyin.core.ui.SubHead
import com.yiyan.qiyin.player.FloatingLyricsStyle
import com.yiyan.qiyin.player.canDrawOverlay
import com.yiyan.qiyin.player.requestOverlayPermission
import com.yiyan.qiyin.player.setFloatingLyrics
import com.yiyan.qiyin.ui.components.QTopBar
import kotlinx.coroutines.delay

private val LYRIC_COLORS = listOf(
    "白" to Color(0xFFFFFFFF),
    "青" to Color(0xFF6FE0D0),
    "紫" to Color(0xFFB9A4FF),
    "粉" to Color(0xFFFF9CC8),
    "黄" to Color(0xFFFFD86B),
    "灰" to Color(0xFFB7C0BE),
)

private val BG_OPTIONS = listOf("无背景", "深色", "浅色")

@Composable
fun FloatingLyricsScreen(
    c: AppContainer,
    onBack: () -> Unit,
) {
    val q = LocalQ.current
    val context = LocalContext.current
    val prefs = c.prefs

    var enabled by remember { mutableStateOf(c.player.floatingLyrics) }
    var h by remember { mutableStateOf(prefs.floatingH) }
    var v by remember { mutableStateOf(prefs.floatingV) }
    var width by remember { mutableStateOf(prefs.floatingWidth) }
    var fontSize by remember { mutableStateOf(prefs.floatingFontSize) }
    var color by remember { mutableStateOf(Color(prefs.floatingColor)) }
    var bg by remember { mutableStateOf(prefs.floatingBg) }
    var hasPermission by remember { mutableStateOf(canDrawOverlay(context)) }

    // 从系统授权页回来时刷新权限状态
    LaunchedEffect(Unit) {
        while (true) {
            hasPermission = canDrawOverlay(context)
            delay(800)
        }
    }

    val applyH: (Float) -> Unit = { h = it; prefs.floatingH = it }
    val applyV: (Float) -> Unit = { v = it; prefs.floatingV = it }
    val applyWidth: (Float) -> Unit = { width = it; prefs.floatingWidth = it }
    val applyFont: (Float) -> Unit = { fontSize = it; prefs.floatingFontSize = it }
    val applyColor: (Color) -> Unit = { color = it; prefs.floatingColor = it.toArgb() }
    val applyBg: (Int) -> Unit = { bg = it; prefs.floatingBg = it }

    Column(Modifier.fillMaxSize()) {
        QTopBar(title = "悬浮歌词", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Panel(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("开启悬浮歌词", style = QType.sub, color = q.ink)
                        Spacer(Modifier.height(2.dp))
                        Text("播放时在桌面显示当前一句歌词", style = QType.small, color = q.inkFaint)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            setFloatingLyrics(context, c.player, it)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = q.onPrimary, checkedTrackColor = q.primary),
                    )
                }
                if (!hasPermission) {
                    Spacer(Modifier.height(10.dp))
                    Panel(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                        Column {
                            Text("还没有「显示在其他应用上层」权限，悬浮歌词不会出现。", style = QType.small, color = q.warning)
                            Spacer(Modifier.height(8.dp))
                            QButton(
                                text = "去授权",
                                onClick = { requestOverlayPermission(context) },
                                variant = BtnVariant.Outlined,
                                size = BtnSize.Sm,
                            )
                        }
                    }
                }
            }

            SubHead("预览", "按当前样式显示")
            Panel(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(q.surfaceLow),
                    contentAlignment = Alignment.Center,
                ) {
                    val previewBg = when (bg) {
                        FloatingLyricsStyle.BG_DARK -> Color.Black.copy(alpha = 0.66f)
                        FloatingLyricsStyle.BG_LIGHT -> Color.White.copy(alpha = 0.85f)
                        else -> Color.Transparent
                    }
                    val previewShadow = if (bg == FloatingLyricsStyle.BG_LIGHT) {
                        null
                    } else {
                        Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 2f), blurRadius = 8f)
                    }
                    val textModifier = if (bg == FloatingLyricsStyle.BG_NONE) {
                        Modifier
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(previewBg)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    }
                    Text(
                        text = "把回忆拼好给你",
                        maxLines = 1,
                        style = TextStyle(
                            fontSize = fontSize.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = color,
                            shadow = previewShadow,
                        ),
                        modifier = textModifier,
                    )
                }
            }

            SubHead("位置与大小", "改完播放中实时生效")
            Panel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SliderRow("左右", h, 0f..1f, "${(h * 100).toInt()}%", applyH)
                    SliderRow("上下", v, 0f..1f, "${(v * 100).toInt()}%", applyV)
                    SliderRow("宽度", width, 0.25f..1f, "${(width * 100).toInt()}%", applyWidth)
                    SliderRow("字号", fontSize, 10f..32f, "${fontSize.toInt()}sp", applyFont)
                }
            }

            SubHead("颜色", "文字颜色")
            Panel(modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LYRIC_COLORS.forEach { (_, col) ->
                        val selected = col.toArgb() == color.toArgb()
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) q.primary else q.line,
                                    shape = CircleShape,
                                )
                                .clickable { applyColor(col) }
                        )
                    }
                }
            }

            SubHead("背景", "看不清字就加个底")
            Segmented(
                options = BG_OPTIONS,
                selected = bg.coerceIn(0, BG_OPTIONS.lastIndex),
                onSelect = applyBg,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))
            QButton(
                text = "重置为初始设置",
                onClick = {
                    applyH(FloatingLyricsStyle.DEFAULT.h)
                    applyV(FloatingLyricsStyle.DEFAULT.v)
                    applyWidth(FloatingLyricsStyle.DEFAULT.width)
                    applyFont(FloatingLyricsStyle.DEFAULT.fontSize)
                    applyColor(Color(FloatingLyricsStyle.DEFAULT.color))
                    applyBg(FloatingLyricsStyle.DEFAULT.bg)
                },
                variant = BtnVariant.Outlined,
                size = BtnSize.Sm,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(12.dp))
            Text(
                "位置和宽度按屏幕比例算：上下 0 在最上面、1 在最下面，左右 0 最左、1 最右。默认无背景白字加阴影，壁纸太亮就在背景里选深色或浅色。",
                style = QType.small,
                color = q.inkFaint,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit,
) {
    val q = LocalQ.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = QType.small, color = q.inkSoft, modifier = Modifier.width(42.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = q.primary,
                activeTrackColor = q.primary,
                inactiveTrackColor = q.surfaceHigh,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = display,
            style = QType.monoSmall,
            color = q.inkFaint,
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
    }
}
