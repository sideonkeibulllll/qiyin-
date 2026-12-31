package com.yiyan.qiyin.data

import android.content.Context

/** 轻量落盘：主题、断点续播、首启标记 */
class AppPrefs(context: Context) {
    private val sp = context.getSharedPreferences("qiyin", Context.MODE_PRIVATE)

    var accentId: String
        get() = sp.getString("accent", "qinglan") ?: "qinglan"
        set(v) = sp.edit().putString("accent", v).apply()

    /** light / dark / system */
    var mode: String
        get() = sp.getString("mode", "system") ?: "system"
        set(v) = sp.edit().putString("mode", v).apply()

    var lastSongPath: String?
        get() = sp.getString("last_song", null)
        set(v) = sp.edit().putString("last_song", v).apply()

    var lastQueue: List<String>
        get() = sp.getString("last_queue", "")?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(v) = sp.edit().putString("last_queue", v.joinToString("\n")).apply()

    var lastIndex: Int
        get() = sp.getInt("last_index", 0)
        set(v) = sp.edit().putInt("last_index", v).apply()

    var lastPositionMs: Long
        get() = sp.getLong("last_pos", 0L)
        set(v) = sp.edit().putLong("last_pos", v).apply()

    /** 冷启动恢复上次队列 / 曲目 / 进度 */
    var restoreLast: Boolean
        get() = sp.getBoolean("restore_last", true)
        set(v) = sp.edit().putBoolean("restore_last", v).apply()

    var speed: Float
        get() = sp.getFloat("speed", 1f)
        set(v) = sp.edit().putFloat("speed", v).apply()

    var fadeEnabled: Boolean
        get() = sp.getBoolean("fade", true)
        set(v) = sp.edit().putBoolean("fade", v).apply()

    var eqEnabled: Boolean
        get() = sp.getBoolean("eq_on", false)
        set(v) = sp.edit().putBoolean("eq_on", v).apply()

    var eqPreset: Int
        get() = sp.getInt("eq_preset", 0)
        set(v) = sp.edit().putInt("eq_preset", v).apply()

    /** 与其他应用同时播放：不抢音频焦点 */
    var allowConcurrent: Boolean
        get() = sp.getBoolean("allow_concurrent", false)
        set(v) = sp.edit().putBoolean("allow_concurrent", v).apply()

    /** 桌面悬浮歌词 */
    var floatingLyrics: Boolean
        get() = sp.getBoolean("floating_lyrics", false)
        set(v) = sp.edit().putBoolean("floating_lyrics", v).apply()

    /** 播放页显示歌词（有歌词时用歌词替代封面） */
    var showLyrics: Boolean
        get() = sp.getBoolean("show_lyrics", true)
        set(v) = sp.edit().putBoolean("show_lyrics", v).apply()

    /* ---------------- 曲库页 ---------------- */

    /** 曲库页上次停留的视图：0 歌曲 / 1 文件夹 / 2 艺术家 / 3 专辑 */
    var libraryView: Int
        get() = sp.getInt("library_view", 0)
        set(v) = sp.edit().putInt("library_view", v.coerceIn(0, 3)).apply()

    /** 曲库页上次选中的排序（SortKey.name） */
    var librarySort: String
        get() = sp.getString("library_sort", "Title") ?: "Title"
        set(v) = sp.edit().putString("library_sort", v).apply()

    /* ---------------- 每日歌单 ---------------- */

    /** 每日歌单生成的日期（yyyy-MM-dd），同一天复用 */
    var dailyMixDate: String?
        get() = sp.getString("daily_mix_date", null)
        set(v) = sp.edit().putString("daily_mix_date", v).apply()

    /** 当天每日歌单的歌曲路径，按播放顺序 */
    var dailyMixPaths: List<String>
        get() = sp.getString("daily_mix_paths", "")?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(v) = sp.edit().putString("daily_mix_paths", v.joinToString("\n")).apply()

    /* ---------------- 悬浮歌词样式 ---------------- */

    /** 水平位置 0 左 ~ 1 右 */
    var floatingH: Float
        get() = sp.getFloat("floating_h", 0.5f)
        set(v) = sp.edit().putFloat("floating_h", v.coerceIn(0f, 1f)).apply()

    /** 垂直位置 0 最上 ~ 1 最下 */
    var floatingV: Float
        get() = sp.getFloat("floating_v", 0.8f)
        set(v) = sp.edit().putFloat("floating_v", v.coerceIn(0f, 1f)).apply()

    /** 宽度占屏幕比例 0.25 ~ 1 */
    var floatingWidth: Float
        get() = sp.getFloat("floating_width", 0.86f)
        set(v) = sp.edit().putFloat("floating_width", v.coerceIn(0.25f, 1f)).apply()

    /** 字号 sp */
    var floatingFontSize: Float
        get() = sp.getFloat("floating_font_size", 17f)
        set(v) = sp.edit().putFloat("floating_font_size", v.coerceIn(10f, 32f)).apply()

    /** 文字颜色 ARGB */
    var floatingColor: Int
        get() = sp.getInt("floating_color", 0xFFFFFFFF.toInt())
        set(v) = sp.edit().putInt("floating_color", v).apply()

    /** 背景 0 无 / 1 深色 / 2 浅色 */
    var floatingBg: Int
        get() = sp.getInt("floating_bg", 0)
        set(v) = sp.edit().putInt("floating_bg", v.coerceIn(0, 2)).apply()
}
