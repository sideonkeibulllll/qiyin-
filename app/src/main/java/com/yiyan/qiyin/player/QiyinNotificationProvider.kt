package com.yiyan.qiyin.player

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.yiyan.qiyin.QiyinApp

/**
 * 通知栏媒体控制按钮：收藏（左）· 上一首 · 播放/暂停 · 下一首 · 播放方式（右）。
 * 顺序由 getMediaButtons 返回顺序决定。
 */
class QiyinNotificationProvider(context: Context) : DefaultMediaNotificationProvider(context) {
    private val appContext = context.applicationContext

    override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        showPlayPause: Boolean,
    ): ImmutableList<CommandButton> {
        val player = session.player
        val container = (appContext as? QiyinApp)?.container
        val path = player.currentMediaItem?.mediaId
        val favorite = path != null &&
            container?.library?.favorites?.value?.any { it.songPath == path } == true
        val builder = ImmutableList.builder<CommandButton>()

        // 左：收藏 / 取消收藏
        builder.add(
            CommandButton.Builder(
                if (favorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
            )
                .setSessionCommand(PlaybackService.COMMAND_TOGGLE_FAVORITE)
                .setDisplayName(if (favorite) "取消收藏" else "收藏")
                .build()
        )

        if (playerCommands.contains(Player.COMMAND_SEEK_TO_PREVIOUS)) {
            builder.add(
                CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                    .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .setDisplayName("上一首")
                    .build()
            )
        }

        if (playerCommands.contains(Player.COMMAND_PLAY_PAUSE)) {
            val playing = player.isPlaying || player.playWhenReady
            builder.add(
                CommandButton.Builder(if (playing) CommandButton.ICON_PAUSE else CommandButton.ICON_PLAY)
                    .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                    .setDisplayName(if (playing) "暂停" else "播放")
                    .build()
            )
        }

        if (playerCommands.contains(Player.COMMAND_SEEK_TO_NEXT)) {
            builder.add(
                CommandButton.Builder(CommandButton.ICON_NEXT)
                    .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
                    .setDisplayName("下一首")
                    .build()
            )
        }

        // 右：播放方式，点一下切到下一个模式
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
        builder.add(
            CommandButton.Builder(repeatIcon)
                .setPlayerCommand(Player.COMMAND_SET_REPEAT_MODE, nextRepeat)
                .setDisplayName(repeatName)
                .build()
        )

        return builder.build()
    }
}
