package com.yiyan.qiyin.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.yiyan.qiyin.data.AppPrefs
import com.yiyan.qiyin.data.db.SongEntity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * M1 的播放内核：进程内 ExoPlayer 单例。
 * 后台服务 / 通知栏 / 线控在 M2 换成 MediaSessionService，这里的状态接口保持不变。
 */
class PlayerController(context: Context, private val prefs: AppPrefs) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val exo: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    var queue by mutableStateOf<List<SongEntity>>(emptyList())
        private set
    var index by mutableStateOf(-1)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_ALL)
        private set

    val current: SongEntity? get() = queue.getOrNull(index)

    init {
        exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) saveProgress()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    durationMs = exo.duration.coerceAtLeast(0L)
                }
            }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                val path = item?.mediaId
                val i = queue.indexOfFirst { it.path == path }
                if (i >= 0) index = i
                durationMs = exo.duration.coerceAtLeast(0L)
                positionMs = 0L
                saveProgress()
            }
        })
        scope.launch {
            while (isActive) {
                if (isPlaying) positionMs = exo.currentPosition.coerceAtLeast(0L)
                delay(250)
            }
        }
    }

    fun loadQueue(songs: List<SongEntity>, startIndex: Int, startPositionMs: Long = 0L, autoPlay: Boolean = false) {
        if (songs.isEmpty()) return
        queue = songs
        index = startIndex.coerceIn(0, songs.lastIndex)
        val items = songs.map {
            MediaItem.Builder()
                .setUri(Uri.fromFile(File(it.path)))
                .setMediaId(it.path)
                .build()
        }
        exo.setMediaItems(items, index, startPositionMs.coerceAtLeast(0L))
        exo.prepare()
        if (autoPlay) exo.play() else exo.pause()
        saveProgress()
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int) = loadQueue(songs, startIndex, autoPlay = true)

    fun toggle() {
        if (current == null) return
        if (isPlaying) exo.pause() else exo.play()
    }

    fun play() {
        if (current != null) exo.play()
    }

    fun pause() {
        if (isPlaying) exo.pause()
    }

    fun next() {
        if (queue.isEmpty()) return
        exo.seekToNextMediaItem()
        exo.play()
    }

    fun previous() {
        if (queue.isEmpty()) return
        if (exo.currentPosition > 3000) exo.seekTo(0) else exo.seekToPreviousMediaItem()
        exo.play()
    }

    fun playAt(i: Int) {
        if (i !in queue.indices) return
        index = i
        exo.seekTo(i, 0L)
        exo.play()
        saveProgress()
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        exo.seekTo(target)
        positionMs = target
    }

    fun toggleRepeat() {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        exo.repeatMode = repeatMode
    }

    fun saveProgress() {
        val c = current ?: return
        prefs.lastQueue = queue.map { it.path }
        prefs.lastIndex = index
        prefs.lastSongPath = c.path
        prefs.lastPositionMs = exo.currentPosition.coerceAtLeast(0L)
    }
}
