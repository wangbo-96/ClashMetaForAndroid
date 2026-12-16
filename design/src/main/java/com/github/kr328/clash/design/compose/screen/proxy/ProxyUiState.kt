package com.github.kr328.clash.design.compose.screen.proxy

import androidx.compose.runtime.Immutable
import com.github.kr328.clash.core.model.Proxy
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.model.ProxyState

/**
 * 单个代理节点/子策略组的不可变展示模型（供 120Hz `LazyVerticalGrid` 稳定跳过重组）。
 */
@Immutable
data class ProxyNodeUiModel(
    val stableKey: String,
    val name: String,
    val title: String,
    val subtitle: String,
    val delayMs: Int,
    val selected: Boolean,
    val proxyType: String = "",
    val isGroup: Boolean = false,
) {
    /**
     * 判断是否为内置虚拟节点（DIRECT / REJECT / PASS / Compatible），此类节点不参与常规测速超时判定。
     */
    val isBuiltInVirtual: Boolean
        get() = proxyType.equals("Direct", ignoreCase = true) ||
            proxyType.equals("Reject", ignoreCase = true) ||
            proxyType.equals("RejectDrop", ignoreCase = true) ||
            proxyType.equals("Pass", ignoreCase = true) ||
            proxyType.equals("Compatible", ignoreCase = true) ||
            name.equals("DIRECT", ignoreCase = true) ||
            name.equals("REJECT", ignoreCase = true) ||
            name.equals("PASS", ignoreCase = true)

    /**
     * 是否为普通可测速实体节点（排除子策略组与内置虚拟节点）。
     */
    val isTestableLeaf: Boolean
        get() = !isGroup && !isBuiltInVirtual

    /**
     * 当前节点是否持有有效延迟读数（1..32767 ms）。
     */
    val hasValidDelay: Boolean
        get() = delayMs in 1..Short.MAX_VALUE
}

/**
 * 单个策略组页签的不可变页面状态。
 */
@Immutable
data class ProxyGroupPageUiState(
    val groupName: String,
    val groupType: String = "",
    val selectable: Boolean = false,
    val urlTesting: Boolean = false,
    val nodes: List<ProxyNodeUiModel> = emptyList(),
    val tested: Boolean = false,
    val selectedNodeName: String? = null,
    val fixedNodeName: String? = null,
)

/**
 * 代理界面的完整不可变 UI 状态（兼容 `embeddedInMain = true` 与独立 `ProxyActivity` 模式）。
 */
@Immutable
data class ProxyUiState(
    val embeddedInMain: Boolean = false,
    val isOfflineMode: Boolean = false,
    val overrideMode: TunnelState.Mode? = null,
    val groupNames: List<String> = emptyList(),
    val initialGroupIndex: Int = 0,
    val pages: List<ProxyGroupPageUiState> = emptyList(),
    val proxyLine: Int = 2,
    val proxySort: ProxySort = ProxySort.Default,
    val excludeNotSelectable: Boolean = false,
    val rebindGeneration: Long = 0L,
    val scrollToTopToken: Int = 0,
    val hideTimeoutNodes: Boolean = false,
    val testedGroups: Set<String> = emptySet(),
    val targetGroupName: String? = null,
    val targetGroupToken: Int = 0,
)

/**
 * 代理界面的全部交互回调集合（供 `ProxyDesign` 桥接与 Phase 6 `NavHost` ViewModel 共用）。
 */
@Immutable
data class ProxyScreenActions(
    val onBackClick: () -> Unit,
    val onSelectNode: (groupIndex: Int, proxyName: String) -> Unit,
    val onUrlTest: (groupIndex: Int) -> Unit,
    val onGroupSelected: (groupIndex: Int, groupName: String) -> Unit,
    val onToggleExcludeNotSelectable: (Boolean) -> Unit,
    val onSelectOverrideMode: (TunnelState.Mode?) -> Unit,
    val onSelectProxyLine: (Int) -> Unit,
    val onSelectProxySort: (ProxySort) -> Unit,
    val onToggleHideTimeoutNodes: (Boolean) -> Unit = {},
    val onOpenProfiles: (() -> Unit)? = null,
    val onUnlockTestNode: ((proxyName: String) -> Unit)? = null,
    val onOpenUnlockTest: (() -> Unit)? = null,
    val onClearFixedNode: (groupIndex: Int) -> Unit = {},
)

/**
 * 将原始 [Proxy] 列表与当前策略组/子策略组实时选中状态快照为不可变 [ProxyNodeUiModel] 列表；
 * 自动为极少数畸形配置中的同名节点补齐去重稳定键，防止 `LazyVerticalGrid` 抛重键异常。
 */
fun snapshotProxyNodes(
    proxies: List<Proxy>,
    parent: ProxyState,
    links: Map<String, ProxyState>,
): List<ProxyNodeUiModel> {
    if (proxies.isEmpty()) return emptyList()

    val parentNow = parent.now
    val seenCounts = HashMap<String, Int>(proxies.size)
    return ArrayList<ProxyNodeUiModel>(proxies.size).apply {
        for (proxy in proxies) {
            val occurrence = seenCounts[proxy.name] ?: 0
            seenCounts[proxy.name] = occurrence + 1
            val stableKey = if (occurrence == 0) proxy.name else "${proxy.name}#$occurrence"

            val title: String
            val subtitle: String
            if (proxy.isGroup) {
                title = proxy.name
                val link = links[proxy.name]
                subtitle = if (link == null) {
                    proxy.type
                } else {
                    "${proxy.type}(${link.now.ifEmpty { "*" }})"
                }
            } else {
                title = proxy.title
                subtitle = proxy.subtitle
            }

            add(
                ProxyNodeUiModel(
                    stableKey = stableKey,
                    name = proxy.name,
                    title = title,
                    subtitle = subtitle,
                    delayMs = proxy.delay,
                    selected = proxy.name == parentNow,
                    proxyType = proxy.type,
                    isGroup = proxy.isGroup,
                )
            )
        }
    }
}
