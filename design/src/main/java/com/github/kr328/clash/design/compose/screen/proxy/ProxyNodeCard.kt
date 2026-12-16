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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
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
    val checkBadgeSize: Dp,
    val checkIconSize: Dp,
    val checkGap: Dp,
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
    checkBadgeSize = 16.dp,
    checkIconSize = 10.dp,
    checkGap = 6.dp,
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
    checkBadgeSize = 15.dp,
    checkIconSize = 9.5.dp,
    checkGap = 5.dp,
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
    checkBadgeSize = 13.5.dp,
    checkIconSize = 8.5.dp,
    checkGap = 3.5.dp,
    minHeight = 52.dp,
    maxTitleLines = 2,
)

private val ProxyCardShape = ContinuousRoundedCornerShape(14.dp)
private val DelayPillShape = ContinuousRoundedCornerShape(50)

/**
 * 120Hz 高性能代理节点卡片（Liquid Glass 清晰可读双行节点名布局）：
 * - **严禁使用 `drawBackdrop` / AGSL `lens` / 离屏 `RenderNode`**，纯 `drawWithCache` 绘制未选清透玻璃与选中高对比反相液态玻璃；
 * - 选中态采用与全应用强调控件一致的极性反转高对比配色（浅色深岩黑曜石玻璃 / 暗夜冷雾铂银玻璃），搭配加粗标题与紧凑圆形对勾徽章；
 * - 标题支持最多 2 行完整展示节点序号/倍率，并支持长按弹出完整名称、协议与延迟详情；
 * - 区分“已测速超时（显式红色超时徽章）”与“未测速（留白）”，选中态同步适配延迟圆点与胶囊对比度；
 * - 支持 180ms 选中态平滑过渡、按压微缩反馈、不可选组点击轻提示与 Android TV D-Pad 自适应高对比焦点环。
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

    // 选中态与全应用强调控件对齐，统一使用 onPrimary 高对比前景色（浅色纯白字 / 暗夜深墨字）
    val selectedTitleColor = colors.onPrimary
    val selectedSubtitleColor = colors.onPrimary.copy(alpha = if (isNight) 0.72f else 0.78f)
    val titleColor = lerp(colors.textPrimary, selectedTitleColor, selectedProgress)
    val subtitleColor = lerp(colors.textSecondary, selectedSubtitleColor, selectedProgress)

    // 紧凑圆形对勾徽章：浅色黑曜石底配纯白实心圆，暗夜铂银底配深墨实心圆，确保 3 列紧凑卡片下依然锐利
    val checkBadgeBgColor = if (isNight) {
        colors.onPrimary.copy(alpha = 0.88f)
    } else {
        Color.White.copy(alpha = 0.92f)
    }
    val checkBadgeIconTint = if (isNight) {
        colors.onPrimaryContainer
    } else {
        colors.primary
    }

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

        val unselectedDelayDot = if (isNight) {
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

        // 选中态底色极性反转后同步切换语义圆点与胶囊配色，确保延迟数字与绿/黄/红状态在反相底上高对比可读
        val selectedDelayDot = if (isNight) {
            if (hasDelay) {
                when {
                    node.delayMs <= 100 -> Color(0xFF059669)
                    node.delayMs <= 300 -> Color(0xFFD97706)
                    else -> Color(0xFFDC2626)
                }
            } else {
                Color(0xFFDC2626)
            }
        } else {
            if (hasDelay) {
                when {
                    node.delayMs <= 100 -> Color(0xFF34D399)
                    node.delayMs <= 300 -> Color(0xFFFBBF24)
                    else -> Color(0xFFF87171)
                }
            } else {
                Color(0xFFF87171)
            }
        }
        val selectedDelayText = colors.onPrimary
        val selectedDelayBg = if (isNight) {
            Color.White.copy(alpha = 0.45f)
        } else {
            Color(0xFF0F172A).copy(alpha = 0.32f)
        }
        val selectedDelayBorder = selectedDelayDot.copy(alpha = if (isNight) 0.42f else 0.48f)

        delayDotColor = lerp(unselectedDelayDot, selectedDelayDot, selectedProgress)
        delayTextColor = lerp(unselectedDelayText, selectedDelayText, selectedProgress)
        delayPillBg = lerp(unselectedDelayBg, selectedDelayBg, selectedProgress)
        delayPillBorder = lerp(unselectedDelayBorder, selectedDelayBorder, selectedProgress)
    } else {
        delayDotColor = Color.Transparent
        delayTextColor = subtitleColor
        delayPillBg = Color.Transparent
        delayPillBorder = Color.Transparent
    }

    val surfaceColor = colors.surface
    val cardBorderColor = colors.cardBorder
    val primaryColor = colors.primary
    val heroStart = colors.heroStart
    val unselectedFocusColor = colors.primary.copy(alpha = 0.85f)
    val selectedFocusColor = colors.onPrimary.copy(alpha = 0.92f)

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

                val selectedFillBrush = if (useGlassLook) {
                    if (isNight) {
                        // 暗夜选中态：冷雾铂银半透液态玻璃，保持约 50% 柔和亮度兼顾醒目区分与夜间舒适观感
                        Brush.linearGradient(
                            0f to Color(0xFFE2E8F0).copy(alpha = 0.86f),
                            0.55f to Color(0xFFCBD5E1).copy(alpha = 0.78f),
                            1f to Color(0xFFD8E1EC).copy(alpha = 0.84f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    } else {
                        // 浅色选中态：深岩黑曜石半透液态玻璃，与浅色冰晶未选卡片拉开约 10:1 亮度反差
                        Brush.linearGradient(
                            0f to Color(0xFF1E293B).copy(alpha = 0.90f),
                            0.55f to Color(0xFF283548).copy(alpha = 0.84f),
                            1f to Color(0xFF334155).copy(alpha = 0.88f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }
                } else {
                    // 玻璃关闭档位（GlassRenderTier.Off）：实色高对比极性反转渐变，同步修复暗夜+Off 区分偏弱问题
                    if (isNight) {
                        Brush.linearGradient(
                            colors = listOf(primaryColor, Color(0xFFCBD5E1)),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(primaryColor, heroStart),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }
                }
                val selectedSpotBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isNight) 0.28f else 0.16f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.22f, h * 0.18f),
                    radius = max(w * 0.58f, h * 0.90f),
                )
                val selectedDomeBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isNight) 0.36f else 0.22f),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeTop + domeHeight,
                )
                val selectedRimBrush = if (isNight) {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.82f),
                        0.5f to Color(0xFF94A3B8).copy(alpha = 0.42f),
                        1f to Color.White.copy(alpha = 0.64f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                } else {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.44f),
                        0.5f to Color(0xFF94A3B8).copy(alpha = 0.28f),
                        1f to Color.White.copy(alpha = 0.34f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                }
                val selectedSolidBorderColor = if (isNight) {
                    Color.White.copy(alpha = 0.55f)
                } else {
                    Color(0xFF0F172A).copy(alpha = 0.35f)
                }
                // clipPath 会裁掉描边外半边，实际内侧可见宽度为此处设定值的一半
                val rimStrokeW = 1.2.dp.toPx()
                val selectedRimStrokeW = 2.2.dp.toPx()
                val solidBorderStrokeW = 1.6.dp.toPx()
                val selectedSolidBorderStrokeW = 2.0.dp.toPx()
                val focusBorderStrokeW = 2.5.dp.toPx()

                onDrawWithContent {
                    val sel = selectedProgress.coerceIn(0f, 1f)
                    val unselectedAlpha = 1f - sel

                    if (sel < 0.999f) {
                        // 过渡期间同步淡出未选底色与顶部高光，避免 180ms 交叉淡入淡出时叠加发闷
                        drawRect(brush = glassFillBrush, alpha = unselectedAlpha)
                        if (useGlassLook && w > domeInsetX * 2f) {
                            drawRoundRect(
                                brush = glassDomeBrush,
                                topLeft = Offset(domeInsetX, domeTop),
                                size = Size(w - domeInsetX * 2f, domeHeight),
                                cornerRadius = CornerRadius(cornerRadiusPx * 0.72f, cornerRadiusPx * 0.72f),
                                alpha = unselectedAlpha,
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

                        if (sel > 0.001f) {
                            if (useGlassLook) {
                                drawOutline(
                                    outline = outline,
                                    brush = selectedRimBrush,
                                    alpha = sel,
                                    style = Stroke(width = selectedRimStrokeW),
                                )
                            } else {
                                // 补齐玻璃关闭档位的选中态边框，保持实体卡片轮廓清晰
                                drawOutline(
                                    outline = outline,
                                    color = selectedSolidBorderColor,
                                    alpha = sel,
                                    style = Stroke(width = selectedSolidBorderStrokeW),
                                )
                            }
                        }

                        if (focused) {
                            // 焦点环在 primary 与 onPrimary 之间按选中进度插值，避免选中态卡片与焦点环同色隐身
                            val activeFocusColor = lerp(unselectedFocusColor, selectedFocusColor, sel)
                            drawOutline(
                                outline = outline,
                                color = activeFocusColor,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = node.title,
                    color = titleColor,
                    style = TextStyle(
                        fontSize = metrics.titleSize,
                        lineHeight = metrics.titleLineHeight,
                        // 全渲染档位统一用 Bold 与 Medium 拉开两档字重，提升中文字体下的选中态层次感
                        fontWeight = if (node.selected) FontWeight.Bold else FontWeight.Medium,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    maxLines = metrics.maxTitleLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                // 仅在选中或退场过渡期间渲染紧凑圆形对勾，保证非选中卡片拥有 100% 标题展示宽度
                if (node.selected || selectedProgress > 0.01f) {
                    Spacer(modifier = Modifier.width(metrics.checkGap))
                    Box(
                        modifier = Modifier
                            .padding(top = 0.5.dp)
                            .size(metrics.checkBadgeSize)
                            .graphicsLayer {
                                val badgeProgress = selectedProgress.coerceIn(0f, 1f)
                                val badgeScale = 0.65f + 0.35f * badgeProgress
                                scaleX = badgeScale
                                scaleY = badgeScale
                                alpha = badgeProgress
                            }
                            .clip(CircleShape)
                            .background(checkBadgeBgColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ios_checkmark),
                            contentDescription = null,
                            tint = checkBadgeIconTint,
                            modifier = Modifier.size(metrics.checkIconSize),
                        )
                    }
                }
            }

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
