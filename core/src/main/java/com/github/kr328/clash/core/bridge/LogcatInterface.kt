package com.github.kr328.clash.core.bridge

import androidx.annotation.Keep

@Keep
interface LogcatInterface {
    /**
     * 接收内核日志 JSON；返回 true 表示接收通道仍打开，返回 false 通知内核停止订阅并释放资源。
     */
    fun received(jsonPayload: String): Boolean
}