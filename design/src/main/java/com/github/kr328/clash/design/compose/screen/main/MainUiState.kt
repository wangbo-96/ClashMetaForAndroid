package com.github.kr328.clash.design.compose.screen.main

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.util.trafficDownload
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.core.util.trafficUpload
import com.github.kr328.clash.service.model.Profile
import java.util.UUID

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
 * 核心代理服务的启停过渡状态，用于在点击首页核心开关大卡后提供即时反馈并防止重复触发。
 */
enum class ClashTransitionState {
    Idle,
    Starting,
    Stopping,
}

/**
 * 首页 1Hz 独立流量快照（通过独立 StateFlow 下发，避免每秒刷新带动主壳与其他卡片重组）：
 * - [totalText] 为本次运行累计转发总流量；
 * - [uploadText] 与 [downloadText] 为当前实时上行 / 下行速率（带 `/s` 后缀）。
 */
@Immutable
data class HomeTrafficSnapshot(
    val totalText: String = 0L.trafficTotal(),
    val uploadText: String = "${0L.trafficUpload()}/s",
    val downloadText: String = "${0L.trafficDownload()}/s",
)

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
    OpenConnections,
    OpenRules,
    OpenUnlockTest,
}

/**
 * 非首页页签的预见式返回手势变换状态（保留用于旧调用方兼容）。
 */
@Immutable
data class TabPredictiveBackState(
    val active: Boolean = false,
    val progress: Float = 0f,
    val fromLeftEdge: Boolean = true,
    val snapResetToken: Int = 0,
)

/**
 * 60-120Hz 预见式返回手势轻量化控制器：
 * 与 [MainUiState] 完全解耦，拖拽进度直接由 `graphicsLayer` 在绘制阶段读取，
 * 避免每帧刷新触发 `MainShellScreen` 整壳重组。
 */
@Stable
class TabPredictiveBackController {
    var active by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var fromLeftEdge by mutableStateOf(true)
        private set
    var snapResetToken by mutableIntStateOf(0)
        private set
    var cancelToken by mutableIntStateOf(0)
        private set
    var cancelStartProgress: Float = 0f
        private set

    fun update(progress: Float, fromLeftEdge: Boolean) {
        this.active = true
        this.fromLeftEdge = fromLeftEdge
        this.progress = progress.coerceIn(0f, 1f)
    }

    fun cancel() {
        this.cancelStartProgress = if (this.active) this.progress else 0f
        this.active = false
        this.progress = 0f
        this.cancelToken += 1
    }

    fun snapReset() {
        this.cancelStartProgress = 0f
        this.active = false
        this.progress = 0f
        this.snapResetToken += 1
    }
}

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
    val transitionState: ClashTransitionState = ClashTransitionState.Idle,
    val updatingProfileUuids: Set<UUID> = emptySet(),
)
