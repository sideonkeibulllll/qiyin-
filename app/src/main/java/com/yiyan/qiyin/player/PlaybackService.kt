package com.yiyan.qiyin.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.yiyan.qiyin.MainActivity
import com.yiyan.qiyin.QiyinApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 后台播放：MediaSessionService 包住 App 里那一个 ExoPlayer，
 * 通知栏、锁屏、线控、耳机拔出暂停都交给 Media3 的 MediaSession 处理。
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var repeatListener: Player.Listener? = null
    private var floatingOverlay: FloatingLyricsOverlay? = null

    override fun onCreate() {
        super.onCreate()
        val container = (application as QiyinApp).container
        val exo = container.player.exo
        floatingOverlay = FloatingLyricsOverlay(this, container.player, container.prefs)
        setMediaNotificationProvider(QiyinNotificationProvider(this))

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val built = MediaSession.Builder(this, exo)
            .setId("qiyin")
            .setSessionActivity(sessionActivity)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                        .buildUpon()
                        .add(COMMAND_TOGGLE_FAVORITE)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                        .setAvailableSessionCommands(commands)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle,
                ): ListenableFuture<SessionResult> {
                    if (customCommand.customAction == COMMAND_TOGGLE_FAVORITE.customAction) {
                        val song = container.player.current
                        if (song != null) {
                            serviceScope.launch {
                                container.library.toggleFavorite(song)
                                refreshNotification()
                                updateMediaButtons()
                            }
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
        session = built
        // 先把系统媒体控件的按钮偏好设好，再登记服务，控制中心一上来就有爱心
        updateMediaButtons()
        // 必须把 session 登记到服务上，服务才会挂通知监听（不然只有 MediaController 连上才会登记）
        addSession(built)

        // 收藏状态变化时刷新通知栏 / 系统媒体控件的爱心
        serviceScope.launch {
            container.library.favorites.collect {
                refreshNotification()
                updateMediaButtons()
            }
        }
        // 悬浮歌词：播放中且开关打开、有权限时显示当前一句
        serviceScope.launch {
            val player = container.player
            while (isActive) {
                runCatching {
                    floatingOverlay?.update(player.floatingLyrics && player.isPlaying)
                }
                delay(300)
            }
        }
        // 通知栏 / 控制中心切了播放方式、换歌时也刷新图标
        val listener = object : Player.Listener {
            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshNotification()
                updateMediaButtons()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                refreshNotification()
                updateMediaButtons()
            }
        }
        repeatListener = listener
        exo.addListener(listener)
    }

    private fun refreshNotification() {
        runCatching { triggerNotificationUpdate() }
    }

    /**
     * 系统媒体控件（控制中心媒体卡片）读的是 MediaSession 的 media button preferences，
     * 不是通知里的 action。把爱心和循环模式写进偏好，卡片才会显示爱心快捷按钮。
     */
    private fun updateMediaButtons() {
        val s = session ?: return
        val container = (application as QiyinApp).container
        val player = s.player
        val path = player.currentMediaItem?.mediaId
        val favorite = path != null && container.library.favorites.value.any { it.songPath == path }

        val repeatMode = player.repeatMode
        val repeatIcon = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        val repeatName = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> "单曲循环"
            Player.REPEAT_MODE_ALL -> "列表循环"
            else -> "顺序播放"
        }
        val nextRepeat = when (repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }

        val buttons = listOf(
            CommandButton.Builder(
                if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
            )
                .setSessionCommand(COMMAND_TOGGLE_FAVORITE)
                .setDisplayName(if (favorite) "取消收藏" else "收藏")
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .build(),
            CommandButton.Builder(repeatIcon)
                .setPlayerCommand(Player.COMMAND_SET_REPEAT_MODE, nextRepeat)
                .setDisplayName(repeatName)
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .build(),
        )
        s.setMediaButtonPreferences(buttons)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        floatingOverlay?.hide()
        floatingOverlay = null
        repeatListener?.let { (application as QiyinApp).container.player.exo.removeListener(it) }
        repeatListener = null
        serviceScope.cancel()
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        val COMMAND_TOGGLE_FAVORITE = SessionCommand("com.yiyan.qiyin.TOGGLE_FAVORITE", Bundle.EMPTY)
    }
}
