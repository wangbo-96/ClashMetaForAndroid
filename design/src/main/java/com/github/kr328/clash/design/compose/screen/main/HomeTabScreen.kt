package com.github.kr328.clash.design.compose.screen.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.compose.components.LightweightGlassCard
import com.github.kr328.clash.design.compose.components.LiquidBadgeShape
import com.github.kr328.clash.design.compose.components.LiquidBadgeTone
import com.github.kr328.clash.design.compose.components.LiquidGlassCard
import com.github.kr328.clash.design.compose.components.LiquidGlassPillBadge
import com.github.kr328.clash.design.compose.components.LiquidGlassProgressBar
import com.github.kr328.clash.design.compose.components.LiquidIconBadge
import com.github.kr328.clash.design.compose.components.LiquidJewelCard
import com.github.kr328.clash.design.compose.glass.ContinuousCapsuleShape
import com.github.kr328.clash.design.compose.glass.ContinuousRoundedCornerShape
import com.github.kr328.clash.design.compose.glass.LiquidDropletTrack
import com.github.kr328.clash.design.compose.glass.LiquidGlassSpecs
import com.github.kr328.clash.design.compose.glass.rememberLiquidDropletState
import com.github.kr328.clash.design.compose.theme.ClashLiquidTheme
import com.github.kr328.clash.design.compose.theme.LocalIsNight
import com.github.kr328.clash.design.util.elapsedIntervalString
import com.github.kr328.clash.design.util.format
import com.github.kr328.clash.design.util.toBytesString
import com.github.kr328.clash.design.util.toString as profileTypeToString
import kotlinx.coroutines.flow.StateFlow
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * 首页签（Tab 0）全量 Jetpack Compose + iOS 26 液态玻璃实现：
 * 包含品牌头栏、宝石/液态核心开关大卡（含启停过渡态与 1Hz 独立流量订阅）、3 段液态水滴模式切换胶囊、
 * 当前节点摘要卡、配置订阅流量进度卡（含超额与临期/过期警示）、条件展示的外部资源卡、
 * 实时连接与分流规则双列入口卡、解锁测试入口卡与日志状态卡。
 */
@Composable
fun HomeTabScreen(
    state: MainUiState,
    onRequest: (MainHomeRequest) -> Unit,
    modifier: Modifier = Modifier,
    trafficFlow: StateFlow<HomeTrafficSnapshot>? = null,
) {
    val scrollState = rememberScrollState()
    val bottomBarClearance = LocalMainBottomBarClearance.current
    val hasAvailableProfile = state.activeProfile?.imported == true

    LaunchedEffect(state.scrollToTopToken) {
        if (state.scrollToTopToken > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = bottomBarClearance),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
        ) {
            HomeBrandHeader()

            Spacer(modifier = Modifier.height(4.dp))

            HomeHeroStatusCard(
                clashRunning = state.clashRunning,
                transitionState = state.transitionState,
                hasAvailableProfile = hasAvailableProfile,
                trafficFlow = trafficFlow,
                fallbackForwardedText = state.forwardedText,
                onToggleStatus = { onRequest(MainHomeRequest.ToggleStatus) },
                onSelectProfile = { onRequest(MainHomeRequest.OpenProfiles) },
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

            HomeNetworkToolsRow(
                clashRunning = state.clashRunning,
                onOpenConnections = { onRequest(MainHomeRequest.OpenConnections) },
                onOpenRules = { onRequest(MainHomeRequest.OpenRules) },
            )

            Spacer(modifier = Modifier.height(10.dp))

            HomeUnlockTestCard(
                clashRunning = state.clashRunning,
                onClick = { onRequest(MainHomeRequest.OpenUnlockTest) },
            )

            Spacer(modifier = Modifier.height(10.dp))

            HomeLogsCard(
                summary = state.logsSummary,
                onClick = { onRequest(MainHomeRequest.OpenLogs) },
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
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
    transitionState: ClashTransitionState,
    hasAvailableProfile: Boolean,
    trafficFlow: StateFlow<HomeTrafficSnapshot>?,
    fallbackForwardedText: String,
    onToggleStatus: () -> Unit,
    onSelectProfile: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors
    val isNight = LocalIsNight.current
    val isClearHighlight = ClashLiquidTheme.isClearGlassHighlight
    val density = LocalDensity.current

    val isTransitioning = transitionState != ClashTransitionState.Idle
    val showJewelStyle = clashRunning || transitionState == ClashTransitionState.Starting
    val runningTitleColor = if (isClearHighlight && !isNight) colors.textPrimary else colors.onHero
    val runningSubtitleColor = if (isClearHighlight && !isNight) {
        colors.textSecondary
    } else {
        colors.onHero.copy(alpha = 220f / 255f)
    }
    // 鲜明运行态翡翠绿点/光晕色：大幅强化浅色高通透玻璃下“运行中”与“已停止”的视觉反差
    val runningAccent = if (isNight) Color(0xFF34D399) else Color(0xFF059669)
    val runningPillBg = runningAccent.copy(alpha = if (isNight) 0.20f else 0.14f)
    val runningPillBorder = runningAccent.copy(alpha = if (isNight) 0.45f else 0.36f)
    val runningPillText = if (isNight) Color(0xFF6EE7B7) else Color(0xFF047857)

    // 统一 5 种状态（已停止/启动中/运行中/停止中/无配置）的卡片内容高度：
    // 运行态包含 3 行（状态胶囊 + 累计总转发流量 + 实时上下行速率），其余状态为 2 行；
    // 按当前系统字体缩放实时换算 3 行满载高度并固定内层 Row 高度，确保启停切换零高度跳动且大字体不裁切。
    val statusRowHeight = with(density) {
        maxOf(22.dp, 16.sp.toDp() + 4.dp, 18.sp.toDp())
    }
    val heroContentHeight = with(density) {
        val primaryLineHeight = 28.sp.toDp()
        val detailLineHeight = 16.sp.toDp()
        // 状态行 + 4dp 间距 + 主标题行 + 2dp 间距 + 上下行明细行 + 2dp 字体渲染安全余量，同时不低于右侧 48dp 图标徽章
        maxOf(
            48.dp,
            statusRowHeight + 4.dp + primaryLineHeight + 2.dp + detailLineHeight + 2.dp,
        )
    }
    val heroCardPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)

    val effectiveOnClick: () -> Unit = when {
        isTransitioning -> ({})
        !clashRunning && !hasAvailableProfile -> onSelectProfile
        else -> onToggleStatus
    }

    val cardContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroContentHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                when {
                    transitionState == ClashTransitionState.Starting -> {
                        HeroStatusDotRow(
                            dotColor = runningAccent,
                            showHalo = true,
                            label = stringResource(R.string.clash_starting),
                            labelColor = if (showJewelStyle) runningSubtitleColor else colors.textSecondary,
                            modifier = Modifier.height(statusRowHeight),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.clash_starting_hint),
                            color = if (showJewelStyle) runningTitleColor else colors.textPrimary,
                            fontSize = 20.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    transitionState == ClashTransitionState.Stopping -> {
                        HeroStatusDotRow(
                            dotColor = colors.delayMedium,
                            showHalo = true,
                            label = stringResource(R.string.clash_stopping),
                            labelColor = if (showJewelStyle) runningSubtitleColor else colors.textSecondary,
                            modifier = Modifier.height(statusRowHeight),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.clash_stopping_hint),
                            color = if (showJewelStyle) runningTitleColor else colors.textPrimary,
                            fontSize = 20.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    clashRunning -> {
                        Row(
                            modifier = Modifier.height(statusRowHeight),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(ContinuousCapsuleShape)
                                    .background(runningPillBg)
                                    .border(0.75.dp, runningPillBorder, ContinuousCapsuleShape)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HeroStatusGlowDot(
                                    color = runningAccent,
                                    showHalo = true,
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.running),
                                    color = runningPillText,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.tap_to_stop),
                                color = runningSubtitleColor,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        // 仅在最小子组件中订阅 1Hz 流量流，并启用等宽数字（tnum）防抖动
                        HeroLiveTrafficFocal(
                            trafficFlow = trafficFlow,
                            fallbackForwardedText = fallbackForwardedText,
                            titleColor = runningTitleColor,
                            subtitleColor = runningSubtitleColor,
                        )
                    }

                    !hasAvailableProfile -> {
                        HeroStatusDotRow(
                            dotColor = colors.delayMedium,
                            showHalo = false,
                            label = "${stringResource(R.string.stopped)} · ${stringResource(R.string.no_profile_selected)}",
                            labelColor = colors.textSecondary,
                            modifier = Modifier.height(statusRowHeight),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.tap_to_select_profile),
                                color = colors.textPrimary,
                                fontSize = 19.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    else -> {
                        HeroStatusDotRow(
                            dotColor = colors.stoppedSurface,
                            showHalo = false,
                            label = stringResource(R.string.stopped),
                            labelColor = colors.textSecondary,
                            modifier = Modifier.height(statusRowHeight),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.tap_to_start),
                            color = colors.textPrimary,
                            fontSize = 21.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            when {
                isTransitioning -> {
                    LiquidIconBadge(
                        size = 48.dp,
                        tone = if (showJewelStyle) LiquidBadgeTone.OnJewel else LiquidBadgeTone.Neutral,
                        shape = LiquidBadgeShape.Squircle,
                    ) { glyphColor ->
                        CircularProgressIndicator(
                            color = if (transitionState == ClashTransitionState.Starting && isClearHighlight && !isNight) {
                                runningAccent
                            } else {
                                glyphColor
                            },
                            strokeWidth = 2.4.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                clashRunning -> {
                    LiquidIconBadge(
                        size = 48.dp,
                        tone = LiquidBadgeTone.OnJewel,
                        shape = LiquidBadgeShape.Squircle,
                    ) { glyphColor ->
                        val iconTint = if (isClearHighlight) runningAccent else glyphColor
                        Icon(
                            painter = painterResource(R.drawable.ic_hero_running),
                            contentDescription = stringResource(R.string.running),
                            tint = iconTint,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                !hasAvailableProfile -> {
                    LiquidIconBadge(
                        painter = painterResource(R.drawable.ic_baseline_view_list),
                        contentDescription = stringResource(R.string.profiles),
                        size = 48.dp,
                        glyphScale = 24f / 48f,
                        tone = LiquidBadgeTone.Primary,
                        shape = LiquidBadgeShape.Squircle,
                    )
                }

                else -> {
                    LiquidIconBadge(
                        painter = painterResource(R.drawable.ic_hero_stopped),
                        contentDescription = stringResource(R.string.stopped),
                        size = 48.dp,
                        glyphScale = 26f / 48f,
                        tone = LiquidBadgeTone.Neutral,
                        shape = LiquidBadgeShape.Squircle,
                    )
                }
            }
        }
    }

    if (showJewelStyle) {
        LiquidJewelCard(
            modifier = Modifier.fillMaxWidth(),
            startColor = colors.heroStart,
            endColor = colors.heroEnd,
            shape = ContinuousRoundedCornerShape(26.dp),
            contentPadding = heroCardPadding,
            enabled = !isTransitioning,
            onClick = effectiveOnClick,
        ) {
            cardContent()
        }
    } else {
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = ContinuousRoundedCornerShape(26.dp),
            contentPadding = heroCardPadding,
            enabled = !isTransitioning,
            onClick = effectiveOnClick,
        ) {
            cardContent()
        }
    }
}

/**
 * 独立订阅 1Hz 流量状态流的焦点数字区域：
 * - 与主壳和其他卡片完全隔离重组范围；
 * - 继承 `LocalTextStyle` 并显式锁定行高，保证中英文及等宽数字（`tnum`）与非运行态排版高度严格一致。
 */
@Composable
private fun HeroLiveTrafficFocal(
    trafficFlow: StateFlow<HomeTrafficSnapshot>?,
    fallbackForwardedText: String,
    titleColor: Color,
    subtitleColor: Color,
) {
    val snapshot = if (trafficFlow != null) {
        trafficFlow.collectAsState().value
    } else {
        null
    }
    val totalText = snapshot?.totalText ?: fallbackForwardedText
    val baseTextStyle = LocalTextStyle.current

    Text(
        text = stringResource(R.string.format_traffic_forwarded, totalText),
        color = titleColor,
        style = baseTextStyle.copy(
            fontSize = 21.sp,
            lineHeight = 28.sp,
            letterSpacing = 0.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (snapshot != null) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "↑ ${snapshot.uploadText}  ·  ↓ ${snapshot.downloadText}",
            color = subtitleColor,
            style = baseTextStyle.copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroStatusDotRow(
    dotColor: Color,
    showHalo: Boolean,
    label: String,
    labelColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeroStatusGlowDot(color = dotColor, showHalo = showHalo)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroStatusGlowDot(
    color: Color,
    showHalo: Boolean,
) {
    if (showHalo) {
        Canvas(modifier = Modifier.size(12.dp)) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val outerR = size.minDimension * 0.5f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.42f), Color.Transparent),
                    center = center,
                    radius = outerR,
                ),
                radius = outerR,
                center = center,
            )
            drawCircle(
                color = color,
                radius = outerR * 0.54f,
                center = center,
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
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
    // 与外框 22dp 连续曲率圆角同心（22dp - 4dp 垂直间距 = 18dp），保持一致的连续曲率观感
    val dropletState = rememberLiquidDropletState(
        restInsetVertical = 4.dp,
        maxCornerRadius = 18.dp,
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
    val isNight = LocalIsNight.current
    val proxyLabel = stringResource(R.string.proxy)
    val offlineLabel = stringResource(R.string.offline)
    val directModeLabel = stringResource(R.string.direct_mode)
    val noProxyLabel = stringResource(R.string.no_proxy_selected)

    val title: String
    val subtext: String
    var badgeText: String? = null
    var badgeTint: Color = Color.Unspecified
    var badgeForeground: Color = colors.textSecondary

    if (summary.isDirectMode) {
        title = directModeLabel
        subtext = if (summary.isOffline) "$proxyLabel · $offlineLabel" else proxyLabel
        badgeText = "DIRECT"
        badgeTint = colors.primary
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
                badgeTint = semanticColor
                // 日间已使用高对比深色语义变体直接渲染；暗夜轻微向白提亮确保暗晶玻璃上读数锐利
                badgeForeground = if (isNight) {
                    lerp(semanticColor, Color.White, 0.22f)
                } else {
                    semanticColor
                }
            } else {
                badgeText = "--"
                badgeTint = Color.Unspecified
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
                LiquidGlassPillBadge(
                    text = badgeText,
                    tintColor = badgeTint,
                    contentColor = badgeForeground,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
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
    // 读取 elapsedRefreshTick，确保定时刷新相对时间文案与过期倒计时
    val refreshTick = state.elapsedRefreshTick
    val nowMillis = remember(refreshTick, profile?.updatedAt, profile?.expire) {
        System.currentTimeMillis()
    }

    val title = profile?.name ?: state.profileName ?: stringResource(R.string.not_selected)
    val elapsedText = if (profile != null && profile.updatedAt > 0L) {
        (nowMillis - profile.updatedAt)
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

    val usageRatio = if (hasTotalTraffic) {
        usedTraffic.toDouble() / totalTraffic.toDouble()
    } else {
        0.0
    }
    val rawProgress = usageRatio.toFloat().coerceIn(0f, 1f)
    // 订阅流量超额（>=100% 红）与预警（>=85% 琥珀黄）语义分级
    val isTrafficExceeded = hasTotalTraffic && usageRatio >= 1.0
    val isTrafficWarning = hasTotalTraffic && !isTrafficExceeded && usageRatio >= 0.85
    val trafficColor = when {
        isTrafficExceeded -> colors.error
        isTrafficWarning -> colors.delayMedium
        else -> colors.textSecondary
    }
    val progressFillColor = when {
        isTrafficExceeded -> colors.error
        isTrafficWarning -> colors.delayMedium
        else -> Color.Unspecified
    }

    val expireMillis = if (hasExpire) {
        val rawExpire = profile!!.expire
        if (rawExpire < 10_000_000_000L) rawExpire * 1000L else rawExpire
    } else {
        0L
    }
    val remainingMillis = expireMillis - nowMillis
    val isExpired = hasExpire && remainingMillis <= 0L
    val isExpiringSoon = hasExpire && !isExpired && remainingMillis <= TimeUnit.DAYS.toMillis(7)
    val expireColor = when {
        isExpired -> colors.error
        isExpiringSoon -> colors.delayMedium
        else -> colors.textSecondary
    }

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
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (profile != null && hasSubscriptionDetails) {
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasTotalTraffic) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${usedTraffic.toBytesString()} / ${profile.total.toBytesString()}",
                                color = trafficColor,
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontWeight = if (isTrafficExceeded || isTrafficWarning) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isTrafficExceeded) {
                                Spacer(modifier = Modifier.width(6.dp))
                                LiquidGlassPillBadge(
                                    text = stringResource(R.string.profile_traffic_over_limit),
                                    tintColor = colors.error,
                                    contentColor = colors.error,
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    if (hasExpire) {
                        val dateText = Date(expireMillis).format(
                            context = context,
                            includeDate = true,
                            includeTime = false,
                        )
                        val expireLabel = when {
                            isExpired -> stringResource(R.string.profile_expired_on, dateText)
                            isExpiringSoon -> {
                                val dayMs = TimeUnit.DAYS.toMillis(1)
                                val daysLeft = ((remainingMillis + dayMs - 1L) / dayMs).toInt().coerceAtLeast(1)
                                stringResource(R.string.profile_expire_soon_days, daysLeft)
                            }
                            else -> stringResource(R.string.format_profile_expire, dateText)
                        }
                        Text(
                            text = expireLabel,
                            color = expireColor,
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = if (isExpired || isExpiringSoon) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = if (hasTotalTraffic) 10.dp else 0.dp),
                        )
                    }
                }

                if (hasTotalTraffic) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LiquidGlassProgressBar(
                        progress = rawProgress,
                        fillColor = progressFillColor,
                        modifier = Modifier.fillMaxWidth(),
                        height = 6.dp,
                    )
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
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 首页「实时连接」与「分流规则」双列轻量玻璃入口卡：
 * 采用 [LightweightGlassCard] 控制同屏折射预算，并通过 `IntrinsicSize.Min` 保证左右两卡等高。
 */
@Composable
private fun HomeNetworkToolsRow(
    clashRunning: Boolean,
    onOpenConnections: () -> Unit,
    onOpenRules: () -> Unit,
) {
    val offlineSubtitle = stringResource(R.string.home_network_tools_offline_hint)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HomeNetworkToolCard(
            icon = Icons.Rounded.Hub,
            title = stringResource(R.string.home_connections_title),
            subtitle = if (clashRunning) {
                stringResource(R.string.home_connections_subtitle_running)
            } else {
                offlineSubtitle
            },
            clashRunning = clashRunning,
            onClick = onOpenConnections,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        HomeNetworkToolCard(
            icon = Icons.AutoMirrored.Rounded.AltRoute,
            title = stringResource(R.string.home_rules_title),
            subtitle = if (clashRunning) {
                stringResource(R.string.home_rules_subtitle_running)
            } else {
                offlineSubtitle
            },
            clashRunning = clashRunning,
            onClick = onOpenRules,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun HomeNetworkToolCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    clashRunning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClashLiquidTheme.colors

    LightweightGlassCard(
        modifier = modifier.defaultMinSize(minHeight = 84.dp),
        shape = ContinuousRoundedCornerShape(20.dp),
        contentPadding = PaddingValues(14.dp),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidIconBadge(
                    icon = icon,
                    contentDescription = title,
                    size = 34.dp,
                    glyphScale = 19f / 34f,
                    tone = if (clashRunning) LiquidBadgeTone.Primary else LiquidBadgeTone.Neutral,
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeUnlockTestCard(
    clashRunning: Boolean,
    onClick: () -> Unit,
) {
    val colors = ClashLiquidTheme.colors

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
                icon = Icons.Rounded.LiveTv,
                contentDescription = stringResource(R.string.unlock_test),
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
                    text = stringResource(R.string.unlock_test),
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.unlock_test_home_subtitle),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!clashRunning) {
                LiquidGlassPillBadge(
                    text = stringResource(R.string.offline),
                    tintColor = Color.Unspecified,
                    contentColor = colors.textSecondary,
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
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
                LiquidGlassPillBadge(
                    text = stringResource(R.string.logs_recording),
                    tintColor = colors.primary,
                    contentColor = colors.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
