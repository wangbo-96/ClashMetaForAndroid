package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.dialog.showLiquidCustomModal
import com.github.kr328.clash.design.compose.screen.settings.AboutDialogSurface
import com.github.kr328.clash.design.compose.screen.settings.SettingsScreen
import com.github.kr328.clash.design.compose.screen.settings.SettingsUiState
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.getPixels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设置入口界面设计（全量 Jetpack Compose + iOS 26 液态玻璃），支持独立 `SettingsActivity` 与主壳内嵌两种模式：
 * - `embeddedInMain = true` 时返回轻量 [com.github.kr328.clash.design.compose.bridge.ComposeTabMarkerView]，
 *   无缝合入 `MainDesign` 单树 Compose 渲染并共享 `contentBackdrop` 与模态宿主；
 * - 顶部展示实时背景缩略图预览卡，下方承接双分组液态玻璃卡片与右侧实时状态摘要。
 */
class SettingsDesign(
    context: Context,
    val embeddedInMain: Boolean = false,
) : Design<SettingsDesign.Request>(context) {
    enum class Request {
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
     * 兼容保留属性（过渡期供 `design_settings.xml` DataBinding 编译引用，Phase 5 移除 XML 后一并清理）。
     */
    val bottomClearance: Float = if (embeddedInMain) {
        context.getPixels(R.dimen.main_bottom_nav_clearance).toFloat()
    } else {
        0f
    }

    private var uiState by mutableStateOf(
        run {
            val initialStore = UiStore(context)
            SettingsUiState(
                embeddedInMain = embeddedInMain,
                darkMode = initialStore.darkMode,
                vpnEnabled = initialStore.enableVpn,
            )
        }
    )

    override val root: View = createComposeRoot(
        embeddedInMain = embeddedInMain,
        frostedForTextPage = false,
    ) { _, _ ->
        SettingsScreen(
            state = uiState,
            onRequest = ::request,
            onBackClick = if (embeddedInMain) null else ({ context.navigateBack() }),
        )
    }

    /**
     * 更新“检查更新”行的右侧状态文案（例如正在检查 / 已是最新 / 发现新版本）。
     */
    suspend fun setUpdateSummary(summary: String?) {
        withContext(Dispatchers.Main) {
            uiState = if (summary.isNullOrBlank()) {
                uiState.copy(updateSummary = null, showUpdateSummary = false)
            } else {
                uiState.copy(updateSummary = summary, showUpdateSummary = true)
            }
        }
    }

    /**
     * 设置“关于”行的右侧应用版本号文案（例如 v2.11.38）。
     */
    suspend fun setAppVersion(versionName: String?) {
        withContext(Dispatchers.Main) {
            val trimmed = versionName?.trim().orEmpty()
            val formatted = when {
                trimmed.isEmpty() -> null
                trimmed.startsWith("v", ignoreCase = true) -> trimmed
                else -> "v$trimmed"
            }
            uiState = uiState.copy(appVersion = formatted)
        }
    }

    /**
     * 刷新应用暗黑模式与网络 VPN/代理模式实时状态摘要（背景与日夜文案由 `ClashLiquidTheme` 自动响应）。
     */
    fun refreshSummary(
        uiStore: UiStore,
        vpnEnabled: Boolean = uiStore.enableVpn,
    ) {
        uiState = uiState.copy(
            darkMode = uiStore.darkMode,
            vpnEnabled = vpnEnabled,
        )
    }

    /**
     * 弹出液态玻璃应用与内核版本关于对话框。
     */
    suspend fun showAbout(versionName: String) {
        context.showLiquidCustomModal(defaultResult = Unit) { backdrop, finish ->
            AboutDialogSurface(
                versionName = versionName,
                onClose = { finish(Unit) },
                backdrop = backdrop,
            )
        }
    }

    /**
     * 刷新设置页状态摘要（背景与卡片玻璃色板由 `ClashLiquidTheme` 自动监听 `AppBackgroundManager` 响应，
     * 此处不再反调 `notifyAppearanceChanged()` 以免与 `onGlobalBackgroundUpdated` 递归）。
     */
    fun refreshBackgroundStyle(uiStore: UiStore) {
        refreshSummary(uiStore)
    }

    /**
     * 将设置页滚动区域平滑滚动回顶部。
     */
    fun scrollToTop() {
        val cur = uiState
        uiState = cur.copy(scrollToTopToken = cur.scrollToTopToken + 1)
    }

    fun request(request: Request) {
        requests.trySend(request)
    }
}
