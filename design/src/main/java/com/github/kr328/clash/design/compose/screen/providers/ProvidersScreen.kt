package com.github.kr328.clash.design.compose.screen.providers

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidIconButton
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.type

/**
 * 单个外部提供者（Proxy / Rule Provider）的不可变界面状态快照。
 */
@Immutable
data class ProviderItemUiState(
    val provider: Provider,
    val updatedAt: Long,
    val updating: Boolean,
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

    Box(modifier = modifier.fillMaxSize()) {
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
                LightweightGlassCard(
                    shape = ContinuousRoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.empty),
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
            ) {
                itemsIndexed(
                    items = items,
                    key = { index, item -> "${item.provider.type.name}:${item.provider.name}:$index" },
                ) { index, item ->
                    ProviderRowCard(
                        item = item,
                        currentTimeMs = currentTimeMs,
                        onUpdateClick = { onUpdateItemClick(index) },
                    )
                }
            }
        }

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
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        )
    }
}

@Composable
private fun UpdateAllActionButton(
    anyUpdating: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val rotation = if (anyUpdating) {
        val transition = rememberInfiniteTransition(label = "providers_sync_spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = -360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "providers_sync_angle",
        )
        angle
    } else {
        0f
    }

    LiquidIconButton(
        icon = Icons.Rounded.Sync,
        contentDescription = stringResource(R.string.update_all),
        onClick = onClick,
        enabled = enabled,
        size = 40.dp,
        useGlassBackground = false,
        modifier = Modifier.graphicsLayer { rotationZ = rotation },
    )
}

@Composable
private fun ProviderRowCard(
    item: ProviderItemUiState,
    currentTimeMs: Long,
    onUpdateClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val context = LocalContext.current
    val provider = item.provider
    val isInline = provider.vehicleType == Provider.VehicleType.Inline
    val typeText = remember(provider, context) { provider.type(context) }
    val elapsedText = remember(currentTimeMs, item.updatedAt, context, isInline) {
        if (isInline) {
            ""
        } else {
            (currentTimeMs - item.updatedAt).coerceAtLeast(0L).elapsedIntervalString(context)
        }
    }

    LightweightGlassCard(
        shape = ContinuousRoundedCornerShape(18.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.fillMaxWidth(),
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

                Box(
                    modifier = Modifier
                        .width(0.75.dp)
                        .height(26.dp)
                        .background(colors.cardBorder.copy(alpha = 0.65f)),
                )

                Spacer(modifier = Modifier.width(4.dp))

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .then(
                            if (!item.updating) {
                                Modifier
                                    .focusable()
                                    .clickable(role = Role.Button, onClick = onUpdateClick)
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.updating) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_swap_vert),
                            contentDescription = stringResource(R.string.update),
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}
