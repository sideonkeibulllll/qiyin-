package com.yiyan.qiyin.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.Player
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
        session = MediaSession.Builder(this, exo)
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
                            }
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
        // 必须把 session 登记到服务上，服务才会挂通知监听（不然只有 MediaController 连上才会登记）
        session?.let { addSession(it) }

        // 收藏状态变化时刷新通知栏爱心
        serviceScope.launch {
            container.library.favorites.collect { refreshNotification() }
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
        // 通知栏切了播放方式也刷新图标
        val listener = object : Player.Listener {
            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshNotification()
            }
        }
        repeatListener = listener
        exo.addListener(listener)
    }

    private fun refreshNotification() {
        runCatching { triggerNotificationUpdate() }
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
