package com.github.kr328.clash.core.bridge

import androidx.annotation.Keep

/**
 * Go 内核流媒体解锁检测回调接口，由 JNI 层回调结果与结束事件。
 */
@Keep
interface UnlockCheckCallback {
    fun report(itemJson: String)
    fun complete(error: String?)
}
