package com.github.kr328.clash.design

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.ImageViewCompat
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
import com.github.kr328.clash.design.util.applyEmbedded
import com.github.kr328.clash.design.util.applyFrom
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.root
import com.github.kr328.clash.design.view.SoftGlassDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 代理策略组与节点管理界面设计（Liquid Glass 8×2 极细小字号紧凑版），支持独立 ProxyActivity 与主壳内嵌两种模式。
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

    private val density = context.resources.displayMetrics.density
    private val colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private val colorOnSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    private val headerButtonRadiusPx = context.getPixels(R.dimen.proxy_header_button_size) * 0.5f
    private val offlinePillRadiusPx = density * 10f

    private var config = ProxyViewConfig(context, uiStore.proxyLine)
    private val bottomClearance = if (embeddedInMain) {
        context.getPixels(R.dimen.main_bottom_nav_clearance)
    } else {
        0
    }

    private var currentOverrideMode: TunnelState.Mode? = overrideMode
    private var currentGroupNames: List<String> = emptyList()
    private var menu: ProxyMenu? = null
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
     * 原地重建策略组液态玻璃标签栏、页面适配器与右上角菜单，无需销毁重建整个 Activity。
     * 适用于切换配置文件、启停切换、或切换“隐藏不可选组”后策略组列表发生变化的场景。
     */
    fun rebindGroups(overrideMode: TunnelState.Mode?, groupNames: List<String>) {
        currentOverrideMode = overrideMode
        menu?.dismiss()
        menu = null

        currentGroupNames = groupNames
        horizontalScrolling = false

        // 先安全解绑旧 ViewPager2 回调并清空策略组标签，防止重复绑定或残影
        binding.tabBarView.detachViewPager()

        if (groupNames.isEmpty()) {
            binding.pagesView.adapter = null
            binding.tabBarView.setTabs(emptyList())
            binding.activityBarLayout.setScrolledOverlay(false)

            binding.emptyView.visibility = View.VISIBLE
            binding.urlTestLayout.visibility = View.GONE
            binding.urlTestView.visibility = View.GONE
            binding.urlTestProgressView.visibility = View.GONE
            binding.tabBarView.visibility = View.GONE
            binding.pagesView.visibility = View.GONE
            binding.urlTestFloatView.visibility = View.GONE
            return
        }

        binding.emptyView.visibility = View.GONE
        binding.urlTestLayout.visibility = View.VISIBLE
        binding.tabBarView.visibility = View.VISIBLE
        binding.pagesView.visibility = View.VISIBLE

        val initialPosition = groupNames.indexOf(uiStore.proxyLastGroup).coerceAtLeast(0)
        val newAdapter = ProxyPageAdapter(
            surface = surface,
            config = config,
            adapters = List(groupNames.size) { index ->
                ProxyAdapter(config) { name ->
                    requests.trySend(Request.Select(index, name))
                }
            },
            extraBottomPadding = bottomClearance,
            onTopScrolledChanged = { pageIndex, isTop ->
                if (pageIndex == binding.pagesView.currentItem) {
                    binding.activityBarLayout.setScrolledOverlay(!isTop)
                }
            },
        ) { pageIndex ->
            if (pageIndex == binding.pagesView.currentItem) {
                updateUrlTestButtonStatus()
            }
        }

        isRebinding = true
        try {
            binding.pagesView.adapter = newAdapter
            binding.tabBarView.setTabs(groupNames, initialPosition)
            binding.tabBarView.attachViewPager(binding.pagesView)
        } finally {
            isRebinding = false
        }

        binding.activityBarLayout.setScrolledOverlay(false)

        if (initialPosition > 0) {
            binding.pagesView.post {
                if (binding.pagesView.adapter === newAdapter && initialPosition < currentGroupNames.size) {
                    binding.pagesView.setCurrentItem(initialPosition, false)
                    binding.tabBarView.selectTab(initialPosition, animate = false)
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
     * 刷新代理页悬浮顶栏、圆形液态玻璃操作按钮、策略组胶囊栏及所有可见节点卡片的柔光玻璃样式。
     */
    fun refreshBackgroundStyle() {
        config.refreshBackground(uiStore)
        binding.activityBarLayout.refreshBackgroundStyle()
        binding.tabBarView.refreshBackgroundStyle(uiStore)

        val effectiveBg = config.background
        val isNight = config.isNight
        val glassBg = if (effectiveBg.isCustomVisual) effectiveBg else AppBackground.PureMinimal
        val version = config.backgroundVersion
        val buttonElevation = if (isNight) 0f else density * 2.5f

        applyGlassSurface(binding.urlTestLayout, headerButtonRadiusPx, glassBg, isNight, version, buttonElevation)
        applyGlassSurface(binding.menuView, headerButtonRadiusPx, glassBg, isNight, version, buttonElevation)
        applyGlassSurface(binding.offlineBadgeView, offlinePillRadiusPx, glassBg, isNight, version, 0f)

        // 浅色模式下闪电测速按钮呈主题薄荷青、暗夜模式呈通透纯白，与参考视觉稿严格对齐
        val flashTint = ColorStateList.valueOf(if (isNight) colorOnSurface else colorPrimary)
        ImageViewCompat.setImageTintList(binding.urlTestView, flashTint)
        binding.urlTestProgressView.indeterminateTintList = flashTint
        ImageViewCompat.setImageTintList(binding.menuIconView, ColorStateList.valueOf(colorOnSurface))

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
            // 主壳已有底部悬浮导航栏，隐藏右下角重复悬浮测速球，统一使用顶部栏右侧闪电玻璃按钮
            binding.urlTestFloatContainer.visibility = View.GONE
            binding.urlTestFloatView.visibility = View.GONE
        } else {
            binding.activityBarLayout.applyFrom(context)
            binding.urlTestFloatView.supportImageTintList = ColorStateList.valueOf(
                context.resolveThemedColor(com.google.android.material.R.attr.colorOnPrimary)
            )
        }

        // 强化顶部标题为 20sp 粗体，与首页及三屏液态玻璃视觉体系一致
        binding.activityBarLayout.findViewById<TextView>(R.id.activity_bar_title_view)?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorOnSurface)
        }

        setupCircularOutline(binding.urlTestLayout)
        setupCircularOutline(binding.menuView)
        setupRoundedOutline(binding.offlineBadgeView, offlinePillRadiusPx)

        binding.menuView.setOnClickListener {
            obtainMenu().show()
        }

        binding.tabBarView.onTabReselected = {
            scrollToTop()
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

                val isTop = adapter?.isPageAtTop(position) ?: true
                binding.activityBarLayout.setScrolledOverlay(!isTop)

                updateUrlTestButtonStatus()
            }
        })

        rebindGroups(overrideMode, groupNames)
        refreshBackgroundStyle()
    }

    private fun setupCircularOutline(view: View) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(target: View, outline: Outline) {
                outline.setOval(0, 0, target.width, target.height)
            }
        }
        view.clipToOutline = true
    }

    private fun setupRoundedOutline(view: View, radiusPx: Float) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(target: View, outline: Outline) {
                outline.setRoundRect(0, 0, target.width, target.height, radiusPx)
            }
        }
        view.clipToOutline = true
    }

    private fun applyGlassSurface(
        view: View,
        radiusPx: Float,
        background: AppBackground,
        isNight: Boolean,
        version: Long,
        elevationPx: Float,
    ) {
        view.background = SoftGlassDrawable(
            hostView = view,
            cornerRadiusPx = radiusPx,
            background = background,
            isNight = isNight,
            backgroundVersion = version,
        )
        view.elevation = elevationPx
    }

    private fun obtainMenu(): ProxyMenu {
        val existing = menu
        if (existing != null) return existing

        return ProxyMenu(context, binding.menuView, currentOverrideMode, uiStore, requests) {
            config.proxyLine = uiStore.proxyLine
            adapter?.requestLayoutVisible()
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
            binding.urlTestLayout.visibility = View.GONE
            binding.urlTestView.visibility = View.GONE
            binding.urlTestProgressView.visibility = View.GONE
            return
        }

        binding.urlTestLayout.visibility = View.VISIBLE

        if (embeddedInMain) {
            binding.urlTestFloatView.visibility = View.GONE
        } else if (verticalBottomScrolled || horizontalScrolling || urlTesting) {
            binding.urlTestFloatView.hide()
        } else {
            binding.urlTestFloatView.show()
        }

        val iconView = binding.urlTestView
        val progressView = binding.urlTestProgressView
        iconView.animate().cancel()
        progressView.animate().cancel()

        // 尚未附着到窗口时直接落位，避免属性动画被挂起导致图标停留在透明状态
        if (!binding.urlTestLayout.isAttachedToWindow) {
            iconView.alpha = 1f
            iconView.scaleX = 1f
            iconView.scaleY = 1f
            progressView.alpha = 1f
            progressView.scaleX = 1f
            progressView.scaleY = 1f
            iconView.visibility = if (urlTesting) View.GONE else View.VISIBLE
            progressView.visibility = if (urlTesting) View.VISIBLE else View.GONE
            return
        }

        if (urlTesting) {
            if (iconView.visibility == View.VISIBLE) {
                iconView.animate()
                    .alpha(0f)
                    .scaleX(0.75f)
                    .scaleY(0.75f)
                    .setDuration(120L)
                    .withEndAction {
                        if (urlTesting) {
                            iconView.visibility = View.GONE
                        }
                    }
                    .start()
            } else {
                iconView.visibility = View.GONE
            }

            if (progressView.visibility != View.VISIBLE) {
                progressView.alpha = 0f
                progressView.scaleX = 0.75f
                progressView.scaleY = 0.75f
                progressView.visibility = View.VISIBLE
            }
            progressView.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(150L)
                .start()
        } else {
            if (progressView.visibility == View.VISIBLE) {
                progressView.animate()
                    .alpha(0f)
                    .scaleX(0.75f)
                    .scaleY(0.75f)
                    .setDuration(120L)
                    .withEndAction {
                        if (!urlTesting) {
                            progressView.visibility = View.GONE
                        }
                    }
                    .start()
            } else {
                progressView.visibility = View.GONE
            }

            if (iconView.visibility != View.VISIBLE) {
                iconView.alpha = 0f
                iconView.scaleX = 0.75f
                iconView.scaleY = 0.75f
                iconView.visibility = View.VISIBLE
            }
            iconView.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(150L)
                .start()
        }
    }
}
