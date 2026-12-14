package com.github.kr328.clash.design.model

/**
 * 与背景联动的同色系主题强调色方案（Material You / 澎湃OS 莫奈同色体系）。
 * 覆盖主色、浅容器色、运行状态大卡片渐变及提示胶囊配色，由 Compose `ClashLiquidTheme` 实时驱动。
 */
enum class AppAccent {
    Mint,      // 薄荷青（默认 / 薄荷晨雾 / 纯粹极简）
    Ocean,     // 晴海蓝（海风蓝 / 蓝色系照片）
    Lavender,  // 暮色紫（暮色紫 / 紫色系照片）
    Peach,     // 暖阳桃橙（暖阳桃 / 橙红夕阳系照片）
    Rose,      // 绯樱粉（粉色/玫瑰系照片）
    Sage,      // 温润暖棕（护眼柔纸 / 复古大地系照片）
    Slate,     // 极简石墨（黑白/极低饱和照片）
}
