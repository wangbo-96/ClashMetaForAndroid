package com.github.kr328.clash.ui.logs

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.kr328.clash.LogcatService
import com.github.kr328.clash.MainActivity
import com.github.kr328.clash.common.compat.startForegroundServiceCompat
import com.github.kr328.clash.common.compat.versionCodeCompat
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.screen.logs.LogcatEntry
import com.github.kr328.clash.design.dialog.withModelProgressBar
import com.github.kr328.clash.design.model.LogFile
import com.github.kr328.clash.log.LogcatFilter
import com.github.kr328.clash.log.LogcatReader
import com.github.kr328.clash.log.SystemLogcat
import com.github.kr328.clash.navigation.AppRoute
import com.github.kr328.clash.util.logsDir
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.OutputStreamWriter
import kotlin.coroutines.resume

// ==================== Logs ====================

class LogsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    var logs by mutableStateOf<List<LogFile>>(emptyList())
        private set

    var logFileSizes by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val (sortedLogs, sizes) = withContext(Dispatchers.IO) {
                val files = appContext.logsDir.listFiles()?.toList().orEmpty()
                val parsed = files.mapNotNull { file ->
                    val logFile = LogFile.parseFromFileName(file.name) ?: return@mapNotNull null
                    logFile to file.length()
                }
                // 历史日志按录制时间倒序排列，最新日志展示在最前，并同步采集文件字节大小
                val ordered = parsed.sortedByDescending { it.first.date.time }
                val logList = ordered.map { it.first }
                val sizeMap = ordered.associate { it.first.fileName to it.second }
                logList to sizeMap
            }
            logs = sortedLogs
            logFileSizes = sizes
        }
    }

    fun requestDeleteAll(activityContext: Context) {
        viewModelScope.launch {
            val confirmed = activityContext.showLiquidAlertDialog(
                title = activityContext.getString(DesignR.string.delete_all_logs),
                message = activityContext.getString(DesignR.string.delete_all_logs_warn),
                positiveText = activityContext.getString(DesignR.string.ok),
                negativeText = activityContext.getString(DesignR.string.cancel),
                cancelable = true,
            ) == AlertDialogAction.Positive

            if (confirmed) {
                withContext(Dispatchers.IO) {
                    appContext.logsDir.deleteRecursively()
                }
                refresh()
            }
        }
    }
}

// ==================== Logcat ====================

class LogcatViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val route = savedStateHandle.toRoute<AppRoute.Logcat>()
    val fileName: String? = route.fileName
    val streaming: Boolean = fileName == null

    var entries by mutableStateOf<List<LogcatEntry>>(emptyList())
        private set

    var totalEntryCount by mutableIntStateOf(0)
        private set

    var streamUpdateToken by mutableIntStateOf(0)
        private set

    var isPaused by mutableStateOf(false)
        private set

    var searchQuery by mutableStateOf("")
        private set

    var selectedLevels by mutableStateOf<Set<LogMessage.Level>>(emptySet())
        private set

    var invalidFile by mutableStateOf(false)
        private set

    private var rawEntries: List<LogcatEntry> = emptyList()
    private var filterJob: Job? = null

    private var localLogFile: LogFile? = null
    private var localMessages: List<LogMessage> = emptyList()
    private var baseSequenceId: Long = 0L

    private var serviceConnection: ServiceConnection? = null
    private var boundService: LogcatService? = null
    private var isForeground: Boolean = true
    private var streamingJob: Job? = null
    private val resumeSignal = Channel<Unit>(Channel.CONFLATED)

    init {
        if (streaming) {
            startStreamingSession()
        } else {
            loadLocalFile(fileName!!)
        }
    }

    fun onForegroundChanged(foreground: Boolean) {
        isForeground = foreground
        if (foreground && streaming && !isPaused) {
            resumeSignal.trySend(Unit)
        }
    }

    fun togglePause() {
        if (!streaming) return
        isPaused = !isPaused
        if (!isPaused) {
            // 恢复实时流时立即唤醒轮询协程拉取最新日志，不必等待 500ms 周期结束
            resumeSignal.trySend(Unit)
        }
    }

    fun updateSearchQuery(query: String) {
        if (searchQuery == query) return
        searchQuery = query
        applyFiltersAsync()
    }

    fun toggleLevelFilter(level: LogMessage.Level) {
        selectedLevels = if (level in selectedLevels) {
            selectedLevels - level
        } else {
            selectedLevels + level
        }
        applyFiltersAsync()
    }

    fun clearFilters() {
        if (searchQuery.isEmpty() && selectedLevels.isEmpty()) return
        searchQuery = ""
        selectedLevels = emptySet()
        applyFiltersAsync()
    }

    private fun loadLocalFile(name: String) {
        val parsed = LogFile.parseFromFileName(name)
        if (parsed == null) {
            invalidFile = true
            return
        }
        localLogFile = parsed

        viewModelScope.launch {
            val loaded = try {
                withContext(Dispatchers.IO) {
                    // 使用 .use 确保底层 BufferedReader 与文件描述符在读取完成或异常时及时释放，并对历史日志做展示前脱敏
                    LogcatReader(appContext, parsed).use { reader ->
                        reader.readAll().map { msg ->
                            msg.copy(message = redactSensitiveText(msg.message))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Fail to read log file ${parsed.fileName}: ${redactSensitiveText(e.message.orEmpty())}")
                invalidFile = true
                return@launch
            }
            localMessages = loaded
            patchMessages(loaded, removed = 0, appended = loaded.size)
        }
    }

    private fun startStreamingSession() {
        streamingJob = viewModelScope.launch {
            appContext.startForegroundServiceCompat(LogcatService::class.intent)
            val service = bindLogcatService()
            boundService = service
            var initial = true

            while (isActive) {
                if (isForeground && !isPaused) {
                    val snapshot = service.snapshot(initial)
                    if (snapshot != null) {
                        patchMessages(snapshot.messages, snapshot.removed, snapshot.appended)
                        initial = false
                    }
                }
                withTimeoutOrNull(500L) {
                    resumeSignal.receive()
                }
            }
        }
    }

    private suspend fun bindLogcatService(): LogcatService {
        return suspendCancellableCoroutine { cont ->
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    val srv = service?.queryLocalInterface("") as? LogcatService ?: return
                    if (cont.isActive) {
                        cont.resume(srv)
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    boundService = null
                    serviceConnection = null
                }
            }
            serviceConnection = conn
            appContext.bindService(LogcatService::class.intent, conn, Context.BIND_AUTO_CREATE)
            cont.invokeOnCancellation {
                unbindIfNeeded()
            }
        }
    }

    private fun patchMessages(messages: List<LogMessage>, removed: Int, appended: Int) {
        baseSequenceId += removed.coerceAtLeast(0).toLong()
        val keyed = if (streaming) {
            val lastIdx = messages.lastIndex
            List(messages.size) { displayIdx ->
                val origIdx = lastIdx - displayIdx
                LogcatEntry(
                    sequenceId = baseSequenceId + origIdx,
                    message = messages[origIdx],
                )
            }
        } else {
            List(messages.size) { origIdx ->
                LogcatEntry(
                    sequenceId = baseSequenceId + origIdx,
                    message = messages[origIdx],
                )
            }
        }
        rawEntries = keyed
        totalEntryCount = keyed.size
        val shouldBumpStreamToken = streaming && !isPaused && (appended > 0 || removed > 0 || messages.isNotEmpty())
        applyFiltersAsync(bumpStreamToken = shouldBumpStreamToken)
    }

    private fun applyFiltersAsync(bumpStreamToken: Boolean = false) {
        val source = rawEntries
        val keyword = searchQuery.trim()
        val levels = selectedLevels

        filterJob?.cancel()
        if (keyword.isEmpty() && levels.isEmpty()) {
            entries = source
            if (bumpStreamToken) {
                streamUpdateToken += 1
            }
            return
        }

        filterJob = viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                source.filter { entry ->
                    val levelOk = levels.isEmpty() || entry.message.level in levels
                    val queryOk = keyword.isEmpty() ||
                        entry.message.message.contains(keyword, ignoreCase = true) ||
                        entry.message.level.name.contains(keyword, ignoreCase = true)
                    levelOk && queryOk
                }
            }
            entries = filtered
            if (bumpStreamToken) {
                streamUpdateToken += 1
            }
        }
    }

    fun stopStreaming(onStopped: () -> Unit) {
        streamingJob?.cancel()
        streamingJob = null
        unbindIfNeeded()
        appContext.stopService(LogcatService::class.intent)
        onStopped()
    }

    fun deleteLocalFile(activityContext: Context, onDeleted: () -> Unit) {
        val file = localLogFile ?: return
        viewModelScope.launch {
            val confirmed = activityContext.showLiquidAlertDialog(
                title = activityContext.getString(DesignR.string.delete_log_title),
                message = activityContext.getString(DesignR.string.delete_log_message),
                positiveText = activityContext.getString(DesignR.string.delete),
                negativeText = activityContext.getString(DesignR.string.cancel),
                cancelable = true,
            ) == AlertDialogAction.Positive
            if (!confirmed) return@launch

            withContext(Dispatchers.IO) {
                appContext.logsDir.resolve(file.fileName).delete()
            }
            onDeleted()
        }
    }

    fun exportFileName(): String = localLogFile?.fileName ?: "clash.log"

    @Suppress("BlockingMethodInNonBlockingContext")
    fun exportToUri(
        activityContext: Context,
        uri: Uri,
        onExported: () -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val file = localLogFile ?: return
        val messages = localMessages
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val outputStream = appContext.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Unable to open output stream")
                    LogcatFilter(OutputStreamWriter(outputStream), appContext).use { filter ->
                        withContext(Dispatchers.Main) {
                            activityContext.withModelProgressBar {
                                configure {
                                    isIndeterminate = true
                                    max = messages.size
                                }
                                withContext(Dispatchers.IO) {
                                    filter.writeHeader(file.date)
                                    val total = messages.size
                                    var lastUiUpdateMs = 0L
                                    // 对导出进度条做 80ms 节流，避免每写入一行就切主线程刷新一次 UI
                                    messages.forEachIndexed { idx, msg ->
                                        filter.writeMessage(msg)
                                        val now = SystemClock.elapsedRealtime()
                                        val isLast = idx == total - 1
                                        if (isLast || now - lastUiUpdateMs >= 80L) {
                                            lastUiUpdateMs = now
                                            configure {
                                                isIndeterminate = false
                                                progress = idx + 1
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                onExported()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e)
            }
        }
    }

    fun copyMessage(message: LogMessage) {
        val sanitized = redactSensitiveText(message.message)
        val data = ClipData.newPlainText("log_message", sanitized)
        appContext.getSystemService<ClipboardManager>()?.setPrimaryClip(data)
    }

    private fun unbindIfNeeded() {
        val conn = serviceConnection ?: return
        serviceConnection = null
        boundService = null
        runCatching {
            appContext.unbindService(conn)
        }
    }

    override fun onCleared() {
        filterJob?.cancel()
        streamingJob?.cancel()
        resumeSignal.close()
        unbindIfNeeded()
        super.onCleared()
    }
}

// ==================== AppCrashed ====================

class AppCrashedViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    var isLoading by mutableStateOf(true)
        private set

    var logs by mutableStateOf("")
        private set

    init {
        viewModelScope.launch {
            try {
                val packageInfo = withContext(Dispatchers.IO) {
                    appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                }
                Log.i("App version: versionName = ${packageInfo.versionName} versionCode = ${packageInfo.versionCodeCompat}")
                logs = withContext(Dispatchers.IO) {
                    redactSensitiveText(SystemLogcat.dumpCrash())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Dump crash logs failed", e)
            } finally {
                isLoading = false
            }
        }
    }

    fun copyLogs(): Boolean {
        if (logs.isBlank()) return false
        val sanitized = redactSensitiveText(logs)
        val data = ClipData.newPlainText("clash_crash_logs", sanitized)
        appContext.getSystemService<ClipboardManager>()?.setPrimaryClip(data)
        return true
    }

    /**
     * 调用系统分享发送崩溃日志；先做敏感信息脱敏并对超大日志安全截断，避免泄露凭据或触发 Binder 1MB 限制导致二次崩溃。
     */
    fun shareLogs(activityContext: Context): Boolean {
        if (logs.isBlank()) return false
        val sanitized = redactSensitiveText(logs)
        val maxShareChars = 200_000
        val payload = if (sanitized.length > maxShareChars) {
            sanitized.take(maxShareChars) + "\n\n... (truncated)"
        } else {
            sanitized
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, activityContext.getString(DesignR.string.application_crashed))
            putExtra(Intent.EXTRA_TEXT, payload)
        }
        val chooser = Intent.createChooser(
            shareIntent,
            activityContext.getString(DesignR.string.crash_share_logs),
        )
        return runCatching {
            activityContext.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    /**
     * 重新启动应用主界面；若用户开启了“隐藏应用图标”，桌面启动 Intent 为空，回退到显式启动 MainActivity。
     */
    fun restartApp(activityContext: Context) {
        val launchIntent = activityContext.packageManager
            .getLaunchIntentForPackage(activityContext.packageName)
            ?: Intent(activityContext, MainActivity::class.java)
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        runCatching {
            activityContext.startActivity(launchIntent)
        }
        (activityContext as? Activity)?.finishAffinity()
    }
}
