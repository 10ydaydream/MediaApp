package com.daydreaminger.mediaapp.pipeline

import java.io.File

/** 导出流程的状态（UI 只读）。 */
enum class ExportStatus { IDLE, RUNNING, SUCCEEDED, FAILED, CANCELLED }

/** 一次成功导出后给 UI 展示的结果摘要（容器时长来自 `ExportProbe`，其余来自 `ExportResult`）。 */
data class ExportOutput(
    val file: File,
    val fileName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val videoMimeType: String?,
    val audioMimeType: String?,
)

/**
 * 导出界面的唯一状态源（M1：导出按钮 / 进度 / 取消 / 结果 / 错误文案 / 打开成片）。
 *
 * [message] 是已经本地化的状态或错误文案（错误码 → 中文由 `ExportErrorMessages` 完成）。
 */
data class ExportUiState(
    val status: ExportStatus = ExportStatus.IDLE,
    val progress: Int = 0,
    val message: String? = null,
    val output: ExportOutput? = null,
) {
    val isRunning: Boolean
        get() = status == ExportStatus.RUNNING

    val canOpenOutput: Boolean
        get() = output != null && status != ExportStatus.RUNNING
}
