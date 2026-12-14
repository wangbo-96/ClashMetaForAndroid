package com.github.kr328.clash.design.compose.screen.main

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.service.model.Profile

/**
 * 主界面的 4 个常驻导航页签，顺序与主壳 HorizontalPager 页面索引一致。
 */
enum class MainTab {
    Home,
    Proxy,
    Profiles,
    Settings,
}

/**
 * 首页通栏“当前节点”卡片展示所需摘要信息。
 */
@Immutable
data class CurrentNodeSummary(
    val nodeName: String? = null,
    val groupName: String? = null,
    val protocolType: String? = null,
    val delayMs: Int? = null,
    val isOffline: Boolean = true,
    val isDirectMode: Boolean = false,
)

/**
 * 首页通栏“日志”卡片展示所需摘要信息。
 */
@Immutable
data class LogsSummary(
    val isRecording: Boolean = false,
    val savedCount: Int = 0,
)

/**
 * 首页页签用户交互动作。
 */
enum class MainHomeRequest {
    ToggleStatus,
    OpenProxy,
    OpenProfiles,
    OpenProviders,
    OpenLogs,
    OpenSettings,
    SwitchModeRule,
    SwitchModeGlobal,
    SwitchModeDirect,
}

/**
 * 非首页页签的预见式返回手势变换状态（用于驱动 `HorizontalPager` 跟手缩放、平移与回弹恢复）。
 */
@Immutable
data class TabPredictiveBackState(
    val active: Boolean = false,
    val progress: Float = 0f,
    val fromLeftEdge: Boolean = true,
    val snapResetToken: Int = 0,
)

/**
 * 主界面单 Activity 4 页签主壳与首页状态快照（供 `MainShellScreen` 与 `HomeTabScreen` 消费）。
 */
@Stable
data class MainUiState(
    val currentTab: MainTab = MainTab.Home,
    val tabTransitionSmooth: Boolean = true,
    val tabSelectionToken: Int = 0,
    val clashRunning: Boolean = false,
    val forwardedText: String = 0L.trafficTotal(),
    val mode: TunnelState.Mode = TunnelState.Mode.Rule,
    val profileName: String? = null,
    val activeProfile: Profile? = null,
    val elapsedRefreshTick: Int = 0,
    val nodeSummary: CurrentNodeSummary = CurrentNodeSummary(),
    val providerCount: Int = 0,
    val logsSummary: LogsSummary = LogsSummary(),
    val scrollToTopToken: Int = 0,
    val predictiveBack: TabPredictiveBackState = TabPredictiveBackState(),
)
