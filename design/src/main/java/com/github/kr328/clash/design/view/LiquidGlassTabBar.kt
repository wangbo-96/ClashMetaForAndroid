package com.github.kr328.clash.design.view

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.viewpager2.widget.ViewPager2
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.resolveThemedColor
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * 悬浮液态玻璃分段策略组标签栏：
 * - 外层采用 SoftGlassDrawable 全圆角胶囊轨道，自适应浅色/暗黑及全部自定义/相册背景；
 * - 内部复用 LiquidGlassIndicatorView 贝塞尔液滴透镜滑块，点击流畅滚滑、横划页面 1:1 跟手；
 * - 少量分组自动撑满居中均布，多分组平滑横向滚动并自动将选中项居中。
 */
class LiquidGlassTabBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val tabTextSizePx = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        12f,
        resources.displayMetrics
    )
    private val containerPadHorizontalPx = (4f * density).roundToInt()
    private val tabPadHorizontalPx = (12f * density).roundToInt()
    private val minTabWidthPx = (56f * density).roundToInt()
    private val maxTabWidthPx = (180f * density).roundToInt()

    private val colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private val colorOnPrimaryContainer = context.resolveThemedColor(R.attr.colorClashOnPrimaryContainer)
    private val colorTextSecondary = context.resolveThemedColor(R.attr.colorClashTextSecondary)

    private val inactiveTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val activeTypeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val measurePaint = TextPaint().apply {
        isAntiAlias = true
        textSize = tabTextSizePx
        typeface = activeTypeface
    }

    private var activeTextColor: Int = colorPrimary
    private var inactiveTextColor: Int = colorTextSecondary
    private var currentBackground: AppBackground = AppBackground.Default
    private var currentIsNight: Boolean = false
    private var currentBackgroundVersion: Long = 0L

    private val scrollView = HorizontalScrollView(context).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        isFillViewport = true
        clipChildren = false
        clipToPadding = false
    }

    private val trackFrame = FrameLayout(context).apply {
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        clipChildren = false
        clipToPadding = false
    }

    private val indicatorView = LiquidGlassIndicatorView(context).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        restInsetVerticalDp = 3.5f
        maxCornerRadiusDp = 16f
        emphasized = false
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private val tabsContainer = LinearLayout(context).apply {
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(containerPadHorizontalPx, 0, containerPadHorizontalPx, 0)
        clipChildren = false
        clipToPadding = false
    }

    private val tabViews = ArrayList<TextView>()
    private var titles: List<String> = emptyList()
    private var selectedIndex: Int = -1
    private var lastAppliedBarWidth: Int = -1
    private var pendingSnapAfterLayout: Boolean = false

    private var attachedPager: ViewPager2? = null
    private var pagerCallback: ViewPager2.OnPageChangeCallback? = null
    private var pagerScrollState: Int = ViewPager2.SCROLL_STATE_IDLE
    private var animatingFromTabClick: Boolean = false

    /**
     * 点击切换到新分组标签时触发。
     */
    var onTabSelected: ((index: Int) -> Unit)? = null

    /**
     * 重复点击当前已选中的分组标签时触发（可用于滚回列表顶部）。
     */
    var onTabReselected: ((index: Int) -> Unit)? = null

    init {
        clipChildren = true
        clipToPadding = false

        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val radius = view.height * 0.5f
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        clipToOutline = true

        trackFrame.addView(indicatorView)
        trackFrame.addView(tabsContainer)
        scrollView.addView(trackFrame)
        addView(scrollView)

        indicatorView.onLiquidFrameUpdated = { centerX, swell ->
            updateTabVisualsByCenter(centerX, swell)
        }

        tabsContainer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (pendingSnapAfterLayout && selectedIndex in tabViews.indices) {
                val tab = tabViews[selectedIndex]
                if (tab.width > 0) {
                    pendingSnapAfterLayout = false
                    syncIndicatorToSelected(animate = false)
                }
            }
        }

        refreshBackgroundStyle()
    }

    /**
     * 更新全部分组标签文案并复位选中项；支持传入空列表安全清空。
     */
    fun setTabs(newTitles: List<String>, initialSelectedIndex: Int = 0) {
        titles = newTitles
        tabsContainer.removeAllViews()
        tabViews.clear()
        animatingFromTabClick = false
        pagerScrollState = ViewPager2.SCROLL_STATE_IDLE
        lastAppliedBarWidth = -1

        if (newTitles.isEmpty()) {
            selectedIndex = -1
            pendingSnapAfterLayout = false
            indicatorView.visibility = View.INVISIBLE
            scrollView.scrollTo(0, 0)
            return
        }

        selectedIndex = initialSelectedIndex.coerceIn(0, newTitles.lastIndex)
        indicatorView.visibility = View.VISIBLE

        newTitles.forEachIndexed { index, title ->
            val tab = createTabView(title, index)
            tabViews.add(tab)
            tabsContainer.addView(tab)
        }

        applyTabWidths(width)
        updateTabVisualsByIndex(selectedIndex)
        pendingSnapAfterLayout = true
        scrollView.scrollTo(0, 0)

        post {
            if (selectedIndex in tabViews.indices) {
                if (width > 0 && width != lastAppliedBarWidth && applyTabWidths(width)) {
                    pendingSnapAfterLayout = true
                    return@post
                }
                val tab = tabViews[selectedIndex]
                if (tab.width > 0) {
                    pendingSnapAfterLayout = false
                    syncIndicatorToSelected(animate = false)
                }
            }
        }
    }

    /**
     * 绑定 ViewPager2，实现页面滑动 1:1 驱动液态玻璃滑块以及点击标签联动切页。
     */
    fun attachViewPager(viewPager: ViewPager2) {
        detachViewPager()

        val callback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrollStateChanged(state: Int) {
                pagerScrollState = state
                when (state) {
                    ViewPager2.SCROLL_STATE_DRAGGING -> {
                        animatingFromTabClick = false
                    }
                    ViewPager2.SCROLL_STATE_IDLE -> {
                        val wasTabClick = animatingFromTabClick
                        animatingFromTabClick = false
                        if (!wasTabClick && selectedIndex in tabViews.indices) {
                            syncIndicatorToSelected(animate = false)
                        }
                    }
                }
            }

            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int,
            ) {
                if (animatingFromTabClick) return
                if (pagerScrollState == ViewPager2.SCROLL_STATE_IDLE && positionOffset == 0f) return
                if (position !in tabViews.indices) return

                val fromTab = tabViews[position]
                if (fromTab.width <= 0) return

                val toTab = tabViews.getOrNull(position + 1)
                if (toTab != null && toTab.width > 0 && positionOffset > 0f) {
                    val left = fromTab.left + (toTab.left - fromTab.left) * positionOffset
                    val right = fromTab.right + (toTab.right - fromTab.right) * positionOffset
                    indicatorView.snapTo(left, right)
                    scrollToCenterX((left + right) * 0.5f, smooth = false)
                } else {
                    indicatorView.snapTo(fromTab.left.toFloat(), fromTab.right.toFloat())
                    scrollToCenterX(fromTab.left + fromTab.width * 0.5f, smooth = false)
                }
            }

            override fun onPageSelected(position: Int) {
                if (position !in tabViews.indices) return

                if (animatingFromTabClick && position == selectedIndex) {
                    scrollToCenterTab(position, smooth = true)
                    return
                }

                selectedIndex = position
                val animate = pagerScrollState != ViewPager2.SCROLL_STATE_IDLE
                syncIndicatorToSelected(animate = animate)
            }
        }

        attachedPager = viewPager
        pagerCallback = callback
        viewPager.registerOnPageChangeCallback(callback)
    }

    /**
     * 解除 ViewPager2 绑定，避免原地重建代理页时累积回调。
     */
    fun detachViewPager() {
        val pager = attachedPager
        val callback = pagerCallback
        if (pager != null && callback != null) {
            pager.unregisterOnPageChangeCallback(callback)
        }
        attachedPager = null
        pagerCallback = null
        animatingFromTabClick = false
        pagerScrollState = ViewPager2.SCROLL_STATE_IDLE
    }

    /**
     * 主动选中指定下标标签，可选择是否播放液滴滑移动画。
     */
    fun selectTab(index: Int, animate: Boolean = true) {
        if (index !in tabViews.indices) return
        selectedIndex = index
        animatingFromTabClick = false
        syncIndicatorToSelected(animate = animate)
    }

    /**
     * 同步刷新外层胶囊轨道与内部液滴透镜的柔光玻璃与日夜配色。
     */
    fun refreshBackgroundStyle(uiStore: UiStore = UiStore(context)) {
        currentBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        currentIsNight = AppBackgroundManager.isNightTheme(context, uiStore)
        currentBackgroundVersion = uiStore.appBackgroundVersion

        activeTextColor = if (currentIsNight) {
            ColorUtils.blendARGB(Color.WHITE, colorOnPrimaryContainer, 0.28f)
        } else {
            colorPrimary
        }
        inactiveTextColor = colorTextSecondary

        applyTrackGlassDrawable()
        indicatorView.refreshStyle(uiStore)
        elevation = if (currentIsNight) 0f else density * 2f

        if (selectedIndex in tabViews.indices) {
            updateTabVisualsByIndex(selectedIndex)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h != oldh && h > 0) {
            applyTrackGlassDrawable()
            invalidateOutline()
        }
        if (w > 0 && w != lastAppliedBarWidth && tabViews.isNotEmpty()) {
            pendingSnapAfterLayout = true
            post {
                if (width > 0 && width != lastAppliedBarWidth && tabViews.isNotEmpty() && applyTabWidths(width)) {
                    pendingSnapAfterLayout = true
                    return@post
                }
                if (selectedIndex in tabViews.indices) {
                    val tab = tabViews[selectedIndex]
                    if (tab.width > 0) {
                        pendingSnapAfterLayout = false
                        syncIndicatorToSelected(animate = false)
                    }
                }
            }
        }
    }

    private fun applyTrackGlassDrawable() {
        val radiusPx = if (height > 0) {
            height * 0.5f
        } else {
            context.getPixels(R.dimen.proxy_tab_bar_height) * 0.5f
        }
        // 默认背景使用 PureMinimal 柔光玻璃色板，保证全背景模式下均为统一液态玻璃胶囊
        val glassBackground = if (currentBackground.isCustomVisual) {
            currentBackground
        } else {
            AppBackground.PureMinimal
        }
        background = SoftGlassDrawable(
            hostView = this,
            cornerRadiusPx = radiusPx,
            background = glassBackground,
            isNight = currentIsNight,
            backgroundVersion = currentBackgroundVersion,
        )
    }

    private fun createTabView(title: String, index: Int): TextView {
        return TextView(context).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_PX, tabTextSizePx)
            typeface = inactiveTypeface
            setTextColor(inactiveTextColor)
            gravity = Gravity.CENTER
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            setPadding(tabPadHorizontalPx, 0, tabPadHorizontalPx, 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                handleTabClick(index)
            }
        }
    }

    private fun handleTabClick(index: Int) {
        if (index !in tabViews.indices) return
        if (index == selectedIndex) {
            scrollToCenterTab(index, smooth = true)
            onTabReselected?.invoke(index)
            return
        }

        selectedIndex = index
        animatingFromTabClick = true
        syncIndicatorToSelected(animate = true)

        attachedPager?.let { pager ->
            val adapterCount = pager.adapter?.itemCount ?: 0
            if (index in 0 until adapterCount && pager.currentItem != index) {
                pager.setCurrentItem(index, true)
            } else {
                animatingFromTabClick = false
            }
        } ?: run {
            animatingFromTabClick = false
        }

        onTabSelected?.invoke(index)
    }

    private fun applyTabWidths(barWidth: Int): Boolean {
        if (tabViews.isEmpty()) return false

        val naturalWidths = IntArray(tabViews.size) { index ->
            val title = titles.getOrNull(index).orEmpty()
            val textWidth = ceil(measurePaint.measureText(title)).toInt()
            (textWidth + tabPadHorizontalPx * 2).coerceIn(minTabWidthPx, maxTabWidthPx)
        }
        val totalNatural = naturalWidths.sum()
        val availableWidth = (barWidth - containerPadHorizontalPx * 2).coerceAtLeast(0)

        val finalWidths = if (availableWidth > 0 && totalNatural <= availableWidth) {
            // 少量策略组可完全容纳于胶囊内时，将多余空白均摊到各标签，既对称满宽又不截断长标题
            val extra = availableWidth - totalNatural
            val perTab = extra / naturalWidths.size
            val remainder = extra % naturalWidths.size
            IntArray(naturalWidths.size) { index ->
                naturalWidths[index] + perTab + if (index < remainder) 1 else 0
            }
        } else {
            naturalWidths
        }

        var changed = false
        for (index in tabViews.indices) {
            val tab = tabViews[index]
            val existing = tab.layoutParams as? LinearLayout.LayoutParams
            if (existing == null || existing.width != finalWidths[index]) {
                val lp = existing ?: LinearLayout.LayoutParams(
                    finalWidths[index],
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                lp.width = finalWidths[index]
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                tab.layoutParams = lp
                changed = true
            }
        }

        val totalTrackWidth = finalWidths.sum() + containerPadHorizontalPx * 2
        val indicatorLp = (indicatorView.layoutParams as? LayoutParams)
            ?: LayoutParams(totalTrackWidth, LayoutParams.MATCH_PARENT)
        if (indicatorLp.width != totalTrackWidth) {
            indicatorLp.width = totalTrackWidth
            indicatorLp.height = LayoutParams.MATCH_PARENT
            indicatorView.layoutParams = indicatorLp
            changed = true
        }

        if (barWidth > 0) {
            lastAppliedBarWidth = barWidth
        }
        return changed
    }

    private fun syncIndicatorToSelected(animate: Boolean) {
        val index = selectedIndex
        val tab = tabViews.getOrNull(index) ?: return
        if (tab.width <= 0) {
            pendingSnapAfterLayout = true
            updateTabVisualsByIndex(index)
            return
        }

        val left = tab.left.toFloat()
        val right = tab.right.toFloat()
        if (animate) {
            indicatorView.animateTo(left, right)
        } else {
            indicatorView.snapTo(left, right)
            updateTabVisualsByCenter((left + right) * 0.5f, 0f)
        }
        scrollToCenterTab(index, smooth = animate)
    }

    private fun scrollToCenterTab(index: Int, smooth: Boolean) {
        val tab = tabViews.getOrNull(index) ?: return
        if (tab.width <= 0 || scrollView.width <= 0) return
        scrollToCenterX(tab.left + tab.width * 0.5f, smooth = smooth)
    }

    private fun scrollToCenterX(centerX: Float, smooth: Boolean) {
        val viewportWidth = scrollView.width
        if (viewportWidth <= 0) return
        val maxScroll = (trackFrame.width - viewportWidth).coerceAtLeast(0)
        if (maxScroll <= 0) return

        val targetScrollX = (centerX - viewportWidth * 0.5f).roundToInt().coerceIn(0, maxScroll)
        if (smooth) {
            scrollView.smoothScrollTo(targetScrollX, 0)
        } else {
            scrollView.scrollTo(targetScrollX, 0)
        }
    }

    private fun updateTabVisualsByCenter(centerX: Float, swell: Float) {
        for (index in tabViews.indices) {
            val tab = tabViews[index]
            if (tab.width <= 0) continue

            val tabCenter = tab.left + tab.width * 0.5f
            val span = tab.width.toFloat().coerceAtLeast(1f)
            val proximity = (1f - abs(centerX - tabCenter) / span).coerceIn(0f, 1f)

            tab.setTextColor(ColorUtils.blendARGB(inactiveTextColor, activeTextColor, proximity))
            val scale = 1f + proximity * (0.02f + 0.04f * swell)
            tab.scaleX = scale
            tab.scaleY = scale

            val targetTypeface = if (proximity >= 0.5f) activeTypeface else inactiveTypeface
            if (tab.typeface !== targetTypeface) {
                tab.typeface = targetTypeface
            }
        }
    }

    private fun updateTabVisualsByIndex(activeIndex: Int) {
        for (index in tabViews.indices) {
            val selected = index == activeIndex
            val tab = tabViews[index]
            tab.setTextColor(if (selected) activeTextColor else inactiveTextColor)
            val scale = if (selected) 1.02f else 1f
            tab.scaleX = scale
            tab.scaleY = scale
            val targetTypeface = if (selected) activeTypeface else inactiveTypeface
            if (tab.typeface !== targetTypeface) {
                tab.typeface = targetTypeface
            }
        }
    }
}
