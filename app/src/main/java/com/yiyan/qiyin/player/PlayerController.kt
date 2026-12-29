package com.yiyan.qiyin.player

import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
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
import com.yiyan.qiyin.core.db.PlaySessionEntity
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.data.AppPrefs
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 播放内核：进程里只有一个 ExoPlayer，PlaybackService 用 MediaSession 包着它。
 * 顺带负责：播放会话埋点、断点续播、淡入淡出、倍速、均衡器、定时关闭。
 */
class PlayerController(
    private val context: Context,
    private val prefs: AppPrefs,
    private val onSession: (PlaySessionEntity) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val audioAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    val exo: ExoPlayer = ExoPlayer.Builder(appContext)
        .setAudioAttributes(audioAttrs, !prefs.allowConcurrent)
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

    /* 加分项状态 */
    var speed by mutableStateOf(prefs.speed)
        private set
    var fadeEnabled by mutableStateOf(prefs.fadeEnabled)
        private set
    var eqEnabled by mutableStateOf(prefs.eqEnabled)
        private set
    var eqPreset by mutableStateOf(prefs.eqPreset)
        private set
    var sleepRemainingMs by mutableStateOf<Long?>(null)
        private set
    var sleepAfterCurrent by mutableStateOf(false)
        private set
    var allowConcurrent by mutableStateOf(prefs.allowConcurrent)
        private set
    var floatingLyrics by mutableStateOf(prefs.floatingLyrics)
        private set
    var showLyrics by mutableStateOf(prefs.showLyrics)
        private set

    private var applyingArtwork = false
    private var equalizer: Equalizer? = null
    private var volumeJob: Job? = null
    private var sleepJob: Job? = null

    /* 播放会话埋点 */
    private var sessionSong: SongEntity? = null
    private var sessionStartedAt = 0L
    private var sessionRunStart = 0L
    private var sessionAccum = 0L
    private var queueSource = "library"

    val current: SongEntity? get() = queue.getOrNull(index)

    init {
        exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.setPlaybackSpeed(speed)
        applyEq()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                val now = System.currentTimeMillis()
                if (playing) {
                    val cur = current
                    if (cur != null && sessionSong?.path == cur.path) {
                        sessionRunStart = now
                    } else {
                        finishSession(completed = false, now = now, addElapsed = false)
                        beginSession(now)
                    }
                } else {
                    if (sessionSong != null) sessionAccum += (now - sessionRunStart).coerceAtLeast(0)
                    finishSession(completed = false, now = now, addElapsed = false)
                    saveProgress()
                }
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    durationMs = exo.duration.coerceAtLeast(0L)
                }
                if (state == Player.STATE_ENDED) {
                    finishSession(completed = true)
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                // 通知栏 / 外部控制器改了播放方式时，同步回界面状态
                this@PlayerController.repeatMode = repeatMode
            }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                val path = item?.mediaId
                val i = queue.indexOfFirst { it.path == path }
                if (i >= 0) index = i
                val newSong = queue.getOrNull(index)
                if (newSong != null) {
                    val sameSong = sessionSong?.path == newSong.path
                    val autoOrRepeat = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                    // 单曲循环 / 单曲队列循环时切到的是同一首歌，也要把这一轮结算掉再开新会话
                    if (!sameSong || autoOrRepeat) {
                        finishSession(autoOrRepeat)
                        if (exo.isPlaying) beginSession(System.currentTimeMillis())
                    }
                }
                if (sleepAfterCurrent) {
                    sleepAfterCurrent = false
                    exo.pause()
                }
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

    /* ---------------- 会话埋点 ---------------- */

    private fun beginSession(now: Long = System.currentTimeMillis()) {
        val c = current ?: return
        sessionSong = c
        sessionStartedAt = now
        sessionRunStart = now
        sessionAccum = 0L
    }

    private fun finishSession(completed: Boolean, now: Long = System.currentTimeMillis(), addElapsed: Boolean = true) {
        val song = sessionSong ?: return
        if (addElapsed) sessionAccum += (now - sessionRunStart).coerceAtLeast(0)
        val listened = sessionAccum.coerceAtLeast(0L)
        sessionSong = null
        sessionAccum = 0L
        if (listened < 1000) return
        val dur = song.durationMs.coerceAtLeast(1L)
        val done = completed || listened >= (dur * 0.9).toLong()
        onSession(
            PlaySessionEntity(
                songPath = song.path,
                songTitle = song.title,
                songArtist = song.artist,
                folder = song.folder,
                startedAt = sessionStartedAt,
                endedAt = now,
                listenedMs = listened,
                completed = done,
                skipped = !done && listened < 30_000,
                source = queueSource,
            )
        )
    }

    /* ---------------- 服务 / 元数据 / 封面 ---------------- */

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

    /* ---------------- 队列控制 ---------------- */

    fun loadQueue(
        songs: List<SongEntity>,
        startIndex: Int,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = false,
        source: String = "library",
    ) {
        if (songs.isEmpty()) return
        finishSession(completed = false, addElapsed = false)
        queueSource = source
        queue = songs
        index = startIndex.coerceIn(0, songs.lastIndex)
        val items = songs.mapIndexed { i, s -> itemOf(s, withArt = i == index || i == index + 1) }
        exo.setMediaItems(items, index, startPositionMs.coerceAtLeast(0L))
        exo.prepare()
        if (autoPlay) {
            exo.volume = if (fadeEnabled) 0f else 1f
            exo.play()
            ensureService()
            if (fadeEnabled) fadeTo(1f, 600)
        } else {
            exo.pause()
        }
        saveProgress()
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int, source: String = "library") =
        loadQueue(songs, startIndex, autoPlay = true, source = source)

    fun toggle() {
        if (current == null) return
        if (exo.playWhenReady) pauseWithFade() else startWithFade()
    }

    private fun startWithFade() {
        if (current == null) return
        exo.volume = if (fadeEnabled) 0f else 1f
        exo.play()
        ensureService()
        if (fadeEnabled) fadeTo(1f, 600)
    }

    private fun pauseWithFade() {
        if (!fadeEnabled) {
            exo.pause()
            return
        }
        fadeTo(0f, 320) {
            exo.pause()
            exo.volume = 1f
        }
    }

    fun play() = startWithFade()

    fun pause() {
        if (isPlaying) pauseWithFade()
    }

    fun next() {
        if (queue.isEmpty()) return
        exo.seekToNextMediaItem()
        if (!exo.playWhenReady) startWithFade()
    }

    fun previous() {
        if (queue.isEmpty()) return
        if (exo.currentPosition > 3000) exo.seekTo(0) else exo.seekToPreviousMediaItem()
        if (!exo.playWhenReady) startWithFade()
    }

    fun playAt(i: Int) {
        if (i !in queue.indices) return
        index = i
        ensureArtAt(i)
        exo.seekTo(i, 0L)
        if (!exo.playWhenReady) startWithFade()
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

    fun playNext(song: SongEntity) {
        if (queue.isEmpty()) {
            loadQueue(listOf(song), 0, autoPlay = true, source = "single")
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

    /* ---------------- 淡入淡出 ---------------- */

    private fun fadeTo(target: Float, durationMs: Long, then: (() -> Unit)? = null) {
        volumeJob?.cancel()
        volumeJob = scope.launch {
            val start = exo.volume
            val steps = (durationMs / 30).coerceAtLeast(1)
            for (i in 1..steps) {
                exo.volume = (start + (target - start) * i / steps).coerceIn(0f, 1f)
                delay(30)
            }
            exo.volume = target
            then?.invoke()
        }
    }

    fun updateFadeEnabled(on: Boolean) {
        fadeEnabled = on
        prefs.fadeEnabled = on
    }

    /* ---------------- 同时播放 / 歌词 ---------------- */

    /** 与其他应用同时播放：关掉音频焦点处理，不抢焦点也不被别人打断 */
    fun updateAllowConcurrent(on: Boolean) {
        allowConcurrent = on
        prefs.allowConcurrent = on
        runCatching { exo.setAudioAttributes(audioAttrs, !on) }
    }

    fun updateFloatingLyrics(on: Boolean) {
        floatingLyrics = on
        prefs.floatingLyrics = on
    }

    fun updateShowLyrics(on: Boolean) {
        showLyrics = on
        prefs.showLyrics = on
    }

    /* ---------------- 倍速 ---------------- */

    fun updateSpeed(v: Float) {
        val s = v.coerceIn(0.5f, 2.0f)
        speed = s
        exo.setPlaybackSpeed(s)
        prefs.speed = s
    }

    /* ---------------- 定时关闭 ---------------- */

    fun startSleepTimer(minutes: Int) {
        cancelSleepTimer()
        val total = minutes * 60_000L
        sleepRemainingMs = total
        sleepAfterCurrent = false
        sleepJob = scope.launch {
            var left = total
            while (left > 0 && isActive) {
                delay(500)
                left -= 500
                sleepRemainingMs = left.coerceAtLeast(0)
                if (left in 1..FADE_OUT_MS && fadeEnabled) {
                    exo.volume = (left.toFloat() / FADE_OUT_MS).coerceIn(0f, 1f)
                }
            }
            if (isActive) {
                exo.pause()
                exo.volume = 1f
            }
            sleepRemainingMs = null
        }
    }

    fun sleepAfterCurrentSong() {
        cancelSleepTimer()
        sleepAfterCurrent = true
        sleepRemainingMs = null
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        sleepRemainingMs = null
        sleepAfterCurrent = false
        if (!isPlaying) exo.volume = 1f
    }

    /* ---------------- 均衡器 ---------------- */

    fun updateEqEnabled(on: Boolean) {
        eqEnabled = on
        prefs.eqEnabled = on
        applyEq()
    }

    fun updateEqPreset(preset: Int) {
        eqPreset = preset
        prefs.eqPreset = preset
        applyEq()
    }

    private fun applyEq() {
        runCatching {
            if (equalizer == null) equalizer = Equalizer(0, exo.audioSessionId)
            val eq = equalizer ?: return
            eq.enabled = eqEnabled
            if (!eqEnabled) return
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            for (i in 0 until eq.numberOfBands.toInt()) {
                val freqHz = (eq.getCenterFreq(i.toShort()) / 1000).coerceAtLeast(0)
                val gain = presetGain(eqPreset, freqHz)
                val level = (min + ((max - min) * gain).toInt()).coerceIn(min, max).toShort()
                eq.setBandLevel(i.toShort(), level)
            }
        }
    }

    private fun presetGain(preset: Int, freqHz: Int): Float = when (preset) {
        1 -> when { freqHz < 200 -> 0.85f; freqHz < 600 -> 0.45f; freqHz < 2000 -> 0.15f; else -> 0.3f }
        2 -> when { freqHz < 300 -> 0.15f; freqHz < 1000 -> 0.5f; freqHz < 4000 -> 0.9f; else -> 0.4f }
        3 -> when { freqHz < 200 -> 0.55f; freqHz < 800 -> 0.2f; freqHz < 3000 -> 0.55f; else -> 0.75f }
        4 -> when { freqHz < 150 -> 0.8f; freqHz < 600 -> 0.4f; freqHz < 2000 -> 0.5f; freqHz < 6000 -> 0.7f; else -> 0.55f }
        else -> 0.5f
    }

    companion object {
        const val FADE_OUT_MS = 15_000L
        val EQ_PRESETS = listOf("原声", "低音增强", "人声", "古典", "流行")
        val SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    }
}
