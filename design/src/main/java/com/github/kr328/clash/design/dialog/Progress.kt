package com.github.kr328.clash.design.dialog

import android.content.Context
import com.github.kr328.clash.design.compose.dialog.withLiquidProgressDialog

interface ModelProgressBarConfigure {
    var isIndeterminate: Boolean
    var text: String?
    var progress: Int
    var max: Int
}

interface ModelProgressBarScope {
    suspend fun configure(block: suspend ModelProgressBarConfigure.() -> Unit)
}

suspend fun Context.withModelProgressBar(block: suspend ModelProgressBarScope.() -> Unit) {
    withLiquidProgressDialog(
        title = null,
        cancelText = null,
        onCancel = null,
        block = block,
    )
}
