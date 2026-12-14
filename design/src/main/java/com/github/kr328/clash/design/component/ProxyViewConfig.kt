package com.github.kr328.clash.design.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import com.github.kr328.clash.common.compat.getColorCompat
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.resolveThemedResourceId
import com.github.kr328.clash.design.view.SoftGlassDrawable

/**
 * 代理节点卡片的绘制配置：
 * 统一服务于单列 / 双列（8×2 紧凑小字号） / 三列液态玻璃卡片，并预缓存常用像素值与字体避免滚动期重复分配。
 */
class ProxyViewConfig(val context: Context, var proxyLine: Int) {
    private val displayMetrics = context.resources.displayMetrics
    val density: Float = displayMetrics.density

    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)

    var background: AppBackground = AppBackground.Default
        private set
    var isNight: Boolean = false
        private set
    var backgroundVersion: Long = 0L
        private set

    init {
        refreshBackground(UiStore(context))
    }

    /**
     * 同步当前全局背景设置，供 ProxyView 切换默认或自定义背景下的液态玻璃绘制色板。
     */
    fun refreshBackground(uiStore: UiStore) {
        background = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        isNight = AppBackgroundManager.isNightTheme(context, uiStore)
        backgroundVersion = uiStore.appBackgroundVersion
    }

    /**
     * 读取相册图片背景对应的预模糊柔光位图；非相册模式返回 null。
     */
    fun obtainSoftGlassBitmap(): Bitmap? {
        if (background != AppBackground.CustomImage) return null
        return AppBackgroundManager.getSoftGlassBitmap(context, isNight, backgroundVersion)
    }

    val clickableBackground =
        context.resolveThemedResourceId(android.R.attr.selectableItemBackground)

    val selectedControl = context.resolveThemedColor(com.google.android.material.R.attr.colorOnPrimary)
    val selectedBackground = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)
    val colorHeroStart = context.resolveThemedColor(R.attr.colorClashHeroStart)
    val colorHeroEnd = context.resolveThemedColor(R.attr.colorClashHeroEnd)

    val unselectedControl = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    val unselectedSubtextControl = context.resolveThemedColor(R.attr.colorClashTextSecondary)
    val unselectedBackground: Int
        get() = if (background.isCustomVisual) {
            SoftGlassDrawable.resolveGlassPalette(background, isNight).fillTop
        } else {
            colorSurface
        }

    // 卡片描边与延迟语义色（绿色低延迟 / 琥珀色中等 / 珊瑚红偏高）
    val cardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    val cardBorderWidth = context.getPixels(R.dimen.card_stroke_width).toFloat()
    val delayFastColor = context.getColorCompat(R.color.color_delay_fast)
    val delayMediumColor = context.getColorCompat(R.color.color_delay_medium)
    val delaySlowColor = context.getColorCompat(R.color.color_delay_slow)

    // 预缓存字体样式（兼容 API 21+）
    val titleTypeface: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val subtitleTypeface: Typeface = Typeface.DEFAULT
    val delayTypeface: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

    // 预缓存尺寸像素值，避免 120Hz 滚动期间频繁读取 Resources
    val layoutPadding: Float = context.getPixels(R.dimen.proxy_layout_padding).toFloat()
    private val contentPaddingGrid1: Float = density * 12f
    private val contentPaddingGrid2: Float = context.getPixels(R.dimen.proxy_content_padding).toFloat()
    private val contentPaddingGrid3: Float = context.getPixels(R.dimen.proxy_content_padding_grid3).toFloat()

    private val contentPaddingVerticalGrid1: Float = density * 8f
    private val contentPaddingVerticalGrid2: Float = context.getPixels(R.dimen.proxy_content_padding_vertical).toFloat()
    private val contentPaddingVerticalGrid3: Float = context.getPixels(R.dimen.proxy_content_padding_vertical_grid3).toFloat()

    private val textMarginGrid2: Float = context.getPixels(R.dimen.proxy_text_margin).toFloat()
    private val textMarginGrid3: Float = context.getPixels(R.dimen.proxy_text_margin_grid3).toFloat()

    private val textSizeGrid1: Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, displayMetrics)
    private val textSizeGrid2: Float = context.getPixels(R.dimen.proxy_text_size).toFloat()
    private val textSizeGrid3: Float = context.getPixels(R.dimen.proxy_text_size_grid3).toFloat()

    private val subtitleSizeGrid1: Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, displayMetrics)
    private val subtitleSizeGrid2: Float = context.getPixels(R.dimen.proxy_subtitle_size).toFloat()
    private val subtitleSizeGrid3: Float = context.getPixels(R.dimen.proxy_subtitle_size_grid3).toFloat()

    val contentPadding: Float
        get() = when (proxyLine) {
            1 -> contentPaddingGrid1
            3 -> contentPaddingGrid3
            else -> contentPaddingGrid2
        }

    val contentPaddingVertical: Float
        get() = when (proxyLine) {
            1 -> contentPaddingVerticalGrid1
            3 -> contentPaddingVerticalGrid3
            else -> contentPaddingVerticalGrid2
        }

    val textMargin: Float
        get() = if (proxyLine == 3) textMarginGrid3 else textMarginGrid2

    val textSize: Float
        get() = when (proxyLine) {
            1 -> textSizeGrid1
            3 -> textSizeGrid3
            else -> textSizeGrid2
        }

    val subtitleTextSize: Float
        get() = when (proxyLine) {
            1 -> subtitleSizeGrid1
            3 -> subtitleSizeGrid3
            else -> subtitleSizeGrid2
        }

    val delayPillPaddingHorizontal: Float
        get() = if (proxyLine == 3) density * 4.5f else density * 5.5f

    val delayPillPaddingVertical: Float
        get() = if (proxyLine == 3) density * 1.6f else density * 2.0f

    val delayGap: Float
        get() = if (proxyLine == 3) density * 5f else density * 6f

    val minCardInnerHeight: Float
        get() = when (proxyLine) {
            1 -> density * 50f
            3 -> density * 44f
            else -> density * 48f
        }

    val shadow = Color.argb(
        0x0C,
        Color.red(Color.DKGRAY),
        Color.green(Color.DKGRAY),
        Color.blue(Color.DKGRAY),
    )

    val cardRadius: Float = context.getPixels(R.dimen.proxy_card_radius).toFloat()
    var cardOffset: Float = context.getPixels(R.dimen.proxy_card_offset).toFloat()
}
