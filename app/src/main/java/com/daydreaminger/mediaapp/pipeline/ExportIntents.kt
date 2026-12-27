package com.daydreaminger.mediaapp.pipeline

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

/**
 * 把导出成片交给系统播放器（M1 验收：导出文件可被系统播放器访问）。
 *
 * 用 `FileProvider` 把 `filesDir/exports/` 下的私有文件暴露成只读 `content://` URI，
 * 不申请任何存储权限、不写公共存储。返回 `false` 表示没有可用播放器或文件不在共享目录内。
 */
object ExportIntents {

    private const val TAG = "MediaAppExport"
    const val MIME_MP4: String = "video/mp4"

    /** `FileProvider` 的 authority：`<applicationId>.fileprovider`（与 `AndroidManifest.xml` 一致）。 */
    fun authority(context: Context): String = "${context.packageName}.fileprovider"

    fun openVideo(context: Context, file: File): Boolean = try {
        val uri = FileProvider.getUriForFile(context, authority(context), file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, MIME_MP4)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "没有可用的视频播放器", e)
        false
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "导出文件不在 FileProvider 共享目录内：${file.absolutePath}", e)
        false
    }
}
