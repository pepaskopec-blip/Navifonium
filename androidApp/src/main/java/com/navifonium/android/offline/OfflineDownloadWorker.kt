package com.navifonium.android.offline

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.navifonium.android.NavifoniumAndroidApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class OfflineDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val trackId = inputData.getString(KEY_TRACK_ID).orEmpty()
        val urlStr = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val destPath = inputData.getString(KEY_DEST_PATH) ?: return@withContext Result.failure()
        val app = applicationContext as? NavifoniumAndroidApp
        val destFile = File(destPath)
        val tmpFile = File("$destPath.part")

        var conn: HttpURLConnection? = null
        try {
            destFile.parentFile?.mkdirs()
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            val code = conn.responseCode
            if (code in 400..499) {
                tmpFile.delete()
                if (trackId.isNotBlank()) {
                    app?.androidBridge?.emitDownloadResult(trackId, destPath, false, "HTTP $code")
                }
                return@withContext Result.failure()
            }
            if (code !in 200..299) {
                throw IOException("HTTP $code")
            }
            val contentType = conn.contentType?.lowercase().orEmpty()
            if (contentType.startsWith("text/") || contentType.contains("json") || contentType.contains("xml")) {
                tmpFile.delete()
                if (trackId.isNotBlank()) {
                    app?.androidBridge?.emitDownloadResult(trackId, destPath, false, "Server returned $contentType")
                }
                return@withContext Result.failure()
            }

            conn.inputStream.use { input ->
                tmpFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32_768)
                }
            }
            if (!tmpFile.exists() || tmpFile.length() <= 0L) {
                throw IOException("Empty download response")
            }
            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            if (trackId.isNotBlank()) {
                app?.androidBridge?.emitDownloadResult(trackId, destPath, true, null)
            }
            Result.success()
        } catch (e: Exception) {
            tmpFile.delete()
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                if (trackId.isNotBlank()) {
                    app?.androidBridge?.emitDownloadResult(trackId, destPath, false, e.message)
                }
                Result.failure()
            }
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val KEY_TRACK_ID = "track_id"
        const val KEY_URL = "download_url"
        const val KEY_DEST_PATH = "dest_path"
        const val KEY_TITLE = "track_title"
    }
}
