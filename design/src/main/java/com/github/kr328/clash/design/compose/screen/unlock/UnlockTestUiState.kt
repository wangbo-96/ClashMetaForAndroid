package com.github.kr328.clash.design.compose.screen.unlock

import androidx.compose.runtime.Immutable
import com.github.kr328.clash.core.model.UnlockItem

/**
 * 流媒体解锁测试可选出口目标项。
 */
@Immutable
data class UnlockTestTargetOption(
    val proxyName: String?,   // null 表示“当前出口（按当前模式与分流规则）”
    val groupName: String?,   // 所属策略组名（当前出口为 null）
    val label: String,        // 显示标题
    val subtitle: String?,    // 协议类型或模式副标题
)

/**
 * 流媒体解锁测试页面不可变状态快照。
 */
@Immutable
data class UnlockTestUiState(
    val clashRunning: Boolean = false,
    val tunnelModeLabel: String = "",
    val currentExitNodeName: String = "",
    val selectedProxyName: String? = null,
    val selectedTargetLabel: String = "",
    val availableTargets: List<UnlockTestTargetOption> = emptyList(),
    val items: List<UnlockItem> = UnlockItem.defaultItems(),
    val isCheckingAll: Boolean = false,
    val loadingServiceIds: Set<String> = emptySet(),
    val lastError: String? = null,
)

/**
 * 流媒体解锁测试页面交互动作回调集合。
 */
@Immutable
data class UnlockTestScreenActions(
    val onBack: () -> Unit,
    val onStartCheckAll: () -> Unit,
    val onCancelCheck: () -> Unit,
    val onCheckSingle: (serviceId: String) -> Unit,
    val onSelectTarget: (proxyName: String?) -> Unit,
    val onRefreshTargets: () -> Unit,
)
