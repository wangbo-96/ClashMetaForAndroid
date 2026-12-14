package com.github.kr328.clash.remote

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * 全应用 Clash 运行态广播事件（替代原 `BaseActivity : Broadcasts.Observer` 与 `events` 通道）。
 */
sealed interface ClashRuntimeEvent {
    data object ServiceRecreated : ClashRuntimeEvent
    data object ClashStart : ClashRuntimeEvent
    data class ClashStop(val cause: String?) : ClashRuntimeEvent
    data object ProfileLoaded : ClashRuntimeEvent
    data object ProfileChanged : ClashRuntimeEvent
    data class ProfileUpdateCompleted(val uuid: UUID?) : ClashRuntimeEvent
    data class ProfileUpdateFailed(val uuid: UUID?, val reason: String?) : ClashRuntimeEvent
}

/**
 * 单例 Clash 运行态事件总线：
 * 在单 Activity `MainActivity` 的 `onStart`/`onStop` 中挂接 [Remote.broadcasts]，
 * 将服务启停、配置切换及后台更新结果统一广播给所有存活的导航路由 ViewModel 与全局 Toast 宿主。
 */
object ClashRuntimeBus : Broadcasts.Observer {
    private val _clashRunning = MutableStateFlow(Remote.broadcasts.clashRunning)
    val clashRunning: StateFlow<Boolean> = _clashRunning.asStateFlow()

    private val _events = MutableSharedFlow<ClashRuntimeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<ClashRuntimeEvent> = _events.asSharedFlow()

    private var attachCount = 0

    @Synchronized
    fun attach() {
        if (attachCount == 0) {
            Remote.broadcasts.addObserver(this)
        }
        attachCount += 1
        _clashRunning.value = Remote.broadcasts.clashRunning
    }

    @Synchronized
    fun detach() {
        if (attachCount <= 0) return
        attachCount -= 1
        if (attachCount == 0) {
            Remote.broadcasts.removeObserver(this)
        }
    }

    fun syncClashRunning() {
        _clashRunning.value = Remote.broadcasts.clashRunning
    }

    override fun onServiceRecreated() {
        _clashRunning.value = false
        _events.tryEmit(ClashRuntimeEvent.ServiceRecreated)
    }

    override fun onStarted() {
        _clashRunning.value = true
        _events.tryEmit(ClashRuntimeEvent.ClashStart)
    }

    override fun onStopped(cause: String?) {
        _clashRunning.value = false
        _events.tryEmit(ClashRuntimeEvent.ClashStop(cause))
    }

    override fun onProfileChanged() {
        _events.tryEmit(ClashRuntimeEvent.ProfileChanged)
    }

    override fun onProfileUpdateCompleted(uuid: UUID?) {
        _events.tryEmit(ClashRuntimeEvent.ProfileUpdateCompleted(uuid))
    }

    override fun onProfileUpdateFailed(uuid: UUID?, reason: String?) {
        _events.tryEmit(ClashRuntimeEvent.ProfileUpdateFailed(uuid, reason))
    }

    override fun onProfileLoaded() {
        _events.tryEmit(ClashRuntimeEvent.ProfileLoaded)
    }
}
