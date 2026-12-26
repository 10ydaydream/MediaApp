package com.daydreaminger.mediaapp.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.daydreaminger.mediaapp.library.DemoTrack
import com.daydreaminger.mediaapp.library.ToneLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 界面所需的全部播放状态。单向数据流：服务 → 状态 → UI，UI 只发命令不读播放器。 */
data class PlaybackUiState(
    val ready: Boolean = false,
    val tracks: List<DemoTrack> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val repeat: QueueNavigator.RepeatMode = QueueNavigator.RepeatMode.ALL,
)

/**
 * 界面与 [PlaybackService] 之间的**唯一通道**。
 *
 * 关键点：这里持有的是 `MediaController`（跨进程 Binder 的代理），不是 ExoPlayer 本体。
 * 所以界面被销毁、旋转、退到后台，播放器都不受影响——这正是「服务持有播放器」换来的解耦。
 * 反过来，控制器必须先 `release()` 再丢弃，否则服务端会一直挂着一个连接。
 *
 * 异步性：`buildAsync()` 返回的是 Future，连接成功前所有命令都应当是可丢弃的（点太快的按钮
 * 不该把 App 弄崩）。所以下面的命令都写成 `controller?.` 的空安全调用。
 */
class PlaybackConnection(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controller: MediaController? = null

    /** 控制器就绪前加载好的曲目，就绪后补灌，避免「先点播放、后连上」的竞态丢歌。 */
    private var pendingTracks: List<DemoTrack> = emptyList()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish()
        }
    }

    fun start() {
        if (controller != null) return
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                val connected = runCatching { future.get() }.getOrNull() ?: return@addListener
                controller = connected
                connected.addListener(playerListener)
                applyRepeatMode()
                _state.update { it.copy(ready = true) }
                if (pendingTracks.isNotEmpty()) {
                    connected.setMediaItems(pendingTracks.toMediaItems())
                    connected.prepare()
                }
                publish()
                startPositionTicker()
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    /**
     * 生成（或复用）示例音轨并灌进播放器。
     *
     * 生成 WAV 是磁盘 IO，必须离开主线程——M0 只有三条 6~12 秒的音轨，代价看着很小，
     * 但这段代码在 M1 会换成「扫描整个 MediaStore」，那时留在主线程就是一次确定的 ANR。
     */
    fun loadDemoTracks() {
        scope.launch {
            val tracks = withContext(Dispatchers.IO) { ToneLibrary.ensureDemoTracks(appContext) }
            pendingTracks = tracks
            _state.update { it.copy(tracks = tracks) }
            controller?.let {
                it.setMediaItems(tracks.toMediaItems())
                it.prepare()
            }
            publish()
        }
    }

    fun playAt(index: Int) {
        val current = _state.value
        if (index !in current.tracks.indices) return
        controller?.apply {
            seekToDefaultPosition(index)
            prepare()
            play()
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() {
        val snapshot = _state.value
        val target = QueueNavigator.next(snapshot.currentIndex, snapshot.tracks.size, snapshot.repeat)
            ?: return
        controller?.apply {
            seekToDefaultPosition(target)
            play()
        }
    }

    fun previous() {
        val snapshot = _state.value
        val target = QueueNavigator.previous(snapshot.currentIndex, snapshot.tracks.size, snapshot.repeat)
            ?: return
        controller?.apply {
            seekToDefaultPosition(target)
            play()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun cycleRepeat() {
        _state.update { it.copy(repeat = QueueNavigator.nextRepeatMode(it.repeat)) }
        applyRepeatMode()
    }

    fun release() {
        scope.cancel()
        controller?.let {
            it.removeListener(playerListener)
            it.release()
        }
        controller = null
    }

    private fun applyRepeatMode() {
        controller?.repeatMode = when (_state.value.repeat) {
            QueueNavigator.RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            QueueNavigator.RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            QueueNavigator.RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        }
    }

    /**
     * 每 500ms 拉一次进度。
     *
     * 为什么不订阅播放器回调：ExoPlayer 不会在播放过程中持续上报 position，界面要么自己轮询，
     * 要么用 `Player.Listener.onPositionDiscontinuity`（只在跳变时给）。500ms 是肉眼看不到跳格、
     * 又不至于唤醒太频繁的折中；只在实际播放时轮询，暂停后立刻停。
     */
    private fun startPositionTicker() {
        scope.launch {
            while (isActive) {
                delay(POSITION_TICK_MS)
                if (_state.value.isPlaying) publish()
            }
        }
    }

    private fun publish() {
        val c = controller ?: return
        _state.update { snapshot ->
            snapshot.copy(
                currentIndex = c.currentMediaItemIndex.coerceAtLeast(0),
                isPlaying = c.isPlaying,
                positionMs = c.currentPosition.coerceIn(0L, Long.MAX_VALUE),
                // C.TIME_UNSET 是 Long.MIN_VALUE + 1，直接当进度会得到一个巨大的负数
                durationMs = c.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L,
            )
        }
    }

    private fun List<DemoTrack>.toMediaItems(): List<MediaItem> = map { track ->
        MediaItem.Builder()
            .setMediaId(track.mediaId)
            .setUri(Uri.fromFile(track.file))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .build(),
            )
            .build()
    }

    private companion object {
        const val POSITION_TICK_MS = 500L
    }
}
