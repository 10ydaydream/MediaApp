package com.daydreaminger.mediaapp.playback

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * 后台播放服务。
 *
 * 为什么必须有它：ExoPlayer 若由 Activity 持有，用户一按 Home 或锁屏，进程被回收就断播。
 * 把播放器放进 `MediaSessionService`，播放这件事就归**服务**管，界面只是它的遥控器。
 *
 * 交给框架的三件事（自己接线都容易漏）：
 * - **前台服务与媒体通知**：`MediaSessionService` 在开始播放时自动 `startForeground` 并挂媒体通知；
 * - **音频焦点**：`setAudioAttributes(attrs, handleAudioFocus = true)` 让来电/导航播报时自动压低或暂停；
 * - **耳机拔出**：`setHandleAudioBecomingNoisy(true)`，否则拔耳机后音乐会从外放继续放（尴尬且常见）。
 *
 * 生命周期：`onGetSession` 返回同一个 session，界面通过 `MediaController` 连上来；
 * `onDestroy` 里必须先 `player.release()` 再 `session.release()`，顺序反了会漏掉监听器回调。
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .build()
            .apply {
                val audioAttributes = AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build()
                // 第二个参数 handleAudioFocus = true：来电/导航播报抢占时由框架自动压低或暂停，
                // 否则「来电话了音乐还在响」——这是播放器最常见的失礼行为。
                setAudioAttributes(audioAttributes, true)
                setHandleAudioBecomingNoisy(true)
            }

        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * 用户从最近任务里划掉 App 时的策略。
     *
     * 默认行为（`super`）是「停止服务但先判断是否在播」——这也正是 M0 想要的：
     * 正在播就继续（音乐类 App 的常规预期），没在播就干净退出。
     * M3 会把这里改成受开关控制，让用户自己决定划掉是否等于停止。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
