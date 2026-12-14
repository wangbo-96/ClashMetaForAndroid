package com.github.kr328.clash.design.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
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
 * 代理节点卡片的绘制配置（支持原版大圆角柔和描边与澎湃OS 柔光玻璃卡片两种形态）。
 */
class ProxyViewConfig(val context: Context, var proxyLine: Int) {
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
     * 同步当前全局背景设置，供 ProxyView 切换原版纯色或澎湃OS 柔光玻璃绘制逻辑。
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

    val unselectedControl = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    val unselectedSubtextControl = context.resolveThemedColor(R.attr.colorClashTextSecondary)
    val unselectedBackground: Int
        get() {
            if (proxyLine == 1) {
                return if (background.isCustomVisual) {
                    val palette = SoftGlassDrawable.resolveGlassPalette(background, isNight)
                    Color.argb(
                        (Color.alpha(palette.fillBottom) * 0.72f).toInt(),
                        Color.red(palette.fillBottom),
                        Color.green(palette.fillBottom),
                        Color.blue(palette.fillBottom)
                    )
                } else {
                    Color.TRANSPARENT
                }
            }
            return if (background.isCustomVisual) {
                SoftGlassDrawable.resolveGlassPalette(background, isNight).fillTop
            } else {
                colorSurface
            }
        }

    // 卡片描边与延迟语义色（绿色低延迟 / 琥珀色中等 / 珊瑚红偏高）
    val cardBorder = context.resolveThemedColor(R.attr.colorClashCardBorder)
    val cardBorderWidth = context.getPixels(R.dimen.card_stroke_width).toFloat()
    val delayFastColor = context.getColorCompat(R.color.color_delay_fast)
    val delayMediumColor = context.getColorCompat(R.color.color_delay_medium)
    val delaySlowColor = context.getColorCompat(R.color.color_delay_slow)

    val layoutPadding = context.getPixels(R.dimen.proxy_layout_padding).toFloat()
    val contentPadding
        get() = if (proxyLine == 2) context.getPixels(R.dimen.proxy_content_padding).toFloat() else context.getPixels(R.dimen.proxy_content_padding_grid3).toFloat()
    val textMargin
        get() = if (proxyLine == 2) context.getPixels(R.dimen.proxy_text_margin).toFloat() else context.getPixels(R.dimen.proxy_text_margin_grid3).toFloat()
    val textSize
        get() = if (proxyLine == 2) context.getPixels(R.dimen.proxy_text_size).toFloat() else context.getPixels(R.dimen.proxy_text_size_grid3).toFloat()

    // 采用柔和微影，配合 1dp 细描边呈现 Material You 扁平层次
    val shadow = Color.argb(
        0x0A,
        Color.red(Color.DKGRAY),
        Color.green(Color.DKGRAY),
        Color.blue(Color.DKGRAY),
    )

    val cardRadius = context.getPixels(R.dimen.proxy_card_radius).toFloat()
    var cardOffset = context.getPixels(R.dimen.proxy_card_offset).toFloat()
}
