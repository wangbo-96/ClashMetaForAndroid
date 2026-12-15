package com.github.kr328.clash.design.compose.screen.proxy

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalLiquidPalette
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val ProxyMenuShape = ContinuousRoundedCornerShape(20.dp)
private val ProxyMenuRowShape = ContinuousRoundedCornerShape(10.dp)

/**
 * 代理页右上角树内悬浮液态玻璃菜单（替代旧 `PopupWindow` 版 `ProxyMenu`）：
 * 直接采样下方策略组网格与全局壁纸 [backdrop]，保留 4 分组（过滤 / 模式 / 布局 / 排序）全部选项与勾选态，
 * 支持右上角微弹入场、点击外部关闭、系统返回键关闭与 TV D-Pad 焦点可达。
 */
@Composable
internal fun ProxyMenuOverlay(
    expanded: Boolean,
    excludeNotSelectable: Boolean,
    overrideMode: TunnelState.Mode?,
    proxyLine: Int,
    proxySort: ProxySort,
    backdrop: Backdrop,
    onDismiss: () -> Unit,
    onToggleExcludeNotSelectable: (Boolean) -> Unit,
    onSelectOverrideMode: (TunnelState.Mode?) -> Unit,
    onSelectProxyLine: (Int) -> Unit,
    onSelectProxySort: (ProxySort) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = expanded) {
        onDismiss()
    }

    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val themePalette = LocalLiquidPalette.current
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop

    val scrimColor = if (isNight) {
        Color(0xFF04070D).copy(alpha = 0.84f)
    } else {
        Color(0xFFDCE3EE).copy(alpha = 0.86f)
    }
    val scrimLayerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val menuBackdrop = if (scrimLayerBackdrop != null) {
        rememberCombinedBackdrop(backdrop, scrimLayerBackdrop)
    } else {
        backdrop
    }

    val menuSpec = remember(isNight) {
        LiquidGlassSpecs.Modal.copy(
            refractionHeight = 14.dp,
            refractionAmount = 30.dp,
            surfaceAlphaScale = 0.26f,
            shadowRadius = 20.dp,
            shadowAlpha = if (isNight) 0.24f else 0.16f,
        )
    }
    val accentColor = if (isNight) colors.onPrimaryContainer else colors.primary
    val dividerColor = if (isNight) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(110)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (scrimLayerBackdrop != null) {
                            Modifier.layerBackdrop(scrimLayerBackdrop)
                        } else {
                            Modifier
                        }
                    )
                    .background(scrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(130)) + scaleIn(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                initialScale = 0.90f,
                transformOrigin = TransformOrigin(0.92f, 0f),
            ),
            exit = fadeOut(tween(110)) + scaleOut(
                animationSpec = tween(110),
                targetScale = 0.93f,
                transformOrigin = TransformOrigin(0.92f, 0f),
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 56.dp, end = 20.dp, bottom = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(216.dp)
                    .heightIn(max = 460.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .clashLiquidGlass(
                        shape = ProxyMenuShape,
                        backdrop = menuBackdrop,
                        palette = themePalette,
                        spec = menuSpec,
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            ) {
                // 分组 1：过滤
                ProxyMenuSectionHeader(text = stringResource(R.string.filter))
                ProxyMenuItemRow(
                    text = stringResource(R.string.not_selectable),
                    checked = excludeNotSelectable,
                    accentColor = accentColor,
                    onClick = {
                        onToggleExcludeNotSelectable(!excludeNotSelectable)
                        onDismiss()
                    },
                )

                ProxyMenuDivider(color = dividerColor)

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

                ProxyMenuDivider(color = dividerColor)

                // 分组 3：列数布局
                ProxyMenuSectionHeader(text = stringResource(R.string.layout))
                ProxyMenuItemRow(
                    text = stringResource(R.string.single),
                    checked = proxyLine == 1,
                    accentColor = accentColor,
                    onClick = {
                        onSelectProxyLine(1)
                        onDismiss()
                    },
                )
                ProxyMenuItemRow(
                    text = stringResource(R.string.doubles),
                    checked = proxyLine == 2,
                    accentColor = accentColor,
                    onClick = {
                        onSelectProxyLine(2)
                        onDismiss()
                    },
                )
                ProxyMenuItemRow(
                    text = stringResource(R.string.multiple),
                    checked = proxyLine == 3,
                    accentColor = accentColor,
                    onClick = {
                        onSelectProxyLine(3)
                        onDismiss()
                    },
                )

                ProxyMenuDivider(color = dividerColor)

                // 分组 4：排序
                ProxyMenuSectionHeader(text = stringResource(R.string.sort))
                ProxyMenuItemRow(
                    text = stringResource(R.string.default_),
                    checked = proxySort == ProxySort.Default,
                    accentColor = accentColor,
                    onClick = {
                        onSelectProxySort(ProxySort.Default)
                        onDismiss()
                    },
                )
                ProxyMenuItemRow(
                    text = stringResource(R.string.name),
                    checked = proxySort == ProxySort.Title,
                    accentColor = accentColor,
                    onClick = {
                        onSelectProxySort(ProxySort.Title)
                        onDismiss()
                    },
                )
                ProxyMenuItemRow(
                    text = stringResource(R.string.delay),
                    checked = proxySort == ProxySort.Delay,
                    accentColor = accentColor,
                    onClick = {
                        onSelectProxySort(ProxySort.Delay)
                        onDismiss()
                    },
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
private fun ProxyMenuDivider(color: Color) {
    HorizontalDivider(
        thickness = 1.dp,
        color = color,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
            .height(34.dp)
            .clip(ProxyMenuRowShape)
            .background(rowHighlight)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics { selected = checked }
            .padding(horizontal = 10.dp),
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
