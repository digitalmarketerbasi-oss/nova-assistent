package com.personal.assistant.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String
)

/**
 * Checks a JSON manifest hosted on GitHub Releases (or your own server) like:
 * {
 *   "versionCode": 2,
 *   "versionName": "1.1.0",
 *   "apkUrl": "https://github.com/youruser/nova/releases/download/v1.1.0/app-debug.apk",
 *   "notes": "Improved Malayalam commands and speaker accuracy."
 * }
 */
object AppUpdater {
    suspend fun checkForUpdate(jsonUrl: String, currentVersionCode: Int): Result<UpdateInfo?> =
        withContext(Dispatchers.IO) {
            try {
                if (jsonUrl.isBlank()) return@withContext Result.success(null)
                val conn = (URL(jsonUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val obj = JSONObject(text)
                val remoteCode = obj.getInt("versionCode")
                if (remoteCode > currentVersionCode) {
                    Result.success(
                        UpdateInfo(
                            versionCode = remoteCode,
                            versionName = obj.getString("versionName"),
                            apkUrl = obj.getString("apkUrl"),
                            notes = obj.optString("notes", "New update available.")
                        )
                    )
                } else {
                    Result.success(null)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun downloadAndInstall(context: Context, apkUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updatesDir, "update.apk")
                val conn = URL(apkUrl).openConnection() as HttpURLConnection
                conn.inputStream.use { input ->
                    apkFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                conn.disconnect()

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
