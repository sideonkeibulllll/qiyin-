package com.yiyan.qiyin.player

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import com.yiyan.qiyin.data.AppPrefs

fun canDrawOverlay(context: Context): Boolean =
    runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

/** 跳系统「显示在其他应用上层」授权页 */
fun requestOverlayPermission(context: Context) {
    Toast.makeText(context, "请允许「显示在其他应用上层」，回来后悬浮歌词会自动出现", Toast.LENGTH_LONG).show()
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** 切换悬浮歌词；开启时没权限就跳系统授权页，回来播放中会自动出现 */
fun setFloatingLyrics(context: Context, player: PlayerController, on: Boolean) {
    player.updateFloatingLyrics(on)
    if (on && !canDrawOverlay(context)) {
        requestOverlayPermission(context)
    }
}

/** 悬浮歌词样式快照，设置页与悬浮窗共用 */
data class FloatingLyricsStyle(
    val h: Float = 0.5f,
    val v: Float = 0.8f,
    val width: Float = 0.86f,
    val fontSize: Float = 17f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val bg: Int = BG_NONE,
) {
    companion object {
        const val BG_NONE = 0
        const val BG_DARK = 1
        const val BG_LIGHT = 2

        val DEFAULT = FloatingLyricsStyle()

        fun read(prefs: AppPrefs): FloatingLyricsStyle = FloatingLyricsStyle(
            h = prefs.floatingH,
            v = prefs.floatingV,
            width = prefs.floatingWidth,
            fontSize = prefs.floatingFontSize,
            color = prefs.floatingColor,
            bg = prefs.floatingBg,
        )
    }
}

/**
 * 桌面悬浮歌词窗口：挂在 PlaybackService 里，播放时显示当前一句歌词（没歌词显示歌名）。
 * 不可触摸、不抢焦点；位置 / 宽度 / 字号 / 颜色 / 背景全部按设置来，播放中改设置实时生效。
 */
class FloatingLyricsOverlay(
    private val context: Context,
    private val player: PlayerController,
    private val prefs: AppPrefs,
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: TextView? = null
    private var loadedPath: String? = null
    private var lyrics: Lyrics? = null
    private var applied: FloatingLyricsStyle? = null

    fun update(show: Boolean) {
        if (!show || !canDrawOverlay(context)) {
            hide()
            return
        }
        val song = player.current
        if (song == null || !player.isPlaying) {
            hide()
            return
        }
        if (loadedPath != song.path) {
            loadedPath = song.path
            lyrics = Lyrics.loadFromSidecar(song.path)
        }
        val style = FloatingLyricsStyle.read(prefs)
        val tv = view ?: showWindow(style) ?: return
        if (style != applied) applyStyle(tv, style)
        val line = lyrics?.lineAt(player.positionMs)?.takeIf { it.isNotBlank() } ?: "♪ ${song.title}"
        if (tv.text.toString() != line) tv.text = line
    }

    fun hide() {
        val v = view ?: return
        view = null
        runCatching { wm.removeView(v) }
    }

    private fun showWindow(style: FloatingLyricsStyle): TextView? {
        val tv = TextView(context).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        return runCatching {
            applyStyleTo(tv, params, style)
            wm.addView(tv, params)
            view = tv
            applied = style
            tv
        }.getOrNull()
    }

    private fun applyStyle(tv: TextView, style: FloatingLyricsStyle) {
        val params = tv.layoutParams as? WindowManager.LayoutParams ?: return
        applyStyleTo(tv, params, style)
        runCatching { wm.updateViewLayout(tv, params) }
        applied = style
    }

    private fun applyStyleTo(tv: TextView, params: WindowManager.LayoutParams, style: FloatingLyricsStyle) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.fontSize.coerceIn(10f, 32f))
        tv.setTextColor(style.color)
        when (style.bg) {
            FloatingLyricsStyle.BG_DARK -> {
                tv.setPadding(dp(14), dp(8), dp(14), dp(8))
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.argb(170, 0, 0, 0))
                }
                tv.setShadowLayer(4f, 0f, 1f, Color.BLACK)
            }
            FloatingLyricsStyle.BG_LIGHT -> {
                tv.setPadding(dp(14), dp(8), dp(14), dp(8))
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(Color.argb(215, 255, 255, 255))
                }
                tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
            }
            else -> {
                tv.setPadding(dp(4), dp(2), dp(4), dp(2))
                tv.background = null
                tv.setShadowLayer(8f, 0f, 2f, Color.BLACK)
            }
        }

        val screenW: Int
        val screenH: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching { wm.currentWindowMetrics.bounds }.getOrNull()
            screenW = bounds?.width() ?: context.resources.displayMetrics.widthPixels
            screenH = bounds?.height() ?: context.resources.displayMetrics.heightPixels
        } else {
            screenW = context.resources.displayMetrics.widthPixels
            screenH = context.resources.displayMetrics.heightPixels
        }
        val widthPx = (screenW * style.width.coerceIn(0.25f, 1f)).toInt().coerceAtLeast(dp(120))
        tv.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val heightPx = tv.measuredHeight.coerceAtLeast(dp(24))

        params.gravity = Gravity.TOP or Gravity.START
        params.width = widthPx
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        params.x = ((screenW - widthPx) * style.h.coerceIn(0f, 1f)).toInt().coerceAtLeast(0)
        params.y = ((screenH - heightPx) * style.v.coerceIn(0f, 1f)).toInt().coerceAtLeast(0)
    }
}
