package com.github.kr328.clash.design

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.design.compose.bridge.ComposeTabContentProvider
import com.github.kr328.clash.design.compose.components.LiquidModalHostState
import com.github.kr328.clash.design.compose.components.LiquidToastHostState
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.components.LocalLiquidToastHostState
import com.github.kr328.clash.design.compose.dialog.LiquidModalRegistry
import com.github.kr328.clash.design.compose.dialog.findActivity
import com.github.kr328.clash.design.compose.screen.main.MainShellScreen
import com.github.kr328.clash.design.compose.screen.main.MainUiState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.service.model.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 主界面单 Activity 4 页签主壳与首页设计实现（全量 Jetpack Compose + iOS 26 液态玻璃）：
 * - 在单一 `ComposeView` 与单一 `LiquidBackdropContainer` 中托管全部 4 个页签（通过
 *   [ComposeTabContentProvider] 解包内嵌的 Proxy / Profiles / Settings），确保底部悬浮液态玻璃导航栏
 *   可实时折射 4 个页签的动态像素且无跨树断裂；
 * - 完整保留 `MainActivity` 所需的全部公共方法、状态回调与 `toastAnchorView` 契约。
 */
class MainDesign(context: Context) : Design<MainDesign.Request>(context) {
    /**
     * 主界面的 4 个常驻导航页签，顺序与主壳 Pager 页面索引一致。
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
    data class LogsSummary(
        val isRecording: Boolean = false,
        val savedCount: Int = 0,
    )

    enum class Request {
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

    private var uiState by mutableStateOf(MainUiState())
    private var proxyTabView by mutableStateOf<View?>(null)
    private var profilesTabView by mutableStateOf<View?>(null)
    private var settingsTabView by mutableStateOf<View?>(null)

    private val modalHostState = LiquidModalHostState()
    private val toastHostState = LiquidToastHostState()

    /**
     * 当前选中的主导航页签。
     */
    var currentTab: MainTab = MainTab.Home
        private set

    /**
     * 切换到新页签时触发，便于 MainActivity 按需刷新代理/配置页数据。
     */
    var onTabSelected: ((MainTab) -> Unit)? = null

    /**
     * 重复点击当前已选中页签时触发，便于 MainActivity 通知对应子页签平滑滚回顶部。
     */
    var onTabReselected: ((MainTab) -> Unit)? = null

    // 底部 1px 不可见锚点视图：供带操作按钮的兼容 Snackbar 精准锚定在悬浮液态导航栏上方
    private val navAnchorBaseBottomPx: Int =
        (context.resources.displayMetrics.density * 82f).roundToInt()

    private val anchorView: View = View(context).apply {
        visibility = View.INVISIBLE
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            1,
            Gravity.BOTTOM,
        ).apply {
            bottomMargin = navAnchorBaseBottomPx
        }
    }

    private val composeView: ComposeView = ComposeView(context).apply {
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setContent {
            val uiStore = remember(context) { UiStore(context) }

            DisposableEffect(context, modalHostState, toastHostState) {
                val activity = context.findActivity()
                if (activity != null) {
                    LiquidModalRegistry.register(activity, modalHostState)
                }
                attachLiquidToastHost(toastHostState)
                onDispose {
                    if (activity != null) {
                        LiquidModalRegistry.unregister(activity, modalHostState)
                    }
                    detachLiquidToastHost(toastHostState)
                }
            }

            ClashLiquidTheme(uiStore = uiStore) {
                CompositionLocalProvider(
                    LocalLiquidModalHostState provides modalHostState,
                    LocalLiquidToastHostState provides toastHostState,
                ) {
                    MainShellScreen(
                        state = uiState,
                        proxyTab = { EmbeddedTabHost(proxyTabView) },
                        profilesTab = { EmbeddedTabHost(profilesTabView) },
                        settingsTab = { EmbeddedTabHost(settingsTabView) },
                        onHomeRequest = ::request,
                        onTabSelect = { tab -> selectTab(tab, smoothScroll = true) },
                        onTabReselect = ::onNavItemClicked,
                        modalHostState = modalHostState,
                        toastHostState = toastHostState,
                    )
                }
            }
        }
    }

    private val rootContainer: FrameLayout = FrameLayout(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        addView(composeView)
        addView(anchorView)

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val navBottom = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            ).bottom
            val lp = anchorView.layoutParams as? FrameLayout.LayoutParams
            val targetBottomMargin = navAnchorBaseBottomPx + navBottom
            if (lp != null && lp.bottomMargin != targetBottomMargin) {
                lp.bottomMargin = targetBottomMargin
                anchorView.layoutParams = lp
            }
            insets
        }
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ViewCompat.requestApplyInsets(v)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }

    override val root: View
        get() = rootContainer

    /**
     * 供页面 Snackbar 锚定在悬浮导航栏上方，避免提示条被底栏遮挡。
     */
    val toastAnchorView: View
        get() = anchorView

    /**
     * 将代理 / 配置 / 设置 3 个嵌入页签挂载到主壳：
     * 若子页签实现 [ComposeTabContentProvider]，直接解包合入主壳单树 Compose 渲染；否则通过 `AndroidView` 兜底。
     */
    fun attachTabViews(proxyRoot: View, profilesRoot: View, settingsRoot: View) {
        (proxyRoot.parent as? ViewGroup)?.removeView(proxyRoot)
        (profilesRoot.parent as? ViewGroup)?.removeView(profilesRoot)
        (settingsRoot.parent as? ViewGroup)?.removeView(settingsRoot)

        proxyTabView = proxyRoot
        profilesTabView = profilesRoot
        settingsTabView = settingsRoot
    }

    /**
     * 响应非首页页签的预见式返回手势进度：让当前页面跟手缩放并沿滑动方向轻微平移，底层壁纸保持稳定。
     */
    fun updateTabPredictiveBack(progress: Float, fromLeftEdge: Boolean) {
        val clamped = progress.coerceIn(0f, 1f)
        val cur = uiState
        uiState = cur.copy(
            predictiveBack = cur.predictiveBack.copy(
                active = true,
                progress = clamped,
                fromLeftEdge = fromLeftEdge,
            )
        )
    }

    /**
     * 用户中途取消侧滑返回手势时，将页面弹性恢复到原始比例与位置。
     */
    fun cancelTabPredictiveBack() {
        val cur = uiState
        uiState = cur.copy(
            predictiveBack = cur.predictiveBack.copy(
                active = false,
                progress = 0f,
            )
        )
    }

    /**
     * 完成非首页页签的预见式返回：复位缩放变换并平滑切换回首页页签。
     */
    fun commitTabPredictiveBackToHome() {
        val cur = uiState
        uiState = cur.copy(
            predictiveBack = cur.predictiveBack.copy(
                active = false,
                progress = 0f,
                snapResetToken = cur.predictiveBack.snapResetToken + 1,
            )
        )
        selectTab(MainTab.Home, smoothScroll = true)
    }

    /**
     * 切换当前展示的主导航页签，同步更新底部液态胶囊与 HorizontalPager 切换状态。
     */
    fun selectTab(tab: MainTab, smoothScroll: Boolean = true) {
        val changed = currentTab != tab
        currentTab = tab

        val cur = uiState
        val needsReset = cur.predictiveBack.active || cur.predictiveBack.progress != 0f
        uiState = cur.copy(
            currentTab = tab,
            tabTransitionSmooth = smoothScroll,
            tabSelectionToken = cur.tabSelectionToken + 1,
            predictiveBack = if (needsReset) {
                cur.predictiveBack.copy(
                    active = false,
                    progress = 0f,
                    snapResetToken = cur.predictiveBack.snapResetToken + 1,
                )
            } else {
                cur.predictiveBack
            },
        )

        if (changed) {
            onTabSelected?.invoke(tab)
        }
    }

    /**
     * 处理底部悬浮导航栏 4 项点击与重复点击（滚回顶部）事件。
     */
    fun onNavItemClicked(tab: MainTab) {
        if (tab == currentTab) {
            if (tab == MainTab.Home) {
                scrollToTop()
            }
            onTabReselected?.invoke(tab)
            return
        }

        selectTab(tab, smoothScroll = true)
    }

    suspend fun setProfileName(name: String?) {
        withContext(Dispatchers.Main) {
            val cur = uiState
            uiState = cur.copy(
                profileName = name,
                activeProfile = if (cur.activeProfile?.name != name) null else cur.activeProfile,
            )
        }
    }

    /**
     * 更新首页通栏“当前节点”卡片内容（支持在线/离线、直连模式及空态）。
     */
    suspend fun setCurrentNodeSummary(summary: CurrentNodeSummary) {
        withContext(Dispatchers.Main) {
            uiState = uiState.copy(nodeSummary = summary)
        }
    }

    /**
     * 更新首页通栏“配置订阅信息”卡片内容（含已用/总流量进度条、到期日及无流量回退显示）。
     */
    suspend fun setActiveProfile(profile: Profile?) {
        withContext(Dispatchers.Main) {
            uiState = uiState.copy(
                activeProfile = profile,
                profileName = profile?.name,
            )
        }
    }

    /**
     * 定时刷新首页配置卡片的“距上次更新时间”文案。
     */
    fun updateActiveProfileElapsed() {
        val cur = uiState
        uiState = cur.copy(elapsedRefreshTick = cur.elapsedRefreshTick + 1)
    }

    suspend fun setClashRunning(running: Boolean) {
        withContext(Dispatchers.Main) {
            val cur = uiState
            uiState = cur.copy(
                clashRunning = running,
                forwardedText = if (!running) 0L.trafficTotal() else cur.forwardedText,
            )
        }
    }

    suspend fun setForwarded(value: Long) {
        withContext(Dispatchers.Main) {
            uiState = uiState.copy(forwardedText = value.trafficTotal())
        }
    }

    suspend fun setMode(mode: TunnelState.Mode) {
        withContext(Dispatchers.Main) {
            val normalized = when (mode) {
                TunnelState.Mode.Direct,
                TunnelState.Mode.Global,
                TunnelState.Mode.Rule -> mode
                else -> TunnelState.Mode.Rule
            }
            uiState = uiState.copy(mode = normalized)
        }
    }

    /**
     * 更新首页外部资源（Providers）卡片的数量与可见状态。
     */
    suspend fun setProviderCount(count: Int) {
        withContext(Dispatchers.Main) {
            uiState = uiState.copy(providerCount = count.coerceAtLeast(0))
        }
    }

    /**
     * 更新首页通栏“日志”卡片的录制状态与已保存日志文件数量。
     */
    suspend fun setLogsSummary(summary: LogsSummary) {
        withContext(Dispatchers.Main) {
            uiState = uiState.copy(logsSummary = summary)
        }
    }

    /**
     * 将首页滚动区域平滑滚动回顶部。
     */
    fun scrollToTop() {
        val cur = uiState
        uiState = cur.copy(scrollToTopToken = cur.scrollToTopToken + 1)
    }

    /**
     * 兼容保留接口：Compose 单树 `LiquidBackdropContainer` 自动提供 `contentBackdrop`，无需外部 View 绑定。
     */
    @Suppress("UNUSED_PARAMETER")
    fun bindFloatingNavBlurBackdrop(backdropView: View?) = Unit

    /**
     * 兼容保留接口：`ClashLiquidTheme(uiStore)` 已自动订阅 `AppBackgroundManager` 实时刷新全量样式；
     * 此处不再反调 `notifyAppearanceChanged()` 以防与 `MainActivity.onGlobalBackgroundUpdated` 产生递归。
     */
    @Suppress("UNUSED_PARAMETER")
    fun refreshBackgroundStyle(uiStore: UiStore) = Unit

    init {
        // 同步挂载 Compose Toast 宿主，避免 init 或主壳刚建立时的无操作按钮提示落入旧 Snackbar 路径
        attachLiquidToastHost(toastHostState)
    }

    fun request(request: Request) {
        requests.trySend(request)
    }
}

@Composable
private fun EmbeddedTabHost(tabView: View?) {
    when (tabView) {
        null -> Unit
        is ComposeTabContentProvider -> key(tabView) {
            tabView.TabContent()
        }
        else -> key(tabView) {
            AndroidView(
                factory = {
                    (tabView.parent as? ViewGroup)?.removeView(tabView)
                    tabView
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
