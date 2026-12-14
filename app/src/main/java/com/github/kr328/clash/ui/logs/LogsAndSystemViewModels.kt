package com.github.kr328.clash.ui.logs

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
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
import com.github.kr328.clash.common.compat.startForegroundServiceCompat
import com.github.kr328.clash.common.compat.versionCodeCompat
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.intent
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import kotlin.coroutines.resume

// ==================== Logs ====================

class LogsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    var logs by mutableStateOf<List<LogFile>>(emptyList())
        private set

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            logs = withContext(Dispatchers.IO) {
                val list = appContext.cacheDir.resolve("logs").listFiles()?.toList() ?: emptyList()
                list.mapNotNull { LogFile.parseFromFileName(it.name) }
            }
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

    var streamUpdateToken by mutableIntStateOf(0)
        private set

    var invalidFile by mutableStateOf(false)
        private set

    private var localLogFile: LogFile? = null
    private var localMessages: List<LogMessage> = emptyList()
    private var baseSequenceId: Long = 0L

    private var serviceConnection: ServiceConnection? = null
    private var boundService: LogcatService? = null
    private var isForeground: Boolean = true
    private var streamingJob: Job? = null

    init {
        if (streaming) {
            startStreamingSession()
        } else {
            loadLocalFile(fileName!!)
        }
    }

    fun onForegroundChanged(foreground: Boolean) {
        isForeground = foreground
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
                    LogcatReader(appContext, parsed).readAll()
                }
            } catch (e: Exception) {
                Log.e("Fail to read log file ${parsed.fileName}: ${e.message}")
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
                if (isForeground) {
                    val snapshot = service.snapshot(initial)
                    if (snapshot != null) {
                        patchMessages(snapshot.messages, snapshot.removed, snapshot.appended)
                        initial = false
                    }
                }
                delay(500L)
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
        entries = keyed
        if (streaming && (appended > 0 || removed > 0 || messages.isNotEmpty())) {
            streamUpdateToken += 1
        }
    }

    fun stopStreaming(onStopped: () -> Unit) {
        streamingJob?.cancel()
        streamingJob = null
        unbindIfNeeded()
        appContext.stopService(LogcatService::class.intent)
        onStopped()
    }

    fun deleteLocalFile(onDeleted: () -> Unit) {
        val file = localLogFile ?: return
        viewModelScope.launch {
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
                                    messages.forEachIndexed { idx, msg ->
                                        configure {
                                            isIndeterminate = false
                                            progress = idx
                                        }
                                        filter.writeMessage(msg)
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
        val data = ClipData.newPlainText("log_message", message.message)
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
        streamingJob?.cancel()
        unbindIfNeeded()
        super.onCleared()
    }
}

// ==================== AppCrashed ====================

class AppCrashedViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    var logs by mutableStateOf("")
        private set

    init {
        viewModelScope.launch {
            val packageInfo = withContext(Dispatchers.IO) {
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            }
            Log.i("App version: versionName = ${packageInfo.versionName} versionCode = ${packageInfo.versionCodeCompat}")
            logs = withContext(Dispatchers.IO) {
                SystemLogcat.dumpCrash()
            }
        }
    }

    fun copyLogs(): Boolean {
        if (logs.isBlank()) return false
        val data = ClipData.newPlainText("clash_crash_logs", logs)
        appContext.getSystemService<ClipboardManager>()?.setPrimaryClip(data)
        return true
    }
}
