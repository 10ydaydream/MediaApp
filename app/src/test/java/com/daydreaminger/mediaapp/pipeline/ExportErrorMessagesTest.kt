package com.daydreaminger.mediaapp.pipeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportErrorMessagesTest {

    @Test
    fun `file not found maps to a friendly message with code and name`() {
        val message = ExportErrorMessages.message(
            ExportErrorMessages.CODE_FILE_NOT_FOUND,
            "ERROR_CODE_IO_FILE_NOT_FOUND",
        )
        assertEquals(
            "导出失败：找不到输入素材，请重新生成素材后再试（2005 / ERROR_CODE_IO_FILE_NOT_FOUND）",
            message,
        )
    }

    @Test
    fun `unknown error falls back to a generic message that still carries the code`() {
        val message = ExportErrorMessages.message(1003, "ERROR_CODE_UNEXPECTED")
        assertTrue(message, message.contains("未知错误"))
        assertTrue(message, message.contains("1003"))
        assertTrue(message, message.contains("ERROR_CODE_UNEXPECTED"))
        assertFalse(message, message.contains("找不到输入素材"))
    }
}
