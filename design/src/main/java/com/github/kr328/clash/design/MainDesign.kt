package com.github.kr328.clash.design

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.github.kr328.clash.common.compat.getColorCompat
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.design.databinding.DesignMainBinding
import com.github.kr328.clash.design.databinding.DesignMainHomeBinding
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.root
import com.github.kr328.clash.design.util.toBytesString
import com.github.kr328.clash.design.util.toString as profileTypeToString
import com.github.kr328.clash.design.view.IosIconBadgeDrawable
import com.github.kr328.clash.design.view.SoftGlassDrawable
import com.github.kr328.clash.service.model.Profile
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date
import kotlin.math.abs

/**
 * 主界面单 Activity 4 页签主壳与首页设计实现（方案 A：极简 Material You + 底部悬浮胶囊导航栏）。
 */
class MainDesign(context: Context) : Design<MainDesign.Request>(context) {
    /**
     * 主界面的 4 个常驻导航页签，顺序与 ViewPager2 页面索引一致。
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

    /**
     * 承载 4 个常驻页签根视图的轻量 ViewPager2 适配器，避免引入 Fragment 生命周期复杂度。
     */
    private class MainTabPagerAdapter(
        private val pages: List<View>,
    ) : RecyclerView.Adapter<MainTabPagerAdapter.PageHolder>() {
        class PageHolder(val container: FrameLayout) : RecyclerView.ViewHolder(container)

        override fun getItemViewType(position: Int): Int = position

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            val container = FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            return PageHolder(container)
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            val page = pages[position]
            if (page.parent === holder.container) return

            (page.parent as? ViewGroup)?.removeView(page)
            holder.container.removeAllViews()
            holder.container.addView(
                page,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        override fun onViewRecycled(holder: PageHolder) {
            holder.container.removeAllViews()
        }

        override fun getItemCount(): Int = pages.size
    }

    private val binding = DesignMainBinding
        .inflate(context.layoutInflater, context.root, false)
    private val homeBinding = DesignMainHomeBinding
        .inflate(context.layoutInflater, null, false)

    // 预解析当前主题下的 Material You 语义色，避免每次刷新状态重复查询主题属性
    private val colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private val colorOnPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorOnPrimary)
    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)
    private val colorTextPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    private val colorTextSecondary = context.resolveThemedColor(R.attr.colorClashTextSecondary)
    private val colorPrimaryContainer = context.resolveThemedColor(R.attr.colorClashPrimaryContainer)
    private val colorOnPrimaryContainer = context.resolveThemedColor(R.attr.colorClashOnPrimaryContainer)
    private val colorSurfaceVariant = context.resolveThemedColor(R.attr.colorClashSurfaceVariant)
    private val colorCardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    private val colorHeroStart = context.resolveThemedColor(R.attr.colorClashHeroStart)
    private val colorHeroEnd = context.resolveThemedColor(R.attr.colorClashHeroEnd)
    private val colorDelayFast = context.getColorCompat(R.color.color_delay_fast)
    private val colorDelayMedium = context.getColorCompat(R.color.color_delay_medium)
    private val colorDelaySlow = context.getColorCompat(R.color.color_delay_slow)
    private val cardStrokeWidthPx = context.getPixels(R.dimen.card_stroke_width)
    private val heroCornerRadiusPx = context.getPixels(R.dimen.main_hero_card_radius).toFloat()
    private val pillContainerRadiusPx = context.getPixels(R.dimen.main_pill_container_radius).toFloat()
    private val sectionCardRadiusPx = context.getPixels(R.dimen.main_section_card_radius).toFloat()

    // 当前主界面生效的背景与日夜状态，用于驱动首页所有卡片在原版与澎湃OS 柔光玻璃之间无缝切换
    private var currentAppBackground: AppBackground = AppBackground.Default
    private var currentIsNight: Boolean = false
    private var currentBackgroundVersion: Long = 0L

    // 在代码中构造运行中渐变背景，确保 Android 5.0+（API 21）也能稳定解析主题色渐变
    private val runningHeroBackground = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(colorHeroStart, colorHeroEnd)
    ).apply {
        cornerRadius = heroCornerRadiusPx
    }

    private var isClashRunning: Boolean = false
    private var forwardedText: String = 0L.trafficTotal()
    private var currentMode: TunnelState.Mode = TunnelState.Mode.Rule
    private var currentNodeSummary: CurrentNodeSummary = CurrentNodeSummary()
    private var activeProfile: Profile? = null
    private var providerCount: Int = 0
    private var logsSummary: LogsSummary = LogsSummary()

    // 底部导航 4 个槽位视图引用，供液态玻璃胶囊物理落位与逐帧高亮同步
    private val navCards = listOf(
        binding.navHomeItem,
        binding.navProxyItem,
        binding.navProfilesItem,
        binding.navSettingsItem,
    )
    private val navIcons = listOf(
        binding.navHomeIcon,
        binding.navProxyIcon,
        binding.navProfilesIcon,
        binding.navSettingsIcon,
    )
    // 底部导航 4 个页签的 iOS SF Symbols 线框（未选中）与实心（选中）双态图标表
    private val navOutlineIcons = intArrayOf(
        R.drawable.ic_nav_home_outline,
        R.drawable.ic_nav_proxy_outline,
        R.drawable.ic_nav_profiles_outline,
        R.drawable.ic_nav_settings_outline,
    )
    private val navFilledIcons = intArrayOf(
        R.drawable.ic_nav_home_filled,
        R.drawable.ic_nav_proxy_filled,
        R.drawable.ic_nav_profiles_filled,
        R.drawable.ic_nav_settings_filled,
    )
    private val navIconFilledState = booleanArrayOf(true, false, false, false)
    private val navLabels = listOf(
        binding.navHomeText,
        binding.navProxyText,
        binding.navProfilesText,
        binding.navSettingsText,
    )
    private val navTouchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var navDownX = 0f
    private var navDragging = false

    // 首页模式三段胶囊（规则 / 全局 / 直连）槽位视图与拖拽状态
    private val modeLabels = listOf(
        homeBinding.modeRuleText,
        homeBinding.modeGlobalText,
        homeBinding.modeDirectText,
    )
    private var modeDownX = 0f
    private var modeDragging = false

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

    override val root: View
        get() = binding.root

    /**
     * 供页面 Snackbar 锚定在悬浮导航栏上方，避免提示条被底栏遮挡。
     */
    val toastAnchorView: View
        get() = binding.floatingNavCard

    /**
     * 将代理 / 配置 / 设置 3 个嵌入页签的根视图挂载到主壳 ViewPager2。
     */
    fun attachTabViews(proxyRoot: View, profilesRoot: View, settingsRoot: View) {
        val pages = listOf(homeBinding.root, proxyRoot, profilesRoot, settingsRoot)
        for (page in pages) {
            (page.parent as? ViewGroup)?.removeView(page)
        }

        binding.mainPager.isUserInputEnabled = false
        binding.mainPager.offscreenPageLimit = 3
        binding.mainPager.adapter = MainTabPagerAdapter(pages)
        binding.mainPager.setCurrentItem(currentTab.ordinal, false)

        snapNavIndicatorTo(currentTab.ordinal)
    }

    /**
     * 响应非首页页签的预见式返回手势进度：让当前页面跟手缩放并沿滑动方向轻微平移，底层背景保持稳定。
     */
    fun updateTabPredictiveBack(progress: Float, fromLeftEdge: Boolean) {
        val clamped = progress.coerceIn(0f, 1f)
        val pager = binding.mainPager
        pager.animate().cancel()

        val scale = 1f - 0.07f * clamped
        val maxShiftPx = context.resources.displayMetrics.density * 24f
        val direction = if (fromLeftEdge) 1f else -1f

        pager.pivotX = pager.width * 0.5f
        pager.pivotY = pager.height * 0.5f
        pager.scaleX = scale
        pager.scaleY = scale
        pager.translationX = direction * maxShiftPx * clamped
        pager.alpha = 1f - 0.10f * clamped
        binding.floatingNavBlurView.requestBlurRefresh()
    }

    /**
     * 用户中途取消侧滑返回手势时，将页面弹性恢复到原始比例与位置。
     */
    fun cancelTabPredictiveBack() {
        val pager = binding.mainPager
        pager.animate().cancel()
        pager.animate()
            .scaleX(1f)
            .scaleY(1f)
            .translationX(0f)
            .alpha(1f)
            .setDuration(180L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                binding.floatingNavBlurView.requestBlurRefresh()
            }
            .start()
    }

    /**
     * 完成非首页页签的预见式返回：复位缩放变换并平滑切换回首页页签。
     */
    fun commitTabPredictiveBackToHome() {
        val pager = binding.mainPager
        pager.animate().cancel()
        pager.scaleX = 1f
        pager.scaleY = 1f
        pager.translationX = 0f
        pager.alpha = 1f
        selectTab(MainTab.Home, smoothScroll = true)
        binding.floatingNavBlurView.requestBlurRefresh()
    }

    /**
     * 切换当前展示的主导航页签，同步更新底部滑动胶囊与 ViewPager2 平移动画。
     */
    fun selectTab(tab: MainTab, smoothScroll: Boolean = true) {
        // 切页前复位可能残留的预见式返回缩放状态，防止异常手势打断后页面保持缩小
        val pager = binding.mainPager
        if (pager.scaleX != 1f || pager.scaleY != 1f || pager.translationX != 0f || pager.alpha != 1f) {
            pager.animate().cancel()
            pager.scaleX = 1f
            pager.scaleY = 1f
            pager.translationX = 0f
            pager.alpha = 1f
        }

        val changed = currentTab != tab
        currentTab = tab

        val itemCount = binding.mainPager.adapter?.itemCount ?: 0
        val willScrollPager = tab.ordinal < itemCount && binding.mainPager.currentItem != tab.ordinal
        if (willScrollPager) {
            binding.mainPager.setCurrentItem(tab.ordinal, smoothScroll)
        }

        if (smoothScroll) {
            animateNavIndicatorTo(tab.ordinal)
        } else {
            snapNavIndicatorTo(tab.ordinal)
        }

        if (changed) {
            onTabSelected?.invoke(tab)
        }
    }

    /**
     * 处理底部悬浮导航栏 4 项点击事件（供 XML DataBinding 调用）。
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
            homeBinding.profileName = name
            if (activeProfile?.name != name) {
                activeProfile = null
                renderProfileCard()
            }
        }
    }

    /**
     * 更新首页通栏“当前节点”卡片内容（支持在线/离线、直连模式及空态）。
     */
    suspend fun setCurrentNodeSummary(summary: CurrentNodeSummary) {
        withContext(Dispatchers.Main) {
            currentNodeSummary = summary
            renderNodeCard()
        }
    }

    /**
     * 更新首页通栏“配置订阅信息”卡片内容（含已用/总流量进度条、到期日及无流量回退显示）。
     */
    suspend fun setActiveProfile(profile: Profile?) {
        withContext(Dispatchers.Main) {
            activeProfile = profile
            homeBinding.profileName = profile?.name
            renderProfileCard()
        }
    }

    /**
     * 定时刷新首页配置卡片的“距上次更新时间”文案。
     */
    fun updateActiveProfileElapsed() {
        renderProfileCard()
    }

    suspend fun setClashRunning(running: Boolean) {
        withContext(Dispatchers.Main) {
            isClashRunning = running
            if (!running) {
                forwardedText = 0L.trafficTotal()
            }
            homeBinding.clashRunning = running
            updateHeroCardStyle()
            renderHeroStatusLabel()
            updateModeSwitcherStyle()
        }
    }

    suspend fun setForwarded(value: Long) {
        withContext(Dispatchers.Main) {
            forwardedText = value.trafficTotal()
            renderHeroStatusLabel()
        }
    }

    suspend fun setMode(mode: TunnelState.Mode) {
        withContext(Dispatchers.Main) {
            currentMode = when (mode) {
                TunnelState.Mode.Direct,
                TunnelState.Mode.Global,
                TunnelState.Mode.Rule -> mode
                else -> TunnelState.Mode.Rule
            }

            updateModeSwitcherStyle()
        }
    }

    /**
     * 更新首页外部资源（Providers）卡片的数量与可见状态。
     */
    suspend fun setProviderCount(count: Int) {
        withContext(Dispatchers.Main) {
            providerCount = count.coerceAtLeast(0)
            homeBinding.hasProviders = providerCount > 0
            renderProvidersCard()
        }
    }

    /**
     * 更新首页通栏“日志”卡片的录制状态与已保存日志文件数量。
     */
    suspend fun setLogsSummary(summary: LogsSummary) {
        withContext(Dispatchers.Main) {
            logsSummary = summary
            renderLogsCard()
        }
    }

    /**
     * 将首页滚动区域平滑滚动回顶部。
     */
    fun scrollToTop() {
        homeBinding.mainScrollView.smoothScrollTo(0, 0)
    }

    /**
     * 将底部悬浮导航栏的实时动态模糊视图绑定到主壳底层背景与页面容器。
     */
    fun bindFloatingNavBlurBackdrop(backdropView: View?) {
        binding.floatingNavBlurView.attachBlurSources(backdropView, binding.mainPager)
    }

    /**
     * 刷新首页全部功能卡片的柔光玻璃样式，并同步更新底部悬浮导航栏的实时动态模糊玻璃；默认背景时恢复首页原版纯色卡片。
     */
    fun refreshBackgroundStyle(uiStore: UiStore) {
        currentAppBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        currentIsNight = AppBackgroundManager.isNightTheme(context, uiStore)
        currentBackgroundVersion = uiStore.appBackgroundVersion

        updateHeroCardStyle()
        updateHomeIconBadges()
        applyGlassToHomeCard(homeBinding.modeSwitcherCard, pillContainerRadiusPx)
        applyGlassToHomeCard(homeBinding.proxyShortcutCard, sectionCardRadiusPx)
        applyGlassToHomeCard(homeBinding.profileShortcutCard, sectionCardRadiusPx)
        applyGlassToHomeCard(homeBinding.providersShortcutCard, sectionCardRadiusPx)
        applyGlassToHomeCard(homeBinding.logsShortcutCard, sectionCardRadiusPx)
        binding.floatingNavBlurView.refreshThemeStyle(uiStore)
        binding.navActiveIndicator.refreshStyle(uiStore)
        homeBinding.modeActiveIndicator.refreshStyle(uiStore)
    }

    /**
     * 为首页品牌 Logo 圆环与 4 张功能卡应用 iOS 26 液态玻璃主题色徽章（连续圆角 Squircle + 主题色玻璃高光）。
     */
    private fun updateHomeIconBadges() {
        IosIconBadgeDrawable.applyToBadge(
            badgeContainer = homeBinding.homeLogoBadge,
            iconView = null,
            tone = IosIconBadgeDrawable.Tone.BrandCrystal,
            isNight = currentIsNight,
            shape = IosIconBadgeDrawable.Shape.Circle,
        )
        IosIconBadgeDrawable.applyToBadge(
            badgeContainer = homeBinding.proxyCardIconBadge,
            iconView = homeBinding.proxyCardIcon,
            tone = IosIconBadgeDrawable.Tone.Primary,
            isNight = currentIsNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            badgeContainer = homeBinding.profileCardIconBadge,
            iconView = homeBinding.profileCardIcon,
            tone = IosIconBadgeDrawable.Tone.Primary,
            isNight = currentIsNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            badgeContainer = homeBinding.providersCardIconBadge,
            iconView = homeBinding.providersCardIcon,
            tone = IosIconBadgeDrawable.Tone.Primary,
            isNight = currentIsNight,
        )
        IosIconBadgeDrawable.applyToBadge(
            badgeContainer = homeBinding.logsCardIconBadge,
            iconView = homeBinding.logsCardIcon,
            tone = IosIconBadgeDrawable.Tone.Primary,
            isNight = currentIsNight,
        )
    }

    private fun applyGlassToHomeCard(card: MaterialCardView, cornerRadiusPx: Float) {
        SoftGlassDrawable.applyToMaterialCard(
            card = card,
            cornerRadiusPx = cornerRadiusPx,
            background = currentAppBackground,
            isNight = currentIsNight,
            version = currentBackgroundVersion,
            defaultSurfaceColor = colorSurface,
            defaultBorderColor = colorCardBorder,
            defaultStrokeWidthPx = cardStrokeWidthPx,
        )
    }

    /**
     * 相册图片背景下滚动首页时，刷新玻璃卡片内部坐标对齐，使卡片背后的模糊壁纸保持静止贴合。
     */
    private fun invalidateHomeGlassCards() {
        if (currentAppBackground != AppBackground.CustomImage) return
        if (!isClashRunning) {
            homeBinding.heroStatusContainer.invalidate()
        }
        homeBinding.modeSwitcherCard.getChildAt(0)?.invalidate()
        homeBinding.proxyShortcutCard.getChildAt(0)?.invalidate()
        homeBinding.profileShortcutCard.getChildAt(0)?.invalidate()
        homeBinding.providersShortcutCard.getChildAt(0)?.invalidate()
        homeBinding.logsShortcutCard.getChildAt(0)?.invalidate()
    }

    /**
     * 更新核心状态大卡片顶部的状态副标题：停止时显示“已停止”，运行中合并显示“运行中 · 已转发流量”。
     */
    private fun renderHeroStatusLabel() {
        homeBinding.heroStatusLabel.text = if (isClashRunning) {
            val runningLabel = context.getString(R.string.running)
            val trafficLabel = context.getString(R.string.format_traffic_forwarded, forwardedText)
            "$runningLabel · $trafficLabel"
        } else {
            context.getString(R.string.stopped)
        }
    }

    /**
     * 同步顶部核心状态大卡片的配色、描边与文字对比度。
     */
    private fun updateHeroCardStyle() {
        if (isClashRunning) {
            val whiteSoft = ColorUtils.setAlphaComponent(colorOnPrimary, 220)

            homeBinding.heroStatusCard.strokeWidth = 0
            if (currentAppBackground.isCustomVisual) {
                homeBinding.heroStatusCard.setCardBackgroundColor(Color.TRANSPARENT)
                homeBinding.heroStatusContainer.background = SoftGlassDrawable.JewelGlassDrawable(
                    cornerRadiusPx = heroCornerRadiusPx,
                    startColor = colorHeroStart,
                    endColor = colorHeroEnd,
                    isNight = currentIsNight,
                    density = context.resources.displayMetrics.density,
                )
            } else {
                homeBinding.heroStatusCard.setCardBackgroundColor(colorHeroStart)
                homeBinding.heroStatusContainer.background = runningHeroBackground
            }

            homeBinding.heroStatusLabel.setTextColor(whiteSoft)
            homeBinding.heroStatusAction.setTextColor(colorOnPrimary)

            homeBinding.heroStatusIcon.setImageResource(R.drawable.ic_hero_running)
            IosIconBadgeDrawable.applyToBadge(
                badgeContainer = homeBinding.heroIconBadge,
                iconView = homeBinding.heroStatusIcon,
                tone = IosIconBadgeDrawable.Tone.OnJewel,
                isNight = currentIsNight,
            )
            return
        }

        homeBinding.heroStatusContainer.background = null
        SoftGlassDrawable.applyToMaterialCard(
            card = homeBinding.heroStatusCard,
            cornerRadiusPx = heroCornerRadiusPx,
            background = currentAppBackground,
            isNight = currentIsNight,
            version = currentBackgroundVersion,
            defaultSurfaceColor = colorSurface,
            defaultBorderColor = colorCardBorder,
            defaultStrokeWidthPx = cardStrokeWidthPx,
        )

        homeBinding.heroStatusLabel.setTextColor(colorTextSecondary)
        homeBinding.heroStatusAction.setTextColor(colorTextPrimary)

        homeBinding.heroStatusIcon.setImageResource(R.drawable.ic_hero_stopped)
        IosIconBadgeDrawable.applyToBadge(
            badgeContainer = homeBinding.heroIconBadge,
            iconView = homeBinding.heroStatusIcon,
            tone = IosIconBadgeDrawable.Tone.Neutral,
            isNight = currentIsNight,
        )
    }

    /**
     * 更新规则 / 全局 / 直连三段式液态玻璃胶囊的激活高亮与平滑滑移状态；
     * 停止时呈通透液态玻璃透镜，运行中切换为饱满宝石着色液态玻璃以突出运行态。
     */
    private fun updateModeSwitcherStyle(animate: Boolean = true) {
        homeBinding.modeSwitcherCard.alpha = 1.0f
        homeBinding.modeActiveIndicator.emphasized = isClashRunning

        val targetIndex = modeToIndex(currentMode)
        if (animate) {
            animateModeIndicatorTo(targetIndex)
            updateModeLabelsByIndex(targetIndex)
        } else {
            snapModeIndicatorTo(targetIndex)
        }
    }

    private fun modeToIndex(mode: TunnelState.Mode): Int {
        return when (mode) {
            TunnelState.Mode.Global -> 1
            TunnelState.Mode.Direct -> 2
            else -> 0
        }
    }

    private fun indexToModeRequest(index: Int): Request {
        return when (index) {
            1 -> Request.SwitchModeGlobal
            2 -> Request.SwitchModeDirect
            else -> Request.SwitchModeRule
        }
    }

    private fun syncModeIndicatorHeight() {
        val targetHeight = homeBinding.modeSwitcherItems.height
        if (targetHeight <= 0) return
        val lp = homeBinding.modeActiveIndicator.layoutParams
        if (lp.height != targetHeight) {
            lp.height = targetHeight
            homeBinding.modeActiveIndicator.layoutParams = lp
        }
    }

    private fun snapModeIndicatorTo(index: Int) {
        val safeIndex = index.coerceIn(0, modeLabels.lastIndex)
        syncModeIndicatorHeight()
        val label = modeLabels[safeIndex]
        if (label.width > 0) {
            homeBinding.modeActiveIndicator.snapTo(label.left.toFloat(), label.right.toFloat())
            updateModeLabelsByCenter(label.left + label.width * 0.5f, 0f)
        } else {
            updateModeLabelsByIndex(safeIndex)
        }
    }

    private fun animateModeIndicatorTo(index: Int) {
        val safeIndex = index.coerceIn(0, modeLabels.lastIndex)
        syncModeIndicatorHeight()
        val label = modeLabels[safeIndex]
        if (label.width > 0) {
            homeBinding.modeActiveIndicator.animateTo(label.left.toFloat(), label.right.toFloat())
        } else {
            updateModeLabelsByIndex(safeIndex)
        }
    }

    /**
     * 根据模式液态玻璃透镜实时中心位置，平滑插值 3 项文案颜色与轻弹放大感。
     */
    private fun updateModeLabelsByCenter(centerX: Float, swell: Float) {
        val firstLabel = modeLabels.firstOrNull() ?: return
        val slotWidth = firstLabel.width.toFloat()
        if (slotWidth <= 0f) return

        val activeColor = if (isClashRunning) colorOnPrimary else colorPrimary
        for (index in modeLabels.indices) {
            val label = modeLabels[index]
            val labelCenter = label.left + label.width * 0.5f
            val distance = abs(centerX - labelCenter)
            val proximity = (1f - distance / slotWidth).coerceIn(0f, 1f)

            label.setTextColor(ColorUtils.blendARGB(colorTextSecondary, activeColor, proximity))
            val textScale = 1f + proximity * (0.02f + 0.05f * swell)
            label.scaleX = textScale
            label.scaleY = textScale

            val targetStyle = if (proximity >= 0.5f) Typeface.BOLD else Typeface.NORMAL
            if (label.typeface?.style != targetStyle) {
                label.setTypeface(null, targetStyle)
            }
        }
    }

    private fun updateModeLabelsByIndex(activeIndex: Int) {
        val activeColor = if (isClashRunning) colorOnPrimary else colorPrimary
        for (index in modeLabels.indices) {
            val selected = index == activeIndex
            val label = modeLabels[index]
            label.setTextColor(if (selected) activeColor else colorTextSecondary)
            val scale = if (selected) 1.02f else 1f
            label.scaleX = scale
            label.scaleY = scale
            label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    /**
     * 为首页规则/全局/直连模式栏接入与底部导航同款的液态玻璃点击弹跳 + 按住横划拖动切换交互。
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupLiquidModeTouchInteraction() {
        homeBinding.modeActiveIndicator.restInsetVerticalDp = 5f
        homeBinding.modeActiveIndicator.maxCornerRadiusDp = 13f
        homeBinding.modeActiveIndicator.onLiquidFrameUpdated = { centerX, swell ->
            updateModeLabelsByCenter(centerX, swell)
        }

        homeBinding.modeSwitcherTrack.setOnTouchListener { track, event ->
            val padStart = homeBinding.modeSwitcherItems.paddingStart.toFloat()
            val padEnd = homeBinding.modeSwitcherItems.paddingEnd.toFloat()
            val contentWidth = (homeBinding.modeSwitcherItems.width - padStart - padEnd).coerceAtLeast(1f)
            if (homeBinding.modeSwitcherItems.width <= 0) return@setOnTouchListener false

            val clampedX = event.x.coerceIn(padStart, padStart + contentWidth)
            val slotWidth = contentWidth / modeLabels.size.toFloat()

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    modeDownX = event.x
                    modeDragging = false
                    homeBinding.modeActiveIndicator.setPressing(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!modeDragging && abs(event.x - modeDownX) > navTouchSlop) {
                        modeDragging = true
                        // 横向拖动液态胶囊时禁止外层 ScrollView 抢手势
                        track.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    if (modeDragging) {
                        homeBinding.modeActiveIndicator.dragTo(
                            centerX = clampedX,
                            slotWidth = slotWidth,
                            minLeft = padStart,
                            maxRight = padStart + contentWidth
                        )
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val targetIndex = ((clampedX - padStart) / slotWidth).toInt().coerceIn(0, modeLabels.lastIndex)
                    modeDragging = false
                    track.parent?.requestDisallowInterceptTouchEvent(false)
                    homeBinding.modeActiveIndicator.setPressing(false)
                    animateModeIndicatorTo(targetIndex)
                    request(indexToModeRequest(targetIndex))
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    modeDragging = false
                    track.parent?.requestDisallowInterceptTouchEvent(false)
                    homeBinding.modeActiveIndicator.setPressing(false)
                    animateModeIndicatorTo(modeToIndex(currentMode))
                    true
                }
                else -> false
            }
        }
    }

    /**
     * 渲染首页通栏“当前节点”卡片：节点名、主力分组·协议类型与语义色延迟徽章。
     */
    private fun renderNodeCard() {
        val summary = currentNodeSummary

        if (summary.isDirectMode) {
            homeBinding.proxyCardNodeName.text = context.getString(R.string.direct_mode)
            homeBinding.proxyCardSubtext.text = if (summary.isOffline) {
                "${context.getString(R.string.proxy)} · ${context.getString(R.string.offline)}"
            } else {
                context.getString(R.string.proxy)
            }
            homeBinding.proxyCardDelayBadge.visibility = View.VISIBLE
            homeBinding.proxyCardDelayBadge.setCardBackgroundColor(colorPrimaryContainer)
            homeBinding.proxyCardDelayText.setTextColor(colorOnPrimaryContainer)
            homeBinding.proxyCardDelayText.text = "DIRECT"
            return
        }

        val nodeName = summary.nodeName?.takeIf { it.isNotBlank() }
        if (nodeName == null) {
            homeBinding.proxyCardNodeName.text = context.getString(R.string.no_proxy_selected)
            homeBinding.proxyCardSubtext.text = if (summary.isOffline) {
                "${context.getString(R.string.proxy)} · ${context.getString(R.string.offline)}"
            } else {
                context.getString(R.string.proxy)
            }
            homeBinding.proxyCardDelayBadge.visibility = View.GONE
            return
        }

        homeBinding.proxyCardNodeName.text = nodeName

        val subtitleParts = mutableListOf<String>()
        summary.groupName?.takeIf { it.isNotBlank() }?.let { subtitleParts.add(it) }
        summary.protocolType?.takeIf { it.isNotBlank() }?.let { subtitleParts.add(it) }
        if (summary.isOffline) {
            subtitleParts.add(context.getString(R.string.offline))
        }
        homeBinding.proxyCardSubtext.text = if (subtitleParts.isNotEmpty()) {
            subtitleParts.joinToString(" · ")
        } else {
            context.getString(R.string.proxy)
        }

        homeBinding.proxyCardDelayBadge.visibility = View.VISIBLE
        val delay = summary.delayMs
        if (delay != null && delay in 1..Short.MAX_VALUE) {
            val semanticColor = when {
                delay <= 100 -> colorDelayFast
                delay <= 300 -> colorDelayMedium
                else -> colorDelaySlow
            }
            homeBinding.proxyCardDelayBadge.setCardBackgroundColor(
                ColorUtils.setAlphaComponent(semanticColor, 34)
            )
            homeBinding.proxyCardDelayText.setTextColor(semanticColor)
            homeBinding.proxyCardDelayText.text = "$delay ms"
        } else {
            homeBinding.proxyCardDelayBadge.setCardBackgroundColor(colorSurfaceVariant)
            homeBinding.proxyCardDelayText.setTextColor(colorTextSecondary)
            homeBinding.proxyCardDelayText.text = "--"
        }
    }

    /**
     * 渲染首页通栏“配置订阅信息”卡片：优先展示已用/总流量进度条与到期日，无订阅流量时回退为类型与更新时间。
     */
    private fun renderProfileCard() {
        val profile = activeProfile
        if (profile == null) {
            homeBinding.profileCardTitle.text = homeBinding.profileName ?: context.getString(R.string.not_selected)
            homeBinding.profileCardFallbackSubtext.visibility = View.VISIBLE
            homeBinding.profileCardFallbackSubtext.text = context.getString(R.string.profile)
            homeBinding.profileCardUpdatedText.visibility = View.GONE
            homeBinding.profileCardSubscriptionSection.visibility = View.GONE
            return
        }

        homeBinding.profileCardTitle.text = profile.name

        val elapsedText = if (profile.updatedAt > 0L) {
            (System.currentTimeMillis() - profile.updatedAt).coerceAtLeast(0L)
                .elapsedIntervalString(context)
        } else {
            ""
        }

        val hasTotalTraffic = profile.total > 1L
        val usedTraffic = (profile.upload + profile.download).coerceAtLeast(0L)
        val hasExpire = profile.expire > 0L
        val hasSubscriptionDetails = hasTotalTraffic || hasExpire

        if (!hasSubscriptionDetails) {
            // 本地文件或无 subscription-userinfo 头的配置平滑回退为“类型 · 上次更新时间”
            val typeLabel = profile.type.profileTypeToString(context)
            val fallbackText = if (elapsedText.isNotEmpty()) {
                "$typeLabel · $elapsedText"
            } else {
                typeLabel
            }
            homeBinding.profileCardFallbackSubtext.visibility = View.VISIBLE
            homeBinding.profileCardFallbackSubtext.text = fallbackText
            homeBinding.profileCardUpdatedText.visibility = View.GONE
            homeBinding.profileCardSubscriptionSection.visibility = View.GONE
            return
        }

        homeBinding.profileCardFallbackSubtext.visibility = View.GONE
        if (elapsedText.isNotEmpty()) {
            homeBinding.profileCardUpdatedText.visibility = View.VISIBLE
            homeBinding.profileCardUpdatedText.text = elapsedText
        } else {
            homeBinding.profileCardUpdatedText.visibility = View.GONE
        }

        homeBinding.profileCardSubscriptionSection.visibility = View.VISIBLE

        if (hasTotalTraffic) {
            homeBinding.profileCardTrafficText.visibility = View.VISIBLE
            homeBinding.profileCardTrafficText.text = "${usedTraffic.toBytesString()} / ${profile.total.toBytesString()}"

            val progressValue = ((usedTraffic.toDouble() / profile.total.toDouble()) * 1000.0)
                .toInt()
                .coerceIn(0, 1000)
            homeBinding.profileCardProgress.visibility = View.VISIBLE
            homeBinding.profileCardProgress.progress = progressValue
        } else {
            homeBinding.profileCardTrafficText.visibility = View.GONE
            homeBinding.profileCardProgress.visibility = View.GONE
        }

        if (hasExpire) {
            // 兼容上游可能返回秒或毫秒级时间戳，统一格式化为简洁的 yyyy-MM-dd
            val expireMillis = if (profile.expire < 10_000_000_000L) {
                profile.expire * 1000L
            } else {
                profile.expire
            }
            val dateText = Date(expireMillis).format(context, includeDate = true, includeTime = false)
            homeBinding.profileCardExpireText.visibility = View.VISIBLE
            homeBinding.profileCardExpireText.text = context.getString(R.string.format_profile_expire, dateText)
        } else {
            homeBinding.profileCardExpireText.visibility = View.GONE
        }
    }

    /**
     * 渲染首页通栏“外部资源（Providers）”卡片的副标题数量文案。
     */
    private fun renderProvidersCard() {
        homeBinding.providersCardSubtext.text = when {
            providerCount == 1 -> context.getString(R.string.format_providers_single)
            providerCount > 1 -> context.getString(R.string.format_providers_count, providerCount)
            else -> context.getString(R.string.providers)
        }
    }

    /**
     * 渲染首页通栏“日志”卡片：录制中显示薄荷青状态胶囊，空闲时展示已保存日志数与右箭头。
     */
    private fun renderLogsCard() {
        if (logsSummary.isRecording) {
            homeBinding.logsCardSubtext.text = context.getString(R.string.logs_recording_hint)
            homeBinding.logsCardStatusBadge.visibility = View.VISIBLE
            homeBinding.logsCardChevron.visibility = View.GONE
            return
        }

        homeBinding.logsCardStatusBadge.visibility = View.GONE
        homeBinding.logsCardChevron.visibility = View.VISIBLE
        homeBinding.logsCardSubtext.text = when {
            logsSummary.savedCount == 1 -> context.getString(R.string.format_logs_saved_single)
            logsSummary.savedCount > 1 -> context.getString(R.string.format_logs_saved_count, logsSummary.savedCount)
            else -> context.getString(R.string.logs_empty_hint)
        }
    }

    /**
     * 将液态玻璃选中胶囊精准落位到指定页签（用于初次布局与横竖屏尺寸校准）。
     */
    private fun snapNavIndicatorTo(index: Int) {
        val safeIndex = index.coerceIn(0, navCards.lastIndex)
        syncLiquidIndicatorHeight()
        val card = navCards[safeIndex]
        if (card.width > 0) {
            binding.navActiveIndicator.snapTo(card.left.toFloat(), card.right.toFloat())
            updateNavItemVisualsByCenter(card.left + card.width * 0.5f, 0f)
        } else {
            updateNavItemVisualsByIndex(safeIndex)
        }
    }

    /**
     * 触发液态玻璃选中胶囊的弹性拉伸动画飞向目标页签。
     */
    private fun animateNavIndicatorTo(index: Int) {
        val safeIndex = index.coerceIn(0, navCards.lastIndex)
        syncLiquidIndicatorHeight()
        val card = navCards[safeIndex]
        if (card.width > 0) {
            binding.navActiveIndicator.animateTo(card.left.toFloat(), card.right.toFloat())
        } else {
            updateNavItemVisualsByIndex(safeIndex)
        }
    }

    private fun syncLiquidIndicatorHeight() {
        val targetHeight = binding.floatingNavItems.height
        if (targetHeight <= 0) return
        val lp = binding.navActiveIndicator.layoutParams
        if (lp.height != targetHeight) {
            lp.height = targetHeight
            binding.navActiveIndicator.layoutParams = lp
        }
    }

    /**
     * 根据液态玻璃透镜实时中心坐标，连续插值 4 项图标与文字的高亮色和轻盈放大微弹感。
     */
    private fun updateNavItemVisualsByCenter(centerX: Float, swell: Float) {
        val firstCard = navCards.firstOrNull() ?: return
        val slotWidth = firstCard.width.toFloat()
        if (slotWidth <= 0f) return

        for (index in navCards.indices) {
            val card = navCards[index]
            val cardCenter = card.left + card.width * 0.5f
            val distance = abs(centerX - cardCenter)
            val proximity = (1f - distance / slotWidth).coerceIn(0f, 1f)

            val shouldFill = proximity >= 0.5f
            if (navIconFilledState[index] != shouldFill) {
                navIconFilledState[index] = shouldFill
                navIcons[index].setImageResource(
                    if (shouldFill) navFilledIcons[index] else navOutlineIcons[index]
                )
            }

            val blendedColor = ColorUtils.blendARGB(
                colorTextSecondary,
                colorPrimary,
                proximity
            )
            ImageViewCompat.setImageTintList(navIcons[index], ColorStateList.valueOf(blendedColor))
            navLabels[index].setTextColor(blendedColor)

            // 液态玻璃透镜扫过时图标微微放大上浮，贴近 iOS 液态透镜视觉聚焦感
            val iconScale = 1f + proximity * (0.06f + 0.08f * swell)
            navIcons[index].scaleX = iconScale
            navIcons[index].scaleY = iconScale

            val targetStyle = if (shouldFill) Typeface.BOLD else Typeface.NORMAL
            if (navLabels[index].typeface?.style != targetStyle) {
                navLabels[index].setTypeface(null, targetStyle)
            }
        }
    }

    private fun updateNavItemVisualsByIndex(activeIndex: Int) {
        for (index in navCards.indices) {
            val selected = index == activeIndex
            if (navIconFilledState[index] != selected) {
                navIconFilledState[index] = selected
                navIcons[index].setImageResource(
                    if (selected) navFilledIcons[index] else navOutlineIcons[index]
                )
            }
            val color = if (selected) colorPrimary else colorTextSecondary
            ImageViewCompat.setImageTintList(navIcons[index], ColorStateList.valueOf(color))
            navLabels[index].setTextColor(color)
            val scale = if (selected) 1.06f else 1f
            navIcons[index].scaleX = scale
            navIcons[index].scaleY = scale
            navLabels[index].setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    /**
     * 为底部悬浮导航栏挂载统一触摸交互：支持轻触液态弹跳切页，也支持按住左右拖动液态玻璃球滑动选页。
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupLiquidNavTouchInteraction() {
        binding.floatingNavTrack.setOnTouchListener { _, event ->
            val padStart = binding.floatingNavItems.paddingStart.toFloat()
            val padEnd = binding.floatingNavItems.paddingEnd.toFloat()
            val contentWidth = (binding.floatingNavItems.width - padStart - padEnd).coerceAtLeast(1f)
            if (binding.floatingNavItems.width <= 0) return@setOnTouchListener false

            val clampedX = event.x.coerceIn(padStart, padStart + contentWidth)
            val slotWidth = contentWidth / navCards.size.toFloat()

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    navDownX = event.x
                    navDragging = false
                    binding.navActiveIndicator.setPressing(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!navDragging && abs(event.x - navDownX) > navTouchSlop) {
                        navDragging = true
                    }
                    if (navDragging) {
                        binding.navActiveIndicator.dragTo(
                            centerX = clampedX,
                            slotWidth = slotWidth,
                            minLeft = padStart,
                            maxRight = padStart + contentWidth
                        )
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val targetIndex = ((clampedX - padStart) / slotWidth).toInt().coerceIn(0, navCards.lastIndex)
                    val targetTab = MainTab.values()[targetIndex]
                    binding.navActiveIndicator.setPressing(false)
                    if (navDragging) {
                        navDragging = false
                        selectTab(targetTab, smoothScroll = true)
                    } else {
                        onNavItemClicked(targetTab)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    navDragging = false
                    binding.navActiveIndicator.setPressing(false)
                    animateNavIndicatorTo(currentTab.ordinal)
                    true
                }
                else -> false
            }
        }
    }

    init {
        binding.self = this
        homeBinding.self = this

        // 禁用外层左右滑动手势，彻底防止与代理页内部 ViewPager2 滑动策略组冲突；
        // offscreenPageLimit = 3 保活全部 4 个页签，保留滚动位置与当前策略组。
        binding.mainPager.isUserInputEnabled = false
        binding.mainPager.offscreenPageLimit = 3
        binding.mainPager.adapter = MainTabPagerAdapter(listOf(homeBinding.root))

        // 监听 ViewPager2 页面平移动画，同步刷新底栏实时动态模糊
        binding.mainPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int
            ) {
                binding.floatingNavBlurView.requestBlurRefresh()
            }

            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_IDLE) {
                    binding.floatingNavBlurView.requestBlurRefresh()
                }
            }
        })

        // 液态玻璃胶囊每帧位置更新时同步驱动图标高亮微弹
        binding.navActiveIndicator.onLiquidFrameUpdated = { centerX, swell ->
            updateNavItemVisualsByCenter(centerX, swell)
        }
        setupLiquidNavTouchInteraction()
        setupLiquidModeTouchInteraction()

        // 底部导航首次测量或横竖屏尺寸变化后，同步液态玻璃胶囊高度并校准槽位
        binding.floatingNavItems.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            binding.navActiveIndicator.post {
                if (!navDragging) {
                    snapNavIndicatorTo(currentTab.ordinal)
                }
            }
        }

        // 首页模式三段条首次测量或横竖屏尺寸变化后，同步液态玻璃胶囊高度并校准槽位
        homeBinding.modeSwitcherItems.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            homeBinding.modeActiveIndicator.post {
                if (!modeDragging) {
                    snapModeIndicatorTo(modeToIndex(currentMode))
                }
            }
        }

        // 相册图片模式下随首页滚动刷新柔光玻璃卡片坐标对齐，并同步触发底栏动态模糊更新
        val homeScrollListener = android.view.ViewTreeObserver.OnScrollChangedListener {
            invalidateHomeGlassCards()
            binding.floatingNavBlurView.requestBlurRefresh()
        }
        homeBinding.mainScrollView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.viewTreeObserver.addOnScrollChangedListener(homeScrollListener)
            }

            override fun onViewDetachedFromWindow(v: View) {
                v.viewTreeObserver.removeOnScrollChangedListener(homeScrollListener)
            }
        })

        binding.floatingNavBlurView.attachBlurSources(null, binding.mainPager)

        refreshBackgroundStyle(UiStore(context))
        renderHeroStatusLabel()
        updateModeSwitcherStyle(animate = false)
        snapNavIndicatorTo(currentTab.ordinal)
        renderNodeCard()
        renderProfileCard()
        renderProvidersCard()
        renderLogsCard()
    }

    fun request(request: Request) {
        requests.trySend(request)
    }
}
