package ru.dnevnikplus.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val version: String,
    val apkFile: File,
)

sealed interface UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdater {
    private const val LATEST_RELEASE_PAGE = "https://github.com/Gamardal/dnevnik/releases/latest"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/Gamardal/dnevnik/releases/latest"

    @Volatile
    private var pendingInstallApk: File? = null

    fun currentVersionName(context: Context): String {
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    suspend fun checkAndDownloadUpdate(context: Context): AppUpdateInfo? =
        (checkAndDownloadUpdateResult(context) as? UpdateCheckResult.Available)?.info

    suspend fun checkAndDownloadUpdateResult(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        val current = currentVersionName(context)
        val release = discoverLatestRelease().getOrElse { err ->
            return@withContext UpdateCheckResult.Error(err.message ?: "Не удалось проверить обновления")
        }
        if (!isNewerVersion(release.first, current)) {
            return@withContext UpdateCheckResult.UpToDate(current)
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeTag = release.first.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val targetApk = File(updatesDir, "DnevnikPlus-$safeTag.apk")

        if (isValidApk(targetApk)) {
            return@withContext UpdateCheckResult.Available(AppUpdateInfo(version = release.first, apkFile = targetApk))
        } else if (targetApk.exists()) {
            targetApk.delete()
        }

        val tmpFile = File(updatesDir, "DnevnikPlus-$safeTag.apk.part")
        val dlResult = runCatching {
            downloadWithRedirects(release.second, tmpFile)
        }
        if (dlResult.isFailure || !isValidApk(tmpFile)) {
            tmpFile.delete()
            return@withContext UpdateCheckResult.Error("Не удалось скачать APK (${dlResult.exceptionOrNull()?.message ?: "повреждённый файл"})")
        }
        if (targetApk.exists()) targetApk.delete()
        if (!tmpFile.renameTo(targetApk)) {
            tmpFile.copyTo(targetApk, overwrite = true)
            tmpFile.delete()
        }
        if (isValidApk(targetApk)) {
            UpdateCheckResult.Available(AppUpdateInfo(version = release.first, apkFile = targetApk))
        } else {
            targetApk.delete()
            UpdateCheckResult.Error("Скачанный файл обновления некорректен")
        }
    }

    private fun discoverLatestRelease(): Result<Pair<String, String>> = runCatching {
        val tagFromPage = runCatching {
            val conn = (URL(LATEST_RELEASE_PAGE).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DnevnikPlus-Android")
                connectTimeout = 10_000
                readTimeout = 12_000
            }
            try {
                val loc = conn.getHeaderField("Location") ?: conn.url?.toString().orEmpty()
                val match = Regex("/releases/tag/([^/?#]+)").find(loc)?.groupValues?.getOrNull(1)
                if (!match.isNullOrBlank()) match else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        if (!tagFromPage.isNullOrBlank()) {
            val apkUrl = "https://github.com/Gamardal/dnevnik/releases/download/$tagFromPage/DnevnikPlus-Android.apk"
            return@runCatching tagFromPage to apkUrl
        }

        val apiConn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "DnevnikPlus-Android")
            setRequestProperty("Accept", "application/vnd.github+json")
            connectTimeout = 10_000
            readTimeout = 15_000
        }
        try {
            val code = apiConn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub HTTP $code")
            }
            val body = apiConn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            if (tag.isBlank()) throw IllegalStateException("Пустой тег релиза")
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apkUrl = a.optString("browser_download_url")
                        break
                    }
                }
            }
            tag to (apkUrl ?: "https://github.com/Gamardal/dnevnik/releases/download/$tag/DnevnikPlus-Android.apk")
        } finally {
            apiConn.disconnect()
        }
    }

    private fun downloadWithRedirects(startUrl: String, destFile: File) {
        var currentUrl = startUrl
        for (hop in 0..5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DnevnikPlus-Android")
                connectTimeout = 15_000
                readTimeout = 60_000
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val next = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect without Location")
                    currentUrl = URL(URL(currentUrl), next).toString()
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }
                conn.inputStream.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Слишком много редиректов")
    }

    private fun isValidApk(file: File): Boolean {
        if (!file.exists() || file.length() < 1_000_000L) return false
        return runCatching {
            val header = ByteArray(4)
            file.inputStream().use { it.read(header) == 4 } &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }.getOrDefault(false)
    }

    fun installApk(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            pendingInstallApk = apkFile
            Toast.makeText(
                context,
                "Разрешите установку обновлений и вернитесь в приложение",
                Toast.LENGTH_LONG,
            ).show()
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return
        }
        pendingInstallApk = null
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
            }
            context.startActivity(intent)
        }.onFailure { err ->
            Toast.makeText(context, "Ошибка запуска установщика: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun resumePendingInstallIfPermitted(context: Context) {
        val pending = pendingInstallApk ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) {
            pendingInstallApk = null
            if (isValidApk(pending)) {
                installApk(context, pending)
            }
        }
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val r = remote.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
        val l = local.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(r.size, l.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}
