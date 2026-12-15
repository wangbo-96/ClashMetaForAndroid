package com.github.kr328.clash.design.compose.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpec
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.model.AppBackground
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
    )
}

/**
 * 支持自定义标题区域内容的分离式悬浮液态玻璃顶栏重载：
 * - [wrapTitleInCapsule] 为 false（默认）：左独立返回玻璃球 + 浮空标题 + 右独立玻璃操作球/胶囊；
 * - [wrapTitleInCapsule] 为 true（如搜索栏）：左独立返回玻璃球 + 右侧完整液态玻璃输入胶囊。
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
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val background = LocalAppBackground.current

    // 默认背景下取与顶部壁纸光晕无缝一致的底色，做到静置零色带、滚动时平滑遮蔽标题与状态栏背后的撞字；
    // 相册壁纸模式下适度放轻遮罩，保留顶部照片通透感。
    val isCustomPhoto = background == AppBackground.CustomImage
    val topScrimBase = if (isCustomPhoto) {
        colors.windowBackground
    } else if (isNight) {
        Color(0xFF151B26)
    } else {
        Color(0xFFF1F4F8)
    }
    val topScrimBrush = remember(topScrimBase, isCustomPhoto) {
        if (isCustomPhoto) {
            Brush.verticalGradient(
                0f to topScrimBase.copy(alpha = 0.80f),
                0.62f to topScrimBase.copy(alpha = 0.64f),
                0.86f to topScrimBase.copy(alpha = 0.24f),
                1f to Color.Transparent,
            )
        } else {
            Brush.verticalGradient(
                0f to topScrimBase.copy(alpha = 0.96f),
                0.66f to topScrimBase.copy(alpha = 0.90f),
                0.86f to topScrimBase.copy(alpha = 0.48f),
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
            .background(topScrimBrush)
            .statusBarsPadding()
            .padding(outerPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(SplitTopBarHeight),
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
                    LiquidIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        onClick = onBackClick,
                        size = SplitTopBarButtonSize,
                        iconSize = 20.dp,
                        useGlassBackground = true,
                        backdrop = backdrop,
                        spec = spec,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }

                else -> {
                    Spacer(modifier = Modifier.width(4.dp))
                }
            }

            if (wrapTitleInCapsule) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(SplitTopBarButtonSize)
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
        val leadGapPx = 10.dp.roundToPx()
        val isSingleCircle = contentPlaceable.width <= 44.dp.roundToPx()
        val hPadPx = if (isSingleCircle) 0 else 4.dp.roundToPx()
        val shellW = (contentPlaceable.width + hPadPx * 2).coerceAtLeast(minSizePx)
        val shellH = contentPlaceable.height.coerceAtLeast(minSizePx)

        val shellPlaceable = subcompose("actions_shell") {
            Box(
                modifier = Modifier.clashLiquidGlass(
                    shape = if (isSingleCircle) CircleShape else ContinuousRoundedCornerShape(50),
                    backdrop = backdrop,
                    spec = spec,
                )
            )
        }.first().measure(androidx.compose.ui.unit.Constraints.fixed(shellW, shellH))

        layout(leadGapPx + shellW, shellH) {
            shellPlaceable.place(leadGapPx, 0)
            val contentX = leadGapPx + (shellW - contentPlaceable.width) / 2
            val contentY = (shellH - contentPlaceable.height) / 2
            contentPlaceable.place(contentX, contentY)
        }
    }
}

/**
 * 圆形液态玻璃图标按钮（支持 TV/D-Pad `focusable` 与按压弹性缩放反馈）。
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
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "liquid_icon_btn_scale",
    )

    val glassModifier = if (useGlassBackground) {
        Modifier.clashLiquidGlass(
            shape = CircleShape,
            backdrop = backdrop,
            spec = spec,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            }
            .then(glassModifier)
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
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * 紧凑型液态玻璃胶囊操作按钮（支持图标 + 文案，常用于测速、新建配置、更新全部等操作）。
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
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 550f),
        label = "liquid_capsule_btn_scale",
    )

    val spec = remember(emphasized, colors.primary) {
        if (emphasized) {
            LiquidGlassSpecs.FloatingButton.copy(
                tintOverlay = colors.primary.copy(alpha = 0.84f),
                surfaceAlphaScale = 0.32f,
            )
        } else {
            LiquidGlassSpecs.FloatingButton
        }
    }
    val contentColor = if (emphasized) colors.onPrimary else colors.textPrimary

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clashLiquidGlass(
                shape = ContinuousRoundedCornerShape(50),
                backdrop = backdrop,
                spec = spec,
            )
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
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
