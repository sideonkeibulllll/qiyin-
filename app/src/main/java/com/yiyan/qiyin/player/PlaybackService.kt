package com.yiyan.qiyin.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.yiyan.qiyin.MainActivity
import com.yiyan.qiyin.QiyinApp

/**
 * 后台播放：MediaSessionService 包住 App 里那一个 ExoPlayer，
 * 通知栏、锁屏、线控、耳机拔出暂停都交给 Media3 的 MediaSession 处理。
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val exo = (application as QiyinApp).container.player.exo
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, exo)
            .setId("qiyin")
            .setSessionActivity(sessionActivity)
            .build()
        // 必须把 session 登记到服务上，服务才会挂通知监听（不然只有 MediaController 连上才会登记）
        session?.let { addSession(it) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
