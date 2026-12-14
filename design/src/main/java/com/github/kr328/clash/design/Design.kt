package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import com.github.kr328.clash.design.compose.components.LiquidToastHostState
import com.github.kr328.clash.design.ui.Surface
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.design.util.addOnInsertsChangedListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

abstract class Design<R>(val context: Context) :
    CoroutineScope by CoroutineScope(Dispatchers.Unconfined) {
    abstract val root: View

    val surface = Surface()
    val requests: Channel<R> = Channel(Channel.UNLIMITED)

    @Volatile
    private var attachedToastHostState: LiquidToastHostState? = null

    internal fun attachLiquidToastHost(hostState: LiquidToastHostState) {
        attachedToastHostState = hostState
    }

    internal fun detachLiquidToastHost(hostState: LiquidToastHostState) {
        if (attachedToastHostState === hostState) {
            attachedToastHostState = null
        }
    }

    suspend fun showLiquidToast(
        message: CharSequence,
        duration: ToastDuration,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        showToast(
            message = message,
            duration = duration,
            actionLabel = actionLabel,
            onAction = onAction,
        )
    }

    suspend fun showToast(
        @StringRes resId: Int,
        duration: ToastDuration,
        @StringRes actionLabelResId: Int? = null,
        onAction: (() -> Unit)? = null,
    ) {
        showToast(
            message = context.getString(resId),
            duration = duration,
            actionLabel = actionLabelResId?.let { context.getString(it) },
            onAction = onAction,
        )
    }

    suspend fun showToast(
        message: CharSequence,
        duration: ToastDuration,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        val host = attachedToastHostState ?: return
        withContext(Dispatchers.Main.immediate) {
            host.enqueue(
                message = message.toString(),
                duration = duration,
                actionLabel = actionLabel,
                onAction = onAction,
            )
        }
    }

    init {
        when (context) {
            is AppCompatActivity -> {
                val removeListener = context.window.decorView.addOnInsertsChangedListener {
                    if (surface.insets != it) {
                        surface.insets = it
                    }
                }

                coroutineContext[Job]?.invokeOnCompletion {
                    removeListener()
                }
            }
        }
    }
}
