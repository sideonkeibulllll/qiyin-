package com.yiyan.qiyin.player

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast

fun canDrawOverlay(context: Context): Boolean =
    runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

/** 切换悬浮歌词；开启时没权限就跳系统授权页，回来播放中会自动出现 */
fun setFloatingLyrics(context: Context, player: PlayerController, on: Boolean) {
    player.updateFloatingLyrics(on)
    if (on && !canDrawOverlay(context)) {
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
}

/**
 * 桌面悬浮歌词窗口：挂在 PlaybackService 里，播放时显示当前一句歌词（没歌词显示歌名）。
 * 不可触摸、不抢焦点，暂停或关闭开关时移除。
 */
class FloatingLyricsOverlay(private val context: Context, private val player: PlayerController) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: TextView? = null
    private var loadedPath: String? = null
    private var lyrics: Lyrics? = null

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
        val line = lyrics?.lineAt(player.positionMs)?.takeIf { it.isNotBlank() } ?: "♪ ${song.title}"
        val tv = view ?: showWindow() ?: return
        if (tv.text.toString() != line) tv.text = line
    }

    fun hide() {
        val v = view ?: return
        view = null
        runCatching { wm.removeView(v) }
    }

    private fun showWindow(): TextView? {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val tv = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 17f
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(320)
            setShadowLayer(6f, 0f, 1f, Color.BLACK)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(160, 0, 0, 0))
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(140)
        }
        return runCatching {
            wm.addView(tv, params)
            view = tv
            tv
        }.getOrNull()
    }
}
