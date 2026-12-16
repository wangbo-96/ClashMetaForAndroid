package com.github.kr328.clash.service.remote

import com.github.kr328.clash.core.model.UnlockItem
import com.github.kr328.kaidl.BinderInterface

/**
 * 流媒体解锁检测单项结果回调接口，用于 Service 跨进程实时回推检测进度。
 */
@BinderInterface
fun interface IUnlockObserver {
    fun onItem(item: UnlockItem)
}
