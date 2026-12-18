package com.github.kr328.clash.design.compose.screen.settings

import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidCapsuleButton
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidModalGlassPanel
import com.github.kr328.clash.design.compose.components.LiquidTopBar
import com.github.kr328.clash.design.compose.components.liquidPressHighlight
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.GlassRenderTier
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalContentBackdrop
import com.github.kr328.clash.design.compose.theme.LocalGlassRenderTier
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.compose.theme.LocalWallBackdrop
import com.github.kr328.clash.design.model.DarkMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay

private val SettingsMaxContentWidth = 680.dp

/**
 * 设置入口界面（全量 Jetpack Compose + iOS 26 液态玻璃实现）：
 * 支持独立 `SettingsActivity` 与主壳 4 页签内嵌（`embeddedInMain = true`）两种模式。
 * 保持 2 张主 `LiquidGlassCard`（核心设置卡 + 支持与信息卡）搭配 1 张 `LightweightGlassCard`（网络诊断与缓存卡），严格控制单屏折射预算。
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onRequest: (SettingsRequest) -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
) {
    val colors = ClashLiquidTheme.colors
    val liveIsNight = LocalIsNight.current
    val scrollState = rememberScrollState()

    LaunchedEffect(state.scrollToTopToken) {
        if (state.scrollToTopToken > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    val glassTier = LocalGlassRenderTier.current
    val dividerColor = remember(glassTier, liveIsNight, colors.cardBorder) {
        when {
            glassTier == GlassRenderTier.Off ->
                colors.cardBorder.copy(alpha = (if (liveIsNight) 150f else 175f) / 255f)
            liveIsNight -> Color.White.copy(alpha = 24f / 255f)
            else -> Color(0xFF0F172A).copy(alpha = 18f / 255f)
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
    val checkingLabel = stringResource(R.string.check_update_checking)
    val isCheckingUpdate = state.isCheckingUpdate || state.updateSummary == checkingLabel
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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.embeddedInMain) {
                Row(
                    modifier = Modifier
                        .widthIn(max = SettingsMaxContentWidth)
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

            // 分组卡片一：核心设置（应用 / 网络 / 覆写 / Meta 特性）
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = SettingsMaxContentWidth)
                    .fillMaxWidth(),
                shape = ContinuousRoundedCornerShape(20.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_settings,
                        title = stringResource(R.string.app),
                        statusText = darkModeLabel,
                        onClick = { onRequest(SettingsRequest.StartApp) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_dns,
                        title = stringResource(R.string.network),
                        statusText = networkLabel,
                        onClick = { onRequest(SettingsRequest.StartNetwork) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_extension,
                        title = stringResource(R.string.override),
                        statusText = null,
                        onClick = { onRequest(SettingsRequest.StartOverride) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_meta,
                        title = stringResource(R.string.meta_features),
                        statusText = null,
                        onClick = { onRequest(SettingsRequest.StartMetaFeature) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 分组卡片二：网络诊断与缓存（DNS 查询诊断 / 清理 FakeIP 缓存 / 清理 DNS 缓存）
            Text(
                text = stringResource(R.string.settings_network_diagnostics_section),
                color = colors.primary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                modifier = Modifier
                    .widthIn(max = SettingsMaxContentWidth)
                    .fillMaxWidth()
                    .padding(start = 12.dp, bottom = 6.dp)
                    .semantics { heading() },
            )
            LightweightGlassCard(
                modifier = Modifier
                    .widthIn(max = SettingsMaxContentWidth)
                    .fillMaxWidth(),
                shape = ContinuousRoundedCornerShape(20.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsEntryRow(
                        icon = Icons.Rounded.TravelExplore,
                        title = stringResource(R.string.settings_dns_query_title),
                        statusText = stringResource(R.string.settings_dns_query_summary),
                        onClick = { onRequest(SettingsRequest.StartDnsQuery) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        icon = Icons.Rounded.CleaningServices,
                        title = stringResource(R.string.settings_flush_fakeip_title),
                        statusText = null,
                        isLoading = state.isFlushingFakeIp,
                        onClick = { onRequest(SettingsRequest.FlushFakeIpCache) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = stringResource(R.string.settings_clear_dns_cache_title),
                        statusText = null,
                        isLoading = state.isClearingDnsCache,
                        onClick = { onRequest(SettingsRequest.ClearDnsCache) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 分组卡片三：支持与信息（帮助 / 检查更新 / 关于）
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = SettingsMaxContentWidth)
                    .fillMaxWidth(),
                shape = ContinuousRoundedCornerShape(20.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_help_center,
                        title = stringResource(R.string.help),
                        statusText = null,
                        onClick = { onRequest(SettingsRequest.StartHelp) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_update,
                        title = stringResource(R.string.check_update),
                        statusText = updateStatusText,
                        isLoading = isCheckingUpdate,
                        onClick = { onRequest(SettingsRequest.CheckUpdate) },
                    )
                    SettingsInsetDivider(color = dividerColor)
                    SettingsEntryRow(
                        iconRes = R.drawable.ic_baseline_info,
                        title = stringResource(R.string.about),
                        statusText = state.appVersion,
                        onClick = { onRequest(SettingsRequest.StartAbout) },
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
    title: String,
    statusText: String?,
    onClick: () -> Unit,
    @DrawableRes iconRes: Int? = null,
    icon: ImageVector? = null,
    isLoading: Boolean = false,
) {
    val colors = ClashLiquidTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    // 系统开启大字体（fontScale > 1.15f）时改为上下双行排版，避免右侧状态文案与标题挤撞截断
    val useStackedSubtitle = LocalDensity.current.fontScale > 1.15f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 55.dp)
            .liquidPressHighlight(interactionSource = interactionSource)
            .focusable(interactionSource = interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            LiquidIconBadge(
                icon = icon,
                contentDescription = null,
                size = 34.dp,
                glyphScale = 18f / 34f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
        } else if (iconRes != null) {
            LiquidIconBadge(
                painter = painterResource(iconRes),
                contentDescription = null,
                size = 34.dp,
                glyphScale = 18f / 34f,
                tone = LiquidBadgeTone.Primary,
                shape = LiquidBadgeShape.Squircle,
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        if (statusText.isNullOrBlank()) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
        } else if (useStackedSubtitle) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusText,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            // 标题仅按自身宽度排版（超长时上限 190dp），将全部剩余宽度留给右侧状态文案，保证末尾箭头严格贴右对齐
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 190.dp),
            )
            Text(
                text = statusText,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 6.dp),
            )
        }

        if (isLoading) {
            CircularProgressIndicator(
                color = colors.primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp),
            )
        }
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
 * 液态玻璃“关于”对话框面板（供 `MainTabViewModel.showAboutDialog` 经由 `showLiquidCustomModal` 展示）：
 * 左侧呈现带水晶玻璃圆环的品牌 Logo，右侧呈现应用名称与可点击复制的应用/内核版本号，底部提供关闭胶囊按钮。
 */
@Composable
fun AboutDialogSurface(
    versionName: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalContentBackdrop.current,
    onCopyVersion: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    var versionCopied by remember { mutableStateOf(false) }
    val copyInteractionSource = remember { MutableInteractionSource() }
    val versionRowShape = ContinuousRoundedCornerShape(14.dp)

    LaunchedEffect(versionCopied) {
        if (versionCopied) {
            delay(2000L)
            versionCopied = false
        }
    }

    LiquidModalGlassPanel(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .widthIn(min = 280.dp, max = 420.dp)
            .fillMaxWidth(),
        shape = ContinuousRoundedCornerShape(28.dp),
        backdrop = backdrop,
        spec = LiquidGlassSpecs.Modal,
        contentModifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) { surfaceBackdrop ->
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
                Spacer(modifier = Modifier.height(6.dp))
                // 版本号区块支持点击一键复制，并在弹窗内给出即时已复制反馈
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(versionRowShape)
                        .liquidPressHighlight(
                            interactionSource = copyInteractionSource,
                            shape = versionRowShape,
                        )
                        .focusable(interactionSource = copyInteractionSource)
                        .clickable(
                            role = Role.Button,
                            interactionSource = copyInteractionSource,
                            indication = null,
                            onClickLabel = stringResource(R.string.about_copy_version),
                        ) {
                            val clipboard = context.getSystemService<ClipboardManager>()
                            clipboard?.setPrimaryClip(ClipData.newPlainText("app_version", versionName))
                            versionCopied = true
                            onCopyVersion?.invoke()
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = versionName,
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                if (versionCopied) R.string.copied else R.string.about_copy_version_hint
                            ),
                            color = if (versionCopied) colors.delayFast else colors.primary.copy(alpha = 0.78f),
                            fontSize = 11.5.sp,
                            fontWeight = if (versionCopied) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = if (versionCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.about_copy_version),
                        tint = if (versionCopied) colors.delayFast else colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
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
                backdrop = surfaceBackdrop,
            )
        }
    }
}
