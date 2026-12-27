package com.daydreaminger.mediaapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.daydreaminger.mediaapp.pipeline.ExportController
import com.daydreaminger.mediaapp.pipeline.ExportIntents
import com.daydreaminger.mediaapp.playback.PlaybackConnection
import com.daydreaminger.mediaapp.ui.MusicScreen

/**
 * 唯一的界面入口。
 *
 * 这里只做三件事：建立 [PlaybackConnection] / [ExportController]、把状态交给 [MusicScreen]、
 * 把界面命令转回去。播放器不在这个类里——它在 [com.daydreaminger.mediaapp.playback.PlaybackService] 中，
 * 所以旋转屏幕、退到后台都不会影响播放。
 *
 * 连接对象与导出控制器的生命周期挂在 Compose 上（`remember` + `DisposableEffect`），而不是放 Activity 字段：
 * 旋转时旧界面被销毁会触发 `release()`，新界面重新连一次；播放状态由服务端保持，用户无感。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
            ) {
                val context = LocalContext.current

                val connection = remember { PlaybackConnection(context) }
                LaunchedEffect(connection) {
                    connection.start()
                    connection.loadDemoTracks()
                }
                DisposableEffect(connection) {
                    onDispose { connection.release() }
                }
                val state by connection.state.collectAsState()

                val exportController = remember { ExportController(context) }
                DisposableEffect(exportController) {
                    onDispose { exportController.release() }
                }
                val exportState by exportController.state.collectAsState()

                // Android 13+ 媒体通知需要 POST_NOTIFICATIONS；没授权时通知栏看不到控制条，
                // 用户会以为「后台播放没生效」，所以首页要给一个明确的入口。
                var notificationsGranted by remember { mutableStateOf(hasNotificationPermission()) }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted -> notificationsGranted = granted }

                MusicScreen(
                    state = state,
                    onPlayAt = connection::playAt,
                    onTogglePlayPause = connection::togglePlayPause,
                    onNext = connection::next,
                    onPrevious = connection::previous,
                    onSeek = connection::seekTo,
                    onCycleRepeat = connection::cycleRepeat,
                    onRequestNotificationPermission = if (notificationsGranted) {
                        null
                    } else {
                        { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    },
                    exportState = exportState,
                    onExport = exportController::export,
                    onCancelExport = exportController::cancel,
                    onOpenExport = {
                        val output = exportState.output
                        val opened = output != null && ExportIntents.openVideo(context, output.file)
                        if (!opened) {
                            Toast.makeText(context, "无法打开成片：没有可用的视频播放器", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
