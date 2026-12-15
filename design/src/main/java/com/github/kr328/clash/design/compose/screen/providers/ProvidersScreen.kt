package com.github.kr328.clash.design.compose.screen.providers

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.Provider
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassCircleActionButton
import com.github.kr328.clash.design.compose.components.LiquidGlassVerticalDivider
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.type
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val ProvidersContentMaxWidth = 680.dp

/**
 * 单个外部提供者（Proxy / Rule Provider）的不可变界面状态快照。
 * [errorMessage] 保留最近一次更新失败的原因，便于用户在批量更新后逐条定位并重试。
 */
@Immutable
data class ProviderItemUiState(
    val provider: Provider,
    val updatedAt: Long,
    val updating: Boolean,
    val errorMessage: String? = null,
)

/**
 * 可复用的 Compose “外部资源 / 提供者” 页面入口（供 [com.github.kr328.clash.design.ProvidersDesign] 桥接与 Phase 6 `NavHost` 直接调用）。
 *
 * - 列表项严格使用 [LightweightGlassCard] 与稳定 `key` 保障 120Hz 滚动性能；
 * - 完整保留 `Provider.VehicleType.Inline` 行为：隐藏耗时文案、竖分割线与更新按钮，且不参与更新。
 */
@Composable
fun ProvidersScreen(
    items: List<ProviderItemUiState>,
    currentTimeMs: Long,
    onBackClick: () -> Unit,
    onUpdateAllClick: () -> Unit,
    onUpdateItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val topBarClearance = safePadding.calculateTopPadding() + 74.dp
    val bottomClearance = safePadding.calculateBottomPadding() + 24.dp
    val startInset = safePadding.calculateStartPadding(layoutDirection)
    val endInset = safePadding.calculateEndPadding(layoutDirection)

    val anyUpdating = items.any { it.updating }
    val hasUpdatable = items.any {
        it.provider.vehicleType != Provider.VehicleType.Inline && !it.updating
    }

    // 采集外部资源列表滚动层，供悬浮液态顶栏实时折射下方卡片
    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (localScrollBackdrop != null) {
                        Modifier.layerBackdrop(localScrollBackdrop)
                    } else {
                        Modifier
                    }
                ),
        ) {
            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = startInset + 24.dp,
                            end = endInset + 24.dp,
                            top = topBarClearance,
                            bottom = bottomClearance,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidGlassCard(
                        shape = ContinuousRoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                        modifier = Modifier.widthIn(max = 460.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.empty_list),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = startInset + 16.dp,
                        end = endInset + 16.dp,
                        top = topBarClearance + 8.dp,
                        bottom = bottomClearance,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    itemsIndexed(
                        items = items,
                        key = { index, item -> "${item.provider.type.name}:${item.provider.name}:$index" },
                    ) { index, item ->
                        ProviderRowCard(
                            item = item,
                            currentTimeMs = currentTimeMs,
                            onUpdateClick = { onUpdateItemClick(index) },
                            modifier = Modifier
                                .widthIn(max = ProvidersContentMaxWidth)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = stringResource(R.string.providers),
                onBackClick = onBackClick,
                actions = {
                    UpdateAllActionButton(
                        anyUpdating = anyUpdating,
                        enabled = hasUpdatable,
                        onClick = onUpdateAllClick,
                    )
                },
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

@Composable
private fun UpdateAllActionButton(
    anyUpdating: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
        label = "providers_update_all_scale",
    )

    // 统一使用顺时针双弧同步图标并按箭头指向顺时针旋转，与配置页“全部更新”动效保持一致
    val rotation = if (anyUpdating) {
        val transition = rememberInfiniteTransition(label = "providers_sync_spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "providers_sync_angle",
        )
        angle
    } else {
        0f
    }

    Box(
        modifier = Modifier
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
                .size(40.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (enabled || anyUpdating) 1f else 0.42f
                }
                .then(
                    if (focused && enabled) {
                        Modifier.border(
                            width = 2.dp,
                            color = colors.primary.copy(alpha = 0.85f),
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_baseline_sync),
                contentDescription = stringResource(R.string.update_all),
                tint = colors.textPrimary,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = rotation },
            )
        }
    }
}

@Composable
private fun ProviderRowCard(
    item: ProviderItemUiState,
    currentTimeMs: Long,
    onUpdateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val context = LocalContext.current
    val provider = item.provider
    val isInline = provider.vehicleType == Provider.VehicleType.Inline
    val hasError = !item.errorMessage.isNullOrBlank()
    val typeText = remember(provider, context) { provider.type(context) }
    val elapsedText = remember(currentTimeMs, item.updatedAt, context, isInline) {
        when {
            isInline -> ""
            // 尚未拉取过的外部资源 updatedAt 为 0，避免计算出“两万天前”
            item.updatedAt <= 0L -> context.getString(R.string.never_updated)
            else -> (currentTimeMs - item.updatedAt).coerceAtLeast(0L).elapsedIntervalString(context)
        }
    }

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(18.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 68.dp)
                .padding(
                    start = 14.dp,
                    end = if (isInline) 16.dp else 8.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconBadge(
                painter = painterResource(
                    when (provider.type) {
                        Provider.Type.Proxy -> R.drawable.ic_baseline_dns
                        Provider.Type.Rule -> R.drawable.ic_baseline_assignment
                    }
                ),
                size = 38.dp,
                glyphScale = 0.54f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = provider.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = typeText,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasError) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.provider_update_failed_inline, item.errorMessage!!),
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!isInline) {
                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = elapsedText,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    maxLines = 1,
                )

                Spacer(modifier = Modifier.width(10.dp))

                LiquidGlassVerticalDivider()

                Spacer(modifier = Modifier.width(8.dp))

                LiquidGlassCircleActionButton(
                    onClick = onUpdateClick,
                    enabled = !item.updating,
                    size = 38.dp,
                ) {
                    if (item.updating) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(19.dp),
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_sync),
                            contentDescription = stringResource(R.string.update),
                            tint = if (hasError) colors.error else colors.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}
