package com.github.kr328.clash.design.compose.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.kyant.backdrop.Backdrop
import kotlin.math.roundToInt

private val LiquidAnchoredMenuShape = ContinuousRoundedCornerShape(20.dp)
private val LiquidAnchoredMenuRowShape = ContinuousRoundedCornerShape(10.dp)

/**
 * 布局阶段写入、绘制阶段（`graphicsLayer`）读取的展开锚点状态，避免二次重组与首帧跳动。
 */
private class MenuTransformOriginState(
    var origin: TransformOrigin,
)

/**
 * 锚点液态玻璃悬浮菜单宿主（挂载到 Layer 3 [LocalLiquidModalHostState]）：
 * - 与 `ProxyMenuOverlay` 视觉材质、圆角和弹性展开动效完全一致，且渲染层级压在底部悬浮导航栏之上；
 * - 摒弃独立 Window 的原生 `Popup`/`DropdownMenu`，确保能直接采样根容器 `modalBackdrop` 呈现实时光学折射；
 * - 依据触发按钮在根坐标系中的 [anchorBounds] 动态定位：下方空间不足时自动翻转至按钮上方，并同步切换缩放原点；
 * - 屏幕旋转或分屏窗口尺寸变化时自动关闭，避免浮层停留在过期坐标上。
 */
@Composable
fun LiquidAnchoredMenuOverlay(
    expanded: Boolean,
    anchorBounds: Rect?,
    onDismiss: () -> Unit,
    minWidth: Dp = 220.dp,
    maxWidth: Dp = 272.dp,
    maxHeight: Dp = 580.dp,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val modalHostState = LocalLiquidModalHostState.current

    // 使用 State 引用桥接实时状态与内容，确保菜单展开期间页面状态更新时同步刷新
    val anchorBoundsState = rememberUpdatedState(anchorBounds)
    val onDismissState = rememberUpdatedState(onDismiss)
    val contentState = rememberUpdatedState(content)

    DisposableEffect(expanded, modalHostState) {
        if (!expanded) {
            return@DisposableEffect onDispose {}
        }

        val removeModal = modalHostState.showCustom(
            cancellable = true,
            onDismissed = {
                onDismissState.value.invoke()
            },
        ) { modalBackdrop, dismiss ->
            // 缓存最后一次有效锚点，确保 Layer 3 退场淡出动画期间菜单停留在原位而不跳回右上角
            var lastAnchorBounds by remember { mutableStateOf<Rect?>(null) }
            val latestAnchor = anchorBoundsState.value
            if (latestAnchor != null && !latestAnchor.isEmpty) {
                lastAnchorBounds = latestAnchor
            }

            var initialContainerSize by remember { mutableStateOf<IntSize?>(null) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        if (!coords.isAttached) return@onGloballyPositioned
                        val size = coords.size
                        if (size.width <= 0 || size.height <= 0) return@onGloballyPositioned
                        val previous = initialContainerSize
                        if (previous == null) {
                            initialContainerSize = size
                        } else if (previous != size) {
                            // 旋转屏幕或分屏调整窗口大小时自动关闭，防止锚点错位
                            dismiss()
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = dismiss,
                    ),
            ) {
                AnchoredMenuPanelHost(
                    anchorBoundsInRoot = lastAnchorBounds,
                    backdrop = modalBackdrop,
                    minWidth = minWidth,
                    maxWidth = maxWidth,
                    maxHeight = maxHeight,
                    dismiss = dismiss,
                    content = contentState.value,
                )
            }
        }

        onDispose {
            removeModal()
        }
    }
}

@Composable
private fun AnchoredMenuPanelHost(
    anchorBoundsInRoot: Rect?,
    backdrop: Backdrop,
    minWidth: Dp,
    maxWidth: Dp,
    maxHeight: Dp,
    dismiss: () -> Unit,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val isNight = LocalIsNight.current
    val themePalette = LocalLiquidPalette.current

    val safeDrawing = WindowInsets.safeDrawing
    val statusBars = WindowInsets.statusBars
    val navigationBars = WindowInsets.navigationBars

    val safeLeftPx = safeDrawing.getLeft(density, layoutDirection)
    val safeRightPx = safeDrawing.getRight(density, layoutDirection)
    val safeTopPx = maxOf(statusBars.getTop(density), safeDrawing.getTop(density))
    val safeBottomPx = maxOf(navigationBars.getBottom(density), safeDrawing.getBottom(density))

    val edgeMarginPx = with(density) { 12.dp.roundToPx() }
    val fallbackTopPx = with(density) { 56.dp.roundToPx() }
    val fallbackEndPx = with(density) { 20.dp.roundToPx() }
    val anchorGapPx = with(density) { 8.dp.roundToPx() }
    val maxMenuHeightPx = with(density) { maxHeight.roundToPx() }

    val originState = remember(isRtl) {
        MenuTransformOriginState(
            origin = if (isRtl) TransformOrigin(0f, 0f) else TransformOrigin(1f, 0f),
        )
    }

    // 与 ProxyMenuPanel 完全一致的弹性展开参数
    val appearProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appearProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 540f),
        )
    }

    // 与 ProxyMenuPanel 一致的液态玻璃参数：平衡通透度、边缘实时折射与文字可读性
    val menuSpec = remember(isNight) {
        LiquidGlassSpecs.Modal.copy(
            refractionHeight = 14.dp,
            refractionAmount = 30.dp,
            surfaceAlphaScale = if (isNight) 0.34f else 0.38f,
            shadowRadius = 20.dp,
            shadowAlpha = if (isNight) 0.20f else 0.13f,
        )
    }

    // 使用自定义单次 Layout：先按安全区约束测量面板真实尺寸，再决定向下展开还是向上翻转，避免首帧闪烁
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            Column(
                modifier = Modifier
                    .graphicsLayer {
                        val p = appearProgress.value
                        transformOrigin = originState.origin
                        val scale = 0.86f + 0.14f * p
                        scaleX = scale
                        scaleY = scale
                        alpha = p.coerceIn(0f, 1f)
                    }
                    .widthIn(min = minWidth, max = maxWidth)
                    .heightIn(max = maxHeight)
                    .clashLiquidGlass(
                        shape = LiquidAnchoredMenuShape,
                        backdrop = backdrop,
                        palette = themePalette,
                        spec = menuSpec,
                    )
                    // 必须在 clashLiquidGlass 之后再 clip，既保留完整外投影又让滚动行贴合 20dp 圆角
                    .clip(LiquidAnchoredMenuShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
                content(dismiss)
            }
        },
    ) { measurables, constraints ->
        val containerW = constraints.maxWidth
        val containerH = constraints.maxHeight
        val measurable = measurables.firstOrNull()
            ?: return@Layout layout(containerW, containerH) {}

        val minX = safeLeftPx + edgeMarginPx
        val maxRightX = (containerW - safeRightPx - edgeMarginPx).coerceAtLeast(minX + 1)
        val availableWidth = (maxRightX - minX).coerceAtLeast(1)

        val minY = safeTopPx + edgeMarginPx
        val maxBottomY = (containerH - safeBottomPx - edgeMarginPx).coerceAtLeast(minY + 1)
        val availableHeight = (maxBottomY - minY).coerceAtLeast(1)

        val panelConstraints = Constraints(
            minWidth = 0,
            maxWidth = availableWidth,
            minHeight = 0,
            maxHeight = minOf(maxMenuHeightPx, availableHeight),
        )
        val placeable = measurable.measure(panelConstraints)

        val maxStartX = (maxRightX - placeable.width).coerceAtLeast(minX)
        val maxStartY = (maxBottomY - placeable.height).coerceAtLeast(minY)

        val menuX: Int
        val menuY: Int
        val openedUpward: Boolean
        val pivotX: Float

        val validAnchor = anchorBoundsInRoot?.takeIf { !it.isEmpty }
        if (validAnchor == null) {
            // 无有效锚点时回落至与 ProxyMenuOverlay 相同的右上角（RTL 下左上角）定位
            val fallbackX = if (isRtl) {
                safeLeftPx + fallbackEndPx
            } else {
                containerW - safeRightPx - fallbackEndPx - placeable.width
            }
            menuX = fallbackX.coerceIn(minX, maxStartX)
            menuY = (safeTopPx + fallbackTopPx).coerceIn(minY, maxStartY)
            openedUpward = false
            pivotX = if (isRtl) 0f else 1f
        } else {
            // LiquidModalHost 与页面内容共享根容器 (0, 0) 布局原点，直接使用未受入场缩放干扰的根坐标锚点
            val desiredX = if (isRtl) {
                validAnchor.left.roundToInt()
            } else {
                validAnchor.right.roundToInt() - placeable.width
            }
            menuX = desiredX.coerceIn(minX, maxStartX)

            val belowTop = validAnchor.bottom.roundToInt() + anchorGapPx
            val aboveBottom = validAnchor.top.roundToInt() - anchorGapPx
            val spaceBelow = (maxBottomY - belowTop).coerceAtLeast(0)
            val spaceAbove = (aboveBottom - minY).coerceAtLeast(0)

            // 下方放得下优先向下展开；底部卡片下方不足时自动向上翻转；极矮屏幕取空间更大一侧并钳制在安全区内
            when {
                placeable.height <= spaceBelow -> {
                    menuY = belowTop.coerceIn(minY, maxStartY)
                    openedUpward = false
                }
                placeable.height <= spaceAbove -> {
                    menuY = (aboveBottom - placeable.height).coerceIn(minY, maxStartY)
                    openedUpward = true
                }
                spaceAbove > spaceBelow -> {
                    menuY = (aboveBottom - placeable.height).coerceIn(minY, maxStartY)
                    openedUpward = true
                }
                else -> {
                    menuY = belowTop.coerceIn(minY, maxStartY)
                    openedUpward = false
                }
            }

            val anchorCenterX = (validAnchor.left + validAnchor.right) * 0.5f
            pivotX = if (placeable.width > 0) {
                ((anchorCenterX - menuX) / placeable.width.toFloat()).coerceIn(0.08f, 0.92f)
            } else {
                if (isRtl) 0f else 1f
            }
        }

        originState.origin = TransformOrigin(
            pivotFractionX = pivotX,
            pivotFractionY = if (openedUpward) 1f else 0f,
        )

        layout(containerW, containerH) {
            // menuX 已基于物理坐标系自行处理 LTR/RTL 对齐，必须使用 place 避免 RTL 下二次镜像
            placeable.place(x = menuX, y = menuY)
        }
    }
}

/**
 * 悬浮菜单紧凑分组/头部标题（无副标题时与 `ProxyMenuSectionHeader` 样式一致，有副标题时用于标识目标配置）。
 */
@Composable
fun LiquidAnchoredMenuHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val colors = ClashLiquidTheme.colors
    if (subtitle.isNullOrBlank()) {
        Text(
            text = title,
            color = colors.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 3.dp),
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 3.dp, bottom = 4.dp),
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 悬浮菜单水平发丝分割线（与 `ProxyMenuDivider` 参数一致）。
 */
@Composable
fun LiquidAnchoredMenuDivider(modifier: Modifier = Modifier) {
    LiquidGlassDivider(
        horizontalPadding = 10.dp,
        modifier = modifier.padding(vertical = 4.dp),
    )
}

/**
 * 悬浮菜单标准操作行（40dp 最小触控高度、10dp 圆角、按压/D-Pad 焦点反馈、支持禁用态、危险红与长按扩展）。
 */
@Composable
fun LiquidAnchoredMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    leadingIcon: (@Composable (tint: Color) -> Unit)? = null,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val accentColor = if (isNight) colors.onPrimaryContainer else colors.primary
    val dangerColor = if (isNight) Color(0xFFF87171) else colors.error
    val highlightBase = if (danger) dangerColor else accentColor

    val rowHighlight = when {
        !enabled -> Color.Transparent
        pressed -> highlightBase.copy(alpha = if (isNight) 0.18f else 0.12f)
        focused -> highlightBase.copy(alpha = if (isNight) 0.14f else 0.08f)
        else -> Color.Transparent
    }

    val contentAlpha = if (enabled) 1f else 0.45f
    val textColor = (if (danger) dangerColor else colors.textPrimary).copy(alpha = contentAlpha)
    val iconTint = (if (danger) dangerColor else colors.textSecondary).copy(alpha = contentAlpha)

    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(LiquidAnchoredMenuRowShape)
            .background(rowHighlight)
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .then(clickModifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                leadingIcon(iconTint)
            }
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
