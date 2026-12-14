package com.github.kr328.clash.design.compose.screen.proxy

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import kotlin.math.max
import kotlin.math.min

@Immutable
private data class ProxyCardMetrics(
    val padHorizontal: Dp,
    val padVertical: Dp,
    val textMargin: Dp,
    val titleSize: TextUnit,
    val subtitleSize: TextUnit,
    val delayPillPadH: Dp,
    val delayPillPadV: Dp,
    val delayGap: Dp,
    val minHeight: Dp,
)

private val MetricsGrid1 = ProxyCardMetrics(
    padHorizontal = 12.dp,
    padVertical = 8.dp,
    textMargin = 5.dp,
    titleSize = 12.sp,
    subtitleSize = 10.sp,
    delayPillPadH = 5.5.dp,
    delayPillPadV = 2.dp,
    delayGap = 6.dp,
    minHeight = 50.dp,
)

private val MetricsGrid2 = ProxyCardMetrics(
    padHorizontal = 10.dp,
    padVertical = 7.dp,
    textMargin = 5.dp,
    titleSize = 11.sp,
    subtitleSize = 9.5.sp,
    delayPillPadH = 5.5.dp,
    delayPillPadV = 2.dp,
    delayGap = 6.dp,
    minHeight = 48.dp,
)

private val MetricsGrid3 = ProxyCardMetrics(
    padHorizontal = 8.dp,
    padVertical = 6.dp,
    textMargin = 4.dp,
    titleSize = 10.sp,
    subtitleSize = 9.sp,
    delayPillPadH = 4.5.dp,
    delayPillPadV = 1.6.dp,
    delayGap = 5.dp,
    minHeight = 44.dp,
)

private val ProxyCardShape = RoundedCornerShape(14.dp)
private val DelayPillShape = RoundedCornerShape(50)

private val DefaultUnselectedLightPalette = LiquidGlassPalette(
    fillTop = Color(0xF2FFFFFF),
    fillMid = Color(0xE8F8FCFB),
    fillBottom = Color(0xF0FDFFFE),
    domeGlossTop = Color(0xBEFFFFFF),
    ambientSpot = Color(0x5FFFFFFF),
    causticMid = Color(0x2894C4BC),
    causticBottom = Color(0x96FFFFFF),
    rimTop = Color(0xFFFFFFFF),
    rimMid = Color(0xB0D0DEDB),
    rimBottom = Color(0xE1FFFFFF),
)

private val DefaultUnselectedDarkPalette = LiquidGlassPalette(
    fillTop = Color(0xE41C2A28),
    fillMid = Color(0xE0141F1D),
    fillBottom = Color(0xE8182422),
    domeGlossTop = Color(0x28FFFFFF),
    ambientSpot = Color(0x1A5EEAD4),
    causticMid = Color(0x205EEAD4),
    causticBottom = Color(0x34FFFFFF),
    rimTop = Color(0x6CFFFFFF),
    rimMid = Color(0x2E5EA098),
    rimBottom = Color(0x4EFFFFFF),
)

/**
 * 120Hz 高性能代理节点卡片（Liquid Glass 8×2 极细小字号紧凑布局）：
 * - **严禁使用 `drawBackdrop` / AGSL `lens` / 离屏 `RenderNode`**，纯 `drawWithCache` 绘制清透玻璃与选中态宝石光泽；
 * - 第一行全宽单行节点名，第二行左下协议类型 + 右下语义延迟胶囊，永不重叠；
 * - 支持 180ms 选中态平滑过渡、按压微缩反馈与 Android TV D-Pad `focusable()`。
 */
@Composable
internal fun ProxyNodeCard(
    node: ProxyNodeUiModel,
    proxyLine: Int,
    selectable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val background = LocalAppBackground.current
    val glassTier = LocalGlassRenderTier.current
    val themePalette = LocalLiquidPalette.current

    val metrics = when (proxyLine) {
        1 -> MetricsGrid1
        3 -> MetricsGrid3
        else -> MetricsGrid2
    }

    val useGlassLook = glassTier != GlassRenderTier.Off && !colors.isAmoledPureBlack
    val unselectedPalette = when {
        background.isCustomVisual -> themePalette
        isNight -> DefaultUnselectedDarkPalette
        else -> DefaultUnselectedLightPalette
    }

    val selectedProgress by animateFloatAsState(
        targetValue = if (node.selected) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "proxy_node_selected_progress",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (selectable && pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
        label = "proxy_node_press_scale",
    )

    val titleColor = lerp(colors.textPrimary, colors.onPrimary, selectedProgress)
    val subtitleColor = lerp(colors.textSecondary, colors.onPrimary.copy(alpha = 0.855f), selectedProgress)

    val hasDelay = node.delayMs in 1..Short.MAX_VALUE
    val delayTextColor: Color
    val delayPillBg: Color
    val delayPillBorder: Color
    if (hasDelay) {
        val semanticBase = when {
            node.delayMs <= 100 -> colors.delayFast
            node.delayMs <= 300 -> colors.delayMedium
            else -> colors.delaySlow
        }
        val unselectedDelayText = if (isNight) {
            lerp(semanticBase, Color.White, 0.30f)
        } else {
            lerp(semanticBase, Color.Black, 0.22f)
        }
        val unselectedDelayBg = semanticBase.copy(alpha = if (isNight) 46f / 255f else 34f / 255f)
        val unselectedDelayBorder = semanticBase.copy(alpha = if (isNight) 72f / 255f else 48f / 255f)

        val selectedDelayBg = Color.White.copy(alpha = if (isNight) 62f / 255f else 68f / 255f)
        val selectedDelayBorder = Color.White.copy(alpha = if (isNight) 104f / 255f else 118f / 255f)

        delayTextColor = lerp(unselectedDelayText, colors.onPrimary, selectedProgress)
        delayPillBg = lerp(unselectedDelayBg, selectedDelayBg, selectedProgress)
        delayPillBorder = lerp(unselectedDelayBorder, selectedDelayBorder, selectedProgress)
    } else {
        delayTextColor = subtitleColor
        delayPillBg = Color.Transparent
        delayPillBorder = Color.Transparent
    }

    val isCustomVisual = background.isCustomVisual
    val surfaceColor = colors.surface
    val cardBorderColor = colors.cardBorder
    val focusColor = colors.primary
    val heroStart = colors.heroStart
    val heroEnd = colors.heroEnd

    val clickModifier = if (selectable) {
        Modifier.clickable(
            role = Role.Button,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    } else {
        Modifier.focusable(interactionSource = interactionSource)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = metrics.minHeight)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(ProxyCardShape)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val outline = ProxyCardShape.createOutline(size, layoutDirection, this)
                val clipBoundary = outline.toPath()
                val cornerRadiusPx = 14.dp.toPx()

                val glassFillBrush = if (useGlassLook) {
                    Brush.verticalGradient(
                        0f to unselectedPalette.fillTop,
                        0.52f to unselectedPalette.fillMid,
                        1f to unselectedPalette.fillBottom,
                    )
                } else {
                    Brush.verticalGradient(listOf(surfaceColor, surfaceColor))
                }

                val domeInsetX = min(5.dp.toPx(), w * 0.1f)
                val domeTop = 1.dp.toPx()
                val domeHeight = (h * 0.46f - domeTop).coerceAtLeast(1f)
                val glassDomeBrush = Brush.verticalGradient(
                    colors = listOf(unselectedPalette.domeGlossTop, Color.Transparent),
                    startY = domeTop,
                    endY = domeTop + domeHeight,
                )
                val glassCausticBrush = Brush.linearGradient(
                    0f to Color.Transparent,
                    0.62f to unselectedPalette.causticMid,
                    1f to unselectedPalette.causticBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                val glassRimBrush = Brush.linearGradient(
                    0f to unselectedPalette.rimTop,
                    0.5f to unselectedPalette.rimMid,
                    1f to unselectedPalette.rimBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                val jewelStart = lerp(heroStart, Color.White, if (isNight) 0.10f else 0.14f)
                    .copy(alpha = (if (isCustomVisual) 228f else 242f) / 255f)
                val jewelEnd = heroEnd.copy(alpha = (if (isCustomVisual) 220f else 236f) / 255f)
                val selectedFillBrush = Brush.linearGradient(
                    colors = listOf(jewelStart, jewelEnd),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                val selectedSpotBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 58f else 82f) / 255f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.22f, h * 0.18f),
                    radius = max(w * 0.58f, h * 0.90f),
                )
                val selectedDomeBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 68f else 102f) / 255f),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeTop + domeHeight,
                )
                val selectedRimBrush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 215f / 255f),
                    0.5f to Color.White.copy(alpha = 78f / 255f),
                    1f to Color.White.copy(alpha = 175f / 255f),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                val causticStrokeW = 1.7.dp.toPx()
                val rimStrokeW = 2.1.dp.toPx()
                val selectedRimStrokeW = 2.3.dp.toPx()
                val solidBorderStrokeW = 2.dp.toPx()
                val focusBorderStrokeW = 3.dp.toPx()

                onDrawWithContent {
                    val sel = selectedProgress.coerceIn(0f, 1f)

                    if (sel < 0.999f) {
                        drawRect(brush = glassFillBrush)
                        if (useGlassLook && w > domeInsetX * 2f) {
                            drawRoundRect(
                                brush = glassDomeBrush,
                                topLeft = Offset(domeInsetX, domeTop),
                                size = Size(w - domeInsetX * 2f, domeHeight),
                                cornerRadius = CornerRadius(cornerRadiusPx * 0.72f, cornerRadiusPx * 0.72f),
                            )
                        }
                    }

                    if (sel > 0.001f) {
                        drawRect(brush = selectedFillBrush, alpha = sel)
                        if (useGlassLook) {
                            drawRect(brush = selectedSpotBrush, alpha = sel)
                            if (w > domeInsetX * 2f) {
                                drawRoundRect(
                                    brush = selectedDomeBrush,
                                    topLeft = Offset(domeInsetX, domeTop),
                                    size = Size(w - domeInsetX * 2f, domeHeight),
                                    cornerRadius = CornerRadius(cornerRadiusPx * 0.72f, cornerRadiusPx * 0.72f),
                                    alpha = sel,
                                )
                            }
                        }
                    }

                    drawContent()

                    clipPath(clipBoundary) {
                        if (sel < 0.999f) {
                            val unselectedAlpha = 1f - sel
                            if (useGlassLook) {
                                drawOutline(
                                    outline = outline,
                                    brush = glassCausticBrush,
                                    alpha = unselectedAlpha,
                                    style = Stroke(width = causticStrokeW),
                                )
                                drawOutline(
                                    outline = outline,
                                    brush = glassRimBrush,
                                    alpha = unselectedAlpha,
                                    style = Stroke(width = rimStrokeW),
                                )
                            } else {
                                drawOutline(
                                    outline = outline,
                                    color = cardBorderColor,
                                    alpha = unselectedAlpha,
                                    style = Stroke(width = solidBorderStrokeW),
                                )
                            }
                        }

                        if (sel > 0.001f && useGlassLook) {
                            drawOutline(
                                outline = outline,
                                brush = selectedRimBrush,
                                alpha = sel,
                                style = Stroke(width = selectedRimStrokeW),
                            )
                        }

                        if (focused) {
                            drawOutline(
                                outline = outline,
                                color = focusColor.copy(alpha = 0.80f),
                                style = Stroke(width = focusBorderStrokeW),
                            )
                        }
                    }
                }
            }
            .then(clickModifier)
            .semantics(mergeDescendants = true) {
                selected = node.selected
            }
            .padding(horizontal = metrics.padHorizontal, vertical = metrics.padVertical),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = node.title,
                color = titleColor,
                style = TextStyle(
                    fontSize = metrics.titleSize,
                    fontWeight = FontWeight.Medium,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(metrics.textMargin))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = node.subtitle,
                    color = subtitleColor,
                    style = TextStyle(
                        fontSize = metrics.subtitleSize,
                        fontWeight = FontWeight.Normal,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (hasDelay) {
                    Spacer(modifier = Modifier.width(metrics.delayGap))
                    Box(
                        modifier = Modifier
                            .clip(DelayPillShape)
                            .background(delayPillBg)
                            .border(width = 0.6.dp, color = delayPillBorder, shape = DelayPillShape)
                            .padding(horizontal = metrics.delayPillPadH, vertical = metrics.delayPillPadV),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${node.delayMs} ms",
                            color = delayTextColor,
                            style = TextStyle(
                                fontSize = metrics.subtitleSize,
                                fontWeight = FontWeight.Bold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

private fun Outline.toPath(): Path {
    return Path().apply {
        when (this@toPath) {
            is Outline.Rectangle -> addRect(rect)
            is Outline.Rounded -> addRoundRect(roundRect)
            is Outline.Generic -> addPath(path)
        }
    }
}
