package com.github.kr328.clash.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.github.kr328.clash.BuildConfig
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.design.store.UiStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * GitHub Release 更新清单（update.json）对应的数据结构。
 */
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val releaseNotes: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String,
)

/**
 * 更新检查结果：区分发现新版本与当前已是最新。
 */
sealed class UpdateCheckResult {
    data class NewVersion(val info: AppUpdateInfo) : UpdateCheckResult()
    object UpToDate : UpdateCheckResult()
}

/**
 * APK 下载进度快照。
 */
data class UpdateDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
)

/**
 * 应用自更新核心工具：负责拉取 GitHub Release 的 update.json、下载 APK、校验 SHA-256 并构造系统安装 Intent。
 */
object AppUpdater {
    const val AUTO_CHECK_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

    private const val UPDATES_CACHE_DIR_NAME = "updates"
    private const val MAX_MANIFEST_BYTES = 256 * 1024
    private const val MAX_REDIRECT_HOPS = 8
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val PROGRESS_CALLBACK_INTERVAL_MS = 100L
    private const val USER_AGENT = "ClashMetaForAndroid-Updater"

    /**
     * 判断当前是否满足自动静默检查条件（已开启开关且距离上次成功检查满 24 小时）。
     */
    fun shouldAutoCheck(uiStore: UiStore, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!uiStore.autoCheckUpdate) {
            return false
        }

        val lastChecked = uiStore.lastUpdateCheckTime
        if (lastChecked <= 0L) {
            return true
        }

        // 若系统时钟被回调到早于上次检查时间，允许重新检查以防长期卡死
        if (nowMs < lastChecked) {
            return true
        }

        return (nowMs - lastChecked) >= AUTO_CHECK_INTERVAL_MS
    }

    /**
     * 清理应用缓存目录下遗留的旧更新 APK 和未完成的临时文件。
     */
    fun cleanupOldApks(context: Context, keepFileName: String? = null) {
        val updatesDir = File(context.cacheDir, UPDATES_CACHE_DIR_NAME)
        if (!updatesDir.exists() || !updatesDir.isDirectory) {
            return
        }

        val files = updatesDir.listFiles() ?: return
        for (file in files) {
            if (!file.isFile) {
                continue
            }
            if (keepFileName != null && file.name == keepFileName) {
                continue
            }
            if (!file.delete()) {
                Log.w("Failed to delete old update file: ${file.name}")
            }
        }
    }

    /**
     * 请求 GitHub Releases 最新清单文件，并与当前应用的 versionCode 对比。
     */
    suspend fun checkForUpdate(
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val activeConnection = AtomicReference<HttpURLConnection?>(null)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                activeConnection.getAndSet(null)?.disconnect()
            }
        }

        try {
            val connection = openHttpsUrlFollowingRedirects(manifestUrl, activeConnection)
            try {
                val manifestText = readUtf8Bounded(connection, MAX_MANIFEST_BYTES)
                val info = parseUpdateManifest(manifestText)

                if (info.versionCode > currentVersionCode) {
                    UpdateCheckResult.NewVersion(info)
                } else {
                    UpdateCheckResult.UpToDate
                }
            } finally {
                activeConnection.set(null)
                connection.disconnect()
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    /**
     * 将目标 APK 下载到应用私有缓存目录，并严格校验 SHA-256 指纹。
     * 若本地缓存已存在同名且指纹完全匹配的文件，直接复用以避免重复消耗流量。
     */
    suspend fun downloadAndVerifyApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (UpdateDownloadProgress) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, UPDATES_CACHE_DIR_NAME)
        if (!updatesDir.exists() && !updatesDir.mkdirs()) {
            throw IOException("无法创建更新缓存目录")
        }

        val safeApkName = sanitizeApkFileName(info.apkName)
        val targetFile = File(updatesDir, safeApkName)

        // 若此前已完整下载并通过校验（例如刚去系统设置授予安装权限后返回），直接复用
        if (targetFile.isFile && targetFile.length() > 0L) {
            val cachedHash = computeFileSha256(targetFile)
            if (cachedHash.equals(info.sha256, ignoreCase = true)) {
                val cachedSize = targetFile.length()
                onProgress(UpdateDownloadProgress(cachedSize, cachedSize))
                return@withContext targetFile
            }
        }

        cleanupOldApks(context)

        val tempFile = File(updatesDir, "$safeApkName.tmp")
        val activeConnection = AtomicReference<HttpURLConnection?>(null)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                activeConnection.getAndSet(null)?.disconnect()
            }
        }

        try {
            val connection = openHttpsUrlFollowingRedirects(info.apkUrl, activeConnection)
            try {
                val contentLength = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    connection.contentLengthLong
                } else {
                    connection.contentLength.toLong()
                }
                val totalBytes = when {
                    contentLength > 0L -> contentLength
                    info.apkSize > 0L -> info.apkSize
                    else -> -1L
                }

                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(16 * 1024)
                var downloadedBytes = 0L
                var lastCallbackAt = 0L

                onProgress(UpdateDownloadProgress(0L, totalBytes))

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()

                            val bytesRead = input.read(buffer)
                            if (bytesRead < 0) {
                                break
                            }

                            output.write(buffer, 0, bytesRead)
                            digest.update(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead

                            val now = System.currentTimeMillis()
                            if (now - lastCallbackAt >= PROGRESS_CALLBACK_INTERVAL_MS) {
                                lastCallbackAt = now
                                onProgress(UpdateDownloadProgress(downloadedBytes, totalBytes))
                            }
                        }
                        output.flush()
                    }
                }

                onProgress(UpdateDownloadProgress(downloadedBytes, totalBytes))

                val actualSha256 = digest.digest().toLowerHex()
                if (!actualSha256.equals(info.sha256, ignoreCase = true)) {
                    tempFile.delete()
                    throw UpdateVerificationException(
                        "SHA-256 校验不匹配（期望 ${info.sha256}，实际 $actualSha256）"
                    )
                }

                if (targetFile.exists() && !targetFile.delete()) {
                    throw IOException("无法清理旧的安装包缓存")
                }
                if (!tempFile.renameTo(targetFile)) {
                    throw IOException("无法保存已校验的安装包")
                }

                return@withContext targetFile
            } finally {
                activeConnection.set(null)
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        } finally {
            cancelHandle?.dispose()
        }
    }

    /**
     * 检查当前应用是否已被允许拉起系统安装器安装 APK。
     */
    fun canInstallPackages(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return true
        }
        return context.packageManager.canRequestPackageInstalls()
    }

    /**
     * 构造跳转到系统“允许安装未知应用”授权页面的 Intent（Android 8.0+）。
     */
    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    /**
     * 通过 FileProvider 构造安全拉起系统安装器的 Intent。
     */
    fun createInstallApkIntent(context: Context, apkFile: File): Intent {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * 手动跟随 HTTPS 重定向（兼容 301/302/303/307/308），并阻止降级为非 HTTPS 链接。
     */
    private suspend fun openHttpsUrlFollowingRedirects(
        initialUrl: String,
        activeConnection: AtomicReference<HttpURLConnection?>,
    ): HttpURLConnection {
        var currentUrl = initialUrl.trim()

        for (hop in 0 until MAX_REDIRECT_HOPS) {
            currentCoroutineContext().ensureActive()

            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                throw IOException("仅允许通过 HTTPS 下载更新资源")
            }

            val url = URL(currentUrl)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
                useCaches = false
            }

            activeConnection.set(connection)
            val responseCode = connection.responseCode

            val isRedirect = responseCode == HttpURLConnection.HTTP_MOVED_PERM ||
                responseCode == HttpURLConnection.HTTP_MOVED_TEMP ||
                responseCode == HttpURLConnection.HTTP_SEE_OTHER ||
                responseCode == 307 ||
                responseCode == 308

            if (isRedirect) {
                val location = connection.getHeaderField("Location")
                activeConnection.set(null)
                connection.disconnect()

                if (location.isNullOrBlank()) {
                    throw IOException("服务器返回了空的重定向地址（HTTP $responseCode）")
                }

                currentUrl = URL(url, location).toString()
                continue
            }

            if (responseCode == HttpURLConnection.HTTP_OK) {
                return connection
            }

            activeConnection.set(null)
            connection.disconnect()
            throw IOException("HTTP 请求失败（状态码 $responseCode）")
        }

        throw IOException("重定向次数过多，已中止请求")
    }

    /**
     * 有上限地读取 UTF-8 响应文本，防止异常响应导致内存暴涨。
     */
    private suspend fun readUtf8Bounded(
        connection: HttpURLConnection,
        maxBytes: Int,
    ): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0

        connection.inputStream.use { input ->
            while (true) {
                currentCoroutineContext().ensureActive()

                val bytesRead = input.read(buffer)
                if (bytesRead < 0) {
                    break
                }

                total += bytesRead
                if (total > maxBytes) {
                    throw IOException("更新清单文件体积超出安全上限")
                }

                output.write(buffer, 0, bytesRead)
            }
        }

        return output.toString(Charsets.UTF_8.name())
    }

    /**
     * 解析 update.json 并校验必需字段的合法性。
     */
    private fun parseUpdateManifest(jsonText: String): AppUpdateInfo {
        val root = JSONObject(jsonText)

        val versionCode = root.optInt("versionCode", -1)
        if (versionCode <= 0) {
            throw IOException("更新清单缺少有效的 versionCode")
        }

        val versionName = root.optString("versionName", "").trim().removePrefix("v").removePrefix("V")
        if (versionName.isEmpty()) {
            throw IOException("更新清单缺少有效的 versionName")
        }

        val releaseNotes = root.optString("releaseNotes", "").trim()
        val apkName = sanitizeApkFileName(root.optString("apkName", ""))

        val apkUrl = root.optString("apkUrl", "").trim()
        if (!apkUrl.startsWith("https://", ignoreCase = true)) {
            throw IOException("更新清单中的 apkUrl 必须为 HTTPS 链接")
        }

        val apkSize = root.optLong("apkSize", -1L)

        val sha256 = root.optString("sha256", "").trim().lowercase(Locale.US)
        if (!isValidSha256Hex(sha256)) {
            throw IOException("更新清单缺少有效的 64 位 SHA-256 指纹")
        }

        return AppUpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            releaseNotes = releaseNotes,
            apkName = apkName,
            apkUrl = apkUrl,
            apkSize = apkSize,
            sha256 = sha256,
        )
    }

    /**
     * 只保留纯文件名并确保以 .apk 结尾，防止清单文件名包含路径穿越字符。
     */
    private fun sanitizeApkFileName(rawName: String): String {
        val baseName = File(rawName.trim()).name
        if (baseName.isEmpty() || baseName == "." || baseName == ".." || !baseName.endsWith(".apk", ignoreCase = true)) {
            throw IOException("更新清单中的 apkName 不合法")
        }
        return baseName
    }

    private fun isValidSha256Hex(value: String): Boolean {
        if (value.length != 64) {
            return false
        }
        for (ch in value) {
            val isHex = (ch in '0'..'9') || (ch in 'a'..'f') || (ch in 'A'..'F')
            if (!isHex) {
                return false
            }
        }
        return true
    }

    private suspend fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)

        FileInputStream(file).use { input ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val bytesRead = input.read(buffer)
                if (bytesRead < 0) {
                    break
                }
                digest.update(buffer, 0, bytesRead)
            }
        }

        return digest.digest().toLowerHex()
    }

    private fun ByteArray.toLowerHex(): String {
        val builder = StringBuilder(size * 2)
        for (byte in this) {
            val unsigned = byte.toInt() and 0xFF
            builder.append(HEX_CHARS[unsigned ushr 4])
            builder.append(HEX_CHARS[unsigned and 0x0F])
        }
        return builder.toString()
    }

    private const val HEX_CHARS = "0123456789abcdef"
}

/**
 * 安装包 SHA-256 校验失败异常，便于界面层展示针对性错误提示。
 */
class UpdateVerificationException(message: String) : IOException(message)
