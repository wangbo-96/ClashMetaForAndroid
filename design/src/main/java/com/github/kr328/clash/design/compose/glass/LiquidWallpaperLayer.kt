package com.github.kr328.clash.design.compose.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.max

/**
 * 全屏全局壁纸层（Layer 0）：
 * - 统一渲染默认纯净无色液态背景（中性渐变与柔和环境光晕）；
 * - 若传入 [wallBackdrop]，自动挂载 `Modifier.layerBackdrop(wallBackdrop)` 供上层卡片光学折射采样。
 */
@Composable
fun LiquidWallpaperLayer(
    modifier: Modifier = Modifier,
    isNight: Boolean = LocalIsNight.current,
    frostedForTextPage: Boolean = false,
    wallBackdrop: LayerBackdrop? = null,
) {
    val windowBgColor = ClashLiquidTheme.colors.windowBackground
    val backdropModifier = if (wallBackdrop != null) {
        modifier.fillMaxSize().layerBackdrop(wallBackdrop)
    } else {
        modifier.fillMaxSize()
    }

    Box(
        modifier = backdropModifier.background(windowBgColor)
    ) {
        DefaultLiquidWallpaper(
            isNight = isNight,
            frostedForTextPage = frostedForTextPage,
        )
    }
}

@Composable
private fun DefaultLiquidWallpaper(
    isNight: Boolean,
    frostedForTextPage: Boolean,
) {
    // 浅色与暗黑模式下的中性背景渐变色板（左上到右下）
    val paletteColors = remember(isNight) {
        if (isNight) {
            listOf(Color(0xFF12161F), Color(0xFF19202C), Color(0xFF0B0E14))
        } else {
            listOf(Color(0xFFE4EAF2), Color(0xFFF5F7FA), Color(0xFFDCE3EE))
        }
    }
    if (paletteColors.isEmpty()) return

    val topGlowColor = remember(isNight) {
        if (isNight) Color(0x36CBD5E1) else Color(0xB8FFFFFF)
    }
    val midAccentGlowColor = remember(isNight) {
        if (isNight) Color(0x1EE2E8F0) else Color(0x4CFFFFFF)
    }
    val bottomGlowColor = remember(isNight) {
        if (isNight) Color(0x2A94A3B8) else Color(0x52C8D3E4)
    }
    val textVeilColor = if (isNight) Color(0x2E0B0E14) else Color(0x38FFFFFF)

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawRect(
            brush = Brush.linearGradient(
                colors = paletteColors,
                start = Offset.Zero,
                end = Offset(w, h),
            )
        )

        val radius = max(w, h) * 0.62f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(topGlowColor, Color.Transparent),
                center = Offset(w * 0.18f, h * 0.14f),
                radius = radius,
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(midAccentGlowColor, Color.Transparent),
                center = Offset(w * 0.78f, h * 0.28f),
                radius = radius * 0.78f,
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(bottomGlowColor, Color.Transparent),
                center = Offset(w * 0.85f, h * 0.82f),
                radius = radius,
            )
        )

        if (frostedForTextPage) {
            drawRect(color = textVeilColor)
        }
    }
}

/**
 * 标准三层 Backdrop 液态玻璃根容器：
 * - Layer 0：全局壁纸层（挂载 `wallBackdrop`，供首页/卡片独立采样壁纸）；
 * - Layer 1：页面导航内容层（与壁纸共同包裹进 `contentBackdrop`，供上层悬浮 Chrome 与浮层实时光学折射）；
 * - Layer 2/3：[overlay] 浮层插槽（顶栏、底部液态导航栏、Toast、模态弹窗），直接通过
 *   [LocalWallBackdrop] 与 [LocalContentBackdrop] 读取采样源，彻底杜绝自采样递归。
 */
@Composable
fun LiquidBackdropContainer(
    modifier: Modifier = Modifier,
    frostedForTextPage: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallLayerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val contentLayerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null

    val providedWallBackdrop = wallLayerBackdrop ?: emptyBackdrop()
    val providedContentBackdrop = contentLayerBackdrop ?: emptyBackdrop()

    Box(modifier = modifier.fillMaxSize()) {
        // Layer 0 + Layer 1：仅在启用完整实时光学折射档位（API 33+）时录制 Backdrop；
        // content() 位于 contentLayerBackdrop 录制子树内部，因此将其 LocalContentBackdrop 安全收敛为
        // 已录制完成的 wallBackdrop，彻底杜绝内容页内的 LiquidTopBar / clashLiquidGlass 触发自采样递归。
        CompositionLocalProvider(
            LocalWallBackdrop provides providedWallBackdrop,
            LocalContentBackdrop provides providedWallBackdrop,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (contentLayerBackdrop != null) {
                            Modifier.layerBackdrop(contentLayerBackdrop)
                        } else {
                            Modifier
                        }
                    )
            ) {
                LiquidWallpaperLayer(
                    frostedForTextPage = frostedForTextPage,
                    wallBackdrop = wallLayerBackdrop,
                )
                content()
            }
        }

        // Layer 2 & Layer 3：悬浮导航栏、Toast 与模态对话框，位于录制容器之外，安全采样完整 contentBackdrop
        CompositionLocalProvider(
            LocalWallBackdrop provides providedWallBackdrop,
            LocalContentBackdrop provides providedContentBackdrop,
        ) {
            overlay()
        }
    }
}
