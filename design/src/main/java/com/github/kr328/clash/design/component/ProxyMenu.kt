package com.github.kr328.clash.design.component

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.widget.ImageViewCompat
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.ProxyDesign
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.view.SoftGlassDrawable
import kotlinx.coroutines.channels.Channel
import kotlin.math.roundToInt

/**
 * 代理页右上角液态玻璃悬浮菜单（PopupWindow）：
 * 采用 20dp 圆角 SoftGlassDrawable 磨砂玻璃卡片，日夜自适应，分组展示过滤 / 模式 / 布局 / 排序及勾选态。
 */
class ProxyMenu(
    private val context: Context,
    private val menuView: View,
    mode: TunnelState.Mode?,
    private val uiStore: UiStore,
    private val requests: Channel<ProxyDesign.Request>,
    private val updateConfig: () -> Unit,
) {
    private val density = context.resources.displayMetrics.density
    private val cardRadiusPx = density * 20f
    private val colorPrimary = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    private val colorOnPrimaryContainer = context.resolveThemedColor(R.attr.colorClashOnPrimaryContainer)
    private val colorOnSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    private val activeTypeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val normalTypeface = Typeface.DEFAULT

    private var currentMode: TunnelState.Mode? = mode

    private val rootView: View = LayoutInflater.from(context).inflate(R.layout.popup_proxy_menu, null, false)
    private val menuCard: View = rootView.findViewById(R.id.popup_menu_card)
    private val dividers: List<View> = listOf(
        rootView.findViewById(R.id.menu_divider_1),
        rootView.findViewById(R.id.menu_divider_2),
        rootView.findViewById(R.id.menu_divider_3),
    )

    private val rowNotSelectable = RowViews(R.id.item_not_selectable, R.id.text_not_selectable, R.id.check_not_selectable)
    private val rowDontModify = RowViews(R.id.item_dont_modify, R.id.text_dont_modify, R.id.check_dont_modify)
    private val rowDirectMode = RowViews(R.id.item_direct_mode, R.id.text_direct_mode, R.id.check_direct_mode)
    private val rowGlobalMode = RowViews(R.id.item_global_mode, R.id.text_global_mode, R.id.check_global_mode)
    private val rowRuleMode = RowViews(R.id.item_rule_mode, R.id.text_rule_mode, R.id.check_rule_mode)
    private val rowSingle = RowViews(R.id.item_single, R.id.text_single, R.id.check_single)
    private val rowDoubles = RowViews(R.id.item_doubles, R.id.text_doubles, R.id.check_doubles)
    private val rowMultiple = RowViews(R.id.item_multiple, R.id.text_multiple, R.id.check_multiple)
    private val rowSortDefault = RowViews(R.id.item_sort_default, R.id.text_sort_default, R.id.check_sort_default)
    private val rowSortName = RowViews(R.id.item_sort_name, R.id.text_sort_name, R.id.check_sort_name)
    private val rowSortDelay = RowViews(R.id.item_sort_delay, R.id.text_sort_delay, R.id.check_sort_delay)

    private val popup = PopupWindow(
        rootView,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        true
    ).apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        isOutsideTouchable = true
        isFocusable = true
        isClippingEnabled = true
        elevation = 0f
    }

    init {
        menuCard.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, cardRadiusPx)
            }
        }
        menuCard.clipToOutline = true

        bindRowClicks()
        refreshThemeAndState()
    }

    fun show() {
        if (menuView.windowToken == null) return
        if (popup.isShowing) {
            popup.dismiss()
        }

        refreshThemeAndState()

        val shadowSidePadPx = (10f * density).roundToInt()
        val shadowTopPadPx = (4f * density).roundToInt()
        val popupWidthPx = (216f * density).roundToInt() + shadowSidePadPx * 2

        val anchorLocation = IntArray(2)
        menuView.getLocationOnScreen(anchorLocation)
        val screenHeight = context.resources.displayMetrics.heightPixels
        val maxHeight = (screenHeight - anchorLocation[1] - menuView.height - (20f * density).roundToInt())
            .coerceAtLeast((180f * density).roundToInt())

        rootView.measure(
            View.MeasureSpec.makeMeasureSpec(popupWidthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST)
        )

        popup.width = popupWidthPx
        popup.height = rootView.measuredHeight.coerceAtMost(maxHeight)

        // 右边缘与圆形更多按钮精准对齐，底部留出 6dp 呼吸间距
        val xOff = menuView.width - popupWidthPx + shadowSidePadPx
        val yOff = (6f * density).roundToInt() - shadowTopPadPx

        popup.showAsDropDown(menuView, xOff, yOff)

        // 轻盈右上角展开入场动效（类 iOS 上下文菜单微弹）
        menuCard.animate().cancel()
        menuCard.pivotX = (216f * density) - (18f * density)
        menuCard.pivotY = 0f
        menuCard.alpha = 0f
        menuCard.scaleX = 0.92f
        menuCard.scaleY = 0.92f
        menuCard.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(150L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    /**
     * 关闭已展开的弹出菜单，便于代理页原地重建时安全释放旧菜单。
     */
    fun dismiss() {
        if (popup.isShowing) {
            popup.dismiss()
        }
    }

    private fun refreshThemeAndState() {
        val background = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        val isNight = AppBackgroundManager.isNightTheme(context, uiStore)
        // PopupWindow 拥有独立小窗口根视图，相册背景与默认背景统一使用纯净水晶色板，避免底图坐标缩放错位
        val glassBackground = if (background.isCustomVisual && background != AppBackground.CustomImage) {
            background
        } else {
            AppBackground.PureMinimal
        }
        val palette = SoftGlassDrawable.resolveGlassPalette(glassBackground, isNight)

        // 浮层在密集节点卡片之上叠加较高不透明度磨砂托底，再覆 SoftGlassDrawable 保留镜面与菲涅尔玻璃边
        val backingAlpha = if (isNight) 232 else 236
        val backingColor = Color.argb(
            backingAlpha,
            Color.red(palette.fillMid),
            Color.green(palette.fillMid),
            Color.blue(palette.fillMid)
        )
        val frostedBacking = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cardRadiusPx
            setColor(backingColor)
        }
        val glassOverlay = SoftGlassDrawable(
            hostView = menuCard,
            cornerRadiusPx = cardRadiusPx,
            background = glassBackground,
            isNight = isNight,
            backgroundVersion = uiStore.appBackgroundVersion,
        )
        menuCard.background = LayerDrawable(arrayOf(frostedBacking, glassOverlay))

        val dividerColor = if (isNight) {
            Color.argb(30, 255, 255, 255)
        } else {
            Color.argb(22, 0, 0, 0)
        }
        for (divider in dividers) {
            divider.setBackgroundColor(dividerColor)
        }

        val accentColor = if (isNight) colorOnPrimaryContainer else colorPrimary

        rowNotSelectable.applyChecked(uiStore.proxyExcludeNotSelectable, accentColor)

        rowDontModify.applyChecked(currentMode == null, accentColor)
        rowDirectMode.applyChecked(currentMode == TunnelState.Mode.Direct, accentColor)
        rowGlobalMode.applyChecked(currentMode == TunnelState.Mode.Global, accentColor)
        rowRuleMode.applyChecked(currentMode == TunnelState.Mode.Rule, accentColor)

        rowSingle.applyChecked(uiStore.proxyLine == 1, accentColor)
        rowDoubles.applyChecked(uiStore.proxyLine == 2, accentColor)
        rowMultiple.applyChecked(uiStore.proxyLine == 3, accentColor)

        rowSortDefault.applyChecked(uiStore.proxySort == ProxySort.Default, accentColor)
        rowSortName.applyChecked(uiStore.proxySort == ProxySort.Title, accentColor)
        rowSortDelay.applyChecked(uiStore.proxySort == ProxySort.Delay, accentColor)
    }

    private fun bindRowClicks() {
        rowNotSelectable.container.setOnClickListener {
            uiStore.proxyExcludeNotSelectable = !uiStore.proxyExcludeNotSelectable
            requests.trySend(ProxyDesign.Request.ReLaunch)
            dismiss()
        }

        rowDontModify.container.setOnClickListener {
            currentMode = null
            requests.trySend(ProxyDesign.Request.PatchMode(null))
            dismiss()
        }
        rowDirectMode.container.setOnClickListener {
            currentMode = TunnelState.Mode.Direct
            requests.trySend(ProxyDesign.Request.PatchMode(TunnelState.Mode.Direct))
            dismiss()
        }
        rowGlobalMode.container.setOnClickListener {
            currentMode = TunnelState.Mode.Global
            requests.trySend(ProxyDesign.Request.PatchMode(TunnelState.Mode.Global))
            dismiss()
        }
        rowRuleMode.container.setOnClickListener {
            currentMode = TunnelState.Mode.Rule
            requests.trySend(ProxyDesign.Request.PatchMode(TunnelState.Mode.Rule))
            dismiss()
        }

        rowSingle.container.setOnClickListener {
            uiStore.proxyLine = 1
            updateConfig()
            requests.trySend(ProxyDesign.Request.ReloadAll)
            dismiss()
        }
        rowDoubles.container.setOnClickListener {
            uiStore.proxyLine = 2
            updateConfig()
            requests.trySend(ProxyDesign.Request.ReloadAll)
            dismiss()
        }
        rowMultiple.container.setOnClickListener {
            uiStore.proxyLine = 3
            updateConfig()
            requests.trySend(ProxyDesign.Request.ReloadAll)
            dismiss()
        }

        rowSortDefault.container.setOnClickListener {
            uiStore.proxySort = ProxySort.Default
            requests.trySend(ProxyDesign.Request.ReloadAll)
            dismiss()
        }
        rowSortName.container.setOnClickListener {
            uiStore.proxySort = ProxySort.Title
            requests.trySend(ProxyDesign.Request.ReloadAll)
            dismiss()
        }
        rowSortDelay.container.setOnClickListener {
            uiStore.proxySort = ProxySort.Delay
            requests.trySend(ProxyDesign.Request.ReloadAll)
            dismiss()
        }
    }

    private inner class RowViews(
        containerId: Int,
        textId: Int,
        checkId: Int,
    ) {
        val container: View = rootView.findViewById(containerId)
        val text: TextView = rootView.findViewById(textId)
        val check: ImageView = rootView.findViewById(checkId)

        fun applyChecked(checked: Boolean, accentColor: Int) {
            text.setTextColor(if (checked) accentColor else colorOnSurface)
            text.typeface = if (checked) activeTypeface else normalTypeface
            check.visibility = if (checked) View.VISIBLE else View.INVISIBLE
            ImageViewCompat.setImageTintList(check, ColorStateList.valueOf(accentColor))
        }
    }
}
