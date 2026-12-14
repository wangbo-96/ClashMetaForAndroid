package com.github.kr328.clash.design

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.screen.logs.LogcatEntry
import com.github.kr328.clash.design.compose.screen.logs.LogcatScreen
import com.github.kr328.clash.design.ui.ToastDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LogcatDesign(
    context: Context,
    private val streaming: Boolean,
) : Design<LogcatDesign.Request>(context) {
    enum class Request {
        Close, Delete, Export
    }

    private var baseSequenceId: Long = 0L
    private var entries: List<LogcatEntry> by mutableStateOf(emptyList())
    private var streamUpdateToken: Int by mutableIntStateOf(0)

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        LogcatScreen(
            streaming = streaming,
            entries = entries,
            streamUpdateToken = streamUpdateToken,
            onBackClick = { context.navigateBack() },
            onCloseClick = { requests.trySend(Request.Close) },
            onDeleteClick = { requests.trySend(Request.Delete) },
            onExportClick = { requests.trySend(Request.Export) },
            onCopyMessage = { message -> copyMessage(message) },
        )
    }

    suspend fun patchMessages(messages: List<LogMessage>, removed: Int, appended: Int) {
        withContext(Dispatchers.Main.immediate) {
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
                streamUpdateToken++
            }
        }
    }

    private fun copyMessage(message: LogMessage) {
        launch {
            val data = ClipData.newPlainText("log_message", message.message)
            context.getSystemService<ClipboardManager>()?.setPrimaryClip(data)
            showToast(R.string.copied, ToastDuration.Short)
        }
    }
}
