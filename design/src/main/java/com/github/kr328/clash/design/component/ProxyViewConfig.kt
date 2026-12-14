package com.github.kr328.clash.design.component

import android.content.Context
import android.graphics.Color
import com.github.kr328.clash.common.compat.getColorCompat
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.resolveThemedColor
import com.github.kr328.clash.design.util.resolveThemedResourceId

/**
 * 代理节点卡片的绘制配置（方案 A：大圆角柔和描边 + 延迟语义色）。
 */
class ProxyViewConfig(val context: Context, var proxyLine: Int) {
    private val colorSurface = context.resolveThemedColor(com.google.android.material.R.attr.colorSurface)

    val clickableBackground =
        context.resolveThemedResourceId(android.R.attr.selectableItemBackground)

    val selectedControl = context.resolveThemedColor(com.google.android.material.R.attr.colorOnPrimary)
    val selectedBackground = context.resolveThemedColor(com.google.android.material.R.attr.colorPrimary)

    val unselectedControl = context.resolveThemedColor(com.google.android.material.R.attr.colorOnSurface)
    val unselectedSubtextControl = context.resolveThemedColor(R.attr.colorClashTextSecondary)
    val unselectedBackground: Int
        get() = if (proxyLine == 1) Color.TRANSPARENT else colorSurface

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
