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
}
