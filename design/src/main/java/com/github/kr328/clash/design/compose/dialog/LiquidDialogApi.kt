package com.github.kr328.clash.design.compose.dialog

import android.content.Context
import androidx.compose.runtime.Composable
import com.github.kr328.clash.design.compose.components.LiquidAlertResult
import com.github.kr328.clash.design.compose.components.LiquidProgressState
import com.github.kr328.clash.design.dialog.ModelProgressBarConfigure
import com.github.kr328.clash.design.dialog.ModelProgressBarScope
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 液态玻璃警告对话框统一操作结果枚举。
 */
enum class AlertDialogAction {
    Positive,
    Negative,
    Neutral,
    Dismissed,
}

/**
 * 弹出液态玻璃警告/确认对话框（支持 1–3 个按钮），挂起直到用户做出选择或取消。
 */
suspend fun Context.showLiquidAlertDialog(
    title: CharSequence?,
    message: CharSequence?,
    positiveText: CharSequence,
    negativeText: CharSequence? = null,
    neutralText: CharSequence? = null,
    cancelable: Boolean = true,
): AlertDialogAction {
    val activity = findActivity()
    if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
        return AlertDialogAction.Dismissed
    }

    return withLiquidModalHost { hostState ->
        val result = hostState.showAlert(
            title = title?.toString().orEmpty(),
            message = message?.toString().orEmpty(),
            confirmLabel = positiveText.toString(),
            dismissLabel = negativeText?.toString(),
            neutralLabel = neutralText?.toString(),
            cancellable = cancelable,
        )
        when (result) {
            LiquidAlertResult.Confirmed -> AlertDialogAction.Positive
            LiquidAlertResult.Dismissed -> AlertDialogAction.Negative
            LiquidAlertResult.Neutral -> AlertDialogAction.Neutral
            LiquidAlertResult.Cancelled -> AlertDialogAction.Dismissed
        }
    }
}

/**
 * 弹出液态玻璃进度对话框（可选标题与取消按钮），并在 [block] 结束或异常时自动关闭。
 */
suspend fun Context.withLiquidProgressDialog(
    title: CharSequence? = null,
    cancelText: CharSequence? = null,
    onCancel: (() -> Unit)? = null,
    block: suspend ModelProgressBarScope.() -> Unit,
) {
    val activity = findActivity()
    if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
        return
    }

    val titleStr = title?.toString().orEmpty()
    val cancelStr = cancelText?.toString()
    // 只要外部提供了取消回调，就允许按系统返回键触发取消，避免下载或提交异常时锁死界面
    val allowCancel = onCancel != null

    withLiquidModalHost { hostState ->
        hostState.withProgress(
            initialState = LiquidProgressState(
                title = titleStr,
                message = "",
                progress = null,
                cancellable = allowCancel,
                cancelLabel = cancelStr,
            ),
            onCancel = onCancel,
        ) { updateState ->
            var currentIndeterminate = true
            var currentText: String? = null
            var currentProgress = 0
            var currentMax = 100

            fun publish() {
                val fraction = if (currentIndeterminate) {
                    null
                } else {
                    (currentProgress.toFloat() / currentMax.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                }
                updateState(
                    LiquidProgressState(
                        title = titleStr,
                        message = currentText.orEmpty(),
                        progress = fraction,
                        cancellable = allowCancel,
                        cancelLabel = cancelStr,
                    )
                )
            }

            val configureImpl = object : ModelProgressBarConfigure {
                override var isIndeterminate: Boolean
                    get() = currentIndeterminate
                    set(value) {
                        currentIndeterminate = value
                        publish()
                    }
                override var text: String?
                    get() = currentText
                    set(value) {
                        currentText = value
                        publish()
                    }
                override var progress: Int
                    get() = currentProgress
                    set(value) {
                        currentProgress = value
                        publish()
                    }
                override var max: Int
                    get() = currentMax
                    set(value) {
                        currentMax = value
                        publish()
                    }
            }

            val scopeImpl = object : ModelProgressBarScope {
                override suspend fun configure(block: suspend ModelProgressBarConfigure.() -> Unit) {
                    withContext(Dispatchers.Main.immediate) {
                        configureImpl.block()
                    }
                }
            }

            scopeImpl.block()
        }
    }
}

/**
 * 在当前宿主 [com.github.kr328.clash.design.compose.components.LiquidModalHost] 中弹出自定义液态玻璃浮层，
 * 挂起直到内部调用 `finish(result)` 或用户返回/点击空白取消（返回 [defaultResult]）。
 */
suspend fun <R> Context.showLiquidCustomModal(
    defaultResult: R,
    cancellable: Boolean = true,
    content: @Composable (backdrop: Backdrop, finish: (R) -> Unit) -> Unit,
): R {
    val activity = findActivity()
    if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
        return defaultResult
    }

    return withLiquidModalHost { hostState ->
        val deferred = CompletableDeferred<R>()
        val removeModal = hostState.showCustom(
            cancellable = cancellable,
            onDismissed = {
                if (!deferred.isCompleted) {
                    deferred.complete(defaultResult)
                }
            },
        ) { backdrop, dismiss ->
            content(backdrop) { result ->
                if (!deferred.isCompleted) {
                    deferred.complete(result)
                }
                dismiss()
            }
        }
        try {
            deferred.await()
        } finally {
            removeModal()
            if (!deferred.isCompleted) {
                deferred.complete(defaultResult)
            }
        }
    }
}
