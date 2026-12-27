package com.daydreaminger.mediaapp.dev

import android.content.Context
import android.os.Build
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 真机取证场景编排（仅 debug 构建，见 `ScenarioActivity`）。
 *
 * 场景一览：
 * - `m1_export`：默认 4 图 + 12s 音轨导出，核对轨道/时长/帧数/四张图的画面内容；
 * - `m1_controller`：走 `ExportController` 状态机（进度样本、SUCCEEDED、结果摘要、文件命名）；
 * - `m1_export_3x`：连续导出 3 次，记录每次耗时与内存；
 * - `m1_cancel`：导出中途取消（无残留文件）后重试成功；
 * - `m1_error`：缺失音频（Transformer 错误码）与缺失图片（前置校验）两条失败路径；
 * - `m1_open`：用 `ExportIntents.openVideo` 把成片交给系统播放器；
 * - `m2_effects`：着色 / 灰度 / 旋转 180 / 缩放（居中裁剪）+ 文字叠加 四个片段；
 * - `m2_combo`：同一张图上叠加 裁剪 + 旋转 + 灰度 + 着色 + 文字 的组合效果；
 * - `m2_4k`：3840×2160 输入解码到 640×360 并导出，记录解码路径与峰值内存；
 * - `m2_transmux`：同一段 H.264/AAC 成片分别走转封装与重编码，比较耗时与体积。
 */
internal object ScenarioRunner {

    suspend fun run(context: Context, scenario: String) {
        val report = StringBuilder()
        val checks = Checks(report)
        appendHeader(report, scenario)
        try {
            dispatch(context, scenario, report, checks)
        } catch (t: Throwable) {
            Log.e(TAG_SCENARIO, "场景异常", t)
            report.appendLine("场景异常：${t.javaClass.name}: ${t.message}")
            t.stackTrace.take(8).forEach { line -> report.appendLine("    at $line") }
            checks.check("场景未抛异常", false)
        } finally {
            val result = if (checks.failures == 0) "PASS" else "FAIL(${checks.failures})"
            report.appendLine("result=$result")
            flushReport(context, scenario, report)
        }
    }

    private suspend fun dispatch(context: Context, scenario: String, report: StringBuilder, checks: Checks) {
        when (scenario) {
            "m1_export" -> ExportScenarios.export(context, report, checks)
            "m1_controller" -> ExportScenarios.controller(context, report, checks)
            "m1_export_3x" -> ExportScenarios.exportThreeTimes(context, report, checks)
            "m1_cancel" -> ExportScenarios.cancelAndRetry(context, report, checks)
            "m1_error" -> ExportScenarios.failurePaths(context, report, checks)
            "m1_open" -> ExportScenarios.openOutput(context, report, checks)
            "m2_effects" -> EffectScenarios.effects(context, report, checks)
            "m2_combo" -> EffectScenarios.combo(context, report, checks)
            "m2_4k" -> EffectScenarios.largeImage(context, report, checks)
            "m2_transmux" -> TransmuxScenario.run(context, report, checks)
            else -> {
                val available = listOf(
                    "m1_export", "m1_controller", "m1_export_3x", "m1_cancel",
                    "m1_error", "m1_open", "m2_effects", "m2_combo", "m2_4k", "m2_transmux",
                )
                report.appendLine("未知场景：$scenario（可用：${available.joinToString(" / ")}）")
                checks.check("场景名有效", false, "scenario=$scenario")
            }
        }
    }

    private fun appendHeader(report: StringBuilder, scenario: String) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        report.appendLine("===== MediaApp scenario=$scenario at $timestamp =====")
        val device = "${Build.MANUFACTURER} ${Build.MODEL}"
        report.appendLine("device=$device, Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}")
    }
}
