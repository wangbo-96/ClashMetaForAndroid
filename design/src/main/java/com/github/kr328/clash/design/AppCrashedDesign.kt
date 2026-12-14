package com.github.kr328.clash.design

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.screen.crash.AppCrashedScreen
import com.github.kr328.clash.design.ui.ToastDuration
import kotlinx.coroutines.launch

class AppCrashedDesign(context: Context) : Design<Unit>(context) {
    private var logs: String by mutableStateOf("")

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        AppCrashedScreen(
            logs = logs,
            onBackClick = { context.navigateBack() },
            onCopyLogs = { copyLogsToClipboard() },
        )
    }

    fun setAppLogs(logs: String) {
        this.logs = logs
    }

    private fun copyLogsToClipboard() {
        val currentLogs = logs
        if (currentLogs.isBlank()) return
        launch {
            val data = ClipData.newPlainText("crash_logs", currentLogs)
            context.getSystemService<ClipboardManager>()?.setPrimaryClip(data)
            showToast(R.string.copied, ToastDuration.Short)
        }
    }
}
