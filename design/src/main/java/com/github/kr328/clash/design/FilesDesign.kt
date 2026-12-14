package com.github.kr328.clash.design

import android.app.Dialog
import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.screen.files.FilesScreen
import com.github.kr328.clash.design.dialog.requestModelTextInput
import com.github.kr328.clash.design.model.File
import com.github.kr328.clash.design.util.ValidatorFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FilesDesign(context: Context) : Design<FilesDesign.Request>(context) {
    sealed class Request {
        data class OpenFile(val file: File) : Request()
        data class OpenDirectory(val file: File) : Request()
        data class RenameFile(val file: File) : Request()
        data class DeleteFile(val file: File) : Request()
        data class ImportFile(val file: File?) : Request()
        data class ExportFile(val file: File) : Request()

        object PopStack : Request()
    }

    private var filesState by mutableStateOf<List<File>>(emptyList())
    private var currentInBaseDirState by mutableStateOf(true)
    private var configurationEditableState by mutableStateOf(false)
    private var currentTimeMs by mutableLongStateOf(System.currentTimeMillis())

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        FilesScreen(
            files = filesState,
            currentInBaseDir = currentInBaseDirState,
            configurationEditable = configurationEditableState,
            currentTimeMs = currentTimeMs,
            onBackClick = { context.navigateBack() },
            onNewFileClick = this::requestNew,
            onOpenFile = { requests.trySend(Request.OpenFile(it)) },
            onOpenDirectory = { requests.trySend(Request.OpenDirectory(it)) },
            onImportFile = { requests.trySend(Request.ImportFile(it)) },
            onExportFile = { requests.trySend(Request.ExportFile(it)) },
            onRenameFile = { requests.trySend(Request.RenameFile(it)) },
            onDeleteFile = { requests.trySend(Request.DeleteFile(it)) },
        )
    }

    var configurationEditable: Boolean
        get() = configurationEditableState
        set(value) {
            configurationEditableState = value
        }

    suspend fun swapFiles(files: List<File>, currentInBaseDir: Boolean) {
        withContext(Dispatchers.Main.immediate) {
            filesState = files
            currentInBaseDirState = currentInBaseDir
            currentTimeMs = System.currentTimeMillis()
        }
    }

    fun updateElapsed() {
        currentTimeMs = System.currentTimeMillis()
    }

    suspend fun requestFileName(name: String): String {
        return context.requestModelTextInput(
            initial = name,
            title = context.getText(R.string.file_name),
            hint = context.getText(R.string.file_name),
            error = context.getText(R.string.invalid_file_name),
            validator = ValidatorFileName,
        )
    }

    fun requestRename(dialog: Dialog, file: File) {
        requests.trySend(Request.RenameFile(file))

        dialog.dismiss()
    }

    fun requestImport(dialog: Dialog, file: File) {
        requests.trySend(Request.ImportFile(file))

        dialog.dismiss()
    }

    fun requestExport(dialog: Dialog, file: File) {
        requests.trySend(Request.ExportFile(file))

        dialog.dismiss()
    }

    fun requestDelete(dialog: Dialog, file: File) {
        requests.trySend(Request.DeleteFile(file))

        dialog.dismiss()
    }

    fun requestNew() {
        requests.trySend(Request.ImportFile(null))
    }
}
