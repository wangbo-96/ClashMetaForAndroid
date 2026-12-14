package com.github.kr328.clash.design

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.widget.Toast
import androidx.viewpager2.widget.ViewPager2
import com.github.kr328.clash.core.model.Proxy
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.adapter.ProxyAdapter
import com.github.kr328.clash.design.adapter.ProxyPageAdapter
import com.github.kr328.clash.design.component.ProxyMenu
import com.github.kr328.clash.design.component.ProxyViewConfig
import com.github.kr328.clash.design.databinding.DesignProxyBinding
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.ProxyState
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.applyEmbedded
import com.github.kr328.clash.design.util.applyFrom
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.root
import com.google.android.material.tabs.TabLayoutMediator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 代理策略组与节点管理界面设计，支持独立 ProxyActivity 与主壳内嵌两种模式。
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

    private val binding = DesignProxyBinding
        .inflate(context.layoutInflater, context.root, false)

    private val colorWindowBackground = context.resolveThemedColor(android.R.attr.windowBackground)
    private val colorCardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    private var config = ProxyViewConfig(context, uiStore.proxyLine)
    private val bottomClearance = if (embeddedInMain) {
        context.getPixels(R.dimen.main_bottom_nav_clearance)
    } else {
        0
    }

    private var currentOverrideMode: TunnelState.Mode? = overrideMode
    private var currentGroupNames: List<String> = emptyList()
    private var menu: ProxyMenu? = null
    private var tabLayoutMediator: TabLayoutMediator? = null
    private var isRebinding: Boolean = false

    /**
     * 当前是否处于服务未启动的离线预览/预选模式。
     */
    var isOfflineMode: Boolean = false
        private set

    private val adapter: ProxyPageAdapter?
        get() = binding.pagesView.adapter as? ProxyPageAdapter

    private var horizontalScrolling = false
    private val verticalBottomScrolled: Boolean
        get() = adapter?.states?.getOrNull(binding.pagesView.currentItem)?.bottom ?: false
    private var urlTesting: Boolean
        get() = adapter?.states?.getOrNull(binding.pagesView.currentItem)?.urlTesting ?: false
        set(value) {
            adapter?.states?.getOrNull(binding.pagesView.currentItem)?.urlTesting = value
        }

    override val root: View = binding.root

    suspend fun updateGroup(
        position: Int,
        proxies: List<Proxy>,
        selectable: Boolean,
        parent: ProxyState,
        links: Map<String, ProxyState>
    ) {
        val targetAdapter = adapter ?: return
        if (position !in targetAdapter.states.indices) return

        targetAdapter.updateAdapter(position, proxies, selectable, parent, links)

        withContext(Dispatchers.Main) {
            if (adapter !== targetAdapter) return@withContext
            targetAdapter.states.getOrNull(position)?.urlTesting = false
            updateUrlTestButtonStatus()
        }
    }

    /**
     * 在测速异常未能走到 updateGroup 时主动恢复顶部测速按钮状态。
     */
    suspend fun finishUrlTesting(position: Int) {
        withContext(Dispatchers.Main) {
            adapter?.states?.getOrNull(position)?.urlTesting = false
            updateUrlTestButtonStatus()
        }
    }

    suspend fun requestRedrawVisible() {
        withContext(Dispatchers.Main) {
            adapter?.requestRedrawVisible()
        }
    }

    suspend fun showModeSwitchTips() {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, R.string.mode_switch_tips, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * 原地重建策略组标签栏、页面适配器与右上角菜单，无需销毁重建整个 Activity。
     * 适用于切换配置文件、启停切换、或切换“隐藏不可选组”后策略组列表发生变化的场景。
     */
    fun rebindGroups(overrideMode: TunnelState.Mode?, groupNames: List<String>) {
        currentOverrideMode = overrideMode
        menu?.dismiss()
        menu = null

        currentGroupNames = groupNames
        horizontalScrolling = false

        // 先安全解绑旧的 TabLayoutMediator 并清空旧标签，防止重复绑定导致崩溃或标签残影
        tabLayoutMediator?.detach()
        tabLayoutMediator = null
        binding.tabLayoutView.removeAllTabs()

        if (groupNames.isEmpty()) {
            binding.pagesView.adapter = null

            binding.emptyView.visibility = View.VISIBLE
            binding.urlTestView.visibility = View.GONE
            binding.urlTestProgressView.visibility = View.GONE
            binding.tabLayoutView.visibility = View.GONE
            binding.elevationView.visibility = View.GONE
            binding.pagesView.visibility = View.GONE
            binding.urlTestFloatView.visibility = View.GONE
            return
        }

        binding.emptyView.visibility = View.GONE
        binding.tabLayoutView.visibility = View.VISIBLE
        binding.elevationView.visibility = View.VISIBLE
        binding.pagesView.visibility = View.VISIBLE

        val initialPosition = groupNames.indexOf(uiStore.proxyLastGroup)
        val newAdapter = ProxyPageAdapter(
            surface = surface,
            config = config,
            adapters = List(groupNames.size) { index ->
                ProxyAdapter(config) { name ->
                    requests.trySend(Request.Select(index, name))
                }
            },
            extraBottomPadding = bottomClearance,
        ) { pageIndex ->
            if (pageIndex == binding.pagesView.currentItem) {
                updateUrlTestButtonStatus()
            }
        }

        isRebinding = true
        try {
            binding.pagesView.adapter = newAdapter
            tabLayoutMediator = TabLayoutMediator(binding.tabLayoutView, binding.pagesView) { tab, index ->
                tab.text = currentGroupNames.getOrNull(index).orEmpty()
            }.also {
                it.attach()
            }
        } finally {
            isRebinding = false
        }

        if (initialPosition > 0) {
            binding.pagesView.post {
                if (binding.pagesView.adapter === newAdapter && initialPosition < currentGroupNames.size) {
                    binding.pagesView.setCurrentItem(initialPosition, false)
                }
            }
        }

        updateUrlTestButtonStatus()
    }

    /**
     * 仅同步右上角菜单里的覆写模式勾选态，不重建策略组视图。
     */
    fun updateOverrideMode(overrideMode: TunnelState.Mode?) {
        if (currentOverrideMode == overrideMode) return
        currentOverrideMode = overrideMode
        menu?.dismiss()
        menu = null
    }

    /**
     * 同步离线/在线显示状态；离线时仅显示轻提示徽章，不影响节点点击与延迟测速。
     */
    fun setOfflineMode(offline: Boolean) {
        isOfflineMode = offline
        binding.offlineBadgeView.visibility = if (offline) View.VISIBLE else View.GONE
    }

    /**
     * 刷新代理页顶栏、策略组标签栏与所有可见节点卡片的柔光玻璃样式。
     */
    fun refreshBackgroundStyle() {
        config.refreshBackground(uiStore)
        binding.activityBarLayout.refreshBackgroundStyle()

        val appBackground = config.background
        val isNight = config.isNight
        if (!appBackground.isCustomVisual) {
            binding.tabLayoutView.alpha = 0.98f
            binding.tabLayoutView.setBackgroundColor(colorWindowBackground)
            binding.elevationView.setBackgroundColor(colorCardBorder)
        } else {
            binding.tabLayoutView.alpha = 1f
            binding.tabLayoutView.setBackgroundColor(Color.TRANSPARENT)
            binding.elevationView.setBackgroundColor(
                if (isNight) Color.argb(30, 255, 255, 255) else Color.argb(46, 0, 0, 0)
            )
        }

        adapter?.requestRedrawVisible()
    }

    /**
     * 将当前正在浏览的策略组节点列表平滑滚动回顶部。
     */
    fun scrollToTop() {
        val currentAdapter = adapter ?: return
        if (currentGroupNames.isEmpty()) return
        currentAdapter.scrollToTop(binding.pagesView.currentItem)
    }

    init {
        binding.self = this

        if (embeddedInMain) {
            binding.activityBarLayout.applyEmbedded(context.getString(R.string.proxy))
            // 主壳已有底部悬浮导航栏，隐藏右下角重复悬浮测速球，统一使用顶部栏右侧闪电按钮
            binding.urlTestFloatContainer.visibility = View.GONE
            binding.urlTestFloatView.visibility = View.GONE
        } else {
            binding.activityBarLayout.applyFrom(context)
            binding.urlTestFloatView.supportImageTintList = ColorStateList.valueOf(
                context.resolveThemedColor(com.google.android.material.R.attr.colorOnPrimary)
            )
        }

        binding.menuView.setOnClickListener {
            obtainMenu().show()
        }

        // 只注册一次翻页回调，rebindGroups 原地重建时共用此监听避免重复叠加
        binding.pagesView.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrollStateChanged(state: Int) {
                horizontalScrolling = state != ViewPager2.SCROLL_STATE_IDLE

                updateUrlTestButtonStatus()
            }

            override fun onPageSelected(position: Int) {
                if (!isRebinding) {
                    currentGroupNames.getOrNull(position)?.let {
                        uiStore.proxyLastGroup = it
                    }
                }

                updateUrlTestButtonStatus()
            }
        })

        rebindGroups(overrideMode, groupNames)
        refreshBackgroundStyle()
    }

    private fun obtainMenu(): ProxyMenu {
        val existing = menu
        if (existing != null) return existing

        return ProxyMenu(context, binding.menuView, currentOverrideMode, uiStore, requests) {
            config.proxyLine = uiStore.proxyLine
        }.also {
            menu = it
        }
    }

    fun requestUrlTesting() {
        val currentAdapter = adapter ?: return
        val currentIndex = binding.pagesView.currentItem
        if (currentIndex !in currentAdapter.states.indices) return
        if (currentAdapter.states[currentIndex].urlTesting) return

        currentAdapter.states[currentIndex].urlTesting = true

        requests.trySend(Request.UrlTest(currentIndex))

        updateUrlTestButtonStatus()
    }

    private fun updateUrlTestButtonStatus() {
        if (currentGroupNames.isEmpty() || adapter == null) {
            binding.urlTestFloatView.visibility = View.GONE
            binding.urlTestView.visibility = View.GONE
            binding.urlTestProgressView.visibility = View.GONE
            return
        }

        if (embeddedInMain) {
            binding.urlTestFloatView.visibility = View.GONE
        } else if (verticalBottomScrolled || horizontalScrolling || urlTesting) {
            binding.urlTestFloatView.hide()
        } else {
            binding.urlTestFloatView.show()
        }

        if (urlTesting) {
            binding.urlTestView.visibility = View.GONE
            binding.urlTestProgressView.visibility = View.VISIBLE
        } else {
            binding.urlTestView.visibility = View.VISIBLE
            binding.urlTestProgressView.visibility = View.GONE
        }
    }
}
