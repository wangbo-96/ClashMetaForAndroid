package com.github.kr328.clash.ui.unlock

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.model.ProxyGroup
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.model.UnlockItem
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.screen.unlock.UnlockTestTargetOption
import com.github.kr328.clash.design.compose.screen.unlock.UnlockTestUiState
import com.github.kr328.clash.navigation.AppRoute
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.service.remote.IUnlockObserver
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 流媒体与 AI 解锁测试页面 ViewModel。
 * 负责维护服务运行态、可选测试目标列表，并通过 Binder 实时接收 Go 内核逐条回传的检测结果。
 */
class UnlockTestViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val initialProxyName: String? =
        savedStateHandle.toRoute<AppRoute.UnlockTest>().proxyName?.takeIf { it.isNotBlank() }

    private var refreshJob: Job? = null
    private var checkJob: Job? = null
    private var activeTaskId: String? = null
    private var hasAutoStartedForInitialNode = false

    var uiState by mutableStateOf(
        UnlockTestUiState(
            clashRunning = ClashRuntimeBus.clashRunning.value,
            selectedProxyName = initialProxyName,
            selectedTargetLabel = initialProxyName.orEmpty(),
            items = UnlockItem.defaultItems(),
        )
    )
        private set

    init {
        observeRuntimeState()
    }

    /**
     * 刷新当前运行模式与可选代理节点清单。
     */
    fun refreshTargets() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val running = ClashRuntimeBus.clashRunning.value
            if (!running) {
                uiState = uiState.copy(
                    clashRunning = false,
                    tunnelModeLabel = "",
                    currentExitNodeName = "",
                    availableTargets = listOf(buildCurrentExitOption()),
                )
                return@launch
            }

            try {
                val snapshot = withClash {
                    val mode = queryTunnelState().mode
                    val groupNames = queryProxyGroupNames(false)
                    val groupCache = HashMap<String, ProxyGroup>(groupNames.size)
                    val nodeOptions = mutableListOf<UnlockTestTargetOption>()
                    val seenNames = HashSet<String>()

                    for (groupName in groupNames) {
                        val group = queryProxyGroup(groupName, ProxySort.Default)
                        groupCache[groupName] = group
                        for (proxy in group.proxies) {
                            if (proxy.name.isBlank() || isBuiltInVirtualNode(proxy.name)) {
                                continue
                            }
                            if (!seenNames.add(proxy.name)) {
                                continue
                            }
                            nodeOptions.add(
                                UnlockTestTargetOption(
                                    proxyName = proxy.name,
                                    groupName = groupName,
                                    label = proxy.title.ifBlank { proxy.name },
                                    subtitle = proxy.subtitle.ifBlank { proxy.type },
                                )
                            )
                        }
                    }

                    val currentExitNodeName = resolveCurrentExitNodeName(
                        mode = mode,
                        groupNames = groupNames,
                        loadGroup = { name ->
                            groupCache.getOrPut(name) {
                                queryProxyGroup(name, ProxySort.Default)
                            }
                        },
                    )

                    TargetRefreshSnapshot(
                        mode = mode,
                        currentExitNodeName = currentExitNodeName,
                        nodeOptions = nodeOptions,
                    )
                }

                val modeLabel = resolveModeLabel(snapshot.mode)
                val currentExitOption = buildCurrentExitOption(
                    currentExitNodeName = snapshot.currentExitNodeName,
                    modeLabel = modeLabel,
                )
                val targetOptions = listOf(currentExitOption) + snapshot.nodeOptions
                val selectedName = uiState.selectedProxyName
                val matchedLabel = targetOptions
                    .firstOrNull { it.proxyName == selectedName }
                    ?.label
                    ?: selectedName.orEmpty()

                uiState = uiState.copy(
                    clashRunning = true,
                    tunnelModeLabel = modeLabel,
                    currentExitNodeName = snapshot.currentExitNodeName,
                    selectedTargetLabel = if (selectedName == null) "" else matchedLabel,
                    availableTargets = targetOptions,
                )

                // 从代理页点具体节点进入时，在线状态下首次加载后自动触发一次全量测试，减少一次点击。
                if (!hasAutoStartedForInitialNode && initialProxyName != null && selectedName == initialProxyName) {
                    hasAutoStartedForInitialNode = true
                    startCheckAll()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Refresh unlock test targets failed", e)
                uiState = uiState.copy(
                    tunnelModeLabel = "",
                    currentExitNodeName = "",
                    availableTargets = listOf(buildCurrentExitOption()),
                    lastError = e.message,
                )
            }
        }
    }

    /**
     * 切换测试目标（null 表示走当前运行模式和分流规则的出口；非空表示直连指定节点或代理组）。
     */
    fun selectTarget(proxyName: String?) {
        val normalized = proxyName?.takeIf { it.isNotBlank() }
        if (normalized == uiState.selectedProxyName) {
            return
        }

        cancelCheck()

        val matchedLabel = uiState.availableTargets
            .firstOrNull { it.proxyName == normalized }
            ?.label
            ?: normalized.orEmpty()

        uiState = uiState.copy(
            selectedProxyName = normalized,
            selectedTargetLabel = if (normalized == null) "" else matchedLabel,
            items = UnlockItem.defaultItems(),
            isCheckingAll = false,
            loadingServiceIds = emptySet(),
            lastError = null,
        )
    }

    /**
     * 对全部 9 个流媒体与 AI 平台发起并发解锁检测。
     */
    fun startCheckAll() {
        if (!uiState.clashRunning) {
            return
        }

        cancelCheck()

        val allItems = UnlockItem.defaultItems()
        val allIds = allItems.map { it.id }

        uiState = uiState.copy(
            items = allItems,
            isCheckingAll = true,
            loadingServiceIds = allIds.toSet(),
            lastError = null,
        )

        launchCheck(
            proxyName = uiState.selectedProxyName,
            serviceIds = emptyList(),
            isFullCheck = true,
        )
    }

    /**
     * 单独重测某一个平台，不覆盖其他平台已测得的结果。
     */
    fun checkSingle(serviceId: String) {
        if (!uiState.clashRunning || uiState.isCheckingAll) {
            return
        }
        if (serviceId.isBlank() || serviceId in uiState.loadingServiceIds) {
            return
        }

        // 若之前有单测任务在跑，先安全结束再开启新任务。
        cancelCheck()

        val updatedItems = uiState.items.map { item ->
            if (item.id == serviceId) {
                item.copy(
                    status = UnlockItem.Status.Pending,
                    region = null,
                    detail = null,
                    checkTime = 0L,
                )
            } else {
                item
            }
        }

        uiState = uiState.copy(
            items = updatedItems,
            isCheckingAll = false,
            loadingServiceIds = setOf(serviceId),
            lastError = null,
        )

        launchCheck(
            proxyName = uiState.selectedProxyName,
            serviceIds = listOf(serviceId),
            isFullCheck = false,
        )
    }

    /**
     * 中止正在进行的解锁测试，同时通知 Go 内核取消底层网络探测。
     */
    fun cancelCheck() {
        val taskIdToCancel = activeTaskId
        activeTaskId = null

        checkJob?.cancel()
        checkJob = null

        if (taskIdToCancel != null) {
            dispatchCancelToCore(taskIdToCancel)
        }

        if (uiState.isCheckingAll || uiState.loadingServiceIds.isNotEmpty()) {
            uiState = uiState.copy(
                isCheckingAll = false,
                loadingServiceIds = emptySet(),
            )
        }
    }

    override fun onCleared() {
        val taskIdToCancel = activeTaskId
        activeTaskId = null
        checkJob?.cancel()
        checkJob = null
        refreshJob?.cancel()
        refreshJob = null

        // viewModelScope 在 onCleared 时已取消，使用独立短命协程通知内核释放探测连接。
        if (taskIdToCancel != null) {
            dispatchCancelToCore(taskIdToCancel)
        }
        super.onCleared()
    }

    private fun launchCheck(
        proxyName: String?,
        serviceIds: List<String>,
        isFullCheck: Boolean,
    ) {
        val taskId = UUID.randomUUID().toString()
        activeTaskId = taskId

        checkJob = viewModelScope.launch {
            try {
                withClash {
                    checkMediaUnlock(
                        taskId = taskId,
                        proxyName = proxyName,
                        serviceIds = serviceIds,
                        observer = IUnlockObserver { item ->
                            // Binder 回调运行在线程池中，切回主线程按 taskId 校验后刷新 UI。
                            viewModelScope.launch(Dispatchers.Main.immediate) {
                                applyItemResult(taskId, item)
                            }
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Unlock check failed: task=$taskId proxy=$proxyName", e)
                if (activeTaskId == taskId) {
                    val failedSet = uiState.loadingServiceIds
                    val fallbackItems = uiState.items.map { item ->
                        if (item.id in failedSet && item.status == UnlockItem.Status.Pending) {
                            item.copy(status = UnlockItem.Status.Failed)
                        } else {
                            item
                        }
                    }
                    uiState = uiState.copy(
                        items = fallbackItems,
                        lastError = e.message ?: e.javaClass.simpleName,
                    )
                }
            } finally {
                if (activeTaskId == taskId) {
                    activeTaskId = null
                    uiState = uiState.copy(
                        isCheckingAll = if (isFullCheck) false else uiState.isCheckingAll,
                        loadingServiceIds = emptySet(),
                    )
                }
            }
        }
    }

    private fun applyItemResult(taskId: String, item: UnlockItem) {
        if (activeTaskId != taskId) {
            return
        }

        val updatedItems = uiState.items.map { current ->
            if (current.id == item.id) item else current
        }

        uiState = uiState.copy(
            items = updatedItems,
            loadingServiceIds = uiState.loadingServiceIds - item.id,
        )
    }

    private fun observeRuntimeState() {
        viewModelScope.launch {
            ClashRuntimeBus.clashRunning.collect { running ->
                if (!running) {
                    cancelCheck()
                    uiState = uiState.copy(
                        clashRunning = false,
                        tunnelModeLabel = "",
                        currentExitNodeName = "",
                        availableTargets = listOf(buildCurrentExitOption()),
                    )
                } else {
                    uiState = uiState.copy(clashRunning = true)
                    refreshTargets()
                }
            }
        }

        viewModelScope.launch {
            ClashRuntimeBus.events.collect { event ->
                when (event) {
                    is ClashRuntimeEvent.ClashStart,
                    is ClashRuntimeEvent.ProfileLoaded,
                    is ClashRuntimeEvent.ProfileChanged,
                    -> refreshTargets()

                    is ClashRuntimeEvent.ClashStop,
                    is ClashRuntimeEvent.ServiceRecreated,
                    -> {
                        cancelCheck()
                        uiState = uiState.copy(
                            clashRunning = false,
                            tunnelModeLabel = "",
                            currentExitNodeName = "",
                            availableTargets = listOf(buildCurrentExitOption()),
                        )
                    }

                    else -> Unit
                }
            }
        }
    }

    private fun dispatchCancelToCore(taskId: String) {
        cancelScope.launch {
            runCatching {
                withClash {
                    cancelMediaUnlock(taskId)
                }
            }
        }
    }

    /**
     * 沿当前生效的主策略组向下追踪嵌套子组，解析最终落地的当前节点名称（与首页当前节点卡片口径一致）。
     * 直连模式下流量不经过代理节点，返回空串。
     */
    private fun resolveCurrentExitNodeName(
        mode: TunnelState.Mode,
        groupNames: List<String>,
        loadGroup: (String) -> ProxyGroup,
    ): String {
        if (mode == TunnelState.Mode.Direct || groupNames.isEmpty()) {
            return ""
        }

        var primaryGroupName: String? = null
        if (mode == TunnelState.Mode.Global && "GLOBAL" in groupNames) {
            primaryGroupName = "GLOBAL"
        } else {
            for (name in groupNames) {
                val group = loadGroup(name)
                // 优先定位首个手动 Selector 分组，避免误选前置的 URLTest/Fallback 自动分组
                if (group.type == "Selector") {
                    primaryGroupName = name
                    break
                }
            }
        }

        var traceGroupName = primaryGroupName ?: groupNames.first()
        val groupNameSet = groupNames.toHashSet()
        val visited = HashSet<String>()
        var resolvedNodeName = ""

        for (depth in 0 until MAX_NESTED_GROUP_DEPTH) {
            if (!visited.add(traceGroupName)) {
                break
            }

            val group = loadGroup(traceGroupName)
            val selectedName = group.now.takeIf { it.isNotBlank() }
                ?: group.proxies.firstOrNull()?.name
                ?: break
            val selectedProxy = group.proxies.firstOrNull { it.name == selectedName }

            resolvedNodeName = selectedProxy?.title?.takeIf { it.isNotBlank() } ?: selectedName

            val isNestedGroup = (selectedProxy?.isGroup == true || selectedName in groupNameSet) &&
                selectedName !in visited
            if (isNestedGroup) {
                traceGroupName = selectedName
            } else {
                break
            }
        }

        return resolvedNodeName
    }

    private fun buildCurrentExitOption(
        currentExitNodeName: String = "",
        modeLabel: String = "",
    ): UnlockTestTargetOption {
        val defaultDesc = appContext.getString(DesignR.string.unlock_target_current_exit_desc)
        val subtitle = when {
            currentExitNodeName.isNotBlank() && modeLabel.isNotBlank() ->
                "$currentExitNodeName · $modeLabel"
            currentExitNodeName.isNotBlank() ->
                currentExitNodeName
            modeLabel.isNotBlank() ->
                "$modeLabel · $defaultDesc"
            else ->
                defaultDesc
        }

        return UnlockTestTargetOption(
            proxyName = null,
            groupName = null,
            label = appContext.getString(DesignR.string.unlock_target_current_exit),
            subtitle = subtitle,
        )
    }

    private fun resolveModeLabel(mode: TunnelState.Mode): String {
        return when (mode) {
            TunnelState.Mode.Direct -> appContext.getString(DesignR.string.direct_mode)
            TunnelState.Mode.Global -> appContext.getString(DesignR.string.global_mode)
            TunnelState.Mode.Rule -> appContext.getString(DesignR.string.rule_mode)
            TunnelState.Mode.Script -> mode.name
        }
    }

    private fun isBuiltInVirtualNode(name: String): Boolean {
        return name.equals("DIRECT", ignoreCase = true) ||
            name.equals("REJECT", ignoreCase = true) ||
            name.equals("REJECT-DROP", ignoreCase = true) ||
            name.equals("PASS", ignoreCase = true) ||
            name.equals("COMPATIBLE", ignoreCase = true)
    }

    private data class TargetRefreshSnapshot(
        val mode: TunnelState.Mode,
        val currentExitNodeName: String,
        val nodeOptions: List<UnlockTestTargetOption>,
    )

    private companion object {
        // 嵌套策略组向下追踪的最大层数，防止异常配置形成环路
        const val MAX_NESTED_GROUP_DEPTH = 8

        // 仅用于页面销毁后向 Service 发送轻量的取消信号，避免受 viewModelScope 取消影响。
        val cancelScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
