package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.core.model.Proxy
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.screen.proxy.ProxyGroupPageUiState
import com.github.kr328.clash.design.compose.screen.proxy.ProxyScreen
import com.github.kr328.clash.design.compose.screen.proxy.ProxyScreenActions
import com.github.kr328.clash.design.compose.screen.proxy.ProxyUiState
import com.github.kr328.clash.design.compose.screen.proxy.snapshotProxyNodes
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ToastDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 代理策略组与节点管理界面设计（Jetpack Compose + iOS 26 Liquid Glass）：
 * - 完整保留 `ProxyDesign` 公共 API，兼容主壳内嵌 (`embeddedInMain = true`) 与独立 `ProxyActivity` 模式；
 * - 策略组页签使用 `LiquidGlassGroupTabBar` 1:1 跟随 `HorizontalPager`，节点网格采用零离屏绘制的 `ProxyNodeCard` 保障 120Hz 流畅滚动。
 */
class ProxyDesign(
    context: Context,
    overrideMode: TunnelState.Mode?,
    groupNames: List<String>,
    private val uiStore: UiStore,
    val embeddedInMain: Boolean = false,
) : Design<ProxyDesign.Request>(context) {
    sealed class Request {
        object ReloadAll : Request()
        object ReLaunch : Request()

        data class PatchMode(val mode: TunnelState.Mode?) : Request()
        data class Reload(val index: Int) : Request()
        data class Select(val index: Int, val name: String) : Request()
        data class UrlTest(val index: Int) : Request()
    }

    private data class GroupRawSnapshot(
        val proxies: List<Proxy>,
        val selectable: Boolean,
        val parent: ProxyState,
        val links: Map<String, ProxyState>,
    )

    private var rebindGeneration: Long = 0L
    private var currentGroupIndex: Int = 0
    private var groupSnapshots: Array<GroupRawSnapshot?> = emptyArray()

    private var uiState by mutableStateOf(
        ProxyUiState(
            embeddedInMain = embeddedInMain,
            overrideMode = overrideMode,
            proxyLine = uiStore.proxyLine,
            proxySort = uiStore.proxySort,
            excludeNotSelectable = uiStore.proxyExcludeNotSelectable,
        )
    )

    private val screenActions = ProxyScreenActions(
        onBackClick = { context.navigateBack() },
        onSelectNode = { groupIndex, proxyName ->
            requests.trySend(Request.Select(groupIndex, proxyName))
        },
        onUrlTest = { groupIndex ->
            requestUrlTestingAt(groupIndex)
        },
        onGroupSelected = { groupIndex, groupName ->
            currentGroupIndex = groupIndex
            if (uiStore.proxyLastGroup != groupName) {
                uiStore.proxyLastGroup = groupName
            }
        },
        onToggleExcludeNotSelectable = { exclude ->
            uiStore.proxyExcludeNotSelectable = exclude
            uiState = uiState.copy(excludeNotSelectable = exclude)
            requests.trySend(Request.ReLaunch)
        },
        onSelectOverrideMode = { mode ->
            uiState = uiState.copy(overrideMode = mode)
            requests.trySend(Request.PatchMode(mode))
        },
        onSelectProxyLine = { line ->
            val safeLine = line.coerceIn(1, 3)
            uiStore.proxyLine = safeLine
            uiState = uiState.copy(proxyLine = safeLine)
            requests.trySend(Request.ReloadAll)
        },
        onSelectProxySort = { sort ->
            uiStore.proxySort = sort
            uiState = uiState.copy(proxySort = sort)
            requests.trySend(Request.ReloadAll)
        },
    )

    /**
     * 当前是否处于服务未启动的离线预览/预选模式。
     */
    var isOfflineMode: Boolean = false
        private set

    override val root: View = createComposeRoot(
        embeddedInMain = embeddedInMain,
        frostedForTextPage = false,
    ) { _, _ ->
        ProxyScreen(
            state = uiState,
            actions = screenActions,
        )
    }

    suspend fun updateGroup(
        position: Int,
        proxies: List<Proxy>,
        selectable: Boolean,
        parent: ProxyState,
        links: Map<String, ProxyState>,
    ) {
        val generationAtStart = rebindGeneration
        val nodes = withContext(Dispatchers.Default) {
            snapshotProxyNodes(proxies, parent, links)
        }

        withContext(Dispatchers.Main.immediate) {
            if (generationAtStart != rebindGeneration) return@withContext
            val currentPages = uiState.pages
            if (position !in currentPages.indices) return@withContext

            if (position in groupSnapshots.indices) {
                groupSnapshots[position] = GroupRawSnapshot(
                    proxies = proxies,
                    selectable = selectable,
                    parent = parent,
                    links = links,
                )
            }

            val updatedPages = currentPages.toMutableList()
            updatedPages[position] = updatedPages[position].copy(
                selectable = selectable,
                urlTesting = false,
                nodes = nodes,
            )
            uiState = uiState.copy(pages = updatedPages)
        }
    }

    /**
     * 在测速异常未能走到 [updateGroup] 时主动恢复顶部测速按钮状态。
     */
    suspend fun finishUrlTesting(position: Int) {
        withContext(Dispatchers.Main.immediate) {
            val currentPages = uiState.pages
            if (position !in currentPages.indices) return@withContext
            if (!currentPages[position].urlTesting) return@withContext

            val updatedPages = currentPages.toMutableList()
            updatedPages[position] = updatedPages[position].copy(urlTesting = false)
            uiState = uiState.copy(pages = updatedPages)
        }
    }

    /**
     * 当宿主 Activity 原地更新 [ProxyState.now] 后，重新快照各分组选中态与嵌套子组副标题，触发最小化重组。
     */
    suspend fun requestRedrawVisible() {
        val generationAtStart = rebindGeneration
        val snapshotsCopy = withContext(Dispatchers.Main.immediate) {
            groupSnapshots.copyOf()
        }
        val rebuiltNodes = withContext(Dispatchers.Default) {
            snapshotsCopy.map { snap ->
                snap?.let { snapshotProxyNodes(it.proxies, it.parent, it.links) }
            }
        }

        withContext(Dispatchers.Main.immediate) {
            if (generationAtStart != rebindGeneration) return@withContext
            val currentPages = uiState.pages
            if (currentPages.isEmpty()) return@withContext

            var changed = false
            val updatedPages = currentPages.toMutableList()
            for (index in currentPages.indices) {
                val nodes = rebuiltNodes.getOrNull(index) ?: continue
                if (updatedPages[index].nodes != nodes) {
                    updatedPages[index] = updatedPages[index].copy(nodes = nodes)
                    changed = true
                }
            }
            if (changed) {
                uiState = uiState.copy(pages = updatedPages)
            }
        }
    }

    suspend fun showModeSwitchTips() {
        showToast(R.string.mode_switch_tips, ToastDuration.Long)
    }

    /**
     * 原地重建策略组标签栏与页面列表，无需重建 Activity。
     */
    fun rebindGroups(overrideMode: TunnelState.Mode?, groupNames: List<String>) {
        rebindGeneration += 1L
        val safeNames = groupNames.toList()
        val initialPosition = if (safeNames.isEmpty()) {
            0
        } else {
            safeNames.indexOf(uiStore.proxyLastGroup).coerceAtLeast(0)
        }

        currentGroupIndex = initialPosition
        groupSnapshots = arrayOfNulls(safeNames.size)

        uiState = uiState.copy(
            overrideMode = overrideMode,
            groupNames = safeNames,
            initialGroupIndex = initialPosition,
            pages = safeNames.map { name -> ProxyGroupPageUiState(groupName = name) },
            proxyLine = uiStore.proxyLine.coerceIn(1, 3),
            proxySort = uiStore.proxySort,
            excludeNotSelectable = uiStore.proxyExcludeNotSelectable,
            rebindGeneration = rebindGeneration,
        )
    }

    /**
     * 仅同步右上角菜单里的覆写模式勾选态，不重建策略组视图。
     */
    fun updateOverrideMode(overrideMode: TunnelState.Mode?) {
        if (uiState.overrideMode == overrideMode) return
        uiState = uiState.copy(overrideMode = overrideMode)
    }

    /**
     * 同步离线/在线显示状态；离线时仅显示轻提示胶囊，不影响节点点击与延迟测速。
     */
    fun setOfflineMode(offline: Boolean) {
        isOfflineMode = offline
        if (uiState.isOfflineMode != offline) {
            uiState = uiState.copy(isOfflineMode = offline)
        }
    }

    /**
     * 兼容旧版背景更新钩子：Compose 树已通过 `ClashLiquidTheme(uiStore)` 自动响应背景与主题变更。
     */
    fun refreshBackgroundStyle() {
        val latestLine = uiStore.proxyLine.coerceIn(1, 3)
        val latestSort = uiStore.proxySort
        val latestExclude = uiStore.proxyExcludeNotSelectable
        if (uiState.proxyLine != latestLine ||
            uiState.proxySort != latestSort ||
            uiState.excludeNotSelectable != latestExclude
        ) {
            uiState = uiState.copy(
                proxyLine = latestLine,
                proxySort = latestSort,
                excludeNotSelectable = latestExclude,
            )
        }
    }

    /**
     * 将当前正在浏览的策略组节点列表平滑滚动回顶部。
     */
    fun scrollToTop() {
        if (uiState.groupNames.isEmpty()) return
        uiState = uiState.copy(scrollToTopToken = uiState.scrollToTopToken + 1)
    }

    fun requestUrlTesting() {
        requestUrlTestingAt(currentGroupIndex)
    }

    private fun requestUrlTestingAt(groupIndex: Int) {
        val currentPages = uiState.pages
        if (groupIndex !in currentPages.indices) return
        if (currentPages[groupIndex].urlTesting) return

        val updatedPages = currentPages.toMutableList()
        updatedPages[groupIndex] = updatedPages[groupIndex].copy(urlTesting = true)
        uiState = uiState.copy(pages = updatedPages)

        requests.trySend(Request.UrlTest(groupIndex))
    }

    init {
        rebindGroups(overrideMode, groupNames)
    }
}
