package com.yiyan.qiyin.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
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
 * 播放内核：进程里只有一个 ExoPlayer，PlaybackService 用 MediaSession 包着它，
 * 所以后台播放、通知栏、锁屏、线控、耳机拔出暂停都自动可用。
 */
class PlayerController(private val context: Context, private val prefs: AppPrefs) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val exo: ExoPlayer = ExoPlayer.Builder(appContext)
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

    private var applyingArtwork = false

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
                prefetchArtwork()
            }
        })
        scope.launch {
            while (isActive) {
                if (isPlaying) positionMs = exo.currentPosition.coerceAtLeast(0L)
                delay(250)
            }
        }
    }

    private fun ensureService() {
        runCatching { appContext.startService(Intent(appContext, PlaybackService::class.java)) }
    }

    private fun itemOf(song: SongEntity, withArt: Boolean): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album.takeIf { it.isNotBlank() })
        if (withArt) {
            runCatching {
                meta.setArtworkData(
                    CoverGenerator.bytes(appContext, prefs, song),
                    MediaMetadata.PICTURE_TYPE_FRONT_COVER,
                )
            }
        }
        return MediaItem.Builder()
            .setUri(Uri.fromFile(File(song.path)))
            .setMediaId(song.path)
            .setMediaMetadata(meta.build())
            .build()
    }

    /** 给指定位置的队列项补上程序化封面（生成慢，只给当前和下一首补） */
    private fun ensureArtAt(i: Int) {
        if (i !in queue.indices) return
        try {
            val item = exo.getMediaItemAt(i)
            if (item.mediaMetadata.artworkData != null) return
            exo.replaceMediaItem(i, itemOf(queue[i], withArt = true))
        } catch (_: Throwable) {
            // 封面失败不影响播放
        }
    }

    /** 当前曲目和下一首补封面，切歌时通知栏立刻有图 */
    private fun prefetchArtwork() {
        if (applyingArtwork) return
        applyingArtwork = true
        try {
            ensureArtAt(index)
            ensureArtAt(index + 1)
        } finally {
            applyingArtwork = false
        }
    }

    fun loadQueue(songs: List<SongEntity>, startIndex: Int, startPositionMs: Long = 0L, autoPlay: Boolean = false) {
        if (songs.isEmpty()) return
        queue = songs
        index = startIndex.coerceIn(0, songs.lastIndex)
        val items = songs.mapIndexed { i, s -> itemOf(s, withArt = i == index || i == index + 1) }
        exo.setMediaItems(items, index, startPositionMs.coerceAtLeast(0L))
        exo.prepare()
        if (autoPlay) {
            exo.play()
            ensureService()
        } else {
            exo.pause()
        }
        saveProgress()
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int) = loadQueue(songs, startIndex, autoPlay = true)

    fun toggle() {
        if (current == null) return
        if (isPlaying) {
            exo.pause()
        } else {
            exo.play()
            ensureService()
        }
    }

    fun play() {
        if (current != null) {
            exo.play()
            ensureService()
        }
    }

    fun pause() {
        if (isPlaying) exo.pause()
    }

    fun next() {
        if (queue.isEmpty()) return
        exo.seekToNextMediaItem()
        exo.play()
        ensureService()
    }

    fun previous() {
        if (queue.isEmpty()) return
        if (exo.currentPosition > 3000) exo.seekTo(0) else exo.seekToPreviousMediaItem()
        exo.play()
        ensureService()
    }

    fun playAt(i: Int) {
        if (i !in queue.indices) return
        index = i
        ensureArtAt(i)
        exo.seekTo(i, 0L)
        exo.play()
        ensureService()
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

    /** 队列里换顺序，当前曲目和进度都不受影响 */
    private fun rebuild(newQueue: List<SongEntity>, newIndex: Int) {
        if (newQueue.isEmpty()) return
        val same = newIndex == index
        val pos = if (same) exo.currentPosition.coerceAtLeast(0L) else 0L
        val wasPlaying = exo.playWhenReady
        queue = newQueue
        index = newIndex
        val items = newQueue.mapIndexed { i, s -> itemOf(s, withArt = i == newIndex || i == newIndex + 1) }
        exo.setMediaItems(items, newIndex, pos)
        exo.prepare()
        exo.playWhenReady = wasPlaying
        saveProgress()
        prefetchArtwork()
    }

    fun moveInQueue(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val curPath = current?.path
        val newQueue = queue.toMutableList()
        val item = newQueue.removeAt(from)
        newQueue.add(to, item)
        val newIndex = newQueue.indexOfFirst { it.path == curPath }.coerceAtLeast(0)
        rebuild(newQueue, newIndex)
    }

    /** 下一首播放：插到当前曲目后面；已在队列里就把它挪过来 */
    fun playNext(song: SongEntity) {
        if (queue.isEmpty()) {
            loadQueue(listOf(song), 0, autoPlay = true)
            return
        }
        val curPath = current?.path ?: return
        if (curPath == song.path) return
        val newQueue = queue.toMutableList()
        val existing = newQueue.indexOfFirst { it.path == song.path }
        if (existing >= 0) newQueue.removeAt(existing)
        val curIdx = newQueue.indexOfFirst { it.path == curPath }.coerceAtLeast(0)
        newQueue.add((curIdx + 1).coerceAtMost(newQueue.size), song)
        rebuild(newQueue, newQueue.indexOfFirst { it.path == curPath }.coerceAtLeast(0))
    }

    fun saveProgress() {
        val c = current ?: return
        prefs.lastQueue = queue.map { it.path }
        prefs.lastIndex = index
        prefs.lastSongPath = c.path
        prefs.lastPositionMs = exo.currentPosition.coerceAtLeast(0L)
    }
}
