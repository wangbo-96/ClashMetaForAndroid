package com.github.kr328.clash.design.compose.screen.background

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidJewelCard
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.LiquidWallpaperLayer
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LiquidGlassPalette
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.model.AppAccent
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 背景设置页不可变界面状态快照（同时供 [com.github.kr328.clash.design.BackgroundSettingsDesign]
 * 与 Phase 6 `NavHost` 复用）。
 */
@Immutable
data class BackgroundSettingsUiState(
    val activeBackground: AppBackground,
    val effectiveAccent: AppAccent,
    val hasCustomImage: Boolean,
    val backgroundVersion: Long,
    val selectedGlassTier: GlassRenderTier,
)

/**
 * 可复用的 Compose “背景设置” 页面入口：
 * - 顶部实时预览舞台（宝石透光运行大卡 + 液态玻璃 42ms 节点卡 + 迷你悬浮导航栏）；
 * - 全部 8 项 `AppBackground` 双列预览网格与「更换图片」快捷胶囊；
 * - 莫奈主题强调色板（7 种 `AppAccent`，选择相册图片时支持手动覆盖主色调）；
 * - 液态玻璃渲染档位选择器（5 档 `GlassRenderTier` + 当前设备 API 能力说明）。
 */
@Composable
fun BackgroundSettingsScreen(
    state: BackgroundSettingsUiState,
    onBackClick: () -> Unit,
    onSelectPreset: (AppBackground) -> Unit,
    onPickCustomImage: () -> Unit,
    onSelectCustomAccent: (AppAccent) -> Unit,
    onSelectGlassTier: (GlassRenderTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()

    val startPadding = safePadding.calculateStartPadding(layoutDirection) + 16.dp
    val endPadding = safePadding.calculateEndPadding(layoutDirection) + 16.dp
    val topPadding = safePadding.calculateTopPadding() + 82.dp
    val bottomPadding = safePadding.calculateBottomPadding() + 28.dp

    val optionRows = remember { AppBackground.values().toList().chunked(2) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = startPadding,
                end = endPadding,
                top = topPadding,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "preview_stage") {
                BackgroundPreviewStage(
                    activeBackground = state.activeBackground,
                    backgroundVersion = state.backgroundVersion,
                    isNight = isNight,
                )
            }

            item(key = "presets_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.background_presets_section),
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    if (state.hasCustomImage) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.primaryContainer)
                                .focusable()
                                .clickable(
                                    role = Role.Button,
                                    onClick = onPickCustomImage,
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.background_pick_new_image),
                                color = colors.onPrimaryContainer,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            items(
                count = optionRows.size,
                key = { rowIndex -> "background_row_$rowIndex" },
            ) { rowIndex ->
                val rowOptions = optionRows[rowIndex]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (option in rowOptions) {
                        BackgroundOptionCard(
                            option = option,
                            isSelected = option == state.activeBackground,
                            hasCustomImage = state.hasCustomImage,
                            backgroundVersion = state.backgroundVersion,
                            isNight = isNight,
                            onClick = {
                                if (option == AppBackground.CustomImage) {
                                    if (!state.hasCustomImage || state.activeBackground == AppBackground.CustomImage) {
                                        onPickCustomImage()
                                    } else {
                                        onSelectPreset(AppBackground.CustomImage)
                                    }
                                } else {
                                    onSelectPreset(option)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowOptions.size < 2) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item(key = "monet_accent_palette") {
                MonetAccentPaletteSection(
                    activeBackground = state.activeBackground,
                    effectiveAccent = state.effectiveAccent,
                    isNight = isNight,
                    onSelectCustomAccent = onSelectCustomAccent,
                )
            }

            item(key = "glass_render_tier") {
                GlassRenderTierSection(
                    selectedTier = state.selectedGlassTier,
                    onSelectTier = onSelectGlassTier,
                )
            }
        }

        LiquidTopBar(
            title = stringResource(R.string.background_settings),
            onBackClick = onBackClick,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        )
    }
}

@Composable
private fun BackgroundPreviewStage(
    activeBackground: AppBackground,
    backgroundVersion: Long,
    isNight: Boolean,
) {
    val colors = ClashLiquidTheme.colors
    val resolvedTier = LocalGlassRenderTier.current
    val usesRealtimeBackdrop = resolvedTier.usesRealtimeBackdrop
    val previewLayerBackdrop = if (usesRealtimeBackdrop) rememberLayerBackdrop() else null
    val previewBackdrop = previewLayerBackdrop ?: emptyBackdrop()

    val navPreviewBg = if (activeBackground.isCustomVisual) activeBackground else AppBackground.MintMist
    val navPreviewPalette = remember(navPreviewBg, isNight) {
        LiquidGlassPalette.from(navPreviewBg, isNight)
    }

    val stageShape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(stageShape)
            .border(width = 1.dp, color = colors.cardBorder, shape = stageShape),
    ) {
        // 隔离在 matchParentSize 容器中绘制实时壁纸，避免内部 fillMaxSize 撑开高度
        Box(modifier = Modifier.matchParentSize()) {
            LiquidWallpaperLayer(
                background = activeBackground,
                isNight = isNight,
                backgroundVersion = backgroundVersion,
                frostedForTextPage = false,
                wallBackdrop = previewLayerBackdrop,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 迷你运行中状态卡（宝石透光液态玻璃）
            LiquidJewelCard(
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.background_preview_running),
                            color = Color(0xD9FFFFFF),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.tap_to_stop),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_hero_running),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // 迷你液态玻璃节点卡片（实时折射预览舞台壁纸）
            LiquidGlassCard(
                shape = RoundedCornerShape(16.dp),
                backdrop = previewBackdrop,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.background_preview_node),
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.background_preview_node_sub),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.delayFast.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "42 ms",
                            color = colors.delayFast,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            ),
                        )
                    }
                }
            }

            // 迷你悬浮液态底栏示意
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clashLiquidGlass(
                        shape = RoundedCornerShape(17.dp),
                        backdrop = previewBackdrop,
                        palette = navPreviewPalette,
                        spec = LiquidGlassSpecs.ChromeBar,
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primaryContainer),
                )
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 14.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.textSecondary.copy(alpha = 0.35f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun BackgroundOptionCard(
    option: AppBackground,
    isSelected: Boolean,
    hasCustomImage: Boolean,
    backgroundVersion: Long,
    isNight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val swatchShape = RoundedCornerShape(12.dp)

    val customThumbnailState by produceState(
        initialValue = Pair(!hasCustomImage, null as ImageBitmap?),
        keys = arrayOf<Any>(option, hasCustomImage, backgroundVersion),
    ) {
        if (option != AppBackground.CustomImage || !hasCustomImage) {
            value = true to null
            return@produceState
        }
        val decoded = withContext(Dispatchers.IO) {
            val raw = AppBackgroundManager.getRawCustomBitmap(
                context = context.applicationContext,
                version = backgroundVersion,
            )
            if (raw != null && !raw.isRecycled) raw.asImageBitmap() else null
        }
        value = true to decoded
    }
    val customThumbnailLoaded = customThumbnailState.first
    val customThumbnail = customThumbnailState.second

    val miniPalette = remember(option, isNight) {
        LiquidGlassPalette.from(option, isNight)
    }
    val miniFillColor = if (option == AppBackground.Default) {
        if (isNight) Color(0xEB16201F) else Color(0xF5FFFFFF)
    } else {
        miniPalette.fillTop
    }
    val miniStrokeColor = if (option == AppBackground.Default) {
        colors.cardBorder
    } else {
        miniPalette.rimTop
    }

    LightweightGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        selected = isSelected,
        borderWidth = if (isSelected) 2.dp else 1.dp,
        contentPadding = PaddingValues(10.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(swatchShape)
                    .background(colors.surfaceVariant)
                    .border(width = 1.dp, color = colors.cardBorder, shape = swatchShape),
            ) {
                val showEmptyCustomHint = option == AppBackground.CustomImage &&
                    customThumbnailLoaded &&
                    customThumbnail == null
                when {
                    option == AppBackground.CustomImage && customThumbnail != null -> {
                        Image(
                            bitmap = customThumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (isNight) Color(0x5C0A100F) else Color(0x3AFAFCFB)),
                        )
                    }

                    option == AppBackground.Default -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.windowBackground),
                        )
                    }

                    option != AppBackground.CustomImage -> {
                        LiquidWallpaperLayer(
                            background = option,
                            isNight = isNight,
                            backgroundVersion = backgroundVersion,
                            frostedForTextPage = false,
                            wallBackdrop = null,
                        )
                    }
                }

                if (showEmptyCustomHint) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_baseline_wallpaper),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.background_tap_to_pick_image),
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    // 迷你玻璃卡片剪影，直观对比背景与卡片的层次关系
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(miniFillColor)
                                .border(0.8.dp, miniStrokeColor, RoundedCornerShape(6.dp)),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(miniFillColor)
                                .border(0.8.dp, miniStrokeColor, RoundedCornerShape(7.dp)),
                        )
                    }
                }

                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ios_checkmark),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(option.titleRes),
                color = if (isSelected) colors.primary else colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MonetAccentPaletteSection(
    activeBackground: AppBackground,
    effectiveAccent: AppAccent,
    isNight: Boolean,
    onSelectCustomAccent: (AppAccent) -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val canOverride = activeBackground == AppBackground.CustomImage
    val accents = remember { AppAccent.values().toList() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        Text(
            text = stringResource(R.string.monet_accent_section_title),
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stringResource(
                if (canOverride) R.string.monet_accent_custom_hint else R.string.monet_accent_preset_hint
            ),
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )
        Spacer(modifier = Modifier.height(10.dp))

        LightweightGlassCard(
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (accent in accents) {
                    val isSelected = accent == effectiveAccent
                    val (swatchStart, swatchEnd) = accentSwatchGradient(accent, isNight)
                    val interactiveModifier = if (canOverride) {
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .focusable()
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelectCustomAccent(accent) },
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    } else {
                        Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    }

                    Column(
                        modifier = Modifier
                            .widthIn(min = 50.dp)
                            .graphicsLayer {
                                alpha = if (canOverride || isSelected) 1f else 0.52f
                            }
                            .then(interactiveModifier),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = swatchStart,
                                            shape = CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(colors = listOf(swatchStart, swatchEnd))
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(accent.labelRes()),
                            color = if (isSelected) colors.primary else colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
    onSelectTier: (GlassRenderTier) -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val sdkInt = Build.VERSION.SDK_INT
    val capabilityRes = remember(sdkInt) {
        when {
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> R.string.liquid_glass_capability_api33
            sdkInt >= Build.VERSION_CODES.S -> R.string.liquid_glass_capability_api31
            else -> R.string.liquid_glass_capability_api24
        }
    }
    val tiers = remember { GlassRenderTier.entries.toList() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        Text(
            text = stringResource(R.string.liquid_glass_tier_section_title),
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stringResource(capabilityRes),
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )
        Spacer(modifier = Modifier.height(10.dp))

        LightweightGlassCard(
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                tiers.forEachIndexed { index, tier ->
                    val isSelected = tier == selectedTier
                    val effectiveForTier = remember(tier, sdkInt) { tier.resolve(sdkInt) }
                    val isDowngraded = tier != GlassRenderTier.Auto && effectiveForTier != tier

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 58.dp)
                            .focusable()
                            .selectable(
                                selected = isSelected,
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
                            if (isDowngraded) {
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
                        Spacer(modifier = Modifier.width(10.dp))
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = colors.primary,
                                unselectedColor = colors.textSecondary.copy(alpha = 0.6f),
                            ),
                        )
                    }

                    if (index < tiers.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = colors.cardBorder.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@StringRes
private fun AppAccent.labelRes(): Int = when (this) {
    AppAccent.Mint -> R.string.monet_accent_mint
    AppAccent.Ocean -> R.string.monet_accent_ocean
    AppAccent.Lavender -> R.string.monet_accent_lavender
    AppAccent.Peach -> R.string.monet_accent_peach
    AppAccent.Rose -> R.string.monet_accent_rose
    AppAccent.Sage -> R.string.monet_accent_sage
    AppAccent.Slate -> R.string.monet_accent_slate
}

private fun accentSwatchGradient(accent: AppAccent, isNight: Boolean): Pair<Color, Color> = when (accent) {
    AppAccent.Mint -> if (isNight) Color(0xFF0F766E) to Color(0xFF0F9D8F) else Color(0xFF0D9488) to Color(0xFF10B981)
    AppAccent.Ocean -> if (isNight) Color(0xFF0369A1) to Color(0xFF38BDF8) else Color(0xFF0284C7) to Color(0xFF38BDF8)
    AppAccent.Lavender -> if (isNight) Color(0xFF6D28D9) to Color(0xFFA78BFA) else Color(0xFF7C3AED) to Color(0xFFA78BFA)
    AppAccent.Peach -> if (isNight) Color(0xFFB8471E) to Color(0xFFF49265) else Color(0xFFDF6232) to Color(0xFFF59460)
    AppAccent.Rose -> if (isNight) Color(0xFFB2285A) to Color(0xFFF472B6) else Color(0xFFDB3E76) to Color(0xFFF472B6)
    AppAccent.Sage -> if (isNight) Color(0xFF6C5538) to Color(0xFFC8AC85) else Color(0xFF7D6443) to Color(0xFFA5865E)
    AppAccent.Slate -> if (isNight) Color(0xFF334155) to Color(0xFF94A3B8) else Color(0xFF475569) to Color(0xFF64748B)
}

@StringRes
private fun GlassRenderTier.labelRes(): Int = when (this) {
    GlassRenderTier.Auto -> R.string.liquid_glass_tier_auto
    GlassRenderTier.FullRefraction -> R.string.liquid_glass_tier_full
    GlassRenderTier.LightBlur -> R.string.liquid_glass_tier_light
    GlassRenderTier.FrostedFallback -> R.string.liquid_glass_tier_frosted
    GlassRenderTier.Off -> R.string.liquid_glass_tier_off
}

@StringRes
private fun GlassRenderTier.descriptionRes(): Int = when (this) {
    GlassRenderTier.Auto -> R.string.liquid_glass_tier_auto_desc
    GlassRenderTier.FullRefraction -> R.string.liquid_glass_tier_full_desc
    GlassRenderTier.LightBlur -> R.string.liquid_glass_tier_light_desc
    GlassRenderTier.FrostedFallback -> R.string.liquid_glass_tier_frosted_desc
    GlassRenderTier.Off -> R.string.liquid_glass_tier_off_desc
}
