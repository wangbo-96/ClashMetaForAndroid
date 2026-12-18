package com.github.kr328.clash.ui.network

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.getSystemService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.model.ConnectionItem
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.screen.network.ConnectionFilter
import com.github.kr328.clash.design.compose.screen.network.ConnectionRowUiModel
import com.github.kr328.clash.design.compose.screen.network.ConnectionSort
import com.github.kr328.clash.design.compose.screen.network.ConnectionsScreen
import com.github.kr328.clash.design.compose.screen.network.ConnectionsScreenActions
import com.github.kr328.clash.design.compose.screen.network.ConnectionsUiState
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * 实时连接监控二级路由入口（供 ClashNavHost 挂载）。
 */
@Composable
fun ConnectionsRoute(
    onBack: () -> Unit,
    onOpenDnsQuery: (String) -> Unit,
) {
    val vm: ConnectionsViewModel = viewModel()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val toastHostState = LocalLiquidToastHostState.current

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        vm.onForegroundChanged(true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        vm.onForegroundChanged(false)
    }

    val actions = remember(vm, onBack, onOpenDnsQuery, toastHostState) {
        ConnectionsScreenActions(
            onBack = onBack,
            onTogglePause = vm::togglePause,
            onSearchQueryChange = vm::updateSearchQuery,
            onSelectFilter = vm::selectFilter,
            onToggleSort = vm::toggleSortMode,
            onClearFilters = vm::clearFilters,
            onCloseConnection = { id ->
                vm.closeConnection(id) { toastText ->
                    toastHostState.enqueue(toastText, ToastDuration.Short)
                }
            },
            onCloseAllConnections = {
                vm.closeAllConnections { toastText ->
                    toastHostState.enqueue(toastText, ToastDuration.Short)
                }
            },
            onCopyText = { text ->
                vm.copyText(text) { toastText ->
                    toastHostState.enqueue(toastText, ToastDuration.Short)
                }
            },
            onOpenDnsQuery = onOpenDnsQuery,
        )
    }

    ConnectionsScreen(
        state = uiState,
        actions = actions,
    )
}

/**
 * 实时连接监控 ViewModel：
 * - 运行态默认每 1.5s 自动轮询连接快照，并响应前后台切换与手动暂停/继续；
 * - 进程/UID 对应的应用显示名称在 IO 线程异步解析并缓存，杜绝主线程卡顿；
 * - 支持搜索、类型筛选（全部/代理/直连/TCP/UDP）与排序切换（最新/流量大优先）。
 */
class ConnectionsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application
    private val appLabelCache = ConcurrentHashMap<String, String>()
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private var rawRows: List<ConnectionRowUiModel> = emptyList()
    // 初始为 false，由 ConnectionsRoute 的 ON_START 生命周期回调切为前台并触发首次拉取，避免进入页面时重复拉取
    private var isForeground: Boolean = false
    private var pollingJob: Job? = null
    private var filterJob: Job? = null

    private val _uiState = MutableStateFlow(
        ConnectionsUiState(
            clashRunning = ClashRuntimeBus.clashRunning.value,
            isLoading = ClashRuntimeBus.clashRunning.value,
        )
    )
    val uiState: StateFlow<ConnectionsUiState> = _uiState.asStateFlow()

    init {
        observeRuntimeState()
        startPollingLoop()
    }

    /**
     * 跟随页面生命周期控制后台暂停，切回前台后立刻唤醒拉取最新快照；
     * 切入后台时同样发送唤醒信号，立即结束待触发的 1.5s 定时等待并转入纯挂起状态。
     */
    fun onForegroundChanged(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        wakeSignal.trySend(Unit)
    }

    /**
     * 切换自动轮询暂停/继续状态：
     * - 恢复时立即触发一次刷新；
     * - 暂停时立即结束当前定时等待，转入无定时器挂起状态。
     */
    fun togglePause() {
        val nextPaused = !_uiState.value.isPaused
        _uiState.update { it.copy(isPaused = nextPaused) }
        wakeSignal.trySend(Unit)
    }

    fun updateSearchQuery(query: String) {
        if (_uiState.value.searchQuery == query) return
        _uiState.update { it.copy(searchQuery = query) }
        applyFilterAndSortAsync()
    }

    fun selectFilter(filter: ConnectionFilter) {
        if (_uiState.value.selectedFilter == filter) return
        _uiState.update { it.copy(selectedFilter = filter) }
        applyFilterAndSortAsync()
    }

    fun toggleSortMode() {
        val nextSort = when (_uiState.value.sortMode) {
            ConnectionSort.Newest -> ConnectionSort.TrafficDesc
            ConnectionSort.TrafficDesc -> ConnectionSort.Newest
        }
        _uiState.update { it.copy(sortMode = nextSort) }
        applyFilterAndSortAsync()
    }

    fun clearFilters() {
        val current = _uiState.value
        if (current.searchQuery.isEmpty() && current.selectedFilter == ConnectionFilter.All) return
        _uiState.update {
            it.copy(
                searchQuery = "",
                selectedFilter = ConnectionFilter.All,
            )
        }
        applyFilterAndSortAsync()
    }

    /**
     * 断开单条连接，并在成功后立即更新列表并触发一次快照同步。
     */
    fun closeConnection(
        id: String,
        onToast: (String) -> Unit,
    ) {
        if (id.isBlank() || !_uiState.value.clashRunning) return

        viewModelScope.launch {
            try {
                val closed = withClash { closeConnection(id) }
                if (closed) {
                    rawRows = rawRows.filterNot { it.item.id == id }
                    _uiState.update { current ->
                        current.copy(activeCount = rawRows.size)
                    }
                    applyFilterAndSortAsync()
                    onToast(appContext.getString(DesignR.string.conn_closed_single_toast))
                    wakeSignal.trySend(Unit)
                } else {
                    onToast(appContext.getString(DesignR.string.conn_close_failed_toast))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Close connection failed: $id", e)
                val reason = redactSensitiveText(e.message ?: e.javaClass.simpleName)
                onToast(reason)
            }
        }
    }

    /**
     * 一键断开全部活跃连接。
     */
    fun closeAllConnections(onToast: (String) -> Unit) {
        if (!_uiState.value.clashRunning) return

        viewModelScope.launch {
            try {
                withClash { closeAllConnections() }
                rawRows = emptyList()
                _uiState.update { current ->
                    current.copy(
                        activeCount = 0,
                        items = emptyList(),
                        lastError = null,
                    )
                }
                onToast(appContext.getString(DesignR.string.conn_closed_all_toast))
                wakeSignal.trySend(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Close all connections failed", e)
                val reason = redactSensitiveText(e.message ?: e.javaClass.simpleName)
                onToast(reason)
            }
        }
    }

    /**
     * 复制域名或目标地址到系统剪贴板。
     */
    fun copyText(
        text: String,
        onToast: (String) -> Unit,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val clipboard = appContext.getSystemService<ClipboardManager>()
        clipboard?.setPrimaryClip(ClipData.newPlainText("connection_domain", clean))
        onToast(appContext.getString(DesignR.string.copied))
    }

    private fun observeRuntimeState() {
        viewModelScope.launch {
            ClashRuntimeBus.clashRunning.collect { running ->
                if (!running) {
                    resetToOfflineState()
                } else {
                    _uiState.update { current ->
                        current.copy(
                            clashRunning = true,
                            isLoading = rawRows.isEmpty(),
                            lastError = null,
                        )
                    }
                    if (shouldPoll()) {
                        wakeSignal.trySend(Unit)
                    }
                }
            }
        }

        viewModelScope.launch {
            ClashRuntimeBus.events.collect { event ->
                when (event) {
                    is ClashRuntimeEvent.ClashStart,
                    is ClashRuntimeEvent.ProfileLoaded,
                    is ClashRuntimeEvent.ProfileChanged,
                    -> {
                        if (shouldPoll()) {
                            wakeSignal.trySend(Unit)
                        }
                    }

                    is ClashRuntimeEvent.ClashStop,
                    is ClashRuntimeEvent.ServiceRecreated,
                    -> resetToOfflineState()

                    else -> Unit
                }
            }
        }
    }

    private fun resetToOfflineState() {
        filterJob?.cancel()
        rawRows = emptyList()
        _uiState.update { current ->
            current.copy(
                clashRunning = false,
                isLoading = false,
                activeCount = 0,
                memoryBytes = 0L,
                uploadTotalBytes = 0L,
                downloadTotalBytes = 0L,
                items = emptyList(),
                lastError = null,
            )
        }
        // 核心停止后立即中断待触发的轮询定时器，转入无唤醒挂起状态
        wakeSignal.trySend(Unit)
    }

    private fun shouldPoll(): Boolean {
        val state = _uiState.value
        return state.clashRunning && isForeground && !state.isPaused
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                if (!shouldPoll()) {
                    // 处于后台、手动暂停或核心未运行时完全挂起等待状态变更唤醒，不启动任何定时器
                    wakeSignal.receive()
                    continue
                }

                fetchSnapshotOnce()

                // 快照拉取期间前后台、暂停或运行态可能已变更，仅在仍需轮询时才进入 1.5s 定时等待
                if (!shouldPoll()) {
                    continue
                }

                withTimeoutOrNull(POLL_INTERVAL_MS) {
                    wakeSignal.receive()
                }
            }
        }
    }

    private suspend fun fetchSnapshotOnce() {
        try {
            val snapshot = withClash { queryConnections() }
            if (!_uiState.value.clashRunning) return

            val nowMs = System.currentTimeMillis()
            val resolvedRows = withContext(Dispatchers.IO) {
                snapshot.connections.map { item ->
                    ConnectionRowUiModel(
                        item = item,
                        appLabel = resolveAppLabelCached(item.process, item.uid),
                    )
                }
            }
            rawRows = resolvedRows

            val current = _uiState.value
            val filteredAndSorted = withContext(Dispatchers.Default) {
                filterAndSortRows(
                    source = resolvedRows,
                    filter = current.selectedFilter,
                    sortMode = current.sortMode,
                    query = current.searchQuery,
                )
            }

            _uiState.update { latest ->
                if (!latest.clashRunning) {
                    latest
                } else {
                    latest.copy(
                        isLoading = false,
                        activeCount = snapshot.connections.size,
                        memoryBytes = snapshot.memory,
                        uploadTotalBytes = snapshot.uploadTotal,
                        downloadTotalBytes = snapshot.downloadTotal,
                        snapshotTimeMs = nowMs,
                        items = filteredAndSorted,
                        lastError = null,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Query connections failed", e)
            val redacted = redactSensitiveText(e.message ?: e.javaClass.simpleName)
            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    lastError = redacted,
                )
            }
        }
    }

    private fun applyFilterAndSortAsync() {
        val snapshotRows = rawRows
        val state = _uiState.value
        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                filterAndSortRows(
                    source = snapshotRows,
                    filter = state.selectedFilter,
                    sortMode = state.sortMode,
                    query = state.searchQuery,
                )
            }
            _uiState.update { current ->
                current.copy(items = result)
            }
        }
    }

    /**
     * 在 IO 线程解析并缓存应用展示名；解析失败时缓存空串，避免重复穿透 PackageManager。
     */
    private fun resolveAppLabelCached(process: String, uid: Int): String? {
        if (appLabelCache.size > MAX_APP_LABEL_CACHE_SIZE) {
            appLabelCache.clear()
        }

        val cleanProcess = process.trim()
        if (cleanProcess.isNotEmpty()) {
            val cached = appLabelCache[cleanProcess]
            if (cached != null) {
                return cached.ifEmpty { null }
            }
            val resolved = runCatching {
                val appInfo = appContext.packageManager.getApplicationInfo(cleanProcess, 0)
                appContext.packageManager.getApplicationLabel(appInfo).toString().trim()
            }.getOrDefault("")
            appLabelCache[cleanProcess] = resolved
            return resolved.ifEmpty { null }
        }

        if (uid <= 0) return null

        val uidKey = "uid:$uid"
        val cachedByUid = appLabelCache[uidKey]
        if (cachedByUid != null) {
            return cachedByUid.ifEmpty { null }
        }
        val resolvedByUid = runCatching {
            val packageName = appContext.packageManager.getPackagesForUid(uid)?.firstOrNull()
                ?: return@runCatching ""
            val appInfo = appContext.packageManager.getApplicationInfo(packageName, 0)
            appContext.packageManager.getApplicationLabel(appInfo).toString().trim()
                .ifEmpty { packageName }
        }.getOrDefault("")
        appLabelCache[uidKey] = resolvedByUid
        return resolvedByUid.ifEmpty { null }
    }

    private fun filterAndSortRows(
        source: List<ConnectionRowUiModel>,
        filter: ConnectionFilter,
        sortMode: ConnectionSort,
        query: String,
    ): List<ConnectionRowUiModel> {
        val keyword = query.trim()
        val filtered = source.filter { row ->
            matchesFilter(row.item, filter) && matchesQuery(row, keyword)
        }
        return when (sortMode) {
            ConnectionSort.Newest -> filtered.sortedByDescending { it.item.start }
            ConnectionSort.TrafficDesc -> filtered.sortedWith(
                compareByDescending<ConnectionRowUiModel> { it.item.upload + it.item.download }
                    .thenByDescending { it.item.start }
            )
        }
    }

    private fun matchesFilter(item: ConnectionItem, filter: ConnectionFilter): Boolean {
        return when (filter) {
            ConnectionFilter.All -> true
            ConnectionFilter.Direct -> isDirectConnection(item)
            ConnectionFilter.Proxy -> isProxyConnection(item)
            ConnectionFilter.Tcp -> item.network.equals("tcp", ignoreCase = true)
            ConnectionFilter.Udp -> item.network.equals("udp", ignoreCase = true)
        }
    }

    private fun isDirectConnection(item: ConnectionItem): Boolean {
        val leafAdapter = item.chains.firstOrNull()?.trim().orEmpty()
        return leafAdapter.equals("DIRECT", ignoreCase = true)
    }

    private fun isProxyConnection(item: ConnectionItem): Boolean {
        val leafAdapter = item.chains.firstOrNull()?.trim().orEmpty()
        if (leafAdapter.isEmpty()) return false
        if (leafAdapter.equals("DIRECT", ignoreCase = true)) return false
        if (leafAdapter.equals("REJECT", ignoreCase = true)) return false
        if (leafAdapter.equals("REJECT-DROP", ignoreCase = true)) return false
        return true
    }

    private fun matchesQuery(row: ConnectionRowUiModel, keyword: String): Boolean {
        if (keyword.isEmpty()) return true
        val item = row.item
        if (item.host.contains(keyword, ignoreCase = true)) return true
        if (item.sniffHost.contains(keyword, ignoreCase = true)) return true
        if (item.destinationIP.contains(keyword, ignoreCase = true)) return true
        if (item.destinationPort.contains(keyword, ignoreCase = true)) return true
        if (item.sourceIP.contains(keyword, ignoreCase = true)) return true
        if (item.process.contains(keyword, ignoreCase = true)) return true
        if (row.appLabel?.contains(keyword, ignoreCase = true) == true) return true
        if (item.rule.contains(keyword, ignoreCase = true)) return true
        if (item.rulePayload.contains(keyword, ignoreCase = true)) return true
        return item.chains.any { it.contains(keyword, ignoreCase = true) }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        filterJob?.cancel()
        wakeSignal.close()
        super.onCleared()
    }

    private companion object {
        const val POLL_INTERVAL_MS = 1500L
        const val MAX_APP_LABEL_CACHE_SIZE = 512
    }
}
