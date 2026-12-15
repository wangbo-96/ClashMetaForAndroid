package com.github.kr328.clash.design.compose.screen.background

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassDivider
import com.github.kr328.clash.design.compose.components.LiquidGlassPillBadge
import com.github.kr328.clash.design.compose.components.LiquidGlassRadioIndicator
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val AppearanceMaxContentWidth = 680.dp

/**
 * 外观与显示设置页不可变界面状态快照。
 */
@Immutable
data class BackgroundSettingsUiState(
    val selectedGlassTier: GlassRenderTier,
)

/**
 * 可复用的 Compose “外观与显示” 液态玻璃渲染档位设置页：
 * - 顶部高对比度实时材质预览卡在彩色几何背景上即时渲染当前档位，直观对比完整折射 / 轻量透明 / 关闭效果；
 * - 去除重复分组标题，明确标注「自动」在当前设备上的实际生效档位；
 * - 宽屏设备自动居中并限制最大阅读宽度（680dp）。
 */
@Composable
fun BackgroundSettingsScreen(
    state: BackgroundSettingsUiState,
    onBackClick: () -> Unit,
    onSelectGlassTier: (GlassRenderTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sdkInt = Build.VERSION.SDK_INT
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()

    val startPadding = safePadding.calculateStartPadding(layoutDirection) + 16.dp
    val endPadding = safePadding.calculateEndPadding(layoutDirection) + 16.dp
    val topPadding = safePadding.calculateTopPadding() + 82.dp
    val bottomPadding = safePadding.calculateBottomPadding() + 28.dp

    val autoEffectiveTier = remember(context, sdkInt) {
        GlassRenderTier.resolveAutoEffectiveTier(context = context, sdkInt = sdkInt)
    }
    val effectiveSelectedTier = remember(state.selectedGlassTier, context, sdkInt) {
        state.selectedGlassTier.resolve(context = context, sdkInt = sdkInt)
    }

    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (localScrollBackdrop != null) {
                        Modifier.layerBackdrop(localScrollBackdrop)
                    } else {
                        Modifier
                    }
                ),
            contentPadding = PaddingValues(
                start = startPadding,
                end = endPadding,
                top = topPadding,
                bottom = bottomPadding,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "glass_material_preview") {
                GlassMaterialPreviewCard(
                    effectiveTier = effectiveSelectedTier,
                    modifier = Modifier
                        .widthIn(max = AppearanceMaxContentWidth)
                        .fillMaxWidth(),
                )
            }

            item(key = "glass_render_tier") {
                GlassRenderTierSection(
                    selectedTier = state.selectedGlassTier,
                    autoEffectiveTier = autoEffectiveTier,
                    onSelectTier = onSelectGlassTier,
                    modifier = Modifier
                        .widthIn(max = AppearanceMaxContentWidth)
                        .fillMaxWidth(),
                )
            }
        }

        CompositionLocalProvider(LocalContentBackdrop provides topBarBackdrop) {
            LiquidTopBar(
                title = stringResource(R.string.settings_liquid_appearance_title),
                onBackClick = onBackClick,
                backdrop = topBarBackdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        }
    }
}

/**
 * 高对比度液态玻璃实时材质预览卡：
 * 底层绘制明快撞色渐变球体与清晰斜向参考线，供上层玻璃卡通过独立 `layerBackdrop` 实时折射，
 * 切换档位时可立刻看清 AGSL 透镜边缘折射、轻量通透与关闭纯色卡片之间的视觉差异。
 */
@Composable
private fun GlassMaterialPreviewCard(
    effectiveTier: GlassRenderTier,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val stageShape = ContinuousRoundedCornerShape(24.dp)
    val previewLayerBackdrop = if (effectiveTier.usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val previewBackdrop: Backdrop = previewLayerBackdrop ?: LocalWallBackdrop.current

    Box(
        modifier = modifier
            .height(184.dp)
            .clip(stageShape)
            .border(
                width = 0.8.dp,
                color = colors.cardBorder.copy(alpha = if (isNight) 0.55f else 0.70f),
                shape = stageShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 底层高对比彩色几何舞台：完整折射档位下写入局部 Backdrop，供悬浮预览玻璃卡实时折射采样
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (previewLayerBackdrop != null) {
                        Modifier.layerBackdrop(previewLayerBackdrop)
                    } else {
                        Modifier
                    }
                ),
        ) {
            val w = size.width
            val h = size.height

            drawRect(
                brush = Brush.linearGradient(
                    colors = if (isNight) {
                        listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF134E4A))
                    } else {
                        listOf(Color(0xFFE0F2FE), Color(0xFFEDE9FE), Color(0xFFFFEDD5))
                    },
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
            )

            // 清晰斜线网格：在完整折射档位下可明显观察玻璃边缘对直线的光学弯曲折射
            val stripeColor = if (isNight) {
                Color.White.copy(alpha = 0.14f)
            } else {
                Color(0xFF0F172A).copy(alpha = 0.12f)
            }
            val stepPx = 22.dp.toPx()
            val strokePx = 1.2.dp.toPx()
            var startX = -h
            while (startX < w + h) {
                drawLine(
                    color = stripeColor,
                    start = Offset(startX, h),
                    end = Offset(startX + h, 0f),
                    strokeWidth = strokePx,
                )
                startX += stepPx
            }

            // 高对比度彩色球体与几何条，突出玻璃通透与色散层次
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF06B6D4), Color(0xFF06B6D4).copy(alpha = 0.05f)),
                    center = Offset(w * 0.18f, h * 0.28f),
                    radius = h * 0.62f,
                ),
                radius = h * 0.62f,
                center = Offset(w * 0.18f, h * 0.28f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF8B5CF6), Color(0xFF8B5CF6).copy(alpha = 0.05f)),
                    center = Offset(w * 0.82f, h * 0.30f),
                    radius = h * 0.65f,
                ),
                radius = h * 0.65f,
                center = Offset(w * 0.82f, h * 0.30f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF97316), Color(0xFFF97316).copy(alpha = 0.05f)),
                    center = Offset(w * 0.54f, h * 0.88f),
                    radius = h * 0.56f,
                ),
                radius = h * 0.56f,
                center = Offset(w * 0.54f, h * 0.88f),
            )
            drawRoundRect(
                color = Color(0xFFEC4899).copy(alpha = if (isNight) 0.72f else 0.65f),
                topLeft = Offset(w * 0.10f, h * 0.72f),
                size = Size(w * 0.24f, 12.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
            drawRoundRect(
                color = Color(0xFF10B981).copy(alpha = if (isNight) 0.72f else 0.65f),
                topLeft = Offset(w * 0.68f, h * 0.16f),
                size = Size(w * 0.22f, 12.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
        }

        // 上层预览玻璃卡：绑定当前解析后的生效档位与局部舞台 Backdrop
        CompositionLocalProvider(
            LocalGlassRenderTier provides effectiveTier,
            LocalWallBackdrop provides previewBackdrop,
            LocalContentBackdrop provides previewBackdrop,
        ) {
            LiquidGlassCard(
                shape = ContinuousRoundedCornerShape(20.dp),
                backdrop = previewBackdrop,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.delayFast),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.liquid_glass_preview_title),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        LiquidGlassPillBadge(
                            text = stringResource(effectiveTier.labelRes()),
                            tintColor = colors.primary,
                            contentColor = colors.primary,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.liquid_glass_preview_subtitle),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        LiquidGlassPillBadge(
                            text = "38 ms",
                            tintColor = colors.delayFast,
                            contentColor = colors.delayFast,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassRenderTierSection(
    selectedTier: GlassRenderTier,
    autoEffectiveTier: GlassRenderTier,
    onSelectTier: (GlassRenderTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val sdkInt = Build.VERSION.SDK_INT
    val capabilityRes = remember(sdkInt) {
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            R.string.liquid_glass_capability_api33
        } else {
            R.string.liquid_glass_capability_api24
        }
    }
    val tiers = remember { GlassRenderTier.entries.toList() }

    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.liquid_glass_tier_section_title),
            color = colors.primary,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            ),
            modifier = Modifier.padding(start = 12.dp),
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stringResource(capabilityRes),
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            modifier = Modifier.padding(start = 12.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))

        LiquidGlassCard(
            shape = ContinuousRoundedCornerShape(22.dp),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                tiers.forEachIndexed { index, tier ->
                    val isSelected = tier == selectedTier
                    val effectiveForTier = remember(tier, context, sdkInt) {
                        tier.resolve(context = context, sdkInt = sdkInt)
                    }
                    val isDowngraded = tier != GlassRenderTier.Auto && effectiveForTier != tier
                    val interactionSource = remember(tier) { MutableInteractionSource() }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 58.dp)
                            .liquidPressHighlight(interactionSource)
                            .focusable(interactionSource = interactionSource)
                            .selectable(
                                selected = isSelected,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { onSelectTier(tier) },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(tier.labelRes()),
                                color = if (isSelected) colors.primary else colors.textPrimary,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(tier.descriptionRes()),
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                ),
                            )
                            if (tier == GlassRenderTier.Auto) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(
                                        R.string.liquid_glass_auto_resolved_note,
                                        stringResource(autoEffectiveTier.labelRes()),
                                    ),
                                    color = colors.primary,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            } else if (isDowngraded) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = stringResource(
                                        R.string.liquid_glass_tier_fallback_note,
                                        stringResource(effectiveForTier.labelRes()),
                                        sdkInt,
                                    ),
                                    color = colors.delayMedium,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        LiquidGlassRadioIndicator(
                            selected = isSelected,
                        )
                    }

                    if (index < tiers.lastIndex) {
                        LiquidGlassDivider()
                    }
                }
            }
        }
    }
}

@StringRes
private fun GlassRenderTier.labelRes(): Int = when (this) {
    GlassRenderTier.Auto -> R.string.liquid_glass_tier_auto
    GlassRenderTier.FullRefraction -> R.string.liquid_glass_tier_full
    GlassRenderTier.Lightweight -> R.string.liquid_glass_tier_lightweight
    GlassRenderTier.Off -> R.string.liquid_glass_tier_off
}

@StringRes
private fun GlassRenderTier.descriptionRes(): Int = when (this) {
    GlassRenderTier.Auto -> R.string.liquid_glass_tier_auto_desc
    GlassRenderTier.FullRefraction -> R.string.liquid_glass_tier_full_desc
    GlassRenderTier.Lightweight -> R.string.liquid_glass_tier_lightweight_desc
    GlassRenderTier.Off -> R.string.liquid_glass_tier_off_desc
}
