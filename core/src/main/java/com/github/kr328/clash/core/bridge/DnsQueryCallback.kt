package com.github.kr328.clash.core.bridge

import androidx.annotation.Keep

/**
 * Go 内核异步 DNS 查询回调接口，由 JNI 层回传结果 JSON。
 */
@Keep
interface DnsQueryCallback {
    fun complete(resultJson: String)
}
