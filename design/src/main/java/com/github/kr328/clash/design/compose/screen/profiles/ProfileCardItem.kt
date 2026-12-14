package com.github.kr328.clash.design.compose.screen.profiles

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.util.toBytesString
import kotlin.math.max
import kotlin.math.min

private val ProfileCardCornerRadius = 20.dp
private val ProfileCardShape = RoundedCornerShape(ProfileCardCornerRadius)
private val ActivePillShape = RoundedCornerShape(10.dp)

/**
 * 120Hz 轻量液态玻璃配置卡片（严守零逐项 `drawBackdrop`/AGSL `lens` 红线）：
 * - 全部背景渐变、激活态菲涅尔高亮流光与宝石勾选徽章均通过 `drawWithCache` 缓存绘制，滚动零离屏分配；
 * - 支持激活态“使用中”胶囊、分钟级相对更新时间、粗体订阅流量/到期日与 6dp 圆角细进度条；
 * - 卡片本体与右上角 32dp 圆形菜单键各自独立支持 TV D-Pad `focusable()`。
 */
@Composable
fun ProfileCardItem(
    profile: ProfileCardUiModel,
    currentTimeMillis: Long,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val palette = LocalLiquidPalette.current
    val isNight = LocalIsNight.current
    val background = LocalAppBackground.current
    val glassTier = LocalGlassRenderTier.current

    val useGlassVisual = background.isCustomVisual && glassTier != GlassRenderTier.Off
    val isAmoledPureBlack = colors.isAmoledPureBlack

    val activeProgress by animateFloatAsState(
        targetValue = if (profile.active) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "profile_card_active_progress",
    )

    val cardInteraction = remember { MutableInteractionSource() }
    val pressed by cardInteraction.collectIsPressedAsState()
    val focused by cardInteraction.collectIsFocusedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f),
        label = "profile_card_press_scale",
    )

    val subtitleText = remember(
        context,
        profile.type,
        profile.pending,
        profile.updatedAt,
        currentTimeMillis,
    ) {
        formatProfileSubtitle(context, profile, currentTimeMillis)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val radiusPx = ProfileCardCornerRadius.toPx()
                val corner = CornerRadius(radiusPx, radiusPx)
                val cardClipPath = Path().apply {
                    addRoundRect(RoundRect(0f, 0f, w, h, corner))
                }

                // 轻量晶透液态玻璃材质缓存（对应原 SoftGlassDrawable + ActiveCardHighlightDrawable）
                val fillAlphaScale = if (isAmoledPureBlack) 0.96f else 1.0f
                val glassBodyBrush = Brush.verticalGradient(
                    0f to palette.fillTop.copy(alpha = (palette.fillTop.alpha * fillAlphaScale).coerceIn(0f, 1f)),
                    0.52f to palette.fillMid.copy(alpha = (palette.fillMid.alpha * fillAlphaScale * 0.94f).coerceIn(0f, 1f)),
                    1f to palette.fillBottom.copy(alpha = (palette.fillBottom.alpha * fillAlphaScale).coerceIn(0f, 1f)),
                )
                val glassSpotBrush = Brush.radialGradient(
                    colors = listOf(palette.ambientSpot, Color.Transparent),
                    center = Offset(w * 0.18f, min(h * 0.22f, 28.dp.toPx())),
                    radius = max(w * 0.58f, h * 0.55f).coerceAtLeast(1f),
                )
                val domeHeight = min(h * 0.42f, 40.dp.toPx())
                val domeInsetX = min(6.dp.toPx(), w * 0.08f)
                val domeTop = 1.2.dp.toPx()
                val domeBottom = (domeTop + domeHeight).coerceAtMost(h)
                val domeCorner = min(domeHeight * 0.5f, 16.dp.toPx())
                val domeBrush = Brush.verticalGradient(
                    colors = listOf(
                        palette.domeGlossTop.copy(
                            alpha = (palette.domeGlossTop.alpha * if (isNight) 0.85f else 0.92f).coerceIn(0f, 1f),
                        ),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeBottom.coerceAtLeast(domeTop + 1f),
                )
                val causticBrush = Brush.linearGradient(
                    0f to Color.Transparent,
                    0.62f to palette.causticMid,
                    1f to palette.causticBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                val baseRimBrush = Brush.linearGradient(
                    0f to palette.rimTop,
                    0.5f to palette.rimMid,
                    1f to palette.rimBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                // 激活态主题色聚焦流光与菲涅尔高亮描边
                val accent = colors.primary
                val brightAccent = lerp(accent, Color.White, if (isNight) 0.36f else 0.24f)
                val activeWashBrush = Brush.linearGradient(
                    0f to brightAccent.copy(alpha = (if (isNight) 38f else 26f) / 255f),
                    0.52f to accent.copy(alpha = (if (isNight) 18f else 10f) / 255f),
                    1f to brightAccent.copy(alpha = (if (isNight) 30f else 18f) / 255f),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                val activeSpotBrush = Brush.radialGradient(
                    colors = listOf(
                        brightAccent.copy(alpha = (if (isNight) 46f else 28f) / 255f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.16f, h * 0.24f),
                    radius = max(w * 0.52f, h * 0.95f).coerceAtLeast(1f),
                )
                val activeInnerGlowColor = brightAccent.copy(alpha = (if (isNight) 52f else 28f) / 255f)
                val activeOuterRimBrush = Brush.linearGradient(
                    0f to lerp(accent, Color.White, if (isNight) 0.50f else 0.32f)
                        .copy(alpha = (if (isNight) 224f else 178f) / 255f),
                    0.5f to accent.copy(alpha = (if (isNight) 138f else 112f) / 255f),
                    1f to lerp(accent, Color.White, if (isNight) 0.36f else 0.22f)
                        .copy(alpha = (if (isNight) 198f else 156f) / 255f),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                // 默认/纯简/关闭玻璃模式下的克制现代卡片配色
                val defaultActiveFill = lerp(colors.surface, accent, if (isNight) 0.11f else 0.05f)
                val defaultActiveBorder = if (isNight) lerp(accent, Color.White, 0.18f) else accent

                val strokeBasePx = 1.dp.toPx()
                val strokeActivePx = 1.45.dp.toPx()
                val innerGlowInsetPx = 1.9.dp.toPx()
                val innerGlowStrokePx = 3.2.dp.toPx()
                val causticStrokePx = 2.0.dp.toPx()
                val focusStrokePx = 2.dp.toPx()

                onDrawBehind {
                    val t = activeProgress.coerceIn(0f, 1f)

                    if (useGlassVisual) {
                        clipPath(cardClipPath) {
                            drawRect(brush = glassBodyBrush)
                            drawRect(brush = glassSpotBrush)
                            if (domeBottom > domeTop && w > domeInsetX * 2f) {
                                drawRoundRect(
                                    brush = domeBrush,
                                    topLeft = Offset(domeInsetX, domeTop),
                                    size = Size(w - domeInsetX * 2f, domeBottom - domeTop),
                                    cornerRadius = CornerRadius(domeCorner, domeCorner),
                                )
                            }
                            drawRoundRect(
                                brush = causticBrush,
                                cornerRadius = corner,
                                style = Stroke(width = causticStrokePx),
                            )

                            if (t > 0.001f) {
                                drawRect(brush = activeWashBrush, alpha = t)
                                drawRect(brush = activeSpotBrush, alpha = t)
                                val innerRadius = (radiusPx - innerGlowInsetPx).coerceAtLeast(2f)
                                drawRoundRect(
                                    color = activeInnerGlowColor,
                                    topLeft = Offset(innerGlowInsetPx, innerGlowInsetPx),
                                    size = Size(
                                        (w - innerGlowInsetPx * 2f).coerceAtLeast(1f),
                                        (h - innerGlowInsetPx * 2f).coerceAtLeast(1f),
                                    ),
                                    cornerRadius = CornerRadius(innerRadius, innerRadius),
                                    alpha = t,
                                    style = Stroke(width = innerGlowStrokePx),
                                )
                            }
                        }

                        val baseHalf = strokeBasePx * 0.5f
                        drawRoundRect(
                            brush = baseRimBrush,
                            topLeft = Offset(baseHalf, baseHalf),
                            size = Size((w - strokeBasePx).coerceAtLeast(1f), (h - strokeBasePx).coerceAtLeast(1f)),
                            cornerRadius = corner,
                            alpha = (1f - t * 0.55f).coerceIn(0f, 1f),
                            style = Stroke(width = strokeBasePx),
                        )
                        if (t > 0.001f) {
                            val activeHalf = strokeActivePx * 0.5f
                            drawRoundRect(
                                brush = activeOuterRimBrush,
                                topLeft = Offset(activeHalf, activeHalf),
                                size = Size(
                                    (w - strokeActivePx).coerceAtLeast(1f),
                                    (h - strokeActivePx).coerceAtLeast(1f),
                                ),
                                cornerRadius = corner,
                                alpha = t,
                                style = Stroke(width = strokeActivePx),
                            )
                        }
                    } else {
                        val fillColor = lerp(colors.surface, defaultActiveFill, t)
                        val borderColor = lerp(colors.cardBorder, defaultActiveBorder, t)
                        val borderWidth = strokeBasePx + (strokeActivePx - strokeBasePx) * t
                        val half = borderWidth * 0.5f

                        drawRoundRect(
                            color = fillColor,
                            cornerRadius = corner,
                        )
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(half, half),
                            size = Size(
                                (w - borderWidth).coerceAtLeast(1f),
                                (h - borderWidth).coerceAtLeast(1f),
                            ),
                            cornerRadius = corner,
                            style = Stroke(width = borderWidth),
                        )
                    }

                    if (focused) {
                        val halfFocus = focusStrokePx * 0.5f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.72f),
                            topLeft = Offset(halfFocus, halfFocus),
                            size = Size(
                                (w - focusStrokePx).coerceAtLeast(1f),
                                (h - focusStrokePx).coerceAtLeast(1f),
                            ),
                            cornerRadius = corner,
                            style = Stroke(width = focusStrokePx),
                        )
                    }
                }
            }
            .clip(ProfileCardShape)
            .clickable(
                role = Role.Button,
                interactionSource = cardInteraction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 15.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 顶部主体行：左侧 36dp Squircle 徽章 + 中间标题/使用中胶囊/副标题 + 右侧 32dp 圆形菜单键
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileStatusSquircleBadge(active = profile.active)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp, end = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = profile.name,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )

                        if (profile.active) {
                            Spacer(modifier = Modifier.width(6.dp))
                            ProfileActivePill()
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = subtitleText,
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                ProfileCardMenuButton(
                    active = profile.active,
                    useGlassVisual = useGlassVisual,
                    onClick = onMenuClick,
                )
            }

            // 底部订阅流量与到期信息块：仅当配置包含流量或到期数据时显示
            if (profile.hasSubscriptionInfo) {
                Spacer(modifier = Modifier.height(12.dp))
                ProfileSubscriptionSection(
                    profile = profile,
                    useGlassVisual = useGlassVisual,
                )
            }
        }
    }
}

/**
 * 左侧 36dp Squircle 图标徽章：激活态渲染饱满宝石渐变 + 勾选，未激活态使用中性液态玻璃文档徽章。
 */
@Composable
private fun ProfileStatusSquircleBadge(active: Boolean) {
    if (!active) {
        LiquidIconBadge(
            painter = painterResource(R.drawable.ic_outline_article),
            contentDescription = null,
            size = 36.dp,
            glyphScale = 0.50f,
            tone = LiquidBadgeTone.Neutral,
            shape = LiquidBadgeShape.Squircle,
        )
        return
    }

    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current

    Box(
        modifier = Modifier
            .size(36.dp)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val minSide = min(w, h)
                val rimWidthPx = 1.05.dp.toPx()
                val halfRim = rimWidthPx * 0.5f
                val corner = minSide * 0.285f

                val badgePath = Path().also {
                    buildProfileSquirclePath(it, 0f, 0f, w, h, corner)
                }
                val rimPath = Path().also {
                    buildProfileSquirclePath(
                        it,
                        halfRim,
                        halfRim,
                        w - halfRim,
                        h - halfRim,
                        (corner - halfRim).coerceAtLeast(2f),
                    )
                }

                val topTint = lerp(colors.heroStart, Color.White, if (isNight) 0.14f else 0.08f)
                val bodyBrush = Brush.linearGradient(
                    colors = listOf(topTint, colors.heroEnd),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                val spotBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 68f else 88f) / 255f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.26f, h * 0.20f),
                    radius = (minSide * 0.72f).coerceAtLeast(1f),
                )
                val domeInsetX = minSide * 0.08f
                val domeTop = 0.8.dp.toPx()
                val domeBottom = h * 0.48f
                val domeBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (if (isNight) 64f else 94f) / 255f),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeBottom.coerceAtLeast(domeTop + 1f),
                )
                val rimBrush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 215f / 255f),
                    0.52f to Color.White.copy(alpha = 70f / 255f),
                    1f to Color.White.copy(alpha = 156f / 255f),
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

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
        Icon(
            painter = painterResource(R.drawable.ic_ios_checkmark),
            contentDescription = null,
            tint = colors.onPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 激活态“使用中”行内半透明主题色胶囊。
 */
@Composable
private fun ProfileActivePill() {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val pillTint = if (isNight) lerp(colors.primary, Color.White, 0.14f) else colors.primary
    val fillColor = pillTint.copy(alpha = (if (isNight) 62f else 36f) / 255f)
    val borderColor = pillTint.copy(alpha = (if (isNight) 120f else 72f) / 255f)

    Box(
        modifier = Modifier
            .background(color = fillColor, shape = ActivePillShape)
            .border(width = 0.85.dp, color = borderColor, shape = ActivePillShape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.profile_active_badge),
            color = colors.onPrimaryContainer,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 卡片右侧 32dp 圆形磨砂玻璃“⋯”菜单按钮。
 */
@Composable
private fun ProfileCardMenuButton(
    active: Boolean,
    useGlassVisual: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 580f),
        label = "profile_menu_btn_scale",
    )

    val iconTint = if (isNight) {
        lerp(colors.textSecondary, colors.textPrimary, 0.42f)
    } else {
        colors.textSecondary
    }

    Box(
        modifier = Modifier
            .size(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val rimWidthPx = 1.dp.toPx()
                val half = rimWidthPx * 0.5f
                val radius = min(w, h) * 0.5f
                val center = Offset(w * 0.5f, h * 0.5f)
                val accent = colors.primary

                if (!useGlassVisual) {
                    val baseFill = if (active) {
                        lerp(colors.surfaceVariant, accent, if (isNight) 0.14f else 0.08f)
                    } else {
                        colors.surfaceVariant
                    }
                    val fillColor = baseFill.copy(alpha = (if (isNight) 220f else 204f) / 255f)
                    val borderColor = colors.cardBorder.copy(alpha = (if (isNight) 190f else 170f) / 255f)

                    onDrawBehind {
                        drawCircle(color = fillColor, radius = radius, center = center)
                        drawCircle(
                            color = if (focused) accent.copy(alpha = 0.75f) else borderColor,
                            radius = (radius - half).coerceAtLeast(1f),
                            center = center,
                            style = Stroke(width = if (focused) 1.6.dp.toPx() else rimWidthPx),
                        )
                    }
                } else {
                    val fillBrush = if (isNight) {
                        val topColor = if (active) {
                            lerp(Color.White, accent, 0.25f).copy(alpha = 42f / 255f)
                        } else {
                            Color.White.copy(alpha = 34f / 255f)
                        }
                        Brush.verticalGradient(
                            colors = listOf(topColor, Color.White.copy(alpha = 18f / 255f)),
                        )
                    } else {
                        val bottomColor = if (active) {
                            lerp(Color.White, accent, 0.12f).copy(alpha = 124f / 255f)
                        } else {
                            Color(0xFFF4F8F7).copy(alpha = 114f / 255f)
                        }
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 176f / 255f), bottomColor),
                        )
                    }

                    val rimBrush = if (isNight) {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 122f / 255f),
                            0.5f to accent.copy(alpha = (if (active) 76f else 32f) / 255f),
                            1f to Color.White.copy(alpha = 84f / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    } else {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 236f / 255f),
                            0.5f to Color.Black.copy(alpha = 34f / 255f),
                            1f to Color.White.copy(alpha = 172f / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }

                    onDrawBehind {
                        drawCircle(brush = fillBrush, radius = radius, center = center)
                        if (focused) {
                            drawCircle(
                                color = accent.copy(alpha = 0.80f),
                                radius = (radius - half).coerceAtLeast(1f),
                                center = center,
                                style = Stroke(width = 1.6.dp.toPx()),
                            )
                        } else {
                            drawCircle(
                                brush = rimBrush,
                                radius = (radius - half).coerceAtLeast(1f),
                                center = center,
                                style = Stroke(width = rimWidthPx),
                            )
                        }
                    }
                }
            }
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_baseline_more_vert),
            contentDescription = stringResource(R.string.more),
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 底部订阅流量（粗体已用 + 总量）、到期时间与 6dp 圆角细进度条。
 */
@Composable
private fun ProfileSubscriptionSection(
    profile: ProfileCardUiModel,
    useGlassVisual: Boolean,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current

    val showTrafficText = profile.hasTotal || profile.hasUsed
    val styledTraffic = remember(
        context,
        profile.usedBytes,
        profile.total,
        profile.hasTotal,
        colors.textPrimary,
    ) {
        if (!showTrafficText) {
            null
        } else {
            buildStyledTrafficText(
                context = context,
                usedBytes = profile.usedBytes,
                totalBytes = profile.total,
                hasTotal = profile.hasTotal,
                emphasisColor = colors.textPrimary,
            )
        }
    }

    val expireText = remember(context, profile.expire, profile.hasExpire) {
        if (profile.hasExpire) formatProfileExpireDate(context, profile.expire) else null
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (styledTraffic != null) {
                Text(
                    text = styledTraffic,
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (expireText != null) {
                if (styledTraffic != null) {
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = expireText,
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (profile.hasTotal) {
            val fraction = (profile.usedBytes.toDouble() / profile.total.toDouble())
                .toFloat()
                .coerceIn(0f, 1f)
            val trackColor = when {
                !useGlassVisual -> colors.surfaceVariant
                isNight -> Color.White.copy(alpha = 42f / 255f)
                profile.active -> colors.primary.copy(alpha = 34f / 255f)
                else -> Color.Black.copy(alpha = 26f / 255f)
            }
            val indicatorColor = when {
                profile.active && isNight -> lerp(colors.primary, Color.White, 0.24f)
                !profile.active && useGlassVisual ->
                    colors.primary.copy(alpha = (if (isNight) 196f else 220f) / 255f)
                else -> colors.primary
            }

            Spacer(modifier = Modifier.height(7.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
            ) {
                val corner = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                drawRoundRect(
                    color = trackColor,
                    cornerRadius = corner,
                )
                if (fraction > 0f) {
                    val fillWidth = (size.width * fraction).coerceAtLeast(size.height.coerceAtMost(size.width))
                    drawRoundRect(
                        color = indicatorColor,
                        size = Size(fillWidth, size.height),
                        cornerRadius = corner,
                    )
                }
            }
        }
    }
}

private fun buildStyledTrafficText(
    context: android.content.Context,
    usedBytes: Long,
    totalBytes: Long,
    hasTotal: Boolean,
    emphasisColor: Color,
): AnnotatedString {
    val usedText = usedBytes.toBytesString()
    val fullText = if (hasTotal) {
        context.getString(R.string.profile_traffic_used_of_total, usedText, totalBytes.toBytesString())
    } else {
        context.getString(R.string.profile_traffic_used_only, usedText)
    }

    val startIndex = fullText.indexOf(usedText)
    if (startIndex < 0) {
        return AnnotatedString(fullText)
    }

    return buildAnnotatedString {
        append(fullText)
        addStyle(
            style = SpanStyle(
                fontWeight = FontWeight.Bold,
                color = emphasisColor,
            ),
            start = startIndex,
            end = startIndex + usedText.length,
        )
    }
}

/**
 * 4 段对称三次贝塞尔曲线构建苹果连续圆角（Squircle）路径（供配置激活徽章与删除危险徽章共享）。
 */
internal fun buildProfileSquirclePath(
    path: Path,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerRadius: Float,
) {
    val maxR = min(right - left, bottom - top) * 0.5f
    val corner = cornerRadius.coerceIn(0f, maxR)
    val lead = (corner * 1.28f).coerceAtMost(maxR)
    val handle = corner * 0.56f

    path.moveTo(left + lead, top)
    path.lineTo(right - lead, top)
    path.cubicTo(right - handle, top, right, top + handle, right, top + lead)
    path.lineTo(right, bottom - lead)
    path.cubicTo(right, bottom - handle, right - handle, bottom, right - lead, bottom)
    path.lineTo(left + lead, bottom)
    path.cubicTo(left + handle, bottom, left, bottom - handle, left, bottom - lead)
    path.lineTo(left, top + lead)
    path.cubicTo(left, top + handle, left + handle, top, left + lead, top)
    path.close()
}
