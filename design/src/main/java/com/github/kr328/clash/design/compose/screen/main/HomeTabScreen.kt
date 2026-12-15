package com.github.kr328.clash.design.compose.screen.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidJewelCard
import com.github.kr328.clash.design.compose.glass.LiquidDropletTrack
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.rememberLiquidDropletState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.toBytesString
import com.github.kr328.clash.design.util.toString as profileTypeToString
import java.util.Date

/**
 * 首页签（Tab 0）全量 Jetpack Compose + iOS 26 液态玻璃实现：
 * 包含品牌头栏、宝石/液态核心开关大卡、3 段液态水滴模式切换胶囊、当前节点摘要卡、
 * 配置订阅流量进度卡、条件展示的外部资源卡与日志状态卡。
 */
@Composable
fun HomeTabScreen(
    state: MainUiState,
    onRequest: (MainHomeRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()

    LaunchedEffect(state.scrollToTopToken) {
        if (state.scrollToTopToken > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 96.dp),
    ) {
        HomeBrandHeader()

        Spacer(modifier = Modifier.height(4.dp))

        HomeHeroStatusCard(
            clashRunning = state.clashRunning,
            forwardedText = state.forwardedText,
            onClick = { onRequest(MainHomeRequest.ToggleStatus) },
        )

        Spacer(modifier = Modifier.height(12.dp))

        HomeModeSwitcherCard(
            mode = state.mode,
            clashRunning = state.clashRunning,
            onSelectMode = { request -> onRequest(request) },
        )

        Spacer(modifier = Modifier.height(12.dp))

        HomeCurrentNodeCard(
            summary = state.nodeSummary,
            onClick = { onRequest(MainHomeRequest.OpenProxy) },
        )

        Spacer(modifier = Modifier.height(10.dp))

        HomeActiveProfileCard(
            state = state,
            onClick = { onRequest(MainHomeRequest.OpenProfiles) },
        )

        Spacer(modifier = Modifier.height(10.dp))

        AnimatedVisibility(
            visible = state.clashRunning && state.providerCount > 0,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(200)),
        ) {
            Column {
                HomeProvidersCard(
                    providerCount = state.providerCount,
                    onClick = { onRequest(MainHomeRequest.OpenProviders) },
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        HomeLogsCard(
            summary = state.logsSummary,
            onClick = { onRequest(MainHomeRequest.OpenLogs) },
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun HomeBrandHeader() {
    val colors = ClashLiquidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 72.dp)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.application_name),
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Spacer(modifier = Modifier.width(12.dp))

        LiquidIconBadge(
            size = 48.dp,
            tone = LiquidBadgeTone.BrandCrystal,
            shape = LiquidBadgeShape.Circle,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_clash),
                contentDescription = null,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
private fun HomeHeroStatusCard(
    clashRunning: Boolean,
    forwardedText: String,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val runningTitleColor = if (isClearHighlight && !isNight) colors.textPrimary else colors.onHero
    val runningSubtitleColor = if (isClearHighlight && !isNight) {
        colors.textSecondary
    } else {
        colors.onHero.copy(alpha = 220f / 255f)
    }
    val statusLabel = if (clashRunning) {
        val runningLabel = stringResource(R.string.running)
        val trafficLabel = stringResource(R.string.format_traffic_forwarded, forwardedText)
        "$runningLabel · $trafficLabel"
    } else {
        stringResource(R.string.stopped)
    }
    val actionLabel = stringResource(
        if (clashRunning) R.string.tap_to_stop else R.string.tap_to_start
    )

    val cardContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusLabel,
                    color = if (clashRunning) runningSubtitleColor else colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = actionLabel,
                    color = if (clashRunning) runningTitleColor else colors.textPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            LiquidIconBadge(
                painter = painterResource(
                    if (clashRunning) R.drawable.ic_hero_running else R.drawable.ic_hero_stopped
                ),
                contentDescription = stringResource(
                    if (clashRunning) R.string.running else R.string.stopped
                ),
                size = 48.dp,
                glyphScale = 26f / 48f,
                tone = if (clashRunning) LiquidBadgeTone.OnJewel else LiquidBadgeTone.Neutral,
                shape = LiquidBadgeShape.Squircle,
            )
        }
    }

    if (clashRunning) {
        LiquidJewelCard(
            modifier = Modifier.fillMaxWidth(),
            startColor = colors.heroStart,
            endColor = colors.heroEnd,
            shape = ContinuousRoundedCornerShape(26.dp),
            contentPadding = PaddingValues(20.dp),
            onClick = onClick,
        ) {
            cardContent()
        }
    } else {
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = ContinuousRoundedCornerShape(26.dp),
            contentPadding = PaddingValues(20.dp),
            onClick = onClick,
        ) {
            cardContent()
        }
    }
}

@Composable
private fun HomeModeSwitcherCard(
    mode: TunnelState.Mode,
    clashRunning: Boolean,
    onSelectMode: (MainHomeRequest) -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val modeLabels = listOf(
        stringResource(R.string.mode_rule_short),
        stringResource(R.string.mode_global_short),
        stringResource(R.string.mode_direct_short),
    )
    val selectedIndex = when (mode) {
        TunnelState.Mode.Global -> 1
        TunnelState.Mode.Direct -> 2
        else -> 0
    }
    val dropletState = rememberLiquidDropletState(
        restInsetVertical = 4.dp,
        maxCornerRadius = 20.dp,
    )

    fun indexToRequest(index: Int): MainHomeRequest {
        return when (index) {
            1 -> MainHomeRequest.SwitchModeGlobal
            2 -> MainHomeRequest.SwitchModeDirect
            else -> MainHomeRequest.SwitchModeRule
        }
    }

    // 外层分段轨道保持纯透亮液态玻璃，仅叠加一丝极淡的冷光透底以衬托全透明立体水滴胶囊
    val switcherTrackSpec = remember(isNight) {
        LiquidGlassSpecs.ClearLiquidControl.copy(
            tintOverlay = if (isNight) {
                Color(0xFF090D14).copy(alpha = 0.08f)
            } else {
                Color(0xFF64748B).copy(alpha = 0.045f)
            },
        )
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = ContinuousRoundedCornerShape(22.dp),
        spec = switcherTrackSpec,
        contentPadding = PaddingValues(0.dp),
    ) {
        LiquidDropletTrack(
            itemCount = 3,
            selectedIndex = selectedIndex,
            onSelect = { index -> onSelectMode(indexToRequest(index)) },
            onReselect = { index -> onSelectMode(indexToRequest(index)) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            state = dropletState,
            emphasized = clashRunning,
            horizontalPadding = 4.dp,
            slotHorizontalInset = 2.dp,
            backdrop = ClashLiquidTheme.wallBackdrop,
            enableNestedLensRefraction = true,
            itemContentDescriptions = { idx -> modeLabels[idx] },
        ) { index, proximity, swell ->
            val activeColor = when {
                clashRunning && isClearHighlight -> if (isNight) Color.White else colors.textPrimary
                clashRunning -> colors.onPrimary
                else -> colors.textPrimary
            }
            val inactiveColor = colors.textSecondary.copy(alpha = if (isNight) 0.62f else 0.56f)
            val textColor = lerp(inactiveColor, activeColor, proximity)
            val textScale = 1f + proximity * (0.02f + 0.05f * swell)

            Text(
                text = modeLabels[index],
                color = textColor,
                fontSize = 13.sp,
                fontWeight = if (proximity >= 0.5f) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .graphicsLayer {
                        scaleX = textScale
                        scaleY = textScale
                    },
            )
        }
    }
}

@Composable
private fun HomeCurrentNodeCard(
    summary: CurrentNodeSummary,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val proxyLabel = stringResource(R.string.proxy)
    val offlineLabel = stringResource(R.string.offline)
    val directModeLabel = stringResource(R.string.direct_mode)
    val noProxyLabel = stringResource(R.string.no_proxy_selected)

    val title: String
    val subtext: String
    var badgeText: String? = null
    var badgeBackground: Color = colors.surfaceVariant
    var badgeForeground: Color = colors.textSecondary

    if (summary.isDirectMode) {
        title = directModeLabel
        subtext = if (summary.isOffline) "$proxyLabel · $offlineLabel" else proxyLabel
        badgeText = "DIRECT"
        badgeBackground = colors.primaryContainer
        badgeForeground = colors.onPrimaryContainer
    } else {
        val nodeName = summary.nodeName?.takeIf { it.isNotBlank() }
        if (nodeName == null) {
            title = noProxyLabel
            subtext = if (summary.isOffline) "$proxyLabel · $offlineLabel" else proxyLabel
        } else {
            title = nodeName
            val subtitleParts = buildList {
                summary.groupName?.takeIf { it.isNotBlank() }?.let(::add)
                summary.protocolType?.takeIf { it.isNotBlank() }?.let(::add)
                if (summary.isOffline) {
                    add(offlineLabel)
                }
            }
            subtext = if (subtitleParts.isNotEmpty()) {
                subtitleParts.joinToString(" · ")
            } else {
                proxyLabel
            }

            val delay = summary.delayMs
            if (delay != null && delay in 1..Short.MAX_VALUE) {
                val semanticColor = when {
                    delay <= 100 -> colors.delayFast
                    delay <= 300 -> colors.delayMedium
                    else -> colors.delaySlow
                }
                badgeText = "$delay ms"
                badgeBackground = semanticColor.copy(alpha = 34f / 255f)
                badgeForeground = semanticColor
            } else {
                badgeText = "--"
                badgeBackground = colors.surfaceVariant
                badgeForeground = colors.textSecondary
            }
        }
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = ContinuousRoundedCornerShape(20.dp),
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconBadge(
                painter = painterResource(R.drawable.ic_baseline_apps),
                contentDescription = proxyLabel,
                size = 38.dp,
                glyphScale = 21f / 38f,
                tone = LiquidBadgeTone.Primary,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 10.dp),
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtext,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .clip(ContinuousRoundedCornerShape(10.dp))
                        .background(badgeBackground)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeText,
                        color = badgeForeground,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeActiveProfileCard(
    state: MainUiState,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ClashLiquidTheme.colors
    val profile = state.activeProfile
    // 读取 elapsedRefreshTick，确保 MainActivity 定时触发 updateActiveProfileElapsed() 时实时刷新相对时间文案
    val refreshTick = state.elapsedRefreshTick

    val title = profile?.name ?: state.profileName ?: stringResource(R.string.not_selected)
    val elapsedText = if (profile != null && profile.updatedAt > 0L && refreshTick >= 0) {
        (System.currentTimeMillis() - profile.updatedAt)
            .coerceAtLeast(0L)
            .elapsedIntervalString(context)
    } else {
        ""
    }

    val totalTraffic = profile?.total ?: 0L
    val hasTotalTraffic = totalTraffic > 1L
    val usedTraffic = if (profile != null) {
        (profile.upload + profile.download).coerceAtLeast(0L)
    } else {
        0L
    }
    val hasExpire = profile != null && profile.expire > 0L
    val hasSubscriptionDetails = hasTotalTraffic || hasExpire

    val fallbackSubtext = when {
        profile == null -> stringResource(R.string.profile)
        !hasSubscriptionDetails -> {
            val typeLabel = profile.type.profileTypeToString(context)
            if (elapsedText.isNotEmpty()) "$typeLabel · $elapsedText" else typeLabel
        }
        else -> null
    }

    val rawProgress = if (hasTotalTraffic) {
        (usedTraffic.toDouble() / totalTraffic.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 280),
        label = "home_profile_progress",
    )

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = ContinuousRoundedCornerShape(20.dp),
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidIconBadge(
                    painter = painterResource(R.drawable.ic_baseline_view_list),
                    contentDescription = stringResource(R.string.profile),
                    size = 38.dp,
                    glyphScale = 21f / 38f,
                    tone = LiquidBadgeTone.Primary,
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp, end = 10.dp),
                ) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (fallbackSubtext != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = fallbackSubtext,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (profile != null && hasSubscriptionDetails && elapsedText.isNotEmpty()) {
                    Text(
                        text = elapsedText,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (profile != null && hasSubscriptionDetails) {
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasTotalTraffic) {
                        Text(
                            text = "${usedTraffic.toBytesString()} / ${profile.total.toBytesString()}",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    if (hasExpire) {
                        val expireMillis = if (profile.expire < 10_000_000_000L) {
                            profile.expire * 1000L
                        } else {
                            profile.expire
                        }
                        val dateText = Date(expireMillis).format(
                            context = context,
                            includeDate = true,
                            includeTime = false,
                        )
                        Text(
                            text = stringResource(R.string.format_profile_expire, dateText),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = if (hasTotalTraffic) 10.dp else 0.dp),
                        )
                    }
                }

                if (hasTotalTraffic) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(ContinuousRoundedCornerShape(3.dp))
                            .background(colors.surfaceVariant),
                    ) {
                        if (animatedProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedProgress)
                                    .clip(ContinuousRoundedCornerShape(3.dp))
                                    .background(colors.primary),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeProvidersCard(
    providerCount: Int,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val subtext = when {
        providerCount == 1 -> stringResource(R.string.format_providers_single)
        providerCount > 1 -> stringResource(R.string.format_providers_count, providerCount)
        else -> stringResource(R.string.providers)
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = ContinuousRoundedCornerShape(20.dp),
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconBadge(
                painter = painterResource(R.drawable.ic_baseline_swap_vertical_circle),
                contentDescription = stringResource(R.string.providers),
                size = 38.dp,
                glyphScale = 21f / 38f,
                tone = LiquidBadgeTone.Primary,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 10.dp),
            ) {
                Text(
                    text = stringResource(R.string.providers),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtext,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                painter = painterResource(R.drawable.ic_baseline_chevron_right),
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun HomeLogsCard(
    summary: LogsSummary,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val subtext = if (summary.isRecording) {
        stringResource(R.string.logs_recording_hint)
    } else {
        when {
            summary.savedCount == 1 -> stringResource(R.string.format_logs_saved_single)
            summary.savedCount > 1 -> stringResource(R.string.format_logs_saved_count, summary.savedCount)
            else -> stringResource(R.string.logs_empty_hint)
        }
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = ContinuousRoundedCornerShape(20.dp),
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconBadge(
                painter = painterResource(R.drawable.ic_baseline_assignment),
                contentDescription = stringResource(R.string.logs),
                size = 38.dp,
                glyphScale = 21f / 38f,
                tone = LiquidBadgeTone.Primary,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 10.dp),
            ) {
                Text(
                    text = stringResource(R.string.logs),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtext,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (summary.isRecording) {
                Box(
                    modifier = Modifier
                        .clip(ContinuousRoundedCornerShape(10.dp))
                        .background(colors.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.logs_recording),
                        color = colors.onPrimaryContainer,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_chevron_right),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
