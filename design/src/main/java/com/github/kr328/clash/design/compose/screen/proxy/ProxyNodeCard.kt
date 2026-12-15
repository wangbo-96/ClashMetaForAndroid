package com.github.kr328.clash.design.compose.screen.proxy

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.stringResource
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
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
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
    val titleLineHeight: TextUnit,
    val subtitleSize: TextUnit,
    val delayPillPadH: Dp,
    val delayPillPadV: Dp,
    val delayDotSize: Dp,
    val delayGap: Dp,
    val minHeight: Dp,
    val maxTitleLines: Int,
)

private val MetricsGrid1 = ProxyCardMetrics(
    padHorizontal = 12.dp,
    padVertical = 9.dp,
    textMargin = 6.dp,
    titleSize = 13.5.sp,
    titleLineHeight = 17.5.sp,
    subtitleSize = 11.sp,
    delayPillPadH = 6.dp,
    delayPillPadV = 2.5.dp,
    delayDotSize = 5.5.dp,
    delayGap = 6.dp,
    minHeight = 56.dp,
    maxTitleLines = 2,
)

private val MetricsGrid2 = ProxyCardMetrics(
    padHorizontal = 10.dp,
    padVertical = 8.dp,
    textMargin = 5.dp,
    titleSize = 12.5.sp,
    titleLineHeight = 16.sp,
    subtitleSize = 10.sp,
    delayPillPadH = 5.5.dp,
    delayPillPadV = 2.dp,
    delayDotSize = 5.dp,
    delayGap = 5.dp,
    minHeight = 56.dp,
    maxTitleLines = 2,
)

private val MetricsGrid3 = ProxyCardMetrics(
    padHorizontal = 8.dp,
    padVertical = 7.dp,
    textMargin = 4.dp,
    titleSize = 11.5.sp,
    titleLineHeight = 14.5.sp,
    subtitleSize = 9.5.sp,
    delayPillPadH = 4.5.dp,
    delayPillPadV = 1.8.dp,
    delayDotSize = 4.5.dp,
    delayGap = 4.dp,
    minHeight = 52.dp,
    maxTitleLines = 2,
)

private val ProxyCardShape = ContinuousRoundedCornerShape(14.dp)
private val DelayPillShape = ContinuousRoundedCornerShape(50)

/**
 * 120Hz 高性能代理节点卡片（Liquid Glass 清晰可读双行节点名布局）：
 * - **严禁使用 `drawBackdrop` / AGSL `lens` / 离屏 `RenderNode`**，纯 `drawWithCache` 绘制清透玻璃与选中态高亮光泽；
 * - 标题支持最多 2 行完整展示节点序号/倍率，并支持长按弹出完整名称、协议与延迟详情；
 * - 区分“已测速超时（显式红色超时徽章）”与“未测速（留白）”，且选中态始终保留绿/黄/红延迟语义圆点；
 * - 支持 180ms 选中态平滑过渡、按压微缩反馈、不可选组点击轻提示与 Android TV D-Pad 焦点环。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProxyNodeCard(
    node: ProxyNodeUiModel,
    proxyLine: Int,
    selectable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    groupTested: Boolean = false,
    onUnselectableClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val glassTier = LocalGlassRenderTier.current
    val themePalette = LocalLiquidPalette.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight

    val metrics = when (proxyLine) {
        1 -> MetricsGrid1
        3 -> MetricsGrid3
        else -> MetricsGrid2
    }

    val useGlassLook = glassTier != GlassRenderTier.Off && !colors.isAmoledPureBlack
    val unselectedPalette = themePalette

    val selectedProgress by animateFloatAsState(
        targetValue = if (node.selected) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "proxy_node_selected_progress",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val pressScale by animateFloatAsState(
        targetValue = when {
            selectable && pressed -> 0.975f
            pressed -> 0.99f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 580f),
        label = "proxy_node_press_scale",
    )

    val selectedTitleColor = when {
        isClearHighlight && !isNight -> colors.textPrimary
        isClearHighlight -> Color.White
        else -> colors.onHero
    }
    val selectedSubtitleColor = when {
        isClearHighlight && !isNight -> lerp(colors.textSecondary, colors.textPrimary, 0.35f)
        isClearHighlight -> Color.White.copy(alpha = 0.86f)
        else -> colors.onHero.copy(alpha = 0.855f)
    }
    val titleColor = lerp(colors.textPrimary, selectedTitleColor, selectedProgress)
    val subtitleColor = lerp(colors.textSecondary, selectedSubtitleColor, selectedProgress)

    val hasDelay = node.hasValidDelay
    val isTimedOut = !hasDelay && groupTested && node.isTestableLeaf
    val showDelayBadge = hasDelay || isTimedOut

    val delayDotColor: Color
    val delayTextColor: Color
    val delayPillBg: Color
    val delayPillBorder: Color
    if (showDelayBadge) {
        val semanticBase = if (hasDelay) {
            when {
                node.delayMs <= 100 -> colors.delayFast
                node.delayMs <= 300 -> colors.delayMedium
                else -> colors.delaySlow
            }
        } else {
            colors.error
        }

        // 选中态继续保留独立绿/黄/红圆点，确保节点快慢与超时状态不被白色前景抹除
        delayDotColor = if (isNight) {
            lerp(semanticBase, Color.White, 0.14f)
        } else {
            semanticBase
        }

        val unselectedDelayText = if (isNight) {
            lerp(semanticBase, Color.White, 0.28f)
        } else {
            semanticBase
        }
        val unselectedDelayBg = semanticBase.copy(alpha = if (isNight) 48f / 255f else 34f / 255f)
        val unselectedDelayBorder = semanticBase.copy(alpha = if (isNight) 78f / 255f else 52f / 255f)

        val selectedDelayText = when {
            isClearHighlight && !isNight -> unselectedDelayText
            isClearHighlight -> Color.White
            else -> colors.onHero
        }
        val selectedDelayBg = when {
            isClearHighlight && !isNight -> Color.White.copy(alpha = 0.82f)
            else -> Color.White.copy(alpha = if (isNight) 62f / 255f else 68f / 255f)
        }
        val selectedDelayBorder = when {
            isClearHighlight && !isNight -> semanticBase.copy(alpha = 0.38f)
            else -> semanticBase.copy(alpha = if (isNight) 0.52f else 0.45f)
        }

        delayTextColor = lerp(unselectedDelayText, selectedDelayText, selectedProgress)
        delayPillBg = lerp(unselectedDelayBg, selectedDelayBg, selectedProgress)
        delayPillBorder = lerp(unselectedDelayBorder, selectedDelayBorder, selectedProgress)
    } else {
        delayDotColor = Color.Transparent
        delayTextColor = subtitleColor
        delayPillBg = Color.Transparent
        delayPillBorder = Color.Transparent
    }

    val isCustomVisual = colors.isCustomVisual
    val surfaceColor = colors.surface
    val cardBorderColor = colors.cardBorder
    val focusColor = colors.primary
    val heroStart = colors.heroStart
    val heroEnd = colors.heroEnd

    val badgeText = when {
        hasDelay -> "${node.delayMs} ms"
        isTimedOut -> stringResource(R.string.proxy_delay_timeout)
        else -> ""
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
                val domeHeight = min(h * 0.24f, 12.dp.toPx()).coerceAtLeast(1f)
                val glassDomeBrush = Brush.verticalGradient(
                    colors = listOf(
                        unselectedPalette.domeGlossTop.copy(alpha = unselectedPalette.domeGlossTop.alpha * 0.45f),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeTop + domeHeight,
                )
                val glassRimBrush = Brush.linearGradient(
                    0f to unselectedPalette.rimTop,
                    0.5f to unselectedPalette.rimMid,
                    1f to unselectedPalette.rimBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                val selectedFillBrush = if (isClearHighlight) {
                    // 高通透无色液态玻璃选中态：轻盈提亮冰晶 + 锐利亮边，保持通透层次
                    if (isNight) {
                        Brush.verticalGradient(
                            0f to Color(0xFFF1F5F9).copy(alpha = 0.24f),
                            0.52f to Color(0xFF94A3B8).copy(alpha = 0.13f),
                            1f to Color(0xFFE2E8F0).copy(alpha = 0.20f),
                        )
                    } else {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.72f),
                            0.52f to Color(0xFFDCE4F0).copy(alpha = 0.50f),
                            1f to Color(0xFFF3F6FB).copy(alpha = 0.66f),
                        )
                    }
                } else {
                    val jewelStart = lerp(heroStart, Color.White, if (isNight) 0.10f else 0.14f)
                        .copy(alpha = (if (isCustomVisual) 228f else 242f) / 255f)
                    val jewelEnd = heroEnd.copy(alpha = (if (isCustomVisual) 220f else 236f) / 255f)
                    Brush.linearGradient(
                        colors = listOf(jewelStart, jewelEnd),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                }
                val selectedSpotBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(
                            alpha = when {
                                isClearHighlight && isNight -> 76f / 255f
                                isClearHighlight -> 150f / 255f
                                isNight -> 58f / 255f
                                else -> 82f / 255f
                            }
                        ),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.22f, h * 0.18f),
                    radius = max(w * 0.58f, h * 0.90f),
                )
                val selectedDomeBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(
                            alpha = when {
                                isClearHighlight && isNight -> 88f / 255f
                                isClearHighlight -> 190f / 255f
                                isNight -> 68f / 255f
                                else -> 102f / 255f
                            }
                        ),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeTop + domeHeight,
                )
                val selectedRimBrush = if (isClearHighlight) {
                    if (isNight) {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 138f / 255f),
                            0.5f to Color(0xFFCBD5E1).copy(alpha = 72f / 255f),
                            1f to Color.White.copy(alpha = 104f / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    } else {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 164f / 255f),
                            0.5f to Color(0xFF334155).copy(alpha = 88f / 255f),
                            1f to Color.White.copy(alpha = 132f / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }
                } else {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 156f / 255f),
                        0.5f to Color.White.copy(alpha = 60f / 255f),
                        1f to Color.White.copy(alpha = 124f / 255f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                }
                val rimStrokeW = 1.2.dp.toPx()
                val selectedRimStrokeW = 1.4.dp.toPx()
                val solidBorderStrokeW = 1.6.dp.toPx()
                val focusBorderStrokeW = 2.5.dp.toPx()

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
                                // 单层 0.6dp 细锐玻璃边（clipPath 裁掉外半边），避免双层叠成厚白框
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
            .combinedClickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (selectable) {
                        onClick()
                    } else {
                        onUnselectableClick?.invoke()
                    }
                },
                onLongClick = onLongClick,
            )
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
                    lineHeight = metrics.titleLineHeight,
                    fontWeight = if (isClearHighlight && node.selected) FontWeight.SemiBold else FontWeight.Medium,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = metrics.maxTitleLines,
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

                if (showDelayBadge) {
                    Spacer(modifier = Modifier.width(metrics.delayGap))
                    Row(
                        modifier = Modifier
                            .clip(DelayPillShape)
                            .background(delayPillBg)
                            .border(width = 0.6.dp, color = delayPillBorder, shape = DelayPillShape)
                            .padding(horizontal = metrics.delayPillPadH, vertical = metrics.delayPillPadV),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(metrics.delayDotSize)
                                .clip(CircleShape)
                                .background(delayDotColor),
                        )
                        Spacer(modifier = Modifier.width(3.5.dp))
                        Text(
                            text = badgeText,
                            color = delayTextColor,
                            style = TextStyle(
                                fontSize = metrics.subtitleSize,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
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
