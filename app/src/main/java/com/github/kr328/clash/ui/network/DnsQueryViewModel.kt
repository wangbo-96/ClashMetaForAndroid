package com.github.kr328.clash.ui.network

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.getSystemService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.common.util.redactSensitiveText
import com.github.kr328.clash.core.model.DnsAnswer
import com.github.kr328.clash.core.model.DnsQueryResult
import com.github.kr328.clash.design.R as DesignR
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.screen.network.DnsQueryScreen
import com.github.kr328.clash.design.compose.screen.network.DnsQueryScreenActions
import com.github.kr328.clash.design.compose.screen.network.DnsQueryUiState
import com.github.kr328.clash.design.compose.screen.network.SupportedDnsRecordTypes
import com.github.kr328.clash.design.ui.ToastDuration
import com.github.kr328.clash.remote.ClashRuntimeBus
import com.github.kr328.clash.remote.ClashRuntimeEvent
import com.github.kr328.clash.util.withClash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 内置 DNS 查询诊断二级路由入口（供 ClashNavHost 挂载，支持传入预填域名）。
 */
@Composable
fun DnsQueryRoute(
    initialDomain: String = "",
    onBack: () -> Unit,
) {
    val vm: DnsQueryViewModel = viewModel()
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val toastHostState = LocalLiquidToastHostState.current

    LaunchedEffect(initialDomain) {
        vm.applyInitialDomainIfNeeded(initialDomain)
    }

    val actions = remember(vm, onBack, toastHostState) {
        DnsQueryScreenActions(
            onBack = onBack,
            onDomainChange = vm::updateDomainInput,
            onClearDomain = vm::clearDomainInput,
            onSelectRecordType = vm::selectRecordType,
            onSubmitQuery = vm::submitQuery,
            onCopyAnswer = { answer ->
                vm.copyAnswer(answer) { toastText ->
                    toastHostState.enqueue(toastText, ToastDuration.Short)
                }
            },
        )
    }

    DnsQueryScreen(
        state = uiState,
        actions = actions,
    )
}

/**
 * 内置 DNS 查询诊断 ViewModel：
 * - 支持从连接详情页带入 `initialDomain` 自动预填并在运行态首次自动发起查询；
 * - 提供基础域名格式校验、记录类型切换（A/AAAA/CNAME/HTTPS/TXT/MX）与内核 DNS 诊断查询；
 * - 所有错误信息经 `redactSensitiveText` 脱敏后再交由界面展示。
 */
class DnsQueryViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Application = application

    private var appliedInitialDomain: String? = null
    private var queryJob: Job? = null

    private val _uiState = MutableStateFlow(
        DnsQueryUiState(
            clashRunning = ClashRuntimeBus.clashRunning.value,
        )
    )
    val uiState: StateFlow<DnsQueryUiState> = _uiState.asStateFlow()

    init {
        observeRuntimeState()
    }

    /**
     * 接收外部路由传入的预填域名；同一参数仅初始化一次，避免重组覆盖用户手动修改的内容。
     */
    fun applyInitialDomainIfNeeded(rawDomain: String) {
        val trimmed = rawDomain.trim()
        if (trimmed.isEmpty() || appliedInitialDomain == trimmed) {
            return
        }
        appliedInitialDomain = trimmed

        val cleaned = extractDomainCandidate(trimmed)
        _uiState.update { current ->
            current.copy(
                domainInput = cleaned,
                domainError = false,
            )
        }

        // 从连接详情页跳转且当前服务正在运行时，自动发起一次查询减少操作步骤
        if (_uiState.value.clashRunning && isValidDomainName(cleaned)) {
            submitQuery()
        }
    }

    fun updateDomainInput(input: String) {
        _uiState.update { current ->
            current.copy(
                domainInput = input,
                domainError = false,
            )
        }
    }

    fun clearDomainInput() {
        _uiState.update { current ->
            current.copy(
                domainInput = "",
                domainError = false,
            )
        }
    }

    fun selectRecordType(recordType: String) {
        val normalized = recordType.trim().uppercase(Locale.US)
        if (normalized !in SupportedDnsRecordTypes) return
        if (_uiState.value.selectedRecordType == normalized) return
        _uiState.update { it.copy(selectedRecordType = normalized) }
    }

    /**
     * 校验域名并通过当前活跃内核 DNS 引擎执行查询。
     */
    fun submitQuery() {
        val current = _uiState.value
        if (!current.clashRunning) {
            return
        }

        val normalizedDomain = extractDomainCandidate(current.domainInput)
        if (!isValidDomainName(normalizedDomain)) {
            _uiState.update { it.copy(domainError = true) }
            return
        }

        val recordType = current.selectedRecordType
        queryJob?.cancel()
        _uiState.update {
            it.copy(
                domainInput = normalizedDomain,
                domainError = false,
                isQuerying = true,
            )
        }

        val startElapsedMs = SystemClock.elapsedRealtime()
        queryJob = viewModelScope.launch {
            try {
                val rawResult = withClash { queryDns(normalizedDomain, recordType) }
                val sanitizedError = rawResult.error
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::redactSensitiveText)
                val safeResult = rawResult.copy(
                    name = rawResult.name.ifBlank { normalizedDomain },
                    queryType = rawResult.queryType.ifBlank { recordType },
                    error = sanitizedError,
                )
                _uiState.update { state ->
                    state.copy(
                        isQuerying = false,
                        result = safeResult,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DNS query failed: domain=$normalizedDomain type=$recordType", e)
                val elapsed = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
                val safeError = redactSensitiveText(e.message ?: e.javaClass.simpleName)
                _uiState.update { state ->
                    state.copy(
                        isQuerying = false,
                        result = DnsQueryResult(
                            name = normalizedDomain,
                            queryType = recordType,
                            status = -1,
                            elapsedMs = elapsed,
                            answers = emptyList(),
                            error = safeError,
                        ),
                    )
                }
            }
        }
    }

    /**
     * 复制单条 DNS 解析记录数据到剪贴板。
     */
    fun copyAnswer(
        answer: DnsAnswer,
        onToast: (String) -> Unit,
    ) {
        val textToCopy = answer.data.ifBlank { answer.name }.trim()
        if (textToCopy.isEmpty()) return
        val clipboard = appContext.getSystemService<ClipboardManager>()
        clipboard?.setPrimaryClip(ClipData.newPlainText("dns_answer", textToCopy))
        onToast(appContext.getString(DesignR.string.copied))
    }

    private fun observeRuntimeState() {
        viewModelScope.launch {
            ClashRuntimeBus.clashRunning.collect { running ->
                if (!running) {
                    queryJob?.cancel()
                    _uiState.update { it.copy(clashRunning = false, isQuerying = false) }
                } else {
                    _uiState.update { it.copy(clashRunning = true) }
                }
            }
        }

        viewModelScope.launch {
            ClashRuntimeBus.events.collect { event ->
                when (event) {
                    is ClashRuntimeEvent.ClashStop,
                    is ClashRuntimeEvent.ServiceRecreated,
                    -> {
                        queryJob?.cancel()
                        _uiState.update { it.copy(clashRunning = false, isQuerying = false) }
                    }

                    else -> Unit
                }
            }
        }
    }

    /**
     * 对输入做轻度规整：去除首尾空白与末尾根域点；若粘贴的是完整 URL 则自动提取其中的主机名。
     */
    private fun extractDomainCandidate(raw: String): String {
        var text = raw.trim()
        val schemeSeparator = text.indexOf("://")
        if (schemeSeparator > 0) {
            text = text.substring(schemeSeparator + 3)
            val pathEnd = text.indexOfFirst { it == '/' || it == '?' || it == '#' }
            if (pathEnd >= 0) {
                text = text.substring(0, pathEnd)
            }
            val atIndex = text.lastIndexOf('@')
            if (atIndex >= 0) {
                text = text.substring(atIndex + 1)
            }
            if (!text.startsWith("[")) {
                val colonIndex = text.indexOf(':')
                if (colonIndex > 0) {
                    text = text.substring(0, colonIndex)
                }
            }
        }
        return text.trim().trimEnd('.')
    }

    /**
     * 基础域名格式校验：允许标准 FQDN 与带下划线的 SRV/HTTPS 记录名，拦截空白与非法字符。
     */
    private fun isValidDomainName(domain: String): Boolean {
        if (domain.isEmpty() || domain.length > MAX_DOMAIN_LENGTH) {
            return false
        }
        if (domain.any { it.isWhitespace() || it == '/' || it == ':' || it == '@' || it == '?' || it == '#' }) {
            return false
        }

        val labels = domain.split('.')
        for (label in labels) {
            if (label.isEmpty() || label.length > MAX_LABEL_LENGTH) {
                return false
            }
            if (label.first() == '-' || label.last() == '-') {
                return false
            }
            for (ch in label) {
                val allowed = (ch in 'a'..'z') ||
                    (ch in 'A'..'Z') ||
                    (ch in '0'..'9') ||
                    ch == '-' ||
                    ch == '_'
                if (!allowed) {
                    return false
                }
            }
        }
        return true
    }

    override fun onCleared() {
        queryJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val MAX_DOMAIN_LENGTH = 253
        const val MAX_LABEL_LENGTH = 63
    }
}
