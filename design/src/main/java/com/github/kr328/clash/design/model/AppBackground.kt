package com.github.kr328.clash.design.model

import android.graphics.Color
import androidx.annotation.StringRes
import com.github.kr328.clash.design.R

/**
 * 全局应用背景类型定义。
 * 包含默认底色、6 套日夜自适应预设（4 套柔和渐变 + 护眼柔纸 + 纯粹极简）以及用户相册自定义图片。
 */
enum class AppBackground(@StringRes val titleRes: Int) {
    Default(R.string.background_default),
    MintMist(R.string.background_mint_mist),
    OceanBreeze(R.string.background_ocean_breeze),
    TwilightLavender(R.string.background_twilight_lavender),
    WarmPeach(R.string.background_warm_peach),
    SoftPaper(R.string.background_soft_paper),
    PureMinimal(R.string.background_pure_minimal),
    CustomImage(R.string.background_custom_image);

    /**
     * 当前背景是否为除默认纯色外的自定义视觉样式（需要启用柔光玻璃卡片效果）。
     */
    val isCustomVisual: Boolean
        get() = this != Default

    /**
     * 返回当前背景在浅色或暗黑模式下的渐变色板（从左上到右下）；
     * 默认模式与相册图片模式返回空数组，由主题底色或位图渲染。
     */
    fun paletteColors(isNight: Boolean): IntArray {
        return when (this) {
            Default, CustomImage -> IntArray(0)
            MintMist -> if (isNight) {
                intArrayOf(
                    Color.parseColor("#0A2220"),
                    Color.parseColor("#112F2C"),
                    Color.parseColor("#081918")
                )
            } else {
                intArrayOf(
                    Color.parseColor("#D9F7EF"),
                    Color.parseColor("#EEF8F5"),
                    Color.parseColor("#CFEFE7")
                )
            }
            OceanBreeze -> if (isNight) {
                intArrayOf(
                    Color.parseColor("#0A1A2D"),
                    Color.parseColor("#132941"),
                    Color.parseColor("#081320")
                )
            } else {
                intArrayOf(
                    Color.parseColor("#D8ECFD"),
                    Color.parseColor("#EFF6FC"),
                    Color.parseColor("#CEE4FC")
                )
            }
            TwilightLavender -> if (isNight) {
                intArrayOf(
                    Color.parseColor("#1A132C"),
                    Color.parseColor("#261D3E"),
                    Color.parseColor("#110C1D")
                )
            } else {
                intArrayOf(
                    Color.parseColor("#EAE0FC"),
                    Color.parseColor("#F5F0FD"),
                    Color.parseColor("#DFD9FB")
                )
            }
            WarmPeach -> if (isNight) {
                intArrayOf(
                    Color.parseColor("#271915"),
                    Color.parseColor("#35221C"),
                    Color.parseColor("#19100E")
                )
            } else {
                intArrayOf(
                    Color.parseColor("#FDE7DB"),
                    Color.parseColor("#FDF3EC"),
                    Color.parseColor("#F8DDD2")
                )
            }
            SoftPaper -> if (isNight) {
                intArrayOf(
                    Color.parseColor("#1B1915"),
                    Color.parseColor("#151310")
                )
            } else {
                intArrayOf(
                    Color.parseColor("#F6F1E7"),
                    Color.parseColor("#EFE9DB")
                )
            }
            PureMinimal -> if (isNight) {
                intArrayOf(
                    Color.parseColor("#000000"),
                    Color.parseColor("#000000")
                )
            } else {
                intArrayOf(
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#FFFFFF")
                )
            }
        }
    }
}
