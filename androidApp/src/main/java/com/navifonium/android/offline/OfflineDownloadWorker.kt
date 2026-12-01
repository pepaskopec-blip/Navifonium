package com.navifonium.android.offline

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class OfflineDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val urlStr = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val destPath = inputData.getString(KEY_DEST_PATH) ?: return@withContext Result.failure()

        runCatching {
            val destFile = File(destPath)
            destFile.parentFile?.mkdirs()
            val tmpFile = File("$destPath.part")
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
            }
            conn.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32_768)
                }
            }
            conn.disconnect()
            if (destFile.exists()) destFile.delete()
            tmpFile.renameTo(destFile)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        const val KEY_URL = "download_url"
        const val KEY_DEST_PATH = "dest_path"
        const val KEY_TITLE = "track_title"
    }
}
