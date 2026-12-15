package com.github.kr328.clash.design.compose.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.buildIosContinuousRoundedRectPath
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import kotlin.math.min

/**
 * 徽章几何形态：苹果连续圆角方形（[Squircle]）或正圆玻璃透镜（[Circle]）。
 */
enum class LiquidBadgeShape {
    Squircle,
    Circle,
}

/**
 * 徽章视觉样式（忠实对应 `IosIconBadgeDrawable.Tone`）：
 * - [Primary]：各功能项统一中性液态玻璃底座；
 * - [Neutral]：停止态中性石墨灰玻璃；
 * - [OnJewel]：运行态宝石大卡上的纯白通透玻璃；
 * - [BrandCrystal]：顶部品牌 Logo 专用水晶圆环底座；
 * - [Danger]：删除/危险操作专用红调液态玻璃底座。
 */
enum class LiquidBadgeTone {
    Primary,
    Neutral,
    OnJewel,
    BrandCrystal,
    Danger,
}

/**
 * Apple 连续平滑圆角（Squircle）Compose [Shape]：
 * 使用与 `IosIconBadgeDrawable.buildSquirclePath` 一致的 4 段对称三次贝塞尔曲线，消除直线到圆弧的曲率折角。
 */
@Immutable
data class SquircleShape(
    val cornerRatio: Float = 0.285f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        buildSquirclePath(
            path = path,
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = size.height,
            cornerRadius = min(size.width, size.height) * cornerRatio,
        )
        return Outline.Generic(path)
    }
}

/**
 * 解析徽章在当前日夜与主题下的前景图标推荐着色。
 */
@Composable
fun resolveLiquidBadgeGlyphColor(tone: LiquidBadgeTone): Color {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    return when (tone) {
        LiquidBadgeTone.Primary, LiquidBadgeTone.BrandCrystal -> colors.onPrimaryContainer
        LiquidBadgeTone.Neutral -> if (isNight) Color(0xFFE2E8F0) else Color(0xFF475569)
        LiquidBadgeTone.OnJewel -> if (isClearHighlight && !isNight) colors.textPrimary else colors.onHero
        LiquidBadgeTone.Danger -> if (isNight) Color(0xFFF87171) else Color(0xFFDC2626)
    }
}

/**
 * 仿 iOS 26 液态玻璃主题色图标徽章（Vector 图标重载）。
 */
@Composable
fun LiquidIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 40.dp,
    glyphScale: Float = 0.54f,
    tone: LiquidBadgeTone = LiquidBadgeTone.Primary,
    shape: LiquidBadgeShape = LiquidBadgeShape.Squircle,
    tintGlyph: Boolean = true,
) {
    LiquidIconBadge(
        modifier = modifier,
        size = size,
        tone = tone,
        shape = shape,
    ) { glyphColor ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (tintGlyph) glyphColor else Color.Unspecified,
            modifier = Modifier.size(size * glyphScale),
        )
    }
}

/**
 * 仿 iOS 26 液态玻璃主题色图标徽章（Painter / Drawable 资源重载）。
 */
@Composable
fun LiquidIconBadge(
    painter: Painter,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 40.dp,
    glyphScale: Float = 0.54f,
    tone: LiquidBadgeTone = LiquidBadgeTone.Primary,
    shape: LiquidBadgeShape = LiquidBadgeShape.Squircle,
    tintGlyph: Boolean = true,
) {
    LiquidIconBadge(
        modifier = modifier,
        size = size,
        tone = tone,
        shape = shape,
    ) { glyphColor ->
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            tint = if (tintGlyph) glyphColor else Color.Unspecified,
            modifier = Modifier.size(size * glyphScale),
        )
    }
}

/**
 * 仿 iOS 26 液态玻璃主题色图标徽章核心容器（支持自定义内部图标或品牌 Logo 内容）。
 */
@Composable
fun LiquidIconBadge(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tone: LiquidBadgeTone = LiquidBadgeTone.Primary,
    shape: LiquidBadgeShape = LiquidBadgeShape.Squircle,
    content: @Composable BoxScope.(glyphColor: Color) -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val glassTier = LocalGlassRenderTier.current
    val isGlassOff = glassTier == GlassRenderTier.Off
    val isClearDefault = colors.isClearLiquidDefault
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val glyphColor = resolveLiquidBadgeGlyphColor(tone)
    val accent = when (tone) {
        LiquidBadgeTone.Primary, LiquidBadgeTone.BrandCrystal -> colors.primary
        LiquidBadgeTone.Neutral -> if (isNight) Color(0xFF98A2B3) else Color(0xFF6B7280)
        LiquidBadgeTone.OnJewel -> Color.White
        LiquidBadgeTone.Danger -> if (isNight) Color(0xFFF87171) else Color(0xFFDC2626)
    }

    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val w = this.size.width.coerceAtLeast(1f)
                val h = this.size.height.coerceAtLeast(1f)
                val minSide = min(w, h)
                val rimWidthPx = if (isGlassOff) 1.dp.toPx() else 0.65.dp.toPx()
                val halfRim = rimWidthPx * 0.5f

                val badgePath = Path()
                val rimPath = Path()
                if (shape == LiquidBadgeShape.Circle) {
                    badgePath.addOval(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
                    rimPath.addOval(
                        androidx.compose.ui.geometry.Rect(
                            halfRim,
                            halfRim,
                            w - halfRim,
                            h - halfRim,
                        )
                    )
                } else {
                    val cornerRadius = minSide * 0.285f
                    buildSquirclePath(badgePath, 0f, 0f, w, h, cornerRadius)
                    buildSquirclePath(
                        rimPath,
                        halfRim,
                        halfRim,
                        w - halfRim,
                        h - halfRim,
                        (cornerRadius - halfRim).coerceAtLeast(2f),
                    )
                }

                // 关闭液态玻璃档位时，回落为扁平纯色染底 + 1dp 细描边，不绘制镜面高光与菲涅尔边
                if (isGlassOff) {
                    val solidFill = when (tone) {
                        LiquidBadgeTone.Primary, LiquidBadgeTone.BrandCrystal -> colors.primaryContainer
                        LiquidBadgeTone.Neutral -> colors.surfaceVariant
                        LiquidBadgeTone.OnJewel -> lerp(colors.heroStart, Color.White, 0.18f)
                        LiquidBadgeTone.Danger -> if (isNight) Color(0xFF331D22) else Color(0xFFFEE2E2)
                    }
                    val solidBorder = when (tone) {
                        LiquidBadgeTone.OnJewel -> Color.White.copy(alpha = 0.28f)
                        LiquidBadgeTone.Danger -> accent.copy(alpha = if (isNight) 0.36f else 0.28f)
                        else -> colors.cardBorder
                    }
                    return@drawWithCache onDrawBehind {
                        drawPath(path = badgePath, color = solidFill)
                        drawPath(
                            path = rimPath,
                            color = solidBorder,
                            style = Stroke(width = rimWidthPx),
                        )
                    }
                }

                val domeInsetX = minSide * 0.08f
                val domeTop = 0.8.dp.toPx()
                val domeBottom = h * 0.48f

                val bodyBrush: Brush
                val spotBrush: Brush
                val domeBrush: Brush
                val rimBrush: Brush

                when (tone) {
                    LiquidBadgeTone.OnJewel -> {
                        if (isClearHighlight && !isNight) {
                            // 浅色默认透明液态运行大卡上的高通透冰晶徽章，配深色图标与银白反光边
                            bodyBrush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 224f / 255f),
                                0.54f to Color(0xFFE2E8F0).copy(alpha = 166f / 255f),
                                1f to Color.White.copy(alpha = 204f / 255f),
                            )
                            spotBrush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = 172f / 255f), Color.Transparent),
                                center = Offset(w * 0.28f, h * 0.20f),
                                radius = minSide * 0.72f,
                            )
                            domeBrush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 168f / 255f), Color.Transparent),
                                startY = domeTop,
                                endY = domeBottom,
                            )
                            rimBrush = Brush.linearGradient(
                                0f to Color.White.copy(alpha = 152f / 255f),
                                0.52f to Color(0xFF64748B).copy(alpha = 68f / 255f),
                                1f to Color.White.copy(alpha = 120f / 255f),
                                start = Offset.Zero,
                                end = Offset(w, h),
                            )
                        } else {
                            bodyBrush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = (if (isNight) 68f else 86f) / 255f),
                                0.54f to Color.White.copy(alpha = (if (isNight) 40f else 52f) / 255f),
                                1f to Color.White.copy(alpha = (if (isNight) 58f else 70f) / 255f),
                            )
                            spotBrush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (if (isNight) 72f else 96f) / 255f),
                                    Color.Transparent,
                                ),
                                center = Offset(w * 0.28f, h * 0.20f),
                                radius = minSide * 0.72f,
                            )
                            domeBrush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (if (isNight) 66f else 92f) / 255f),
                                    Color.Transparent,
                                ),
                                startY = domeTop,
                                endY = domeBottom,
                            )
                            rimBrush = Brush.linearGradient(
                                0f to Color.White.copy(alpha = 138f / 255f),
                                0.52f to Color.White.copy(alpha = 48f / 255f),
                                1f to Color.White.copy(alpha = 104f / 255f),
                                start = Offset.Zero,
                                end = Offset(w, h),
                            )
                        }
                    }

                    LiquidBadgeTone.BrandCrystal -> {
                        val bodyTop = if (isNight) {
                            if (isClearDefault) {
                                Color.White.copy(alpha = 52f / 255f)
                            } else {
                                lerp(Color(0xFF1A1E24), accent, 0.20f).copy(alpha = 205f / 255f)
                            }
                        } else {
                            if (isClearDefault) {
                                Color.White.copy(alpha = 198f / 255f)
                            } else {
                                lerp(Color.White, accent, 0.10f).copy(alpha = 232f / 255f)
                            }
                        }
                        val bodyMid = if (isNight) {
                            if (isClearDefault) {
                                Color(0xFFCBD5E1).copy(alpha = 28f / 255f)
                            } else {
                                lerp(Color(0xFF12161B), accent, 0.14f).copy(alpha = 186f / 255f)
                            }
                        } else {
                            if (isClearDefault) {
                                Color(0xFFE8EEF6).copy(alpha = 156f / 255f)
                            } else {
                                lerp(Color.White, accent, 0.16f).copy(alpha = 210f / 255f)
                            }
                        }
                        val bodyBottom = if (isNight) {
                            if (isClearDefault) {
                                Color(0xFFE2E8F0).copy(alpha = 46f / 255f)
                            } else {
                                lerp(Color(0xFF181C22), accent, 0.24f).copy(alpha = 210f / 255f)
                            }
                        } else {
                            if (isClearDefault) {
                                Color.White.copy(alpha = 184f / 255f)
                            } else {
                                lerp(Color.White, accent, 0.12f).copy(alpha = 226f / 255f)
                            }
                        }

                        bodyBrush = Brush.verticalGradient(
                            0f to bodyTop,
                            0.55f to bodyMid,
                            1f to bodyBottom,
                        )
                        spotBrush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isNight) 58f else 150f) / 255f),
                                Color.Transparent,
                            ),
                            center = Offset(w * 0.28f, h * 0.22f),
                            radius = minSide * 0.68f,
                        )
                        domeBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isNight) 52f else 140f) / 255f),
                                Color.Transparent,
                            ),
                            startY = domeTop,
                            endY = domeBottom,
                        )
                        rimBrush = Brush.linearGradient(
                            0f to Color.White.copy(alpha = (if (isNight) 114f else 156f) / 255f),
                            0.5f to if (isClearDefault) {
                                Color(0xFF94A3B8).copy(alpha = (if (isNight) 54f else 66f) / 255f)
                            } else {
                                accent.copy(alpha = (if (isNight) 54f else 58f) / 255f)
                            },
                            1f to Color.White.copy(alpha = (if (isNight) 84f else 124f) / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }

                    LiquidBadgeTone.Primary, LiquidBadgeTone.Neutral -> {
                        val useClearGlass = isClearDefault && tone == LiquidBadgeTone.Primary
                        val darkBase = Color(0xFF1A1E24)
                        val topFill = when {
                            useClearGlass && isNight -> Color.White.copy(alpha = 52f / 255f)
                            useClearGlass -> Color.White.copy(alpha = 192f / 255f)
                            isNight -> lerp(darkBase, accent, 0.34f).copy(alpha = 198f / 255f)
                            else -> lerp(Color.White, accent, 0.16f).copy(alpha = 226f / 255f)
                        }
                        val midFill = when {
                            useClearGlass && isNight -> Color(0xFFCBD5E1).copy(alpha = 28f / 255f)
                            useClearGlass -> Color(0xFFE6ECF5).copy(alpha = 148f / 255f)
                            isNight -> lerp(darkBase, accent, 0.22f).copy(alpha = 174f / 255f)
                            else -> lerp(Color.White, accent, 0.23f).copy(alpha = 206f / 255f)
                        }
                        val bottomFill = when {
                            useClearGlass && isNight -> Color(0xFFE2E8F0).copy(alpha = 44f / 255f)
                            useClearGlass -> Color.White.copy(alpha = 176f / 255f)
                            isNight -> lerp(darkBase, accent, 0.30f).copy(alpha = 192f / 255f)
                            else -> lerp(Color.White, accent, 0.19f).copy(alpha = 220f / 255f)
                        }

                        bodyBrush = Brush.verticalGradient(
                            0f to topFill,
                            0.52f to midFill,
                            1f to bottomFill,
                        )
                        spotBrush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isNight) 54f else 148f) / 255f),
                                Color.Transparent,
                            ),
                            center = Offset(w * 0.26f, h * 0.18f),
                            radius = minSide * 0.72f,
                        )
                        domeBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isNight) 44f else 132f) / 255f),
                                Color.Transparent,
                            ),
                            startY = domeTop,
                            endY = domeBottom,
                        )

                        val rimTop = when {
                            useClearGlass && isNight -> Color.White.copy(alpha = 112f / 255f)
                            isNight -> lerp(accent, Color.White, 0.62f).copy(alpha = 104f / 255f)
                            else -> Color.White.copy(alpha = 148f / 255f)
                        }
                        val rimMid = if (useClearGlass) {
                            Color(0xFF94A3B8).copy(alpha = (if (isNight) 52f else 62f) / 255f)
                        } else {
                            accent.copy(alpha = (if (isNight) 52f else 54f) / 255f)
                        }
                        val rimBottom = when {
                            useClearGlass && isNight -> Color(0xFFE2E8F0).copy(alpha = 82f / 255f)
                            useClearGlass -> Color.White.copy(alpha = 116f / 255f)
                            isNight -> lerp(accent, Color.White, 0.45f).copy(alpha = 78f / 255f)
                            else -> lerp(accent, Color.White, 0.72f).copy(alpha = 116f / 255f)
                        }
                        rimBrush = Brush.linearGradient(
                            0f to rimTop,
                            0.5f to rimMid,
                            1f to rimBottom,
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }

                    LiquidBadgeTone.Danger -> {
                        val darkDangerBase = Color(0xFF22181A)
                        val topFill = if (isNight) {
                            lerp(darkDangerBase, accent, 0.34f).copy(alpha = 204f / 255f)
                        } else {
                            lerp(Color.White, accent, 0.14f).copy(alpha = 232f / 255f)
                        }
                        val midFill = if (isNight) {
                            lerp(darkDangerBase, accent, 0.22f).copy(alpha = 178f / 255f)
                        } else {
                            lerp(Color.White, accent, 0.21f).copy(alpha = 214f / 255f)
                        }
                        val bottomFill = if (isNight) {
                            lerp(darkDangerBase, accent, 0.28f).copy(alpha = 196f / 255f)
                        } else {
                            lerp(Color.White, accent, 0.17f).copy(alpha = 226f / 255f)
                        }

                        bodyBrush = Brush.verticalGradient(
                            0f to topFill,
                            0.52f to midFill,
                            1f to bottomFill,
                        )
                        spotBrush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isNight) 58f else 152f) / 255f),
                                Color.Transparent,
                            ),
                            center = Offset(w * 0.26f, h * 0.18f),
                            radius = minSide * 0.72f,
                        )
                        domeBrush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (isNight) 48f else 136f) / 255f),
                                Color.Transparent,
                            ),
                            startY = domeTop,
                            endY = domeBottom,
                        )
                        rimBrush = Brush.linearGradient(
                            0f to if (isNight) {
                                lerp(accent, Color.White, 0.58f).copy(alpha = 112f / 255f)
                            } else {
                                Color.White.copy(alpha = 154f / 255f)
                            },
                            0.5f to accent.copy(alpha = (if (isNight) 64f else 60f) / 255f),
                            1f to lerp(accent, Color.White, if (isNight) 0.42f else 0.70f)
                                .copy(alpha = (if (isNight) 88f else 120f) / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }
                }

                onDrawBehind {
                    clipPath(badgePath) {
                        drawPath(path = badgePath, brush = bodyBrush)
                        drawPath(path = badgePath, brush = spotBrush)
                        val domeH = (domeBottom - domeTop).coerceAtLeast(1f)
                        if (w > domeInsetX * 2f) {
                            drawRoundRect(
                                brush = domeBrush,
                                topLeft = Offset(domeInsetX, domeTop),
                                size = Size(w - domeInsetX * 2f, domeH),
                                cornerRadius = CornerRadius(domeH * 0.6f, domeH * 0.6f),
                            )
                        }
                    }
                    drawPath(
                        path = rimPath,
                        brush = rimBrush,
                        style = Stroke(width = rimWidthPx),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content(glyphColor)
    }
}

private fun buildSquirclePath(
    path: Path,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerRadius: Float,
) {
    buildIosContinuousRoundedRectPath(
        outPath = path,
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        topLeftRadius = cornerRadius,
    )
}
