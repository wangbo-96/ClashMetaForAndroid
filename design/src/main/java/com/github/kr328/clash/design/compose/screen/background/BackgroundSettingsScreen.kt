package com.github.kr328.clash.design.compose.screen.background

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 背景设置页不可变界面状态快照。
 */
@Immutable
data class BackgroundSettingsUiState(
    val activeBackground: AppBackground,
    val hasCustomImage: Boolean,
    val backgroundVersion: Long,
    val selectedGlassTier: GlassRenderTier,
)

/**
 * 可复用的 Compose “背景设置” 页面入口：
 * - 仅保留「默认」与「相册图片」双列背景卡片及「更换图片」快捷胶囊（已移除彩色主题与莫奈配色）；
 * - 液态玻璃渲染档位选择器（4 档零模糊 `GlassRenderTier` + 当前设备 API 能力说明）。
 */
@Composable
fun BackgroundSettingsScreen(
    state: BackgroundSettingsUiState,
    onBackClick: () -> Unit,
    onSelectPreset: (AppBackground) -> Unit,
    onPickCustomImage: () -> Unit,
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
                                .clip(ContinuousRoundedCornerShape(14.dp))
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
    val swatchShape = ContinuousRoundedCornerShape(12.dp)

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

    val miniPalette = remember(isNight) {
        LiquidGlassPalette.default(isNight)
    }
    val miniFillColor = miniPalette.fillTop
    val miniStrokeColor = miniPalette.rimTop

    LightweightGlassCard(
        modifier = modifier,
        shape = ContinuousRoundedCornerShape(18.dp),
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
                                .background(if (isNight) Color(0x5C0B0E14) else Color(0x34F4F7FA)),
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
                    // 迷你高通透玻璃卡片剪影，直观对比背景与卡片的层次关系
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
                                .clip(ContinuousRoundedCornerShape(6.dp))
                                .background(miniFillColor)
                                .border(0.8.dp, miniStrokeColor, ContinuousRoundedCornerShape(6.dp)),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .clip(ContinuousRoundedCornerShape(7.dp))
                                .background(miniFillColor)
                                .border(0.8.dp, miniStrokeColor, ContinuousRoundedCornerShape(7.dp)),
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
                            tint = colors.onPrimary,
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
private fun GlassRenderTierSection(
    selectedTier: GlassRenderTier,
    onSelectTier: (GlassRenderTier) -> Unit,
) {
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
            shape = ContinuousRoundedCornerShape(22.dp),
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
