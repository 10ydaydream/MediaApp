package com.daydreaminger.mediaapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daydreaminger.mediaapp.pipeline.ExportFormat
import com.daydreaminger.mediaapp.pipeline.ExportOutput
import com.daydreaminger.mediaapp.pipeline.ExportStatus
import com.daydreaminger.mediaapp.pipeline.ExportUiState

/**
 * M1 导出卡片：导出按钮 / 进度 / 取消 / 结果摘要 / 错误文案 / 打开成片。
 *
 * 和 [MusicScreen] 一样是「无状态 Composable + 回调」：只读 [ExportUiState]，
 * 命令通过 [onExport] / [onCancel] / [onOpen] 上抛，不接触 `ExportController` 或 Media3。
 */
@Composable
fun ExportPanel(
    state: ExportUiState,
    onExport: () -> Unit,
    onCancel: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "导出视频",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "4 张测试图 × 3 秒 + 示例音轨 → MP4（640×360 · 30fps）",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        when (state.status) {
            ExportStatus.IDLE -> IdleSection(onExport)
            ExportStatus.RUNNING -> RunningSection(state, onCancel)
            ExportStatus.SUCCEEDED -> SucceededSection(state, onExport, onOpen)
            ExportStatus.FAILED, ExportStatus.CANCELLED -> MessageSection(state, onExport)
        }
    }
}

@Composable
private fun IdleSection(onExport: () -> Unit) {
    Button(onClick = onExport) {
        Text(text = "导出示例视频", fontSize = 14.sp)
    }
}

@Composable
private fun RunningSection(state: ExportUiState, onCancel: () -> Unit) {
    val progress = state.progress.coerceIn(0, 100)
    Column(modifier = Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${state.message.orEmpty()} ${ExportFormat.percent(progress)}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onCancel) {
                Text(text = "取消导出", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun SucceededSection(state: ExportUiState, onExport: () -> Unit, onOpen: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = state.message ?: "导出成功",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
        )
        state.output?.let { output -> OutputDetails(output) }
        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.canOpenOutput) {
                Button(onClick = onOpen) {
                    Text(text = "打开成片", fontSize = 14.sp)
                }
            }
            TextButton(onClick = onExport) {
                Text(text = "再次导出", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun OutputDetails(output: ExportOutput) {
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = output.fileName,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
        text = ExportFormat.summary(output),
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MessageSection(state: ExportUiState, onExport: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = state.message ?: "导出失败，请重试",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(
            onClick = onExport,
            modifier = Modifier.padding(top = 2.dp),
        ) {
            Text(text = if (state.status == ExportStatus.CANCELLED) "重新导出" else "重试导出", fontSize = 13.sp)
        }
    }
}
