package com.example.oeplay.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Checks GitHub Releases API (/releases/latest) on startup and handles
 * in-app APK download + FileProvider install prompt (as explicitly confirmed by user).
 */
class UpdateChecker(
    private val context: Context,
    baseClient: OkHttpClient,
    private val prefs: AppPreferences
) {
    private val apiClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val downloadClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(force: Boolean = false): UpdateRelease? =
        withContext(Dispatchers.IO) {
            if (!force && !prefs.autoCheckUpdates) return@withContext null
            val repo = prefs.githubReleasesRepo.trim().trim('/')
            if (repo.isBlank() || repo.contains("YOUR_USERNAME") || !repo.contains("/")) {
                return@withContext null
            }

            try {
                val url = "https://api.github.com/repos/$repo/releases/latest"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "OEPlay/${BuildConfig.VERSION_NAME}")
                    .build()

                apiClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string().orEmpty()
                    val json = JSONObject(body)
                    val tag = json.optString("tag_name", "").trim()
                    val cleanRemote = tag.removePrefix("v").removePrefix("V")
                    if (!isNewerVersion(cleanRemote, BuildConfig.VERSION_NAME)) {
                        return@withContext null
                    }

                    val assets = json.optJSONArray("assets")
                    var apkUrl = ""
                    var apkSize = 0L
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = asset.optString("browser_download_url", "")
                                apkSize = asset.optLong("size", 0L)
                                break
                            }
                        }
                    }

                    UpdateRelease(
                        tagName = tag,
                        versionName = cleanRemote,
                        title = json.optString("name", "OEPlay $tag").ifBlank { "OEPlay $tag" },
                        releaseNotes = json.optString("body", "").trim(),
                        apkDownloadUrl = apkUrl,
                        apkSizeBytes = apkSize,
                        htmlUrl = json.optString("html_url", "")
                    )
                }
            } catch (_: Exception) {
                null
            }
        }

    fun getCachedApkForRelease(release: UpdateRelease): File? {
        val safeName = release.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(File(context.cacheDir, "updates"), "oeplay-$safeName.apk")
        if (!file.exists() || file.length() <= 0L) return null
        if (release.apkSizeBytes > 0L && file.length() != release.apkSizeBytes) return null
        return file
    }

    suspend fun downloadApk(
        release: UpdateRelease,
        onProgress: (percent: Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val apkUrl = release.apkDownloadUrl
        if (apkUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing APK asset URL"))
        }
        getCachedApkForRelease(release)?.let { cached ->
            withContext(Dispatchers.Main) { onProgress(100) }
            return@withContext Result.success(cached)
        }
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = release.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(updatesDir, "oeplay-$safeName.apk")
            // Clean up older cached APKs to save TV storage
            updatesDir.listFiles()?.forEach { f ->
                if (f.name != outFile.name && f.name.endsWith(".apk")) f.delete()
            }
            val tempFile = File(updatesDir, "oeplay-$safeName.part")
            if (tempFile.exists()) tempFile.delete()

            val request = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "OEPlay/${BuildConfig.VERSION_NAME}")
                .build()

            downloadClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${resp.code}"))
                }
                val body = resp.body ?: return@withContext Result.failure(Exception("Empty APK body"))
                val total = if (body.contentLength() > 0L) body.contentLength() else release.apkSizeBytes
                var downloaded = 0L
                val buffer = ByteArray(8192)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (outFile.exists()) outFile.delete()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            withContext(Dispatchers.Main) { onProgress(100) }
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildInstallSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        fun isNewerVersion(remote: String, local: String): Boolean {
            val rParts = remote.split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            val lParts = local.split(".").map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            val max = maxOf(rParts.size, lParts.size)
            for (i in 0 until max) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r != l) return r > l
            }
            return false
        }
    }
}
