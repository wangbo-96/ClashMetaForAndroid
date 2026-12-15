package com.github.kr328.clash.design.model

import android.graphics.Color
import androidx.annotation.StringRes
import com.github.kr328.clash.design.R

/**
 * 全局应用背景类型定义：
 * 仅保留默认（无色高通透液态玻璃背景）与用户相册自定义图片两项。
 */
enum class AppBackground(@StringRes val titleRes: Int) {
    Default(R.string.background_default),
    CustomImage(R.string.background_custom_image);

    /**
     * 当前背景是否启用高通透液态玻璃视觉风格（默认与相册自定义图片均开启）。
     */
    val isCustomVisual: Boolean
        get() = true

    /**
     * 返回默认背景在浅色或暗黑模式下的中性渐变色板（从左上到右下）；
     * 相册图片模式返回空数组，由用户位图渲染。
     */
    fun paletteColors(isNight: Boolean): IntArray {
        return when (this) {
            CustomImage -> IntArray(0)
            Default -> if (isNight) {
                intArrayOf(
                    Color.parseColor("#12161F"),
                    Color.parseColor("#19202C"),
                    Color.parseColor("#0B0E14")
                )
            } else {
                intArrayOf(
                    Color.parseColor("#E4EAF2"),
                    Color.parseColor("#F5F7FA"),
                    Color.parseColor("#DCE3EE")
                )
            }
        }
    }
}
