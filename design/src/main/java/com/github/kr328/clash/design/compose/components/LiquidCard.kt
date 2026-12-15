package com.github.kr328.clash.design.compose.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpec
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.glass.scaleAlpha
import com.github.kr328.clash.design.compose.glass.toClipPath
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.Backdrop
import kotlin.math.max
import kotlin.math.min

/**
 * 完整光学折射液态玻璃卡片（仅用于首页少量固定大卡或 Chrome 级核心卡，单屏建议 ≤ 5 张）：
 * - 默认采样 [LocalWallBackdrop] 全局壁纸层，折射通透且不与邻近卡片相互干扰；
 * - 默认主题与全部预设/自定义背景均默认启用透明液态玻璃，仅在 `GlassRenderTier.Off` 时回落为实体圆角描边卡。
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = ContinuousRoundedCornerShape(22.dp),
    backdrop: Backdrop = LocalWallBackdrop.current,
    spec: LiquidGlassSpec = LiquidGlassSpecs.Card,
    @Suppress("UNUSED_PARAMETER") useGlassOnDefaultBackground: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val glassTier = LocalGlassRenderTier.current
    val shouldUseGlass = glassTier != GlassRenderTier.Off

    if (!shouldUseGlass) {
        LightweightGlassCard(
            modifier = modifier,
            shape = shape,
            forceSolidSurface = true,
            contentPadding = contentPadding,
            enabled = enabled,
            onClick = onClick,
            content = content,
        )
        return
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val showFocusRing = onClick != null && enabled && focused
    val focusRingColor = ClashLiquidTheme.colors.primary.copy(
        alpha = if (LocalIsNight.current) 0.90f else 0.85f,
    )
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && enabled) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "liquid_glass_card_scale",
    )

    val clickModifier = if (onClick != null) {
        Modifier
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clashLiquidGlass(
                shape = shape,
                backdrop = backdrop,
                spec = spec,
            )
            // 在 clashLiquidGlass 之后、padding 之前裁切子内容，既不裁掉 drawBackdrop 外阴影，
            // 又能确保 FullRefraction 模式下内部行高亮/按压态与 D-Pad 焦点环严格贴合连续圆角不外溢
            .clip(shape)
            .cardFocusRing(
                focused = showFocusRing,
                shape = shape,
                color = focusRingColor,
            )
            .then(clickModifier)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * 运行中核心状态大卡（宝石透光 / 默认纯净透明高亮液态玻璃）：
 * - 默认主题开启玻璃时呈现提亮无色冰晶液态玻璃（真实 `drawBackdrop` 折射 + 亮边高光），彻底摆脱薄荷绿染底；
 * - 其余彩色预设背景继续保留宝石渐变液态玻璃，`GlassRenderTier.Off` 回落为高对比实体色块。
 */
@Composable
fun LiquidJewelCard(
    modifier: Modifier = Modifier,
    startColor: Color = ClashLiquidTheme.colors.heroStart,
    endColor: Color = ClashLiquidTheme.colors.heroEnd,
    shape: CornerBasedShape = ContinuousRoundedCornerShape(24.dp),
    backdrop: Backdrop = LocalWallBackdrop.current,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isNight = LocalIsNight.current
    val glassTier = LocalGlassRenderTier.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val isGlassStyle = glassTier != GlassRenderTier.Off

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val showFocusRing = onClick != null && enabled && focused
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && enabled) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "liquid_jewel_card_scale",
    )

    val clickModifier = if (onClick != null) {
        Modifier
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
    } else {
        Modifier
    }

    if (isClearHighlight) {
        val focusRingColor = ClashLiquidTheme.colors.primary.copy(
            alpha = if (isNight) 0.90f else 0.85f,
        )
        val highlightPalette = remember(isNight) { LiquidGlassPalette.clearHighlight(isNight) }
        val highlightSpec = remember(isNight) {
            LiquidGlassSpecs.Card.copy(
                refractionHeight = 16.dp,
                refractionAmount = 34.dp,
                chromaticAberration = true,
                surfaceAlphaScale = if (isNight) 0.48f else 0.42f,
                highlightWidth = 0.85.dp,
                highlightAlpha = 0.68f,
                shadowRadius = 18.dp,
                shadowAlpha = if (isNight) 0.16f else 0.12f,
            )
        }

        Box(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clashLiquidGlass(
                    shape = shape,
                    backdrop = backdrop,
                    palette = highlightPalette,
                    spec = highlightSpec,
                )
                .clip(shape)
                .cardFocusRing(
                    focused = showFocusRing,
                    shape = shape,
                    color = focusRingColor,
                )
                .then(clickModifier)
                .padding(contentPadding),
            content = content,
        )
        return
    }

    val jewelFocusRingColor = Color.White.copy(alpha = 0.92f)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val outline = shape.createOutline(size, layoutDirection, this)
                val clipBoundary = outline.toClipPath()
                val focusStroke = Stroke(width = 2.dp.toPx() * 2f)

                val topTint = if (isGlassStyle) {
                    lerp(startColor, Color.White, 0.14f)
                        .copy(alpha = (if (isNight) 224f else 232f) / 255f)
                } else {
                    startColor
                }
                val bottomTint = if (isGlassStyle) {
                    endColor.copy(alpha = (if (isNight) 216f else 224f) / 255f)
                } else {
                    endColor
                }
                val bodyBrush = Brush.linearGradient(
                    colors = listOf(topTint, bottomTint),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                val spotBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 58f else 82f) / 255f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.22f, h * 0.18f),
                    radius = max(w * 0.56f, h * 0.85f),
                )

                val domeTop = 1.4.dp.toPx()
                val domeHeight = min(h * 0.45f, 38.dp.toPx())
                val domeInsetX = 6.dp.toPx()
                val domeBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 64f else 94f) / 255f),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeTop + domeHeight,
                )

                val innerBrush = Brush.linearGradient(
                    0f to Color.Transparent,
                    0.6f to Color.White.copy(alpha = 46f / 255f),
                    1f to Color.White.copy(alpha = 110f / 255f),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                val outerBrush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 190f / 255f),
                    0.5f to Color.White.copy(alpha = 68f / 255f),
                    1f to Color.White.copy(alpha = 152f / 255f),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                onDrawWithContent {
                    drawRect(brush = bodyBrush)
                    if (isGlassStyle) {
                        drawRect(brush = spotBrush)
                        if (w > domeInsetX * 2f && domeHeight > 1f) {
                            drawRoundRect(
                                brush = domeBrush,
                                topLeft = Offset(domeInsetX, domeTop),
                                size = Size(w - domeInsetX * 2f, domeHeight),
                                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                            )
                        }
                    }

                    drawContent()

                    if (isGlassStyle) {
                        clipPath(clipBoundary) {
                            drawOutline(
                                outline = outline,
                                brush = innerBrush,
                                style = Stroke(width = 2.6.dp.toPx()),
                            )
                            drawOutline(
                                outline = outline,
                                brush = outerBrush,
                                style = Stroke(width = 2.5.dp.toPx()),
                            )
                        }
                    }
                    if (showFocusRing) {
                        clipPath(clipBoundary) {
                            drawOutline(
                                outline = outline,
                                color = jewelFocusRingColor,
                                style = focusStroke,
                            )
                        }
                    }
                }
            }
            .then(clickModifier)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * 轻量高频滚动玻璃卡片（120Hz 性能红线守护组件）：
 * - **严禁使用 `drawBackdrop` / 离屏 `RenderNode` / AGSL 着色器**，通过 `drawWithCache` 缓存渐变与菲涅尔描边，
 *   确保代理页数百节点、应用分流列表、日志流与设置长列表在 120Hz 屏幕上丝滑零掉帧；
 * - 自动适配日/夜、AMOLED 纯黑、全部 6 套背景预设与 `GlassRenderTier.Off`。
 */
@Composable
fun LightweightGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = ContinuousRoundedCornerShape(18.dp),
    selected: Boolean = false,
    forceSolidSurface: Boolean = false,
    borderWidth: Dp = 0.6.dp,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val palette = LocalLiquidPalette.current
    val glassTier = LocalGlassRenderTier.current
    val isNight = LocalIsNight.current

    val useGlassLook = !forceSolidSurface && glassTier != GlassRenderTier.Off

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val showFocusRing = onClick != null && enabled && focused
    val focusRingColor = colors.primary.copy(alpha = if (isNight) 0.90f else 0.85f)
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && enabled) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 580f),
        label = "lightweight_glass_card_scale",
    )

    val clickModifier = if (onClick != null) {
        Modifier
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val outline = shape.createOutline(size, layoutDirection, this)
                val clipBoundary = outline.toClipPath()
                val strokePx = borderWidth.toPx()
                val focusStroke = Stroke(width = 2.dp.toPx() * 2f)

                val fillBrush = if (useGlassLook) {
                    val alphaBoost = if (colors.isAmoledPureBlack) 0.96f else 0.72f
                    val useClearSelected = selected && colors.isClearLiquidDefault
                    val top = when {
                        useClearSelected -> if (isNight) {
                            Color(0xFFF1F5F9).copy(alpha = 0.22f)
                        } else {
                            Color.White.copy(alpha = 0.66f)
                        }
                        selected -> lerp(palette.fillTop, colors.primaryContainer, if (isNight) 0.42f else 0.36f)
                            .scaleAlpha(alphaBoost)
                        else -> palette.fillTop.scaleAlpha(alphaBoost)
                    }
                    val mid = when {
                        useClearSelected -> if (isNight) {
                            Color(0xFF94A3B8).copy(alpha = 0.12f)
                        } else {
                            Color(0xFFE6ECF5).copy(alpha = 0.44f)
                        }
                        selected -> lerp(palette.fillMid, colors.primaryContainer, if (isNight) 0.36f else 0.30f)
                            .scaleAlpha(alphaBoost * 0.95f)
                        else -> palette.fillMid.scaleAlpha(alphaBoost * 0.95f)
                    }
                    val bottom = when {
                        useClearSelected -> if (isNight) {
                            Color(0xFFE2E8F0).copy(alpha = 0.18f)
                        } else {
                            Color(0xFFF8FAFC).copy(alpha = 0.60f)
                        }
                        selected -> lerp(palette.fillBottom, colors.primaryContainer, if (isNight) 0.40f else 0.34f)
                            .scaleAlpha(alphaBoost)
                        else -> palette.fillBottom.scaleAlpha(alphaBoost)
                    }
                    Brush.verticalGradient(
                        0f to top,
                        0.52f to mid,
                        1f to bottom,
                    )
                } else {
                    val solid = if (selected) {
                        lerp(colors.surface, colors.primaryContainer, if (isNight) 0.55f else 0.48f)
                    } else {
                        colors.surface
                    }
                    Brush.verticalGradient(listOf(solid, solid))
                }

                val borderBrush = if (selected) {
                    if (useGlassLook && colors.isClearLiquidDefault) {
                        if (isNight) {
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.86f),
                                    Color(0xFFCBD5E1).copy(alpha = 0.46f),
                                    Color.White.copy(alpha = 0.72f),
                                ),
                                start = Offset.Zero,
                                end = Offset(w, h),
                            )
                        } else {
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF1E293B).copy(alpha = 0.52f),
                                    Color(0xFF64748B).copy(alpha = 0.32f),
                                    Color(0xFF1E293B).copy(alpha = 0.46f),
                                ),
                                start = Offset.Zero,
                                end = Offset(w, h),
                            )
                        }
                    } else {
                        val accentBorder = colors.primary.copy(alpha = if (isNight) 0.72f else 0.65f)
                        Brush.linearGradient(
                            colors = listOf(accentBorder, accentBorder.copy(alpha = 0.42f), accentBorder),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }
                } else if (useGlassLook) {
                    Brush.linearGradient(
                        0f to palette.rimTop,
                        0.5f to palette.rimMid,
                        1f to palette.rimBottom,
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                } else {
                    Brush.linearGradient(listOf(colors.cardBorder, colors.cardBorder))
                }

                val domeHeight = min(h * 0.22f, 14.dp.toPx())
                val domeBrush = if (useGlassLook) {
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.domeGlossTop.scaleAlpha(if (isNight) 0.42f else 0.34f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = domeHeight,
                    )
                } else {
                    null
                }

                onDrawWithContent {
                    drawRect(brush = fillBrush)
                    if (domeBrush != null && domeHeight > 1f) {
                        drawRect(brush = domeBrush, size = Size(w, domeHeight))
                    }
                    drawContent()
                    clipPath(clipBoundary) {
                        drawOutline(
                            outline = outline,
                            brush = borderBrush,
                            style = Stroke(width = strokePx * 2f),
                        )
                        if (showFocusRing) {
                            drawOutline(
                                outline = outline,
                                color = focusRingColor,
                                style = focusStroke,
                            )
                        }
                    }
                }
            }
            .then(clickModifier)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * 为可点击卡片绘制贴合连续圆角的 D-Pad/键盘焦点环（仅在获得焦点时绘制，未聚焦时零开销）。
 */
private fun Modifier.cardFocusRing(
    focused: Boolean,
    shape: Shape,
    color: Color,
): Modifier {
    if (!focused) return this
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clipBoundary = outline.toClipPath()
        val focusStroke = Stroke(width = 2.dp.toPx() * 2f)
        onDrawWithContent {
            drawContent()
            clipPath(clipBoundary) {
                drawOutline(
                    outline = outline,
                    color = color,
                    style = focusStroke,
                )
            }
        }
    }
}
