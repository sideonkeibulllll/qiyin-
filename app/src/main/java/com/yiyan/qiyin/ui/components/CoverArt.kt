package com.yiyan.qiyin.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.data.CoverStore
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun fmtDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}

fun fmtBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.0f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

fun fmtDate(ms: Long): String =
    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(ms))

/**
 * 封面：传了 coverPath 就优先显示音频内嵌封面（走 CoverStore 缓存）；
 * 没有内嵌图或还在加载时，回退到按 seed 哈希生成的程序化封面。
 * 同一首歌永远同一张，换强调色 / 明暗时程序化封面跟着重算。
 */
@Composable
fun CoverArt(
    seed: String,
    modifier: Modifier = Modifier,
    corner: Dp = 10.dp,
    coverPath: String? = null,
) {
    val shape = RoundedCornerShape(corner)
    val ctx = LocalContext.current
    // 读全局版本号：写入新封面后自增，这里跟着重新取图
    val ver = CoverStore.version
    val bmp by produceState<ImageBitmap?>(
        initialValue = coverPath?.let { CoverStore.peekBitmap(it) },
        coverPath, ver,
    ) {
        if (coverPath == null) {
            value = null
            return@produceState
        }
        if (value == null) {
            value = withContext(Dispatchers.IO) { CoverStore.bitmap(ctx.applicationContext, coverPath) }
        }
    }
    if (bmp != null) {
        Image(
            bitmap = bmp!!,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
        return
    }

    val q = LocalQ.current
    val scale = q.scale
    val h = seed.hashCode()
    val base = scale[2 + (abs(h) % 5)]
    val alt = scale[(abs(h / 7) % 11)]
    val variant = abs(h / 13) % 4

    Canvas(modifier.clip(shape)) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(base, alt),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
        )
        val min = size.minDimension
        val light = Color.White.copy(alpha = 0.16f)
        val deep = Color.Black.copy(alpha = 0.10f)
        when (variant) {
            0 -> {
                drawCircle(light, radius = min * 0.36f, center = Offset(size.width * 0.74f, size.height * 0.26f))
                drawCircle(deep, radius = min * 0.24f, center = Offset(size.width * 0.22f, size.height * 0.78f))
            }
            1 -> {
                drawRoundRect(
                    color = light,
                    topLeft = Offset(size.width * 0.12f, size.height * 0.16f),
                    size = Size(size.width * 0.5f, size.height * 0.16f),
                    cornerRadius = CornerRadius(min * 0.08f),
                )
                drawRoundRect(
                    color = deep,
                    topLeft = Offset(size.width * 0.38f, size.height * 0.66f),
                    size = Size(size.width * 0.5f, size.height * 0.16f),
                    cornerRadius = CornerRadius(min * 0.08f),
                )
            }
            2 -> {
                drawArc(
                    color = light,
                    startAngle = 200f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.1f, size.height * 0.1f),
                    size = Size(size.width * 0.8f, size.height * 0.8f),
                    style = Stroke(width = min * 0.1f, cap = StrokeCap.Round),
                )
            }
            else -> {
                drawCircle(
                    color = deep,
                    radius = min * 0.30f,
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    style = Stroke(width = min * 0.08f),
                )
                drawCircle(light, radius = min * 0.12f, center = Offset(size.width * 0.5f, size.height * 0.5f))
            }
        }
    }
}
