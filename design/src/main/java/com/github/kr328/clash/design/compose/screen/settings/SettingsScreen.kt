package com.github.kr328.clash.design.compose.screen.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.SettingsDesign
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.clashLiquidGlass
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalAppBackground
import com.github.kr328.clash.design.compose.theme.LocalBackgroundVersion
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.DarkMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 设置入口界面（全量 Jetpack Compose + iOS 26 液态玻璃实现）：
 * 支持独立 `SettingsActivity` 与主壳 4 页签内嵌（`embeddedInMain = true`）两种模式。
 * 固定 3 张 `LiquidGlassCard`（外观预览卡 + 核心设置卡 + 支持与信息卡），单屏受控折射预算。
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onRequest: (SettingsDesign.Request) -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
) {
    val colors = ClashLiquidTheme.colors
    val liveBackground = LocalAppBackground.current
    val liveIsNight = LocalIsNight.current
    val liveBackgroundVersion = LocalBackgroundVersion.current
    val scrollState = rememberScrollState()

    LaunchedEffect(state.scrollToTopToken) {
        if (state.scrollToTopToken > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    val dividerColor = remember(liveBackground, liveIsNight, colors.cardBorder) {
        when {
            !liveBackground.isCustomVisual ->
                colors.cardBorder.copy(alpha = (if (liveIsNight) 150f else 175f) / 255f)
            liveIsNight -> Color.White.copy(alpha = 24f / 255f)
            else -> Color(0xFF0F2320).copy(alpha = 18f / 255f)
        }
    }

    val darkModeLabel = stringResource(
        when (state.darkMode) {
            DarkMode.Auto -> R.string.settings_liquid_dark_mode_auto
            DarkMode.ForceLight -> R.string.settings_liquid_mode_light
            DarkMode.ForceDark -> R.string.settings_liquid_mode_dark
        }
    )
    val networkLabel = stringResource(
        if (state.vpnEnabled) {
            R.string.settings_liquid_network_vpn
        } else {
            R.string.settings_liquid_network_proxy
        }
    )
    val updateStatusText = if (state.showUpdateSummary) {
        state.updateSummary ?: stringResource(R.string.check_update_summary_idle)
    } else {
        null
    }

    val usesRealtimeBackdrop = LocalGlassRenderTier.current.usesRealtimeBackdrop
    val wallBackdrop = LocalWallBackdrop.current
    val localScrollBackdrop = if (!state.embeddedInMain && usesRealtimeBackdrop) {
        rememberLayerBackdrop()
    } else {
        null
    }
    val topBarBackdrop: Backdrop = if (localScrollBackdrop != null) {
        rememberCombinedBackdrop(wallBackdrop, localScrollBackdrop)
    } else {
        wallBackdrop
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (localScrollBackdrop != null) {
                        Modifier.layerBackdrop(localScrollBackdrop)
                    } else {
                        Modifier
                    }
                )
                .verticalScroll(scrollState)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(
                    top = if (state.embeddedInMain) 0.dp else 78.dp,
                    bottom = if (state.embeddedInMain) 96.dp else 24.dp,
                ),
        ) {
            if (state.embeddedInMain) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 顶部快捷预览卡：外观与背景（实时色块/壁纸缩略图 + 当前预设与日夜模式）
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onClick = { onRequest(SettingsDesign.Request.StartBackground) },
            ) {
                val backgroundTitle = stringResource(liveBackground.titleRes)
                val appearanceModeLabel = stringResource(
                    if (liveIsNight) R.string.settings_liquid_mode_dark else R.string.settings_liquid_mode_light
                )
                val appearanceSubtitle = stringResource(
                    R.string.settings_liquid_appearance_subtitle_format,
                    backgroundTitle,
                    appearanceModeLabel,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppearanceSwatch(
                        background = liveBackground,
                        isNight = liveIsNight,
                        backgroundVersion = liveBackgroundVersion,
                        modifier = Modifier.size(40.dp),
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp, end = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_liquid_appearance_title),
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.5.dp))
                        Text(
                            text = appearanceSubtitle,
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_chevron_right),
                        contentDescription = null,
                        tint = colors.textSecondary.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 分组卡片一：核心设置（应用 / 网络 / 覆写 / Meta 特性）
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_settings,
                        title = stringResource(R.string.app),
                        statusText = darkModeLabel,
                        onClick = { onRequest(SettingsDesign.Request.StartApp) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_dns,
                        title = stringResource(R.string.network),
                        statusText = networkLabel,
                        onClick = { onRequest(SettingsDesign.Request.StartNetwork) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_extension,
                        title = stringResource(R.string.override),
                        statusText = null,
                        onClick = { onRequest(SettingsDesign.Request.StartOverride) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_meta,
                        title = stringResource(R.string.meta_features),
                        statusText = null,
                        onClick = { onRequest(SettingsDesign.Request.StartMetaFeature) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 分组卡片二：支持与信息（帮助 / 检查更新 / 关于）
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_help_center,
                        title = stringResource(R.string.help),
                        statusText = null,
                        onClick = { onRequest(SettingsDesign.Request.StartHelp) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_update,
                        title = stringResource(R.string.check_update),
                        statusText = updateStatusText,
                        onClick = { onRequest(SettingsDesign.Request.CheckUpdate) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_info,
                        title = stringResource(R.string.about),
                        statusText = state.appVersion,
                        onClick = { onRequest(SettingsDesign.Request.StartAbout) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        if (!state.embeddedInMain) {
            LiquidTopBar(
                title = stringResource(R.string.settings),
                onBackClick = onBackClick,
                backdrop = topBarBackdrop,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
private fun SettingsEntryRow(
    @DrawableRes iconRes: Int,
    title: String,
    statusText: String?,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 55.dp)
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidIconBadge(
            painter = painterResource(iconRes),
            contentDescription = null,
            size = 34.dp,
            glyphScale = 18f / 34f,
            tone = LiquidBadgeTone.Primary,
            shape = LiquidBadgeShape.Squircle,
        )

        Spacer(modifier = Modifier.width(14.dp))

        if (!statusText.isNullOrBlank()) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = statusText,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 4.dp),
            )
        } else {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
        }

        Icon(
            painter = painterResource(R.drawable.ic_baseline_chevron_right),
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsInsetDivider(color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 64.dp, end = 16.dp)
            .height(0.75.dp)
            .background(color),
    )
}

/**
 * 液态玻璃“关于”对话框面板（供 `SettingsDesign.showAbout` 经由 `showLiquidCustomModal` 展示）：
 * 左侧呈现带水晶玻璃圆环的品牌 Logo，右侧呈现应用名称与多行应用/内核版本号，底部提供关闭胶囊按钮。
 */
@Composable
fun AboutDialogSurface(
    versionName: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalContentBackdrop.current,
) {
    val colors = ClashLiquidTheme.colors

    Column(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .widthIn(min = 280.dp, max = 420.dp)
            .fillMaxWidth()
            .clashLiquidGlass(
                shape = RoundedCornerShape(28.dp),
                backdrop = backdrop,
                spec = LiquidGlassSpecs.Modal,
            )
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconBadge(
                size = 56.dp,
                tone = LiquidBadgeTone.BrandCrystal,
                shape = LiquidBadgeShape.Circle,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_clash),
                    contentDescription = null,
                    modifier = Modifier.size(38.dp),
                )
            }

            Spacer(modifier = Modifier.width(15.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.application_name),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = versionName,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidCapsuleButton(
                text = stringResource(R.string.close),
                onClick = onClose,
                emphasized = true,
                backdrop = backdrop,
            )
        }
    }
}
