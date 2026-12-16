package com.github.kr328.clash.design.compose.screen.proxy

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidGlassDivider
import com.github.kr328.clash.design.compose.components.LocalLiquidModalHostState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.kyant.backdrop.Backdrop

private val ProxyMenuShape = ContinuousRoundedCornerShape(20.dp)
private val ProxyMenuRowShape = ContinuousRoundedCornerShape(10.dp)
private val LayoutTrackShape = ContinuousRoundedCornerShape(12.dp)
private val LayoutSegmentShape = ContinuousRoundedCornerShape(9.dp)

/**
 * 代理页右上角液态玻璃悬浮菜单宿主桥接（挂载到 Layer 3 [LocalLiquidModalHostState]）：
 * - 渲染层级高于 `MainShellScreen` 的底部悬浮导航栏，避免被底栏遮挡；
 * - 菜单以右上角 `TransformOrigin(1f, 0f)`（RTL 下为左上角）展开，单/双/三列收拢为一行三段胶囊，一屏展示无需滚动；
 * - 过滤文案直白清晰（“隐藏自动策略组”、“隐藏超时节点”），点击过滤/列数/排序后保持菜单展开便于连续调节。
 */
@Composable
internal fun ProxyMenuOverlay(
    expanded: Boolean,
    excludeNotSelectable: Boolean,
    overrideMode: TunnelState.Mode?,
    proxyLine: Int,
    proxySort: ProxySort,
    onDismiss: () -> Unit,
    onToggleExcludeNotSelectable: (Boolean) -> Unit,
    onSelectOverrideMode: (TunnelState.Mode?) -> Unit,
    onSelectProxyLine: (Int) -> Unit,
    onSelectProxySort: (ProxySort) -> Unit,
    hideTimeoutNodes: Boolean = false,
    onToggleHideTimeoutNodes: (Boolean) -> Unit = {},
    onOpenUnlockTest: (() -> Unit)? = null,
) {
    val modalHostState = LocalLiquidModalHostState.current

    // 使用 State 引用桥接实时状态与回调，确保菜单展开期间页面状态更新时同步刷新
    val excludeState = rememberUpdatedState(excludeNotSelectable)
    val hideTimeoutState = rememberUpdatedState(hideTimeoutNodes)
    val overrideModeState = rememberUpdatedState(overrideMode)
    val proxyLineState = rememberUpdatedState(proxyLine)
    val proxySortState = rememberUpdatedState(proxySort)
    val onDismissState = rememberUpdatedState(onDismiss)
    val onToggleExcludeState = rememberUpdatedState(onToggleExcludeNotSelectable)
    val onToggleHideTimeoutState = rememberUpdatedState(onToggleHideTimeoutNodes)
    val onSelectOverrideModeState = rememberUpdatedState(onSelectOverrideMode)
    val onSelectProxyLineState = rememberUpdatedState(onSelectProxyLine)
    val onSelectProxySortState = rememberUpdatedState(onSelectProxySort)
    val onOpenUnlockTestState = rememberUpdatedState(onOpenUnlockTest)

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
            // 外层透明容器铺满全屏承接点击外部关闭，安全区与状态栏留白仅作用于右上角菜单定位
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = dismiss,
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                ProxyMenuPanel(
                    excludeNotSelectable = excludeState.value,
                    hideTimeoutNodes = hideTimeoutState.value,
                    overrideMode = overrideModeState.value,
                    proxyLine = proxyLineState.value,
                    proxySort = proxySortState.value,
                    backdrop = modalBackdrop,
                    onDismiss = dismiss,
                    onToggleExcludeNotSelectable = onToggleExcludeState.value,
                    onToggleHideTimeoutNodes = onToggleHideTimeoutState.value,
                    onSelectOverrideMode = onSelectOverrideModeState.value,
                    onSelectProxyLine = onSelectProxyLineState.value,
                    onSelectProxySort = onSelectProxySortState.value,
                    onOpenUnlockTest = onOpenUnlockTestState.value,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 56.dp, end = 20.dp, bottom = 20.dp),
                )
            }
        }

        onDispose {
            removeModal()
        }
    }
}

@Composable
private fun ProxyMenuPanel(
    excludeNotSelectable: Boolean,
    hideTimeoutNodes: Boolean,
    overrideMode: TunnelState.Mode?,
    proxyLine: Int,
    proxySort: ProxySort,
    backdrop: Backdrop,
    onDismiss: () -> Unit,
    onToggleExcludeNotSelectable: (Boolean) -> Unit,
    onToggleHideTimeoutNodes: (Boolean) -> Unit,
    onSelectOverrideMode: (TunnelState.Mode?) -> Unit,
    onSelectProxyLine: (Int) -> Unit,
    onSelectProxySort: (ProxySort) -> Unit,
    onOpenUnlockTest: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val themePalette = LocalLiquidPalette.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val menuOrigin = if (isRtl) TransformOrigin(0f, 0f) else TransformOrigin(1f, 0f)

    // 从右上角锚点弹性展开，视觉上与顶栏“更多”圆形按钮直接衔接
    val appearProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appearProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 540f),
        )
    }

    // 搭配 Layer 3 柔和遮罩，适度平衡面板通透度与文字对比度，保留边缘实时折射又不影响阅读
    val menuSpec = remember(isNight) {
        LiquidGlassSpecs.Modal.copy(
            refractionHeight = 14.dp,
            refractionAmount = 30.dp,
            surfaceAlphaScale = if (isNight) 0.34f else 0.38f,
            shadowRadius = 20.dp,
            shadowAlpha = if (isNight) 0.20f else 0.13f,
        )
    }
    val accentColor = if (isNight) colors.onPrimaryContainer else colors.primary

    Column(
        modifier = modifier
            .graphicsLayer {
                val p = appearProgress.value
                transformOrigin = menuOrigin
                val s = 0.86f + 0.14f * p
                scaleX = s
                scaleY = s
                alpha = p.coerceIn(0f, 1f)
            }
            .widthIn(min = 228.dp, max = 272.dp)
            .heightIn(max = 580.dp)
            .clashLiquidGlass(
                shape = ProxyMenuShape,
                backdrop = backdrop,
                palette = themePalette,
                spec = menuSpec,
            )
            // 在 clashLiquidGlass 之后裁切子滚动内容，既保留外投影完整渲染，又保证 FullRefraction 滚动时行项贴合 20dp 圆角
            .clip(ProxyMenuShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        // 分组 1：过滤（直白正向语义文案，点击后保持菜单展开便于连续切换）
        ProxyMenuSectionHeader(text = stringResource(R.string.filter))
        ProxyMenuItemRow(
            text = stringResource(R.string.proxy_hide_unselectable_groups),
            checked = excludeNotSelectable,
            accentColor = accentColor,
            onClick = {
                onToggleExcludeNotSelectable(!excludeNotSelectable)
            },
        )
        ProxyMenuItemRow(
            text = stringResource(R.string.proxy_hide_timeout_nodes),
            checked = hideTimeoutNodes,
            accentColor = accentColor,
            onClick = {
                onToggleHideTimeoutNodes(!hideTimeoutNodes)
            },
        )

        ProxyMenuDivider()

        // 分组 2：模式覆写
        ProxyMenuSectionHeader(text = stringResource(R.string.mode))
        ProxyMenuItemRow(
            text = stringResource(R.string.dont_modify),
            checked = overrideMode == null,
            accentColor = accentColor,
            onClick = {
                onSelectOverrideMode(null)
                onDismiss()
            },
        )
        ProxyMenuItemRow(
            text = stringResource(R.string.direct_mode),
            checked = overrideMode == TunnelState.Mode.Direct,
            accentColor = accentColor,
            onClick = {
                onSelectOverrideMode(TunnelState.Mode.Direct)
                onDismiss()
            },
        )
        ProxyMenuItemRow(
            text = stringResource(R.string.global_mode),
            checked = overrideMode == TunnelState.Mode.Global,
            accentColor = accentColor,
            onClick = {
                onSelectOverrideMode(TunnelState.Mode.Global)
                onDismiss()
            },
        )
        ProxyMenuItemRow(
            text = stringResource(R.string.rule_mode),
            checked = overrideMode == TunnelState.Mode.Rule,
            accentColor = accentColor,
            onClick = {
                onSelectOverrideMode(TunnelState.Mode.Rule)
                onDismiss()
            },
        )

        ProxyMenuDivider()

        // 分组 3：列数布局（合并为一行三段横向胶囊，大幅节省菜单高度并支持连续调整）
        ProxyMenuSectionHeader(text = stringResource(R.string.layout))
        ProxyMenuColumnSegmentRow(
            selectedLine = proxyLine,
            accentColor = accentColor,
            onSelectLine = onSelectProxyLine,
        )

        ProxyMenuDivider()

        // 分组 4：排序（点击即时生效且保持菜单展开，方便连续调整）
        ProxyMenuSectionHeader(text = stringResource(R.string.sort))
        ProxyMenuItemRow(
            text = stringResource(R.string.default_),
            checked = proxySort == ProxySort.Default,
            accentColor = accentColor,
            onClick = {
                onSelectProxySort(ProxySort.Default)
            },
        )
        ProxyMenuItemRow(
            text = stringResource(R.string.name),
            checked = proxySort == ProxySort.Title,
            accentColor = accentColor,
            onClick = {
                onSelectProxySort(ProxySort.Title)
            },
        )
        ProxyMenuItemRow(
            text = stringResource(R.string.delay),
            checked = proxySort == ProxySort.Delay,
            accentColor = accentColor,
            onClick = {
                onSelectProxySort(ProxySort.Delay)
            },
        )

        if (onOpenUnlockTest != null) {
            ProxyMenuDivider()
            ProxyMenuActionRow(
                text = stringResource(R.string.unlock_test),
                accentColor = accentColor,
                onClick = {
                    onDismiss()
                    onOpenUnlockTest()
                },
            )
        }
    }
}

/**
 * 1/2/3 列布局三段横向胶囊选择器。
 */
@Composable
private fun ProxyMenuColumnSegmentRow(
    selectedLine: Int,
    accentColor: Color,
    onSelectLine: (Int) -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val options = listOf(
        1 to stringResource(R.string.single),
        2 to stringResource(R.string.doubles),
        3 to stringResource(R.string.multiple),
    )

    val trackBg = if (isNight) {
        Color.White.copy(alpha = 0.07f)
    } else {
        Color(0xFF0F172A).copy(alpha = 0.055f)
    }
    val selectedBg = if (isNight) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.88f)
    }
    val selectedBorder = if (isNight) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color(0xFF0F172A).copy(alpha = 0.12f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(LayoutTrackShape)
            .background(trackBg)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((lineCount, label) in options) {
            val isSelected = selectedLine == lineCount
            val interactionSource = remember(lineCount) { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(LayoutSegmentShape)
                    .background(if (isSelected) selectedBg else Color.Transparent)
                    .then(
                        when {
                            focused -> Modifier.border(1.5.dp, colors.primary.copy(alpha = 0.8f), LayoutSegmentShape)
                            isSelected -> Modifier.border(0.7.dp, selectedBorder, LayoutSegmentShape)
                            else -> Modifier
                        }
                    )
                    .clickable(
                        role = Role.RadioButton,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelectLine(lineCount) },
                    )
                    .semantics { selected = isSelected }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (isSelected) accentColor else colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProxyMenuSectionHeader(text: String) {
    Text(
        text = text,
        color = ClashLiquidTheme.colors.textSecondary,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 3.dp),
    )
}

@Composable
private fun ProxyMenuDivider() {
    LiquidGlassDivider(
        horizontalPadding = 10.dp,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun ProxyMenuItemRow(
    text: String,
    checked: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val rowHighlight = when {
        pressed -> accentColor.copy(alpha = if (isNight) 0.18f else 0.12f)
        focused -> accentColor.copy(alpha = if (isNight) 0.14f else 0.08f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(ProxyMenuRowShape)
            .background(rowHighlight)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics { selected = checked }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = if (checked) accentColor else colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (checked) {
            Icon(
                painter = painterResource(R.drawable.ic_ios_checkmark),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * 菜单内导航/动作项（无选中勾标，右侧配前进箭头，点击后立即执行动作并关闭菜单）。
 */
@Composable
private fun ProxyMenuActionRow(
    text: String,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()

    val rowHighlight = when {
        pressed -> accentColor.copy(alpha = if (isNight) 0.18f else 0.12f)
        focused -> accentColor.copy(alpha = if (isNight) 0.14f else 0.08f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(ProxyMenuRowShape)
            .background(rowHighlight)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}
