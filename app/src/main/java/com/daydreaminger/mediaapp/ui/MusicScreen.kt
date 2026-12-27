package com.daydreaminger.mediaapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daydreaminger.mediaapp.pipeline.ExportUiState
import com.daydreaminger.mediaapp.playback.MusicFormat
import com.daydreaminger.mediaapp.playback.PlaybackUiState
import com.daydreaminger.mediaapp.playback.QueueNavigator

/**
 * 单页界面：曲目列表 + 底部播放控制条 + M1 导出卡片。
 *
 * 刻意做成「无状态 Composable + 回调」：状态来自 [PlaybackUiState] / [ExportUiState]，命令通过 lambda 上抛，
 * 界面本身不碰播放器或导出器。这样界面既能在 Preview 里渲染任意状态，也能在 Robolectric 下断言。
 * 图标用文本符号而不是图标库：不值得为几个按钮引入 `material-icons-extended`（几 MB）。
 */
@Composable
fun MusicScreen(
    state: PlaybackUiState,
    onPlayAt: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleRepeat: () -> Unit,
    onRequestNotificationPermission: (() -> Unit)?,
    exportState: ExportUiState,
    onExport: () -> Unit,
    onCancelExport: () -> Unit,
    onOpenExport: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Header(state = state, onRequestNotificationPermission = onRequestNotificationPermission)

            if (state.tracks.isEmpty()) {
                CenteredHint(text = "正在准备示例音轨…")
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    itemsIndexed(state.tracks, key = { _, track -> track.mediaId }) { index, track ->
                        TrackRow(
                            index = index,
                            title = track.title,
                            subtitle = track.artist,
                            isCurrent = index == state.currentIndex,
                            isPlaying = state.isPlaying,
                            onClick = { onPlayAt(index) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            ControlBar(
                state = state,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeek = onSeek,
                onCycleRepeat = onCycleRepeat,
            )

            ExportPanel(
                state = exportState,
                onExport = onExport,
                onCancel = onCancelExport,
                onOpen = onOpenExport,
            )
        }
    }
}

@Composable
private fun Header(state: PlaybackUiState, onRequestNotificationPermission: (() -> Unit)?) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(
            text = "MediaApp",
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (state.ready) {
                "M1 · 播放服务已连接，可播放并导出示例视频"
            } else {
                "M1 · 正在连接播放服务…"
            },
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onRequestNotificationPermission != null) {
            TextButton(onClick = onRequestNotificationPermission, modifier = Modifier.padding(top = 4.dp)) {
                Text(text = "开启通知栏控制（Android 13+ 需要授权）", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun ColumnScope.CenteredHint(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().weight(1f, fill = true),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TrackRow(
    index: Int,
    title: String,
    subtitle: String,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (isCurrent && isPlaying) "▶" else "${index + 1}",
            fontSize = 14.sp,
            color = if (isCurrent) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(end = 16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ControlBar(
    state: PlaybackUiState,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleRepeat: () -> Unit,
) {
    // 拖动中不能被 500ms 的状态轮询打断，否则滑块会「弹回去」——所以拖动期间用本地值）
    var dragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    val progress = if (dragging) dragProgress else MusicFormat.progress(state.positionMs, state.durationMs)

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(12.dp))

        val current = state.tracks.getOrNull(state.currentIndex)
        Text(
            text = current?.title ?: "未选择曲目",
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Slider(
            value = progress,
            enabled = state.durationMs > 0L,
            onValueChange = {
                dragging = true
                dragProgress = it
            },
            onValueChangeFinished = {
                onSeek(MusicFormat.positionFromProgress(dragProgress, state.durationMs))
                dragging = false
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val shownPosition = if (dragging) {
                MusicFormat.positionFromProgress(dragProgress, state.durationMs)
            } else {
                state.positionMs
            }
            Text(
                text = MusicFormat.duration(shownPosition),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = MusicFormat.duration(state.durationMs),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlButton(symbol = "⏮", onClick = onPrevious)
            ControlButton(symbol = if (state.isPlaying) "⏸" else "▶", onClick = onTogglePlayPause)
            ControlButton(symbol = "⏭", onClick = onNext)
        }

        TextButton(onClick = onCycleRepeat, modifier = Modifier.fillMaxWidth()) {
            Text(text = repeatLabel(state.repeat), fontSize = 13.sp)
        }
    }
}

/**
 * 用文本符号而不是图标：M0 不值得为三个按钮引入 `material-icons-extended`（给包体加几 MB）。
 * M1 换成真图标时，这里换成 `Icon(contentDescription = ...)` 即可，调用方不用改。
 */
@Composable
private fun ControlButton(symbol: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(text = symbol, fontSize = 24.sp)
    }
}

private fun repeatLabel(mode: QueueNavigator.RepeatMode): String = when (mode) {
    QueueNavigator.RepeatMode.OFF -> "循环：关"
    QueueNavigator.RepeatMode.ALL -> "循环：列表"
    QueueNavigator.RepeatMode.ONE -> "循环：单曲"
}
