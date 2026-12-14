package com.github.kr328.clash.design.compose.screen.settings

import androidx.compose.runtime.Immutable
import com.github.kr328.clash.design.model.DarkMode

/**
 * 设置页用户点击动作枚举。
 */
enum class SettingsRequest {
    StartBackground,
    StartApp,
    StartNetwork,
    StartOverride,
    StartMetaFeature,
    StartHelp,
    CheckUpdate,
    StartAbout,
}

/**
 * 设置入口页面状态快照（供 `SettingsScreen` 渲染）：
 * 背景枚举、暗黑状态与自定义图片版本号直接响应 `ClashLiquidTheme` 实时上下文，
 * 此处承载应用暗黑策略选项、网络 VPN/代理模式、检查更新文案与版本号摘要。
 */
@Immutable
data class SettingsUiState(
    val embeddedInMain: Boolean = false,
    val darkMode: DarkMode = DarkMode.Auto,
    val vpnEnabled: Boolean = true,
    val updateSummary: String? = null,
    val showUpdateSummary: Boolean = true,
    val appVersion: String? = null,
    val scrollToTopToken: Int = 0,
)
