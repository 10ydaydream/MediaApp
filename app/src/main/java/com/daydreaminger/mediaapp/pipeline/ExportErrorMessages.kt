package com.daydreaminger.mediaapp.pipeline

/**
 * 把 `ExportException` 的错误码翻译成用户可读的中文文案（纯函数，可 JVM 单测）。
 *
 * `ExportException.message` 是底层英文（实测如 `Asset loader error`），不直接展示给用户。
 * 目前只映射已实测确认的 `2005 / ERROR_CODE_IO_FILE_NOT_FOUND`，其余走兜底文案并带上错误码便于排障。
 */
object ExportErrorMessages {

    /** 实测：输入文件不存在（`ERROR_CODE_IO_FILE_NOT_FOUND`）。 */
    const val CODE_FILE_NOT_FOUND: Int = 2005

    fun message(code: Int, codeName: String): String = when (code) {
        CODE_FILE_NOT_FOUND -> "导出失败：找不到输入素材，请重新生成素材后再试（$code / $codeName）"
        else -> "导出失败：发生未知错误，请重试或查看日志（$code / $codeName）"
    }
}
