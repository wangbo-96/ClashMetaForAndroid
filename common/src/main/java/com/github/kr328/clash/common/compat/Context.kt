@file:Suppress("DEPRECATION")

package com.github.kr328.clash.common.compat

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat

fun Context.getColorCompat(@ColorRes id: Int): Int {
    return ContextCompat.getColor(this, id)
}

fun Context.getDrawableCompat(@DrawableRes id: Int): Drawable? {
    return ContextCompat.getDrawable(this, id)
}

/**
 * 兼容 Android 13+（API 33+）的动态广播注册方法。
 *
 * 默认使用 [Context.RECEIVER_NOT_EXPORTED]，避免未传入 permission 时被误注册为对外导出；
 * 系统受保护广播（如亮屏/息屏、时区变化、应用安装卸载）在非导出模式下同样可由系统进程正常投递，
 * 仅在明确需要接收其他第三方应用广播时才应传入 `exported = true`。
 */
@SuppressLint("UnspecifiedRegisterReceiverFlag")
fun Context.registerReceiverCompat(
    receiver: BroadcastReceiver,
    filter: IntentFilter,
    permission: String? = null,
    handler: Handler? = null,
    exported: Boolean = false,
): Intent? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val flags = if (exported) {
            Context.RECEIVER_EXPORTED
        } else {
            Context.RECEIVER_NOT_EXPORTED
        }
        return registerReceiver(receiver, filter, permission, handler, flags)
    }

    return registerReceiver(receiver, filter, permission, handler)
}

