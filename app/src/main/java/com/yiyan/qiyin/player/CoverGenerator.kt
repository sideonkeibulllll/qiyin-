package com.yiyan.qiyin.player

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.ui.graphics.toArgb
import com.yiyan.qiyin.core.theme.ACCENTS
import com.yiyan.qiyin.core.theme.DEFAULT_ACCENT
import com.yiyan.qiyin.core.theme.buildPalette
import com.yiyan.qiyin.data.AppPrefs
import com.yiyan.qiyin.data.CoverStore
import com.yiyan.qiyin.core.db.SongEntity
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * 程序化封面的位图版本，给通知栏 / 锁屏封面用。
 * 与 Compose 里的 CoverArt 同一套 seed 和取色规则，带内存 LRU。
 */
object CoverGenerator {
    private val cache = object : LruCache<String, ByteArray>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    fun bytes(context: Context, prefs: AppPrefs, song: SongEntity): ByteArray {
        // 有内嵌封面就用真图（通知栏 / 锁屏 / 蓝牙），没有再做程序化封面
        CoverStore.cachedBytes(context, song.path)?.let { return it }
        val accent = ACCENTS.firstOrNull { it.id == prefs.accentId } ?: DEFAULT_ACCENT
        val dark = when (prefs.mode) {
            "light" -> false
            "dark" -> true
            else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
        val key = "${song.title}|${song.artist}|${accent.id}|$dark"
        cache.get(key)?.let { return it }
        val bytes = render(song.title + song.artist, accent, dark)
        cache.put(key, bytes)
        return bytes
    }

    private fun render(seed: String, accent: com.yiyan.qiyin.core.theme.Accent, dark: Boolean): ByteArray {
        val size = 384
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val scale = buildPalette(accent, dark).scale
        val h = seed.hashCode()
        val base = scale[2 + (abs(h) % 5)].toArgb()
        val alt = scale[abs(h / 7) % 11].toArgb()
        val variant = abs(h / 13) % 4
        val s = size.toFloat()
        val min = s

        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.shader = LinearGradient(0f, 0f, s, s, base, alt, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, s, s, fill)

        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AColor.argb(41, 255, 255, 255) }
        val deep = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AColor.argb(26, 0, 0, 0) }

        when (variant) {
            0 -> {
                canvas.drawCircle(s * 0.74f, s * 0.26f, min * 0.36f, light)
                canvas.drawCircle(s * 0.22f, s * 0.78f, min * 0.24f, deep)
            }
            1 -> {
                val r = min * 0.08f
                canvas.drawRoundRect(RectF(s * 0.12f, s * 0.16f, s * 0.62f, s * 0.32f), r, r, light)
                canvas.drawRoundRect(RectF(s * 0.38f, s * 0.66f, s * 0.88f, s * 0.82f), r, r, deep)
            }
            2 -> {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AColor.argb(41, 255, 255, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = min * 0.1f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawArc(RectF(s * 0.1f, s * 0.1f, s * 0.9f, s * 0.9f), 200f, 250f, false, stroke)
            }
            else -> {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AColor.argb(26, 0, 0, 0)
                    style = Paint.Style.STROKE
                    strokeWidth = min * 0.08f
                }
                canvas.drawCircle(s * 0.5f, s * 0.5f, min * 0.30f, stroke)
                canvas.drawCircle(s * 0.5f, s * 0.5f, min * 0.12f, light)
            }
        }

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
