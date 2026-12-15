package com.github.kr328.clash.design.compose.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.compose.glass.ContinuousCapsuleShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpec
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.glass.toClipPath
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.kyant.backdrop.Backdrop

private val SplitTopBarButtonSize = 40.dp
private val SplitTopBarHeight = 48.dp

/**
 * 仿 iOS 26 分离式悬浮液态玻璃顶栏：
 * - 左侧返回按钮呈独立圆形高通透液态玻璃球；
 * - 中间标题直接轻盈浮空（辅以极柔和的顶部背景渐隐，滚动列表经过时不撞字）；
 * - 右侧操作区按子按钮数量自动呈现独立圆球（1 项）或紧凑玻璃胶囊（多项），无操作项时不渲染多余壳体；
 * - 兼容搜索栏等需要标题独立玻璃胶囊的场景（[wrapTitleInCapsule] = true）。
 */
@Composable
fun LiquidTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingCapsule: Boolean = true,
    backdrop: Backdrop = LocalContentBackdrop.current,
    spec: LiquidGlassSpec = LiquidGlassSpecs.FloatingButton,
    scrimAlpha: Float = 1f,
) {
    LiquidTopBar(
        titleContent = {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = title,
                    color = ClashLiquidTheme.colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        letterSpacing = (-0.2).sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = ClashLiquidTheme.colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        modifier = modifier,
        onBackClick = onBackClick,
        navigationIcon = navigationIcon,
        actions = actions,
        floatingCapsule = floatingCapsule,
        wrapTitleInCapsule = false,
        backdrop = backdrop,
        spec = spec,
        scrimAlpha = scrimAlpha,
    )
}

/**
 * 支持自定义标题区域内容的分离式悬浮液态玻璃顶栏重载：
 * - [wrapTitleInCapsule] 为 false（默认）：左独立返回玻璃球 + 浮空标题 + 右独立玻璃操作球/胶囊；
 * - [wrapTitleInCapsule] 为 true（如搜索栏）：左独立返回玻璃球 + 右侧完整液态玻璃输入胶囊；
 * - [scrimAlpha] 支持由外部列表滚动位置平滑驱动顶部渐隐遮罩透明度（0f..1f），默认 1f 保持原有行为。
 */
@Composable
fun LiquidTopBar(
    titleContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingCapsule: Boolean = true,
    wrapTitleInCapsule: Boolean = false,
    backdrop: Backdrop = LocalContentBackdrop.current,
    spec: LiquidGlassSpec = LiquidGlassSpecs.FloatingButton,
    scrimAlpha: Float = 1f,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isGlassOff = LocalGlassRenderTier.current == GlassRenderTier.Off
    val clampedScrimAlpha = scrimAlpha.coerceIn(0f, 1f)

    // 柔和顶部渐隐遮罩：静置时避免出现厚重实色带，滚动时通过 scrimAlpha 平滑淡入衬托标题与状态栏可读性
    val topScrimBase = if (isNight) {
        Color(0xFF151B26)
    } else {
        Color(0xFFF1F4F8)
    }
    val topScrimBrush = remember(topScrimBase, isGlassOff) {
        if (isGlassOff) {
            Brush.verticalGradient(
                0f to topScrimBase.copy(alpha = 0.88f),
                0.62f to topScrimBase.copy(alpha = 0.72f),
                0.88f to topScrimBase.copy(alpha = 0.24f),
                1f to Color.Transparent,
            )
        } else {
            Brush.verticalGradient(
                0f to topScrimBase.copy(alpha = 0.60f),
                0.48f to topScrimBase.copy(alpha = 0.38f),
                0.78f to topScrimBase.copy(alpha = 0.14f),
                1f to Color.Transparent,
            )
        }
    }

    val outerPadding = if (floatingCapsule) {
        PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 14.dp)
    } else {
        PaddingValues(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 8.dp)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                if (clampedScrimAlpha > 0.001f) {
                    drawRect(brush = topScrimBrush, alpha = clampedScrimAlpha)
                }
            }
            .statusBarsPadding()
            .padding(outerPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SplitTopBarHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                navigationIcon != null -> {
                    Box(
                        modifier = Modifier
                            .size(SplitTopBarButtonSize)
                            .clashLiquidGlass(
                                shape = CircleShape,
                                backdrop = backdrop,
                                spec = spec,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides colors.textPrimary) {
                            navigationIcon()
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }

                onBackClick != null -> {
                    // 视觉球维持 40dp 精致比例，外层自动扩展至 48dp 无障碍触控热区，并补齐返回键读屏语义
                    LiquidIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.navigate_up),
                        onClick = onBackClick,
                        size = SplitTopBarButtonSize,
                        iconSize = 20.dp,
                        useGlassBackground = true,
                        backdrop = backdrop,
                        spec = spec,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                else -> {
                    Spacer(modifier = Modifier.width(4.dp))
                }
            }

            if (wrapTitleInCapsule) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = SplitTopBarButtonSize)
                        .clashLiquidGlass(
                            shape = ContinuousRoundedCornerShape(50),
                            backdrop = backdrop,
                            spec = LiquidGlassSpecs.ClearLiquidBar,
                        )
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        titleContent()
                    }
                    CompositionLocalProvider(LocalContentColor provides colors.textPrimary) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            content = actions,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    titleContent()
                }

                SplitTopBarActionsGroup(
                    backdrop = backdrop,
                    spec = spec,
                    contentColor = colors.textPrimary,
                    actions = actions,
                )
            }
        }
    }
}

/**
 * 自适应右侧液态玻璃操作组：
 * 通过先探测 `actions` 子节点数量，做到 0 项时零渲染无残影、1 项时呈独立圆球、多项时呈紧凑悬浮玻璃胶囊。
 */
@Composable
private fun SplitTopBarActionsGroup(
    backdrop: Backdrop,
    spec: LiquidGlassSpec,
    contentColor: Color,
    actions: @Composable RowScope.() -> Unit,
) {
    SubcomposeLayout { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // 只组合一次 actions 内容，避免按钮内部动画/状态被重复创建
        val contentMeasurable = subcompose("actions_content") {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    content = actions,
                )
            }
        }.firstOrNull()

        val contentPlaceable = contentMeasurable?.measure(loose)
        if (contentPlaceable == null || contentPlaceable.width <= 0) {
            return@SubcomposeLayout layout(0, 0) {}
        }

        val minSizePx = SplitTopBarButtonSize.roundToPx()
        val leadGapPx = 8.dp.roundToPx()
        // 单个 48dp 热区图标按钮仍视作单圆球，保持视觉精致度；多项按钮才展开为横向胶囊
        val isSingleCircle = contentPlaceable.width <= 52.dp.roundToPx()
        val hPadPx = if (isSingleCircle) 0 else 4.dp.roundToPx()
        val shellW = if (isSingleCircle) {
            minSizePx
        } else {
            (contentPlaceable.width + hPadPx * 2).coerceAtLeast(minSizePx)
        }
        val shellH = minSizePx
        val totalW = leadGapPx + maxOf(shellW, contentPlaceable.width)
        val totalH = maxOf(shellH, contentPlaceable.height)

        val shellPlaceable = subcompose("actions_shell") {
            Box(
                modifier = Modifier.clashLiquidGlass(
                    shape = if (isSingleCircle) CircleShape else ContinuousRoundedCornerShape(50),
                    backdrop = backdrop,
                    spec = spec,
                )
            )
        }.first().measure(androidx.compose.ui.unit.Constraints.fixed(shellW, shellH))

        layout(totalW, totalH) {
            val shellX = leadGapPx + (maxOf(shellW, contentPlaceable.width) - shellW) / 2
            val shellY = (totalH - shellH) / 2
            shellPlaceable.place(shellX, shellY)
            val contentX = leadGapPx + (maxOf(shellW, contentPlaceable.width) - contentPlaceable.width) / 2
            val contentY = (totalH - contentPlaceable.height) / 2
            contentPlaceable.place(contentX, contentY)
        }
    }
}

/**
 * 圆形液态玻璃图标按钮（支持 TV/D-Pad `focusable` 焦点环与按压弹性缩放反馈）。
 */
@Composable
fun LiquidIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    tint: Color = ClashLiquidTheme.colors.textPrimary,
    useGlassBackground: Boolean = true,
    backdrop: Backdrop = LocalContentBackdrop.current,
    spec: LiquidGlassSpec = LiquidGlassSpecs.FloatingButton,
    tier: GlassRenderTier? = null,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val focusRingColor = colors.primary.copy(alpha = if (isNight) 0.90f else 0.85f)
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "liquid_icon_btn_scale",
    )

    val glassModifier = if (useGlassBackground) {
        Modifier.clashLiquidGlass(
            shape = CircleShape,
            backdrop = backdrop,
            tier = tier,
            spec = spec,
        )
    } else {
        Modifier
    }
    val focusRingModifier = if (focused && enabled) {
        Modifier.drawWithCache {
            val outline = CircleShape.createOutline(this.size, layoutDirection, this)
            val clipBoundary = outline.toClipPath()
            val focusStroke = Stroke(width = 1.75.dp.toPx() * 2f)
            onDrawWithContent {
                drawContent()
                clipPath(clipBoundary) {
                    drawOutline(
                        outline = outline,
                        color = focusRingColor,
                        style = focusStroke,
                    )
                }
            }
        }
    } else {
        Modifier
    }

    // 外层容器保障至少 48dp 最小触控热区，内层保持视觉圆球尺寸不撑胖
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (enabled) 1f else 0.42f
                }
                .then(glassModifier)
                .then(focusRingModifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * 紧凑型液态玻璃胶囊操作按钮（支持图标 + 文案，常用于测速、新建配置、更新全部与弹窗操作按钮）。
 */
@Composable
fun LiquidCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    backdrop: Backdrop = LocalContentBackdrop.current,
    tier: GlassRenderTier? = null,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val effectiveTier = (tier ?: LocalGlassRenderTier.current).resolve(context)
    val isGlassOff = effectiveTier == GlassRenderTier.Off
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 550f),
        label = "liquid_capsule_btn_scale",
    )

    // 强调态胶囊采用半透明有色液态玻璃（兼顾光学折射通透感与 onPrimary 文案清晰对比度），关闭玻璃时回落为纯色
    val emphasizedTintAlpha = when {
        isGlassOff -> 1f
        isNight -> 0.62f
        else -> 0.66f
    }
    val spec = remember(emphasized, colors.primary, emphasizedTintAlpha, effectiveTier) {
        val baseSpec = if (effectiveTier == GlassRenderTier.Lightweight) {
            // 弹窗内轻量玻璃按钮压低外阴影，与承载它的模态玻璃面板自然融合
            LiquidGlassSpecs.FloatingButton.copy(
                shadowRadius = 6.dp,
                shadowAlpha = 0.05f,
            )
        } else {
            LiquidGlassSpecs.FloatingButton
        }
        if (emphasized) {
            baseSpec.copy(
                tintOverlay = colors.primary.copy(alpha = emphasizedTintAlpha),
                surfaceAlphaScale = 0.18f,
            )
        } else {
            baseSpec
        }
    }
    val contentColor = if (emphasized) colors.onPrimary else colors.textPrimary
    val focusRingColor = if (emphasized) {
        colors.onPrimary.copy(alpha = 0.92f)
    } else {
        colors.primary.copy(alpha = if (isNight) 0.90f else 0.85f)
    }
    val focusRingModifier = if (focused && enabled) {
        Modifier.drawWithCache {
            val outline = ContinuousCapsuleShape.createOutline(size, layoutDirection, this)
            val clipBoundary = outline.toClipPath()
            val focusStroke = Stroke(width = 1.75.dp.toPx() * 2f)
            onDrawWithContent {
                drawContent()
                clipPath(clipBoundary) {
                    drawOutline(
                        outline = outline,
                        color = focusRingColor,
                        style = focusStroke,
                    )
                }
            }
        }
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clashLiquidGlass(
                shape = ContinuousCapsuleShape,
                backdrop = backdrop,
                tier = tier,
                spec = spec,
            )
            .then(focusRingModifier)
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
