package com.github.kr328.clash.design.util

import com.github.kr328.clash.design.Design
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.dialog.showLiquidAlertDialog
import com.github.kr328.clash.design.ui.ToastDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

suspend fun Design<*>.showExceptionToast(message: CharSequence) {
    showToast(
        message = message,
        duration = ToastDuration.Long,
        actionLabel = context.getString(R.string.detail),
        onAction = {
            launch(Dispatchers.Main) {
                context.showLiquidAlertDialog(
                    title = context.getString(R.string.error),
                    message = message,
                    positiveText = context.getString(R.string.ok),
                    cancelable = true,
                )
            }
        },
    )
}

suspend fun Design<*>.showExceptionToast(exception: Exception) {
    showExceptionToast(exception.message ?: "Unknown")
}
