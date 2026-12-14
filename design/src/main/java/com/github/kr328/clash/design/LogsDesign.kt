package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.dialog.AlertDialogAction
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.compose.screen.logs.LogsScreen
import com.github.kr328.clash.design.model.LogFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LogsDesign(context: Context) : Design<LogsDesign.Request>(context) {
    sealed class Request {
        object StartLogcat : Request()
        object DeleteAll : Request()

        data class OpenFile(val file: LogFile) : Request()
    }

    private var logs: List<LogFile> by mutableStateOf(emptyList())

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        LogsScreen(
            logs = logs,
            onBackClick = { context.navigateBack() },
            onStartLogcat = { requests.trySend(Request.StartLogcat) },
            onDeleteAll = { requests.trySend(Request.DeleteAll) },
            onOpenFile = { file -> requests.trySend(Request.OpenFile(file)) },
        )
    }

    suspend fun patchLogs(logs: List<LogFile>) {
        withContext(Dispatchers.Main.immediate) {
            this@LogsDesign.logs = logs
        }
    }

    suspend fun requestDeleteAll(): Boolean {
        return context.showLiquidAlertDialog(
            title = context.getString(R.string.delete_all_logs),
            message = context.getString(R.string.delete_all_logs_warn),
            positiveText = context.getString(R.string.ok),
            negativeText = context.getString(R.string.cancel),
            cancelable = true,
        ) == AlertDialogAction.Positive
    }
}
