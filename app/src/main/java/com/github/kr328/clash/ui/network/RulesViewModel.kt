package com.github.kr328.clash.ui.network

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.getSystemService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.model.RuleItem
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.screen.network.RuleFilter
import com.github.kr328.clash.design.compose.screen.network.RulesScreen
import com.github.kr328.clash.design.compose.screen.network.RulesScreenActions
import com.github.kr328.clash.design.compose.screen.network.RulesUiState
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 分流规则查看与单条启停二级路由入口（供 ClashNavHost 挂载）。
 */
@Composable
fun RulesRoute(
    onBack: () -> Unit,
) {
    val vm: RulesViewModel = viewModel()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val toastHostState = LocalLiquidToastHostState.current

    val actions = remember(vm, onBack, toastHostState) {
        RulesScreenActions(
            onBack = onBack,
            onRefresh = { vm.refresh(userTriggered = true) },
            onSearchQueryChange = vm::updateSearchQuery,
            onSelectFilter = vm::selectFilter,
            onClearFilters = vm::clearFilters,
            onToggleRuleDisabled = { index, disabled ->
                vm.toggleRuleDisabled(index, disabled) { toastText ->
                    toastHostState.enqueue(toastText, ToastDuration.Short)
                }
            },
            onCopyRule = { rule ->
                vm.copyRule(rule) { toastText ->
                    toastHostState.enqueue(toastText, ToastDuration.Short)
                }
            },
        )
    }

    RulesScreen(
        state = uiState,
        actions = actions,
    )
}

/**
 * 分流规则查看与单条启停 ViewModel：
 * - 监听服务运行态与配置重载事件，自动拉取当前生效的分流规则及命中统计；
 * - 在后台线程池执行关键字搜索与状态筛选，支持万级规则列表丝滑过滤；
 * - 通过 `setRuleDisabled` 支持运行时单条规则热开关，并即时回写列表状态与统计数。
 */
class RulesViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    private var rawRules: List<RuleItem> = emptyList()
    private var refreshJob: Job? = null
    private var filterJob: Job? = null

    private val _uiState = MutableStateFlow(
        RulesUiState(
            clashRunning = ClashRuntimeBus.clashRunning.value,
            isLoading = ClashRuntimeBus.clashRunning.value,
        )
    )
    val uiState: StateFlow<RulesUiState> = _uiState.asStateFlow()

    init {
        observeRuntimeState()
        if (ClashRuntimeBus.clashRunning.value) {
            refresh(userTriggered = false)
        }
    }

    /**
     * 拉取当前内核中的分流规则列表。
     */
    fun refresh(userTriggered: Boolean = false) {
        if (!ClashRuntimeBus.clashRunning.value) {
            resetToOfflineState()
            return
        }

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    clashRunning = true,
                    isLoading = !userTriggered && rawRules.isEmpty(),
                    isRefreshing = userTriggered,
                    lastError = null,
                )
            }

            try {
                val ruleList = withClash { queryRules() }
                if (!_uiState.value.clashRunning) return@launch

                rawRules = ruleList.rules
                publishFilteredState(isLoading = false, isRefreshing = false, lastError = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Query rules failed", e)
                val redacted = redactSensitiveText(e.message ?: e.javaClass.simpleName)
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isRefreshing = false,
                        lastError = redacted,
                    )
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        if (_uiState.value.searchQuery == query) return
        _uiState.update { it.copy(searchQuery = query) }
        applyFiltersAsync()
    }

    fun selectFilter(filter: RuleFilter) {
        if (_uiState.value.selectedFilter == filter) return
        _uiState.update { it.copy(selectedFilter = filter) }
        applyFiltersAsync()
    }

    fun clearFilters() {
        val current = _uiState.value
        if (current.searchQuery.isEmpty() && current.selectedFilter == RuleFilter.All) return
        _uiState.update {
            it.copy(
                searchQuery = "",
                selectedFilter = RuleFilter.All,
            )
        }
        applyFiltersAsync()
    }

    /**
     * 运行时热切换单条分流规则的禁用状态。
     */
    fun toggleRuleDisabled(
        index: Int,
        disabled: Boolean,
        onToast: (String) -> Unit,
    ) {
        val current = _uiState.value
        if (!current.clashRunning || index in current.togglingIndices) return

        _uiState.update { it.copy(togglingIndices = it.togglingIndices + index) }

        viewModelScope.launch {
            try {
                val success = withClash { setRuleDisabled(index, disabled) }
                if (success) {
                    rawRules = rawRules.map { rule ->
                        if (rule.index == index) rule.copy(disabled = disabled) else rule
                    }
                    publishFilteredState(
                        isLoading = _uiState.value.isLoading,
                        isRefreshing = _uiState.value.isRefreshing,
                        lastError = null,
                    )
                    val displayIndex = index + 1
                    val toastRes = if (disabled) {
                        DesignR.string.rules_toggle_disabled_toast
                    } else {
                        DesignR.string.rules_toggle_enabled_toast
                    }
                    onToast(appContext.getString(toastRes, displayIndex))
                } else {
                    onToast(appContext.getString(DesignR.string.rules_toggle_unsupported_toast))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Toggle rule disabled failed: index=$index disabled=$disabled", e)
                val redacted = redactSensitiveText(e.message ?: e.javaClass.simpleName)
                onToast(redacted)
            } finally {
                _uiState.update { it.copy(togglingIndices = it.togglingIndices - index) }
            }
        }
    }

    /**
     * 将单条分流规则格式化为 Clash 语法文本并复制到剪贴板。
     */
    fun copyRule(
        rule: RuleItem,
        onToast: (String) -> Unit,
    ) {
        val formatted = buildString {
            append(rule.type)
            if (rule.payload.isNotBlank()) {
                append(',')
                append(rule.payload)
            }
            if (rule.proxy.isNotBlank()) {
                append(',')
                append(rule.proxy)
            }
        }.trim()
        if (formatted.isEmpty()) return

        val clipboard = appContext.getSystemService<ClipboardManager>()
        clipboard?.setPrimaryClip(ClipData.newPlainText("clash_rule", formatted))
        onToast(appContext.getString(DesignR.string.copied))
    }

    private fun observeRuntimeState() {
        viewModelScope.launch {
            ClashRuntimeBus.clashRunning.collect { running ->
                if (!running) {
                    resetToOfflineState()
                } else if (!_uiState.value.clashRunning) {
                    _uiState.update { it.copy(clashRunning = true) }
                    refresh(userTriggered = false)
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
                        if (ClashRuntimeBus.clashRunning.value) {
                            refresh(userTriggered = false)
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
        refreshJob?.cancel()
        filterJob?.cancel()
        rawRules = emptyList()
        _uiState.update { current ->
            current.copy(
                clashRunning = false,
                isLoading = false,
                isRefreshing = false,
                totalCount = 0,
                hitRuleCount = 0,
                disabledRuleCount = 0,
                rules = emptyList(),
                togglingIndices = emptySet(),
                lastError = null,
            )
        }
    }

    private suspend fun publishFilteredState(
        isLoading: Boolean,
        isRefreshing: Boolean,
        lastError: String?,
    ) {
        val source = rawRules
        val state = _uiState.value
        val computed = withContext(Dispatchers.Default) {
            var hitCount = 0
            var disabledCount = 0
            for (rule in source) {
                if (rule.hitCount > 0L) hitCount++
                if (rule.disabled) disabledCount++
            }
            val filtered = filterRules(
                source = source,
                filter = state.selectedFilter,
                query = state.searchQuery,
            )
            RuleComputedSnapshot(
                totalCount = source.size,
                hitRuleCount = hitCount,
                disabledRuleCount = disabledCount,
                filtered = filtered,
            )
        }

        _uiState.update { latest ->
            if (!latest.clashRunning) {
                latest
            } else {
                latest.copy(
                    isLoading = isLoading,
                    isRefreshing = isRefreshing,
                    totalCount = computed.totalCount,
                    hitRuleCount = computed.hitRuleCount,
                    disabledRuleCount = computed.disabledRuleCount,
                    rules = computed.filtered,
                    lastError = lastError,
                )
            }
        }
    }

    private fun applyFiltersAsync() {
        val source = rawRules
        val state = _uiState.value
        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                filterRules(
                    source = source,
                    filter = state.selectedFilter,
                    query = state.searchQuery,
                )
            }
            _uiState.update { current ->
                current.copy(rules = filtered)
            }
        }
    }

    private fun filterRules(
        source: List<RuleItem>,
        filter: RuleFilter,
        query: String,
    ): List<RuleItem> {
        val keyword = query.trim()
        return source.filter { rule ->
            val filterMatched = when (filter) {
                RuleFilter.All -> true
                RuleFilter.Hit -> rule.hitCount > 0L
                RuleFilter.Disabled -> rule.disabled
            }
            if (!filterMatched) return@filter false
            if (keyword.isEmpty()) return@filter true

            rule.type.contains(keyword, ignoreCase = true) ||
                rule.payload.contains(keyword, ignoreCase = true) ||
                rule.proxy.contains(keyword, ignoreCase = true)
        }
    }

    private data class RuleComputedSnapshot(
        val totalCount: Int,
        val hitRuleCount: Int,
        val disabledRuleCount: Int,
        val filtered: List<RuleItem>,
    )

    override fun onCleared() {
        refreshJob?.cancel()
        filterJob?.cancel()
        super.onCleared()
    }
}
