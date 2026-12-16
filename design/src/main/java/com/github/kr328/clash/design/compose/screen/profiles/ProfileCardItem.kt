package com.github.kr328.clash.design.compose.screen.profiles

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.buildIosContinuousRoundedRectPath
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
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
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.toBytesString
import java.util.Date
import kotlin.math.max
import kotlin.math.min

private const val TrafficNearLimitRatio = 0.85
private const val TrafficOverLimitRatio = 1.0
private const val MillisPerDay = 24L * 60L * 60L * 1000L
private const val ExpireSoonThresholdMillis = 7L * MillisPerDay

private val ProfileCardCornerRadius = 20.dp
private val ProfileCardShape = ContinuousRoundedCornerShape(ProfileCardCornerRadius)
private val ActivePillShape = ContinuousRoundedCornerShape(10.dp)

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
    onMenuClick: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    isUpdating: Boolean = false,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val palette = LocalLiquidPalette.current
    val isNight = LocalIsNight.current
    val glassTier = LocalGlassRenderTier.current

    val useGlassVisual = glassTier != GlassRenderTier.Off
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
                val cardClipPath = Path().apply {
                    buildIosContinuousRoundedRectPath(
                        outPath = this,
                        left = 0f,
                        top = 0f,
                        right = w,
                        bottom = h,
                        topLeftRadius = radiusPx,
                    )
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
                val domeHeight = min(h * 0.22f, 14.dp.toPx())
                val domeInsetX = min(6.dp.toPx(), w * 0.08f)
                val domeTop = 1.dp.toPx()
                val domeBottom = (domeTop + domeHeight).coerceAtMost(h)
                val domeCorner = min(domeHeight * 0.5f, 8.dp.toPx())
                val domeBrush = Brush.verticalGradient(
                    colors = listOf(
                        palette.domeGlossTop.copy(
                            alpha = (palette.domeGlossTop.alpha * if (isNight) 0.50f else 0.36f).coerceIn(0f, 1f),
                        ),
                        Color.Transparent,
                    ),
                    startY = domeTop,
                    endY = domeBottom.coerceAtLeast(domeTop + 1f),
                )
                val baseRimBrush = Brush.linearGradient(
                    0f to palette.rimTop,
                    0.5f to palette.rimMid,
                    1f to palette.rimBottom,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )

                // 激活态聚焦流光与菲涅尔高亮描边（默认透明液态模式下使用清透白银亮光，避免灰暗沉闷）
                val accent = colors.primary
                val isClearDefault = colors.isClearLiquidDefault
                val brightAccent = lerp(accent, Color.White, if (isNight) 0.36f else 0.24f)
                val activeWashBrush = if (isClearDefault && !isNight) {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 112f / 255f),
                        0.52f to Color(0xFFE2E8F0).copy(alpha = 46f / 255f),
                        1f to Color.White.copy(alpha = 88f / 255f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                } else {
                    Brush.linearGradient(
                        0f to brightAccent.copy(alpha = (if (isNight) 38f else 26f) / 255f),
                        0.52f to accent.copy(alpha = (if (isNight) 18f else 10f) / 255f),
                        1f to brightAccent.copy(alpha = (if (isNight) 30f else 18f) / 255f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                }
                val activeSpotBrush = if (isClearDefault && !isNight) {
                    Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 128f / 255f), Color.Transparent),
                        center = Offset(w * 0.16f, h * 0.24f),
                        radius = max(w * 0.52f, h * 0.95f).coerceAtLeast(1f),
                    )
                } else {
                    Brush.radialGradient(
                        colors = listOf(
                            brightAccent.copy(alpha = (if (isNight) 46f else 28f) / 255f),
                            Color.Transparent,
                        ),
                        center = Offset(w * 0.16f, h * 0.24f),
                        radius = max(w * 0.52f, h * 0.95f).coerceAtLeast(1f),
                    )
                }
                val activeInnerGlowColor = if (isClearDefault && !isNight) {
                    Color.White.copy(alpha = 72f / 255f)
                } else {
                    brightAccent.copy(alpha = (if (isNight) 38f else 22f) / 255f)
                }
                val activeOuterRimBrush = if (isClearDefault && !isNight) {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 160f / 255f),
                        0.5f to Color(0xFF475569).copy(alpha = 84f / 255f),
                        1f to Color.White.copy(alpha = 132f / 255f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                } else {
                    Brush.linearGradient(
                        0f to lerp(accent, Color.White, if (isNight) 0.50f else 0.32f)
                            .copy(alpha = (if (isNight) 150f else 132f) / 255f),
                        0.5f to accent.copy(alpha = (if (isNight) 96f else 82f) / 255f),
                        1f to lerp(accent, Color.White, if (isNight) 0.36f else 0.22f)
                            .copy(alpha = (if (isNight) 128f else 112f) / 255f),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    )
                }

                // 默认/纯简/关闭玻璃模式下的克制现代卡片配色
                val defaultActiveFill = lerp(colors.surface, accent, if (isNight) 0.11f else 0.05f)
                val defaultActiveBorder = if (isNight) lerp(accent, Color.White, 0.18f) else accent

                val strokeBasePx = 0.65.dp.toPx()
                val strokeActivePx = 0.85.dp.toPx()
                val innerGlowInsetPx = 1.2.dp.toPx()
                val innerGlowStrokePx = 1.2.dp.toPx()
                val focusStrokePx = 2.dp.toPx()

                // 预构建 iOS 连续曲率描边路径，确保底框、激活高亮边与焦点框与卡片裁剪完全贴合
                val innerGlowPath = Path().apply {
                    buildIosContinuousRoundedRectPath(
                        outPath = this,
                        left = innerGlowInsetPx,
                        top = innerGlowInsetPx,
                        right = (w - innerGlowInsetPx).coerceAtLeast(innerGlowInsetPx + 1f),
                        bottom = (h - innerGlowInsetPx).coerceAtLeast(innerGlowInsetPx + 1f),
                        topLeftRadius = (radiusPx - innerGlowInsetPx).coerceAtLeast(2f),
                    )
                }
                val baseRimPath = Path().apply {
                    val half = strokeBasePx * 0.5f
                    buildIosContinuousRoundedRectPath(
                        outPath = this,
                        left = half,
                        top = half,
                        right = (w - half).coerceAtLeast(half + 1f),
                        bottom = (h - half).coerceAtLeast(half + 1f),
                        topLeftRadius = (radiusPx - half).coerceAtLeast(2f),
                    )
                }
                val activeRimPath = Path().apply {
                    val half = strokeActivePx * 0.5f
                    buildIosContinuousRoundedRectPath(
                        outPath = this,
                        left = half,
                        top = half,
                        right = (w - half).coerceAtLeast(half + 1f),
                        bottom = (h - half).coerceAtLeast(half + 1f),
                        topLeftRadius = (radiusPx - half).coerceAtLeast(2f),
                    )
                }
                val focusRimPath = Path().apply {
                    val half = focusStrokePx * 0.5f
                    buildIosContinuousRoundedRectPath(
                        outPath = this,
                        left = half,
                        top = half,
                        right = (w - half).coerceAtLeast(half + 1f),
                        bottom = (h - half).coerceAtLeast(half + 1f),
                        topLeftRadius = (radiusPx - half).coerceAtLeast(2f),
                    )
                }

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

                            if (t > 0.001f) {
                                drawRect(brush = activeWashBrush, alpha = t)
                                drawRect(brush = activeSpotBrush, alpha = t)
                                drawPath(
                                    path = innerGlowPath,
                                    color = activeInnerGlowColor,
                                    alpha = t,
                                    style = Stroke(width = innerGlowStrokePx),
                                )
                            }
                        }

                        drawPath(
                            path = baseRimPath,
                            brush = baseRimBrush,
                            alpha = (1f - t * 0.55f).coerceIn(0f, 1f),
                            style = Stroke(width = strokeBasePx),
                        )
                        if (t > 0.001f) {
                            drawPath(
                                path = activeRimPath,
                                brush = activeOuterRimBrush,
                                alpha = t,
                                style = Stroke(width = strokeActivePx),
                            )
                        }
                    } else {
                        val fillColor = lerp(colors.surface, defaultActiveFill, t)
                        val borderColor = lerp(colors.cardBorder, defaultActiveBorder, t)
                        val borderWidth = strokeBasePx + (strokeActivePx - strokeBasePx) * t

                        drawPath(
                            path = cardClipPath,
                            color = fillColor,
                        )
                        drawPath(
                            path = if (t >= 0.5f) activeRimPath else baseRimPath,
                            color = borderColor,
                            style = Stroke(width = borderWidth),
                        )
                    }

                    if (focused) {
                        drawPath(
                            path = focusRimPath,
                            color = accent.copy(alpha = 0.72f),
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
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 15.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 顶部主体行：左侧 36dp Squircle 徽章 + 中间标题/使用中胶囊/副标题 + 右侧 48dp 热区（视觉 32dp）圆形菜单键
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileStatusSquircleBadge(active = profile.active)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp, end = 4.dp),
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

                    if (isUpdating) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                strokeWidth = 1.6.dp,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.profile_updating),
                                color = colors.primary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            text = subtitleText,
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                ProfileCardMenuButton(
                    active = profile.active,
                    useGlassVisual = useGlassVisual,
                    onClick = onMenuClick,
                )
            }

            // 底部订阅流量与到期信息块：仅当配置包含流量或到期数据时显示，右侧补齐 8dp 使视觉边距与顶部对齐
            if (profile.hasSubscriptionInfo) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(modifier = Modifier.padding(end = 8.dp)) {
                    ProfileSubscriptionSection(
                        profile = profile,
                        currentTimeMillis = currentTimeMillis,
                        useGlassVisual = useGlassVisual,
                    )
                }
            }
        }
    }
}

/**
 * 左侧 36dp Squircle 图标徽章：
 * - 激活态在玻璃开启时渲染冰晶/宝石液态高光与勾选，在 `GlassRenderTier.Off` 时回落为纯色平涂徽章与细边；
 * - 未激活态复用中性 [LiquidIconBadge]，同样自动适配 `GlassRenderTier.Off`。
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
    val glassTier = LocalGlassRenderTier.current
    val isGlassOff = glassTier == GlassRenderTier.Off
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val checkmarkTint = when {
        isGlassOff -> colors.onPrimary
        isClearHighlight && !isNight -> colors.textPrimary
        else -> colors.onHero
    }

    Box(
        modifier = Modifier
            .size(36.dp)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val minSide = min(w, h)
                val rimWidthPx = if (isGlassOff) 1.dp.toPx() else 0.85.dp.toPx()
                val halfRim = rimWidthPx * 0.5f
                val corner = minSide * 0.285f

                val badgePath = Path().also {
                    buildIosContinuousRoundedRectPath(
                        outPath = it,
                        left = 0f,
                        top = 0f,
                        right = w,
                        bottom = h,
                        topLeftRadius = corner,
                    )
                }
                val rimPath = Path().also {
                    buildIosContinuousRoundedRectPath(
                        outPath = it,
                        left = halfRim,
                        top = halfRim,
                        right = w - halfRim,
                        bottom = h - halfRim,
                        topLeftRadius = (corner - halfRim).coerceAtLeast(2f),
                    )
                }

                if (isGlassOff) {
                    val solidFill = colors.primary
                    val flatBorder = colors.cardBorder
                    onDrawBehind {
                        drawPath(path = badgePath, color = solidFill)
                        drawPath(
                            path = rimPath,
                            color = flatBorder,
                            style = Stroke(width = rimWidthPx),
                        )
                    }
                } else {
                    val bodyBrush = if (isClearHighlight) {
                        // 默认透明液态主题：激活态勾选徽章使用高通透银白冰晶玻璃，与整页无色液态统一
                        if (isNight) {
                            Brush.verticalGradient(
                                0f to Color(0xFFF1F5F9).copy(alpha = 0.36f),
                                0.55f to Color(0xFF94A3B8).copy(alpha = 0.22f),
                                1f to Color(0xFFE2E8F0).copy(alpha = 0.30f),
                            )
                        } else {
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.92f),
                                0.55f to Color(0xFFDDE5F0).copy(alpha = 0.76f),
                                1f to Color.White.copy(alpha = 0.86f),
                            )
                        }
                    } else {
                        val topTint = lerp(colors.heroStart, Color.White, if (isNight) 0.14f else 0.08f)
                        Brush.linearGradient(
                            colors = listOf(topTint, colors.heroEnd),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }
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
                    val rimBrush = if (isClearHighlight && !isNight) {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 250f / 255f),
                            0.52f to Color(0xFF475569).copy(alpha = 96f / 255f),
                            1f to Color.White.copy(alpha = 230f / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    } else {
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = 215f / 255f),
                            0.52f to Color.White.copy(alpha = 70f / 255f),
                            1f to Color.White.copy(alpha = 156f / 255f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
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
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ios_checkmark),
            contentDescription = null,
            tint = checkmarkTint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 激活态“使用中”行内液态玻璃胶囊（开启玻璃时呈现通透渐变与发丝级菲涅尔细边，关闭玻璃时回落为纯色实体胶囊）。
 */
@Composable
private fun ProfileActivePill() {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight

    Box(
        modifier = Modifier
            .clip(ActivePillShape)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val radiusPx = 10.dp.toPx()
                val strokePx = if (isGlassOff) 0.75.dp.toPx() else 0.65.dp.toPx()
                val halfStroke = strokePx * 0.5f

                val fillPath = Path().also {
                    buildIosContinuousRoundedRectPath(
                        outPath = it,
                        left = 0f,
                        top = 0f,
                        right = w,
                        bottom = h,
                        topLeftRadius = radiusPx,
                    )
                }
                val rimPath = Path().also {
                    buildIosContinuousRoundedRectPath(
                        outPath = it,
                        left = halfStroke,
                        top = halfStroke,
                        right = (w - halfStroke).coerceAtLeast(halfStroke + 1f),
                        bottom = (h - halfStroke).coerceAtLeast(halfStroke + 1f),
                        topLeftRadius = (radiusPx - halfStroke).coerceAtLeast(2f),
                    )
                }

                if (isGlassOff) {
                    val solidFill = colors.primaryContainer
                    val solidBorder = colors.cardBorder
                    onDrawBehind {
                        drawPath(path = fillPath, color = solidFill)
                        drawPath(
                            path = rimPath,
                            color = solidBorder,
                            style = Stroke(width = strokePx),
                        )
                    }
                } else {
                    val pillTint = if (isNight) lerp(colors.primary, Color.White, 0.14f) else colors.primary
                    val bodyBrush = if (isClearHighlight) {
                        if (isNight) {
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.22f),
                                0.52f to Color(0xFFCBD5E1).copy(alpha = 0.11f),
                                1f to Color.White.copy(alpha = 0.16f),
                            )
                        } else {
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.80f),
                                0.52f to Color(0xFFE6ECF5).copy(alpha = 0.58f),
                                1f to Color.White.copy(alpha = 0.72f),
                            )
                        }
                    } else {
                        Brush.verticalGradient(
                            0f to pillTint.copy(alpha = (if (isNight) 72f else 44f) / 255f),
                            0.55f to pillTint.copy(alpha = (if (isNight) 46f else 26f) / 255f),
                            1f to pillTint.copy(alpha = (if (isNight) 62f else 36f) / 255f),
                        )
                    }
                    val rimBrush = if (isClearHighlight) {
                        if (isNight) {
                            Brush.linearGradient(
                                0f to Color.White.copy(alpha = 0.48f),
                                0.5f to Color(0xFFCBD5E1).copy(alpha = 0.22f),
                                1f to Color.White.copy(alpha = 0.34f),
                                start = Offset.Zero,
                                end = Offset(w, h),
                            )
                        } else {
                            Brush.linearGradient(
                                0f to Color.White.copy(alpha = 0.92f),
                                0.5f to Color(0xFF475569).copy(alpha = 0.26f),
                                1f to Color.White.copy(alpha = 0.76f),
                                start = Offset.Zero,
                                end = Offset(w, h),
                            )
                        }
                    } else {
                        Brush.linearGradient(
                            0f to lerp(pillTint, Color.White, 0.45f).copy(alpha = if (isNight) 0.52f else 0.42f),
                            0.5f to pillTint.copy(alpha = if (isNight) 0.26f else 0.18f),
                            1f to lerp(pillTint, Color.White, 0.30f).copy(alpha = if (isNight) 0.40f else 0.30f),
                            start = Offset.Zero,
                            end = Offset(w, h),
                        )
                    }
                    onDrawBehind {
                        drawPath(path = fillPath, brush = bodyBrush)
                        drawPath(
                            path = rimPath,
                            brush = rimBrush,
                            style = Stroke(width = strokePx),
                        )
                    }
                }
            }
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
    onClick: (Rect) -> Unit,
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
    var visualButtonBounds by remember { mutableStateOf(Rect.Zero) }

    val iconTint = if (isNight) {
        lerp(colors.textSecondary, colors.textPrimary, 0.42f)
    } else {
        colors.textSecondary
    }

    // 外层 48dp 独立触控热区并拦截点击，避免单手点“⋯”稍微偏出就误触发激活配置；内层维持 32dp 精致圆球
    Box(
        modifier = Modifier
            .size(48.dp)
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = { onClick(visualButtonBounds) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                // 在按压缩放 graphicsLayer 之前采集根坐标系矩形，确保弹出菜单精准对齐未缩放的 32dp 圆球
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        visualButtonBounds = coords.boundsInRoot()
                    }
                }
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
                            Color(0xFFF3F6FA).copy(alpha = 114f / 255f)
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
            .clip(CircleShape),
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
}

/**
 * 底部订阅流量（粗体已用 + 总量）、到期时间与 6dp 圆角细进度条：
 * - 流量 >=85% 琥珀警告、>=100% 红色超额警示；
 * - 到期时间 <=7 天琥珀临期提醒、已过期红色高亮提醒。
 */
@Composable
private fun ProfileSubscriptionSection(
    profile: ProfileCardUiModel,
    currentTimeMillis: Long,
    useGlassVisual: Boolean,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current

    val usageRatio = if (profile.hasTotal) {
        profile.usedBytes.toDouble() / profile.total.toDouble()
    } else {
        0.0
    }
    val isTrafficOverLimit = profile.hasTotal && usageRatio >= TrafficOverLimitRatio
    val isTrafficNearLimit = profile.hasTotal && !isTrafficOverLimit && usageRatio >= TrafficNearLimitRatio
    val trafficEmphasisColor = when {
        isTrafficOverLimit -> colors.error
        isTrafficNearLimit -> colors.delayMedium
        else -> colors.textPrimary
    }
    val trafficBaseColor = if (isTrafficOverLimit) colors.error else colors.textSecondary

    val showTrafficText = profile.hasTotal || profile.hasUsed
    val styledTraffic = remember(
        context,
        profile.usedBytes,
        profile.total,
        profile.hasTotal,
        isTrafficOverLimit,
        trafficEmphasisColor,
    ) {
        if (!showTrafficText) {
            null
        } else {
            buildStyledTrafficText(
                context = context,
                usedBytes = profile.usedBytes,
                totalBytes = profile.total,
                hasTotal = profile.hasTotal,
                isOverLimit = isTrafficOverLimit,
                emphasisColor = trafficEmphasisColor,
            )
        }
    }

    val expireMillis = remember(profile.expire, profile.hasExpire) {
        if (!profile.hasExpire) {
            null
        } else if (profile.expire < 10_000_000_000L) {
            profile.expire * 1000L
        } else {
            profile.expire
        }
    }
    val remainingMillis = expireMillis?.let { it - currentTimeMillis }
    val isExpired = remainingMillis != null && remainingMillis <= 0L
    val isExpiringSoon = remainingMillis != null &&
        remainingMillis > 0L &&
        remainingMillis <= ExpireSoonThresholdMillis

    val expireText = remember(context, expireMillis, isExpired, isExpiringSoon, remainingMillis) {
        if (expireMillis == null || remainingMillis == null) {
            null
        } else {
            when {
                isExpired -> {
                    val dateText = Date(expireMillis).format(
                        context = context,
                        includeDate = true,
                        includeTime = false,
                    )
                    context.getString(R.string.profile_expired_on, dateText)
                }
                isExpiringSoon -> {
                    val daysLeft = ((remainingMillis + MillisPerDay - 1L) / MillisPerDay)
                        .coerceIn(1L, 7L)
                        .toInt()
                    context.getString(R.string.profile_expire_soon_days, daysLeft)
                }
                else -> formatProfileExpireDate(context, profile.expire)
            }
        }
    }
    val expireColor = when {
        isExpired -> colors.error
        isExpiringSoon -> colors.delayMedium
        else -> colors.textSecondary
    }
    val expireFontWeight = if (isExpired || isExpiringSoon) FontWeight.SemiBold else FontWeight.Normal

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (styledTraffic != null) {
                Text(
                    text = styledTraffic,
                    color = trafficBaseColor,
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
                    color = expireColor,
                    fontSize = 11.5.sp,
                    fontWeight = expireFontWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (profile.hasTotal) {
            val fraction = usageRatio.toFloat().coerceIn(0f, 1f)
            val trackColor = when {
                !useGlassVisual -> colors.surfaceVariant
                isNight -> Color.White.copy(alpha = 42f / 255f)
                profile.active -> colors.primary.copy(alpha = 34f / 255f)
                else -> Color.Black.copy(alpha = 26f / 255f)
            }
            val indicatorColor = when {
                isTrafficOverLimit -> colors.error
                isTrafficNearLimit -> colors.delayMedium
                profile.active && isNight -> lerp(colors.primary, Color.White, 0.24f)
                !profile.active && useGlassVisual ->
                    colors.primary.copy(alpha = (if (isNight) 196f else 220f) / 255f)
                else -> colors.primary
            }

            Spacer(modifier = Modifier.height(7.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    },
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
    isOverLimit: Boolean,
    emphasisColor: Color,
): AnnotatedString {
    val usedText = usedBytes.toBytesString()
    val baseText = if (hasTotal) {
        context.getString(R.string.profile_traffic_used_of_total, usedText, totalBytes.toBytesString())
    } else {
        context.getString(R.string.profile_traffic_used_only, usedText)
    }
    val overLimitSuffix = if (isOverLimit) {
        " · ${context.getString(R.string.profile_traffic_over_limit)}"
    } else {
        ""
    }
    val fullText = baseText + overLimitSuffix

    val startIndex = fullText.indexOf(usedText)
    return buildAnnotatedString {
        append(fullText)
        if (startIndex >= 0) {
            addStyle(
                style = SpanStyle(
                    fontWeight = FontWeight.Bold,
                    color = emphasisColor,
                ),
                start = startIndex,
                end = startIndex + usedText.length,
            )
        }
        if (overLimitSuffix.isNotEmpty()) {
            addStyle(
                style = SpanStyle(
                    fontWeight = FontWeight.SemiBold,
                    color = emphasisColor,
                ),
                start = baseText.length,
                end = fullText.length,
            )
        }
    }
}
