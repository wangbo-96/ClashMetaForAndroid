package com.github.kr328.clash.design

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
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
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.root
import com.github.kr328.clash.design.util.toBytesString
import com.github.kr328.clash.design.util.toString as profileTypeToString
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

    // 在代码中构造运行中渐变背景，确保 Android 5.0+（API 21）也能稳定解析主题色渐变
    private val runningHeroBackground = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(colorHeroStart, colorHeroEnd)
    ).apply {
        cornerRadius = heroCornerRadiusPx
    }

    private var isClashRunning: Boolean = false
    private var currentMode: TunnelState.Mode = TunnelState.Mode.Rule
    private var currentNodeSummary: CurrentNodeSummary = CurrentNodeSummary()
    private var activeProfile: Profile? = null
    private var providerCount: Int = 0
    private var logsSummary: LogsSummary = LogsSummary()

    // 底部导航 4 个槽位视图引用及滑块当前插值位置，用于与 ViewPager2 逐帧同步滑动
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
    private val navLabels = listOf(
        binding.navHomeText,
        binding.navProxyText,
        binding.navProfilesText,
        binding.navSettingsText,
    )
    private var navScrollPosition: Int = 0
    private var navScrollOffset: Float = 0f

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
     * 切换当前展示的主导航页签，同步更新底部滑动胶囊与 ViewPager2 平移动画。
     */
    fun selectTab(tab: MainTab, smoothScroll: Boolean = true) {
        val changed = currentTab != tab
        currentTab = tab

        val itemCount = binding.mainPager.adapter?.itemCount ?: 0
        val willScrollPager = tab.ordinal < itemCount && binding.mainPager.currentItem != tab.ordinal
        if (willScrollPager) {
            binding.mainPager.setCurrentItem(tab.ordinal, smoothScroll)
            if (!smoothScroll) {
                snapNavIndicatorTo(tab.ordinal)
            }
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
            homeBinding.clashRunning = running
            updateHeroCardStyle()
            updateModeSwitcherStyle()
        }
    }

    suspend fun setForwarded(value: Long) {
        withContext(Dispatchers.Main) {
            homeBinding.forwarded = value.trafficTotal()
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

            homeBinding.mode = when (currentMode) {
                TunnelState.Mode.Direct -> context.getString(R.string.direct_mode)
                TunnelState.Mode.Global -> context.getString(R.string.global_mode)
                else -> context.getString(R.string.rule_mode)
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
     * 同步顶部核心状态大卡片的配色、描边与文字对比度。
     */
    private fun updateHeroCardStyle() {
        if (isClashRunning) {
            val whiteSoft = ColorUtils.setAlphaComponent(colorOnPrimary, 215)
            val whiteDivider = ColorUtils.setAlphaComponent(colorOnPrimary, 56)
            val whiteBadge = ColorUtils.setAlphaComponent(colorOnPrimary, 46)

            homeBinding.heroStatusCard.strokeWidth = 0
            homeBinding.heroStatusCard.setCardBackgroundColor(colorHeroStart)
            homeBinding.heroStatusContainer.background = runningHeroBackground

            homeBinding.heroStatusLabel.setTextColor(whiteSoft)
            homeBinding.heroStatusAction.setTextColor(colorOnPrimary)
            homeBinding.heroForwardedText.setTextColor(whiteSoft)
            homeBinding.heroModeText.setTextColor(colorOnPrimary)
            homeBinding.heroDivider.setBackgroundColor(whiteDivider)

            homeBinding.heroIconBadge.setCardBackgroundColor(whiteBadge)
            homeBinding.heroStatusIcon.setImageResource(R.drawable.ic_outline_check_circle)
            ImageViewCompat.setImageTintList(
                homeBinding.heroStatusIcon,
                ColorStateList.valueOf(colorOnPrimary)
            )
            return
        }

        homeBinding.heroStatusContainer.background = null
        homeBinding.heroStatusCard.strokeWidth = cardStrokeWidthPx
        homeBinding.heroStatusCard.strokeColor = colorCardBorder
        homeBinding.heroStatusCard.setCardBackgroundColor(colorSurface)

        homeBinding.heroStatusLabel.setTextColor(colorTextSecondary)
        homeBinding.heroStatusAction.setTextColor(colorTextPrimary)
        homeBinding.heroForwardedText.setTextColor(colorTextSecondary)
        homeBinding.heroModeText.setTextColor(colorTextSecondary)
        homeBinding.heroDivider.setBackgroundColor(colorCardBorder)

        homeBinding.heroIconBadge.setCardBackgroundColor(colorSurfaceVariant)
        homeBinding.heroStatusIcon.setImageResource(R.drawable.ic_outline_not_interested)
        ImageViewCompat.setImageTintList(
            homeBinding.heroStatusIcon,
            ColorStateList.valueOf(colorTextSecondary)
        )
    }

    /**
     * 更新规则 / 全局 / 直连三段式胶囊按钮的激活高亮状态。
     */
    private fun updateModeSwitcherStyle() {
        homeBinding.modeSwitcherCard.alpha = if (isClashRunning) 1.0f else 0.72f

        applyModePillStyle(
            card = homeBinding.modeRuleCard,
            label = homeBinding.modeRuleText,
            selected = currentMode == TunnelState.Mode.Rule
        )
        applyModePillStyle(
            card = homeBinding.modeGlobalCard,
            label = homeBinding.modeGlobalText,
            selected = currentMode == TunnelState.Mode.Global
        )
        applyModePillStyle(
            card = homeBinding.modeDirectCard,
            label = homeBinding.modeDirectText,
            selected = currentMode == TunnelState.Mode.Direct
        )
    }

    private fun applyModePillStyle(card: MaterialCardView, label: TextView, selected: Boolean) {
        if (!selected) {
            card.setCardBackgroundColor(Color.TRANSPARENT)
            label.setTextColor(colorTextSecondary)
            label.setTypeface(null, Typeface.NORMAL)
            return
        }

        if (isClashRunning) {
            card.setCardBackgroundColor(colorPrimary)
            label.setTextColor(colorOnPrimary)
        } else {
            card.setCardBackgroundColor(colorPrimaryContainer)
            label.setTextColor(colorOnPrimaryContainer)
        }
        label.setTypeface(null, Typeface.BOLD)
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
     * 将底部滑块胶囊精准落位到指定页签（用于初次布局、无动画瞬切与滑动停止后的校准）。
     */
    private fun snapNavIndicatorTo(index: Int) {
        val safeIndex = index.coerceIn(0, navCards.lastIndex)
        navScrollPosition = safeIndex
        navScrollOffset = 0f
        updateNavIndicator(safeIndex, 0f)
    }

    /**
     * 根据 ViewPager2 的连续滑动进度更新底层薄荷青滑块的位置，并平滑插值 4 项图标与文字颜色。
     */
    private fun updateNavIndicator(position: Int, positionOffset: Float) {
        val fromIndex = position.coerceIn(0, navCards.lastIndex)
        val toIndex = (fromIndex + 1).coerceAtMost(navCards.lastIndex)
        val clampedOffset = positionOffset.coerceIn(0f, 1f)

        navScrollPosition = fromIndex
        navScrollOffset = clampedOffset

        // 依据实际测量出的槽位坐标做插值，兼顾 LTR / RTL 布局与零像素误差
        val fromCard = navCards[fromIndex]
        val toCard = navCards[toIndex]
        if (fromCard.width > 0 && fromCard.height > 0) {
            val targetWidth = (fromCard.width + (toCard.width - fromCard.width) * clampedOffset).toInt()
            val targetHeight = fromCard.height
            val lp = binding.navActiveIndicator.layoutParams
            if (lp.width != targetWidth || lp.height != targetHeight) {
                lp.width = targetWidth
                lp.height = targetHeight
                binding.navActiveIndicator.layoutParams = lp
            }

            val fromLeft = fromCard.left.toFloat()
            val toLeft = toCard.left.toFloat()
            binding.navActiveIndicator.translationX = fromLeft + (toLeft - fromLeft) * clampedOffset
        }

        // 随着滑块经过，实时插值渐变每个导航项的图标和文字高亮色
        val activeProgress = fromIndex + clampedOffset
        for (index in navCards.indices) {
            val proximity = (1f - abs(index - activeProgress)).coerceIn(0f, 1f)
            val blendedColor = ColorUtils.blendARGB(
                colorTextSecondary,
                colorOnPrimaryContainer,
                proximity
            )
            ImageViewCompat.setImageTintList(navIcons[index], ColorStateList.valueOf(blendedColor))
            navLabels[index].setTextColor(blendedColor)
            val isBold = proximity >= 0.5f
            val targetStyle = if (isBold) Typeface.BOLD else Typeface.NORMAL
            if (navLabels[index].typeface?.style != targetStyle) {
                navLabels[index].setTypeface(null, targetStyle)
            }
        }
    }

    init {
        binding.self = this
        homeBinding.self = this
        homeBinding.forwarded = 0L.trafficTotal()
        homeBinding.mode = context.getString(R.string.rule_mode)

        // 禁用外层左右滑动手势，彻底防止与代理页内部 ViewPager2 滑动策略组冲突；
        // offscreenPageLimit = 3 保活全部 4 个页签，保留滚动位置与当前策略组。
        binding.mainPager.isUserInputEnabled = false
        binding.mainPager.offscreenPageLimit = 3
        binding.mainPager.adapter = MainTabPagerAdapter(listOf(homeBinding.root))

        // 监听 ViewPager2 页面平移动画，使底部选中胶囊逐帧同步滑动过去
        binding.mainPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int
            ) {
                updateNavIndicator(position, positionOffset)
            }

            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_IDLE) {
                    snapNavIndicatorTo(currentTab.ordinal)
                }
            }
        })

        // 底部导航首次测量或横竖屏尺寸变化后，同步滑块胶囊宽高并校准位置
        binding.floatingNavItems.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            binding.navActiveIndicator.post {
                updateNavIndicator(navScrollPosition, navScrollOffset)
            }
        }

        updateHeroCardStyle()
        updateModeSwitcherStyle()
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
